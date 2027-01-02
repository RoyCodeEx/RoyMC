package com.roy.roycore.grave;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.database.DatabaseManager;
import com.roy.roycore.portal.CombatTracker;
import com.roy.roycore.util.SoundResolver;
import com.roy.roycore.util.Text;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/**
 * 1.8.2 자체 묘비 시스템의 정책 조율 서비스 — 사망 저장 · 초과/만료 이관 · 회수(3단계 체크포인트) · 추적 · 관리자 복구.
 * 공개 API({@link GraveApi})도 이 서비스가 구현합니다.
 */
public final class GraveService implements GraveApi {
    public record DeathSaveResult(long id, Long migratedId, boolean xpOnly, boolean fallback, String note,
                                  String world, int x, int y, int z, int stacks, int xp, long expiresAt,
                                  boolean pendingFull) {
    }

    private final RoyCorePlugin plugin;
    private final DatabaseManager db;
    private final GraveConfig cfg;
    private final GraveRepository repo;
    private final SafeSpotFinder finder;
    private final DeathCheckpointTracker checkpoints;
    private final GraveHologram hologram;
    private final GraveTracker tracker;
    private final GraveCompass compass;
    private final GraveReturnScroll scroll;
    private final GraveListGui gui;

    private final Map<String, Predicate<UUID>> exclusions = new LinkedHashMap<>();
    private final Map<String, Predicate<UUID>> teleportBlockers = new LinkedHashMap<>();
    private final Map<Long, GraveRecord> openIndex = new ConcurrentHashMap<>();
    private final Map<UUID, Long> claimCooldown = new HashMap<>();
    private final Map<UUID, Long> graceUntil = new HashMap<>();
    private final List<BukkitTask> tasks = new ArrayList<>();
    private volatile boolean gravesXActive;
    private volatile int quarantineCount;
    private volatile boolean bootQuarantinePending;
    private volatile Consumer<UUID> trackingHook;
    /** 온라인 플레이어 조회(기본 Bukkit.getPlayer · 테스트·진단에서 주입 가능). */
    private volatile Function<UUID, Player> playerLookup = Bukkit::getPlayer;

    public GraveService(RoyCorePlugin plugin, DatabaseManager db) {
        this.plugin = plugin;
        this.db = db;
        this.cfg = new GraveConfig(plugin);
        this.repo = new GraveRepository(db);
        this.finder = new SafeSpotFinder(plugin, cfg);
        this.checkpoints = new DeathCheckpointTracker(cfg, finder);
        this.hologram = new GraveHologram(plugin, cfg);
        this.tracker = new GraveTracker(plugin, this);
        this.compass = new GraveCompass(plugin, cfg);
        this.scroll = new GraveReturnScroll(plugin, this);
        this.gui = new GraveListGui(plugin, this);
    }

    // ------------------------------------------------------------------
    // 접근자
    // ------------------------------------------------------------------

    public GraveConfig cfg() { return cfg; }
    public GraveRepository repository() { return repo; }
    public SafeSpotFinder finder() { return finder; }
    public DeathCheckpointTracker checkpoints() { return checkpoints; }
    public GraveHologram hologram() { return hologram; }
    public GraveTracker tracker() { return tracker; }
    public GraveCompass compass() { return compass; }
    public GraveReturnScroll scroll() { return scroll; }
    public GraveListGui gui() { return gui; }
    public boolean gravesXActive() { return gravesXActive; }
    public int quarantineCount() { return quarantineCount; }

    @Override
    public boolean isEnabled() {
        return cfg.enabled() && !gravesXActive;
    }

    @Override
    public boolean visualTrackingEnabled() {
        return cfg.trackerVisualHologram();
    }

    // ------------------------------------------------------------------
    // 기동 · 종료
    // ------------------------------------------------------------------

    public void start() {
        detectGravesX();
        if (!cfg.enabled()) {
            plugin.getLogger().info("[Grave] graves.enabled=false — 자체 묘비 비활성");
            return;
        }
        recoverOnBoot();
        rebuildOpenIndex();
        if (isEnabled()) {
            startTasks();
        }
        plugin.getLogger().info("[Grave] 자체 묘비 " + (isEnabled() ? "ON" : "OFF(공존 중단)")
                + " · OPEN " + openIndex.size() + "기 · 격리 " + quarantineCount + "기"
                + " · 최대 " + cfg.maxPerPlayer() + "기 · 만료 " + cfg.expireHours() + "h");
    }

    private void detectGravesX() {
        try {
            var pm = plugin.getServer().getPluginManager();
            var gx = pm.getPlugin("GravesX");
            gravesXActive = cfg.detectGravesX() && gx != null && pm.isPluginEnabled(gx);
        } catch (RuntimeException ignored) {
            gravesXActive = false;
        }
        if (gravesXActive) {
            plugin.getLogger().warning("[RoyCore] GravesX가 활성화되어 있어 자체 묘비 생성을 중단합니다(이중 생성 방지).");
        }
    }

    /** 기동 복구: PENDING_COMMITTED → 자동 CLAIMED · LOCKED → QUARANTINE + OP 알림 예약. */
    public void recoverOnBoot() {
        long now = System.currentTimeMillis();
        try {
            int autoClosed = repo.autoClosePendingCommitted(now);
            int quarantined = repo.quarantineLockedAtBoot(now);
            quarantineCount = repo.countByState(GraveState.QUARANTINE);
            if (autoClosed > 0) {
                plugin.getLogger().info("[Grave] 중단 회수 " + autoClosed + "건 자동 마감");
            }
            if (quarantined > 0) {
                plugin.getLogger().warning("[Grave] 격리 " + quarantined + "건 — /roycore grave status");
                bootQuarantinePending = true;
            }
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] 기동 복구 실패", ex);
        }
    }

    private void startTasks() {
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin,
                () -> checkpoints.tick(Bukkit.getOnlinePlayers()), cfg.checkpointTicks(), cfg.checkpointTicks()));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, tracker::tick, 20L, 20L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::refreshHolograms, 40L, cfg.refreshSeconds() * 20L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, 6000L, 6000L));
    }

    public void shutdown() {
        for (BukkitTask task : tasks) {
            try {
                task.cancel();
            } catch (RuntimeException ignored) {
                // 이미 취소됨
            }
        }
        tasks.clear();
        try {
            gui.closeAll();
        } catch (RuntimeException ignored) {
            // 무시
        }
        hologram.removeAll();
        tracker.clearAll();
        checkpoints.clearAll();
        graceUntil.clear();
        claimCooldown.clear();
        scroll.clearAll();
        openIndex.clear();
    }

    public void reloadSettings() {
        cfg.reload();
        try {
            quarantineCount = repo.countByState(GraveState.QUARANTINE);
            rebuildOpenIndex();
        } catch (SQLException ignored) {
            // 무시
        }
    }

    public void rebuildOpenIndex() {
        try {
            Map<Long, GraveRecord> fresh = new LinkedHashMap<>();
            for (GraveRecord g : repo.listOpenMetaAll()) {
                fresh.put(g.id(), g);
            }
            openIndex.clear();
            openIndex.putAll(fresh);
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] OPEN 인덱스 갱신 실패", ex);
        }
    }

    /** DB 기준 단건 조회(캐시 없음 — 상태 변경을 항상 반영). */
    public GraveRecord openMeta(long id) {
        if (id <= 0) {
            return null;
        }
        try {
            GraveRecord g = repo.findMeta(id);
            if (g == null || g.state() != GraveState.OPEN) {
                return null;
            }
            return g;
        } catch (SQLException ex) {
            return null;
        }
    }

    private List<GraveRecord> openInChunk(String worldName, int chunkX, int chunkZ) {
        List<GraveRecord> list = new ArrayList<>();
        for (GraveRecord g : openIndex.values()) {
            if (g.chunkX() == chunkX && g.chunkZ() == chunkZ && g.world().equals(worldName)) {
                list.add(g);
            }
        }
        return list;
    }

    // ------------------------------------------------------------------
    // 훅 · API
    // ------------------------------------------------------------------

    @Override
    public void registerExclusion(String key, Predicate<UUID> excluded) {
        if (key == null || key.isBlank()) {
            return;
        }
        if (excluded == null) {
            exclusions.remove(key);
        } else {
            exclusions.put(key, excluded);
        }
    }

    @Override
    public void registerTeleportBlocker(String key, Predicate<UUID> blocked) {
        if (key == null || key.isBlank()) {
            return;
        }
        if (blocked == null) {
            teleportBlockers.remove(key);
        } else {
            teleportBlockers.put(key, blocked);
        }
    }

    @Override
    public void setTrackingHook(Consumer<UUID> hook) {
        this.trackingHook = hook;
        this.tracker.setHook(hook);
    }

    public boolean isExcluded(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        for (Predicate<UUID> p : exclusions.values()) {
            try {
                if (p.test(playerId)) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // 훅 예외는 무시
            }
        }
        return false;
    }

    public boolean isTeleportBlocked(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        for (Predicate<UUID> p : teleportBlockers.values()) {
            try {
                if (p.test(playerId)) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // 훅 예외는 무시
            }
        }
        return false;
    }

    @Override
    public int openCount(UUID ownerId) {
        if (ownerId == null) {
            return 0;
        }
        try {
            return repo.countOpen(ownerId);
        } catch (SQLException ex) {
            return 0;
        }
    }

    @Override
    public GraveTarget trackingTarget(UUID playerId) {
        Long id = tracker.trackingId(playerId);
        if (id == null) {
            return null;
        }
        GraveRecord g = openMeta(id);
        return g == null ? null : g.toTarget();
    }

    public int totalOpen() {
        try {
            return repo.countOpenAll();
        } catch (SQLException ex) {
            return openIndex.size();
        }
    }

    public List<GraveRecord> quarantineList() {
        try {
            return repo.listByState(GraveState.QUARANTINE);
        } catch (SQLException ex) {
            return List.of();
        }
    }

    // ------------------------------------------------------------------
    // 사망 처리 (MONITOR)
    // ------------------------------------------------------------------

    public void handleDeath(Player player, PlayerDeathEvent event) {
        if (!isEnabled() || player == null) {
            return;
        }
        // 1) 이벤트 값(탑·타 플러그인 강제) — 절대 건드리지 않는다
        if (event.getKeepInventory()) {
            return;
        }
        // 2) 월드·게임룰·override
        World world = player.getWorld();
        if (!cfg.worldAllowed(world)) {
            return;
        }
        // 26.3: GameRule.KEEP_INVENTORY 상수는 deprecated for removal 표시가 있어 헬퍼에서 경고 없이 읽는다(동작 동일).
        boolean rule = keepInventoryGameRule(world);
        if (rule && !(cfg.overrideKeepInventory() && cfg.overrideWorldAllowed(world))) {
            return;
        }
        // 3) 제외: 탑 참가자(훅), 권한, 모드
        if (isExcluded(player.getUniqueId()) || player.hasPermission(cfg.exemptPermission())) {
            return;
        }
        GameMode mode = player.getGameMode();
        if ((cfg.denyCreative() && mode == GameMode.CREATIVE)
                || (cfg.denySpectator() && mode == GameMode.SPECTATOR)) {
            return;
        }
        // 4) 드랍 스냅샷: getItemsToKeep()과 '같은 객체'는 제외(이중 복제 방어), 각 스택 clone
        List<ItemStack> drops = new ArrayList<>();
        List<ItemStack> keep = event.getItemsToKeep();
        for (ItemStack d : event.getDrops()) {
            if (d == null || d.getType().isAir()) {
                continue;
            }
            boolean kept = false;
            if (keep != null) {
                for (ItemStack k : keep) {
                    if (k == d) {
                        kept = true;
                        break;
                    }
                }
            }
            if (!kept) {
                drops.add(d.clone());
            }
        }
        int xp = event.shouldDropExperience() ? Math.max(0, event.getDroppedExp()) : 0;
        if (drops.isEmpty() && (xp <= 0 || !cfg.xpOnlyGrave())) {
            return;
        }
        // 5) 안전 좌표(트랜잭션 밖)
        Location deathLoc = player.getLocation();
        SafeSpotFinder.Result spot;
        try {
            spot = finder.find(player.getUniqueId(), world, deathLoc.getX(), deathLoc.getY(), deathLoc.getZ(), checkpoints);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("[Grave] 안전 좌표 탐색 실패 — 사망 좌표 사용: " + ex);
            spot = new SafeSpotFinder.Result(deathLoc.getBlockX(), deathLoc.getBlockY(), deathLoc.getBlockZ(),
                    true, "last-resort");
        }
        // 6) 직렬화 + 4MB 상한 (트랜잭션 밖)
        byte[] blob;
        try {
            blob = drops.isEmpty() ? new byte[0] : ItemStack.serializeItemsAsBytes(drops.toArray(new ItemStack[0]));
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("[Grave] 직렬화 실패 — 바닐라 드랍 유지: " + ex);
            return;
        }
        if (blob.length > cfg.maxBlobBytes()) {
            plugin.getLogger().warning("[Grave] 직렬화 " + blob.length + "B > 상한 " + cfg.maxBlobBytes() + "B — 바닐라 드랍 유지");
            return;
        }
        // 7) DB 트랜잭션 — 실패하면 아무것도 건드리지 않는다
        DeathSaveResult res;
        try {
            res = saveOnDeath(player, world, deathLoc, spot, drops, blob, xp, causeOf(player));
        } catch (SQLException | RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] 저장 실패 — 바닐라 드랍 유지", ex);
            return;
        }
        if (res == null) {
            return;
        }
        if (res.pendingFull()) {
            plugin.configManager().send(player, "grave-overflow-pending-full", Map.of());
            plugin.getLogger().warning("[Grave] 대기 보관함 가득 참 — 신규 사망은 바닐라 드랍 (owner=" + player.getName() + ")");
            return;
        }
        // 8) 저장 성공 확인 후에만 비움
        event.getDrops().clear();
        event.setDroppedExp(0);
        // 9) 표시·안내·감사
        afterCreated(player, res);
    }

    @SuppressWarnings("removal")
    private static boolean keepInventoryGameRule(World world) {
        return Boolean.TRUE.equals(world.getGameRuleValue(GameRule.KEEP_INVENTORY));
    }

    private static String causeOf(Player player) {
        try {
            EntityDamageSourceLike cause = new EntityDamageSourceLike(player);
            return cause.text();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 사망 원인 요약(Phase 3 대비 cause 컬럼) — 실패해도 null. */
    private static final class EntityDamageSourceLike {
        private final Player player;

        EntityDamageSourceLike(Player player) {
            this.player = player;
        }

        String text() {
            try {
                var lc = player.getLastDamageCause();
                if (lc == null || lc.getCause() == null) {
                    return null;
                }
                return lc.getCause().name();
            } catch (RuntimeException ex) {
                return null;
            }
        }
    }

    /** 사망 저장 트랜잭션(초과 이관 + INSERT). 정책상 미생성은 null, 대기 보관함 가득은 pendingFull=true. */
    public DeathSaveResult saveOnDeath(Player player, World world, Location deathLoc, SafeSpotFinder.Result spot,
                                       List<ItemStack> drops, byte[] blob, int xp, String cause) throws SQLException {
        UUID owner = player.getUniqueId();
        String ownerName = player.getName();
        String worldName = world.getName();
        int stacks = drops.size();
        boolean xpOnly = stacks == 0 && xp > 0;
        long now = System.currentTimeMillis();
        long expiresAt = now + (long) Math.ceil(cfg.expireHours() * 3_600_000.0);
        return db.transaction(conn -> {
            int openCount = repo.countOpen(conn, owner);
            Long migratedId = null;
            if (openCount >= cfg.maxPerPlayer()) {
                if (cfg.overflowPolicy().equals("VANILLA_DROP")) {
                    return null;
                } else if (cfg.overflowPolicy().equals("EXPIRE_OLDEST")) {
                    GraveRecord oldest = repo.oldestOpen(conn, owner);
                    if (oldest != null && repo.markExpiredBlobCleared(conn, oldest.id(), now)) {
                        migratedId = oldest.id();
                    }
                } else {
                    GraveRecord oldest = repo.oldestOpen(conn, owner);
                    if (oldest != null) {
                        byte[] oldBlob = repo.loadBlob(conn, oldest.id());
                        List<ItemStack> oldItems = deserializeBlob(oldBlob);
                        int needRows = GraveRepository.pendingRowsFor(oldItems);
                        int pendingRows = repo.countPendingRows(conn, owner);
                        if (pendingRows + needRows > cfg.pendingMaxRows()) {
                            return new DeathSaveResult(-1, null, false, false, null, worldName,
                                    spot.x(), spot.y(), spot.z(), stacks, xp, 0, true);
                        }
                        if (needRows > 0) {
                            GraveRepository.insertPendingStacks(conn, owner, oldItems, "grave:migrated:" + oldest.id(), now);
                        }
                        if (!repo.markMigrated(conn, oldest.id(), now)) {
                            throw new SQLException("markMigrated rows!=1 (id=" + oldest.id() + ")");
                        }
                        migratedId = oldest.id();
                    }
                }
            }
            long id = repo.insertOpen(conn, owner, ownerName, worldName, deathLoc.getX(), deathLoc.getY(), deathLoc.getZ(),
                    spot.x(), spot.y(), spot.z(), blob, blob.length, stacks, xp, spot.fallback(), cause, spot.note(),
                    now, expiresAt);
            if (id <= 0) {
                throw new SQLException("insertOpen generated key missing");
            }
            return new DeathSaveResult(id, migratedId, xpOnly, spot.fallback(), spot.note(), worldName,
                    spot.x(), spot.y(), spot.z(), stacks, xp, expiresAt, false);
        });
    }

    private void afterCreated(Player player, DeathSaveResult res) {
        GraveRecord grave = openMeta(res.id());
        if (grave != null) {
            openIndex.put(grave.id(), grave);
            if (cfg.hologramEnabled()) {
                hologram.spawn(grave);
            }
        }
        Map<String, String> ph = new HashMap<>();
        ph.put("world", res.world());
        ph.put("x", String.valueOf(res.x()));
        ph.put("y", String.valueOf(res.y()));
        ph.put("z", String.valueOf(res.z()));
        ph.put("xp", String.valueOf(res.xp()));
        ph.put("stacks", String.valueOf(res.stacks()));
        ph.put("id", String.valueOf(res.id()));
        String key;
        if (res.xpOnly()) {
            key = "grave-created-xp-only";
        } else if (res.note() != null && res.note().startsWith("moved-out-of-zone")) {
            key = "grave-created-moved";
        } else if (res.fallback()) {
            key = "grave-created-fallback";
        } else {
            key = "grave-created";
        }
        plugin.configManager().send(player, key, ph);
        if (res.migratedId() != null) {
            plugin.configManager().send(player, "grave-migrated-oldest", Map.of(
                    "max", String.valueOf(cfg.maxPerPlayer()),
                    "old_id", String.valueOf(res.migratedId()),
                    "id", String.valueOf(res.id())));
            GraveRecord old = null;            try {
                old = repo.findMeta(res.migratedId());
            } catch (SQLException ignored) {
                // 무시
            }
            if (old != null) {
                hologram.removeQuietly(old);
                tracker.onGraveClosed(old.id());
            }
            openIndex.remove(res.migratedId());
            audit(res.migratedId(), "migrated", player.getUniqueId(), player.getName(), "overflow -> pending");
        }
        audit(res.id(), "created", player.getUniqueId(), player.getName(),
                res.world() + " " + res.x() + "," + res.y() + "," + res.z() + " stacks=" + res.stacks()
                        + " xp=" + res.xp() + (res.note() == null ? "" : " note=" + res.note()));
        plugin.getLogger().info("[Grave] id=" + res.id() + " owner=" + player.getName() + " action=created by="
                + player.getName() + " at=" + res.world() + " " + res.x() + "," + res.y() + "," + res.z());
    }

    // ------------------------------------------------------------------
    // 리스폰 · 접속 · 종료 · 청크
    // ------------------------------------------------------------------

    public void handleRespawn(Player player) {
        if (!isEnabled() || player == null) {
            return;
        }
        List<GraveRecord> open = List.of();
        try {
            open = repo.listOpenMetaByOwner(player.getUniqueId());
        } catch (SQLException ex) {
            plugin.getLogger().warning("[Grave] 리스폰 조회 실패: " + ex);
        }
        GraveRecord latest = open.isEmpty() ? null : open.get(0);
        if (cfg.trackerAutoTrackOnRespawn() && latest != null) {
            tracker.trackQuietly(player.getUniqueId(), latest.id());
        }
        if (cfg.compassOnRespawn()) {
            compass.onRespawn(player, latest);
        }
    }

    public void handleJoin(Player player) {
        if (player == null) {
            return;
        }
        try {
            int pending = plugin.getAttendanceService() == null ? 0
                    : plugin.getAttendanceService().getPendingCount(player.getUniqueId());
            if (pending > 0) {
                plugin.configManager().send(player, "attendance-pending-remaining", Map.of("count", String.valueOf(pending)));
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        if (!isEnabled()) {
            return;
        }
        try {
            List<GraveRecord> open = repo.listOpenMetaByOwner(player.getUniqueId());
            if (!open.isEmpty()) {
                GraveRecord oldest = open.get(open.size() - 1);
                plugin.configManager().send(player, "grave-join-summary", Map.of(
                        "count", String.valueOf(open.size()),
                        "remaining", GraveConfig.formatRemaining(oldest.remainingMillis(System.currentTimeMillis()))));
            }
            quarantineCount = repo.countByState(GraveState.QUARANTINE);
            if (player.isOp() && quarantineCount > 0) {
                plugin.configManager().send(player, "grave-status-quarantine-warn", Map.of(
                        "count", String.valueOf(quarantineCount)));
                bootQuarantinePending = false;
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("[Grave] 접속 요약 실패: " + ex);
        }
    }

    public void handleQuit(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        tracker.clear(uuid);
        graceUntil.remove(uuid);
        claimCooldown.remove(uuid);
        scroll.clearRuntime(uuid);
    }

    public void handleChunkLoad(Chunk chunk) {
        if (!isEnabled() || !cfg.hologramEnabled() || chunk == null) {
            return;
        }
        List<GraveRecord> list = openInChunk(chunk.getWorld().getName(), chunk.getX(), chunk.getZ());
        if (list.isEmpty()) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (GraveRecord g : list) {
                GraveRecord fresh = openMeta(g.id());
                if (fresh == null) {
                    openIndex.remove(g.id());
                    continue;
                }
                hologram.spawn(fresh);
            }
        });
    }

    public void handleChunkUnload(Chunk chunk) {
        if (chunk == null) {
            return;
        }
        List<GraveRecord> list = openInChunk(chunk.getWorld().getName(), chunk.getX(), chunk.getZ());
        if (list.isEmpty()) {
            return;
        }
        hologram.removeForChunk(chunk.getWorld(), chunk.getX(), chunk.getZ(), list);
    }

    // ------------------------------------------------------------------
    // 상호작용 · 회수
    // ------------------------------------------------------------------

    public void handleInteractEntity(Player player, Entity clicked) {
        if (!isEnabled() || player == null || clicked == null) {
            return;
        }
        if (!hologram.isGraveDisplay(clicked)) {
            return;
        }
        if (!GraveHologram.PART_HITBOX.equals(hologram.displayPartOf(clicked))) {
            return;
        }
        long id;
        try {
            id = Long.parseLong(hologram.displayIdOf(clicked));
        } catch (RuntimeException ex) {
            return;
        }
        if (player.isSneaking()) {
            preview(player, id);
            return;
        }
        claimGrave(player, id, "interact");
    }

    /** Shift+우클릭 미리보기 — 상태 변경 0, 종류·수량 최대 12종 + 외 N스택 + XP + 남은 시간. */
    public void preview(Player player, long id) {
        GraveRecord grave = openMeta(id);
        if (grave == null) {
            plugin.configManager().send(player, "grave-claim-none", Map.of());
            return;
        }
        List<ItemStack> items;
        try {
            items = deserializeBlob(repo.loadBlob(id));
        } catch (SQLException | RuntimeException ex) {
            plugin.configManager().send(player, "grave-claim-busy", Map.of());
            return;
        }
        Map<String, String> ph = new HashMap<>();
        ph.put("id", String.valueOf(grave.id()));
        ph.put("stacks", String.valueOf(items.size()));
        ph.put("xp", String.valueOf(grave.xp()));
        ph.put("remaining", GraveConfig.formatRemaining(grave.remainingMillis(System.currentTimeMillis())));
        player.sendMessage(plugin.configManager().msg("grave-preview-header", ph));
        if (items.isEmpty()) {
            player.sendMessage(plugin.configManager().msg("grave-preview-none", Map.of()));
            return;
        }
        int shown = 0;
        for (ItemStack item : items) {
            if (shown >= 12) {
                break;
            }
            String name = item.getType().name();
            try {
                if (item.hasItemMeta() && item.getItemMeta() != null && item.getItemMeta().hasDisplayName()) {
                    name = Text.plain(item.getItemMeta().displayName());
                }
            } catch (RuntimeException ignored) {
                // 이름을 못 읽으면 재질 이름
            }
            player.sendMessage(plugin.configManager().msg("grave-preview-line", Map.of(
                    "item", name, "amount", String.valueOf(item.getAmount()))));
            shown++;
        }
        if (items.size() > 12) {
            player.sendMessage(plugin.configManager().msg("grave-preview-more", Map.of(
                    "more", String.valueOf(items.size() - 12))));
        }
    }

    public boolean withinClaimRadius(Player player, GraveRecord grave) {
        if (player == null || grave == null) {
            return false;
        }
        Location loc = player.getLocation();
        if (loc.getWorld() == null || !loc.getWorld().getName().equals(grave.world())) {
            return false;
        }
        double dx = (grave.x() + 0.5) - loc.getX();
        double dy = (grave.y() + 0.5) - loc.getY();
        double dz = (grave.z() + 0.5) - loc.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz) <= cfg.claimRadius() + 0.75;
    }

    public boolean isFamily(Player player) {
        if (player == null) {
            return false;
        }
        return cfg.isFamilyUuid(player.getUniqueId()) || player.hasPermission(cfg.familyPermission());
    }

    /** 소유자 / 가족 / claim.other 권한 / 보호 시간(12h) 경과 후 전체 공개 여부. */
    public boolean canClaim(Player player, GraveRecord grave) {
        if (player == null || grave == null) {
            return false;
        }
        if (grave.ownerUuid().equals(player.getUniqueId())) {
            return true;
        }
        if (isFamily(player)) {
            return true;
        }
        if (player.hasPermission(cfg.otherPerm())) {
            return true;
        }
        long protectUntil = grave.createdAt() + cfg.ownerOnlyHours() * 3_600_000L;
        return System.currentTimeMillis() >= protectUntil && "ALL".equals(cfg.afterHours());
    }

    /**
     * 회수 단일 진입점 — 모든 경로(우클릭·명령·GUI)가 이 메서드를 사용합니다.
     * ① 원자 잠금(LOCKED) → ② 권한·보호 재확인 → ③ blob 역직렬화 → ④ 지급 → ⑤ PENDING_COMMITTED → ⑥ CLAIMED → ⑦ 후처리.
     */
    public boolean claimGrave(Player player, long id, String source) {
        if (player == null) {
            return false;
        }
        if (!isEnabled()) {
            plugin.configManager().send(player, "grave-disabled", Map.of());
            return false;
        }
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        Long last = claimCooldown.get(uuid);
        if (last != null && now - last < cfg.claimCooldownMs()) {
            plugin.configManager().send(player, "grave-claim-cooldown", Map.of());
            return false;
        }
        // ① 원자 잠금 — 유일한 중복 방지 관문
        boolean locked;
        try {
            locked = repo.claimLock(id, uuid, now);
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] 회수 잠금 실패 id=" + id, ex);
            plugin.configManager().send(player, "grave-claim-busy", Map.of());
            return false;
        }
        if (!locked) {
            plugin.configManager().send(player, "grave-claim-none", Map.of());
            return false;
        }
        GraveRecord grave;
        try {
            grave = repo.findMeta(id);
        } catch (SQLException ex) {
            safeRevertLock(id, now);
            plugin.configManager().send(player, "grave-claim-busy", Map.of());
            return false;
        }
        if (grave == null) {
            plugin.configManager().send(player, "grave-claim-none", Map.of());
            return false;
        }
        // ② 권한·보호 재확인
        if (!canClaim(player, grave)) {
            safeRevertLock(id, now);
            long protectMs = Math.max(0L, grave.createdAt() + cfg.ownerOnlyHours() * 3_600_000L - now);
            plugin.configManager().send(player, "grave-protected", Map.of(
                    "owner", grave.ownerName(),
                    "hours", String.valueOf((protectMs + 3_599_999L) / 3_600_000L)));
            return false;
        }
        // ③ blob 로드 · 역직렬화
        List<ItemStack> items;
        try {
            items = deserializeBlob(repo.loadBlob(id));
        } catch (SQLException ex) {
            quarantine(id, "blob-corrupt", now);
            plugin.getLogger().log(Level.SEVERE, "[Grave] blob 로드 실패 — 격리 id=" + id, ex);
            plugin.configManager().send(player, "grave-claim-busy", Map.of());
            return false;
        } catch (RuntimeException ex) {
            quarantine(id, "blob-corrupt", now);
            plugin.getLogger().log(Level.SEVERE, "[Grave] blob 역직렬화 실패 — 격리 id=" + id, ex);
            plugin.configManager().send(player, "grave-claim-busy", Map.of());
            return false;
        }
        boolean self = grave.ownerUuid().equals(uuid);
        boolean proxyPending = !self && "PENDING_OWNER".equals(cfg.otherClaim());
        // ④ 지급
        int pendingStacks = 0;
        UUID pendingOwner;
        String pendingSource;
        if (proxyPending) {
            pendingOwner = grave.ownerUuid();
            pendingSource = "grave:proxy:" + id;
            pendingStacks = GraveRepository.pendingRowsFor(items);
            // 아이템은 원 소유자 대기 보관함으로 (⑤에서 INSERT) — 회수자 인벤에는 넣지 않는다
        } else {
            List<ItemStack> overflow = giveItems(player, items);
            pendingOwner = uuid;
            pendingSource = "grave:claim-remainder:" + id;
            pendingStacks = GraveRepository.pendingRowsFor(overflow);
            items = overflow;
        }
        // ⑤ 경험치 (타인 회수는 회수자에게)
        if (grave.xp() > 0) {
            try {
                player.giveExp(grave.xp());
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("[Grave] 경험치 지급 실패: " + ex);
            }
        }
        // ⑥ PENDING_COMMITTED 체크포인트 (한 트랜잭션: 잔여 pending INSERT + phase)
        long commitNow = System.currentTimeMillis();
        final List<ItemStack> pendingItems = items;
        boolean committed;
        try {
            committed = db.transaction(conn -> repo.markPendingCommitted(conn, id, pendingOwner, pendingItems,
                    pendingSource, commitNow));
        } catch (SQLException | RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] PENDING_COMMITTED 실패 id=" + id
                    + " — 상태 LOCKED 유지(기동/스윕 시 격리)", ex);
            plugin.configManager().send(player, "grave-claim-busy", Map.of());
            return false;
        }
        if (!committed) {
            plugin.getLogger().severe("[Grave] PENDING_COMMITTED rows!=1 id=" + id + " — 상태 LOCKED 유지");
            plugin.configManager().send(player, "grave-claim-busy", Map.of());
            return false;
        }
        // ⑦ 최종 확정
        long finalNow = System.currentTimeMillis();
        boolean claimed;
        try {
            claimed = repo.markClaimed(id, finalNow);
        } catch (SQLException ex) {
            claimed = false;
        }
        if (!claimed) {
            plugin.getLogger().warning("[Grave] 최종 확정 rows!=1 id=" + id + " — 기동 시 자동 마감 예정");
        }
        // ⑧ 후처리
        claimCooldown.put(uuid, finalNow);
        hologram.removeQuietly(grave);
        tracker.onGraveClosed(id);
        compass.removeFrom(player);
        openIndex.remove(id);
        // 무적 부여(회수 성공 직후 — 공격 시 즉시 해제)
        if (cfg.claimGraceSeconds() > 0) {
            graceUntil.put(uuid, finalNow + cfg.claimGraceSeconds() * 1000L);
        }        playClaimEffect(player, grave);
        Map<String, String> ph = new HashMap<>();
        ph.put("id", String.valueOf(id));
        ph.put("stacks", String.valueOf(grave.itemCount()));
        ph.put("xp", String.valueOf(grave.xp()));
        plugin.configManager().send(player, "grave-claim-success", ph);
        if (pendingStacks > 0) {
            plugin.configManager().send(player, "grave-claim-pending", Map.of(
                    "stacks", String.valueOf(pendingStacks),
                    "owner", grave.ownerName()));
        }
        audit(id, "claimed", uuid, player.getName(), "source=" + source + " self=" + self
                + " pendingStacks=" + pendingStacks);
        plugin.getLogger().info("[Grave] id=" + id + " owner=" + grave.ownerName() + " action=claimed by="
                + player.getName() + " source=" + source);
        return true;
    }

    private void safeRevertLock(long id, long now) {
        try {
            repo.revertLock(id, now);
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] 잠금 되돌림 실패 id=" + id, ex);
        }
    }

    private void quarantine(long id, String note, long now) {
        try {
            boolean ok = repo.quarantine(id, note, now);
            quarantineCount = repo.countByState(GraveState.QUARANTINE);
            GraveRecord g = repo.findMeta(id);
            if (g != null) {
                hologram.removeQuietly(g);
            }
            tracker.onGraveClosed(id);
            openIndex.remove(id);
            audit(id, "quarantined", null, null, note);
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] 격리 실패 id=" + id, ex);
        }
    }

    /** 갑옷 4칸(빈 칸 자동 장착) → 보조손(빈 칸) → 일반 인벤 addItem. 남은 스택을 반환. */
    private List<ItemStack> giveItems(Player player, List<ItemStack> items) {
        List<ItemStack> overflow = new ArrayList<>();
        List<ItemStack> rest = new ArrayList<>();
        for (ItemStack item : items) {
            if (item == null || item.getType().isAir() || item.getAmount() <= 0) {
                continue;
            }
            boolean placed = false;
            if (cfg.autoEquipArmor() && item.getAmount() == 1) {
                EquipmentSlot slot = armorSlot(item.getType());
                if (slot != null && isEmptyArmorSlot(player, slot)) {
                    setArmorSlot(player, slot, item.clone());
                    placed = true;
                } else if (slot == null && isOffhandCandidate(item) && isEmptyOffHand(player)) {
                    player.getInventory().setItemInOffHand(item.clone());
                    placed = true;
                }
            }
            if (!placed) {
                rest.add(item.clone());
            }
        }
        for (ItemStack item : rest) {
            Map<Integer, ItemStack> leftover = player.getInventory().addItem(item.clone());
            if (leftover != null) {
                overflow.addAll(leftover.values());
            }
        }
        return overflow;
    }

    private static EquipmentSlot armorSlot(Material type) {
        String n = type.name();
        if (n.endsWith("_HELMET") || n.equals("TURTLE_HELMET") || n.equals("CARVED_PUMPKIN") || n.equals("PLAYER_HEAD")) {
            return EquipmentSlot.HEAD;
        }
        if (n.endsWith("_CHESTPLATE") || n.equals("ELYTRA")) {
            return EquipmentSlot.CHEST;
        }
        if (n.endsWith("_LEGGINGS")) {
            return EquipmentSlot.LEGS;
        }
        if (n.endsWith("_BOOTS")) {
            return EquipmentSlot.FEET;
        }
        return null;
    }

    private static boolean isOffhandCandidate(ItemStack item) {
        Material type = item.getType();
        String n = type.name();
        return n.equals("SHIELD") || n.equals("TOTEM_OF_UNDYING");
    }

    private static boolean isEmptyArmorSlot(Player player, EquipmentSlot slot) {
        ItemStack cur = switch (slot) {
            case HEAD -> player.getInventory().getHelmet();
            case CHEST -> player.getInventory().getChestplate();
            case LEGS -> player.getInventory().getLeggings();
            case FEET -> player.getInventory().getBoots();
            default -> null;
        };
        return cur == null || cur.getType().isAir();
    }

    private static void setArmorSlot(Player player, EquipmentSlot slot, ItemStack item) {
        switch (slot) {
            case HEAD -> player.getInventory().setHelmet(item);
            case CHEST -> player.getInventory().setChestplate(item);
            case LEGS -> player.getInventory().setLeggings(item);
            case FEET -> player.getInventory().setBoots(item);
            default -> {
            }
        }
    }

    private static boolean isEmptyOffHand(Player player) {
        ItemStack cur = player.getInventory().getItemInOffHand();
        return cur == null || cur.getType().isAir();
    }

    private void playClaimEffect(Player player, GraveRecord grave) {
        if (!cfg.claimEffectEnabled()) {
            return;
        }
        try {
            World world = Bukkit.getWorld(grave.world());
            if (world == null) {
                return;
            }
            Location loc = new Location(world, grave.x() + 0.5, grave.y() + 0.5, grave.z() + 0.5);
            Particle particle;
            try {
                particle = Particle.valueOf(cfg.claimEffectParticle().toUpperCase(java.util.Locale.ROOT));
            } catch (RuntimeException ex) {
                particle = Particle.HAPPY_VILLAGER;
            }
            world.spawnParticle(particle, loc, 8, 0.4, 0.5, 0.4);
            Sound sound = SoundResolver.resolve(plugin.getLogger(), cfg.claimEffectSound(), Sound.BLOCK_BELL_USE);
            world.playSound(loc, sound, 1.0F, 1.0F);
        } catch (RuntimeException ignored) {
            // 연출 실패는 회수 성공에 영향을 주지 않는다
        }
    }

    // ------------------------------------------------------------------
    // 3초 무적
    // ------------------------------------------------------------------

    public boolean isGraced(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        Long until = graceUntil.get(playerId);
        if (until == null) {
            return false;
        }
        if (until <= System.currentTimeMillis()) {
            graceUntil.remove(playerId);
            return false;
        }
        return true;
    }

    public void clearGrace(UUID playerId) {
        if (playerId != null) {
            graceUntil.remove(playerId);
        }
    }

    // ------------------------------------------------------------------
    // 주기 작업 — 만료 스윕 · 텍스트 갱신
    // ------------------------------------------------------------------

    public void refreshHolograms() {
        if (!isEnabled() || !cfg.hologramEnabled()) {
            return;
        }
        try {
            hologram.refreshAll(repo.listOpenMetaAll());
        } catch (SQLException ex) {
            plugin.getLogger().warning("[Grave] 표시 갱신 실패: " + ex);
        }
    }

    public void sweep() {
        if (!cfg.enabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        try {
            int stale = repo.quarantineStaleLocked(now, cfg.claimLockTimeoutSeconds());
            if (stale > 0) {
                plugin.getLogger().warning("[Grave] LOCKED 잔존 " + stale + "건 격리 — /roycore grave status");
                bootQuarantinePending = true;
            }
            if (isEnabled()) {
                List<GraveRecord> expired = repo.listExpiredOpen(now, 50);
                for (GraveRecord g : expired) {
                    expireOne(g, now);
                }
            }
            long cutoff = now - cfg.purgeClaimedDays() * 86_400_000L;
            repo.purgeClosed(cutoff);
            repo.purgeAudit(cutoff);
            quarantineCount = repo.countByState(GraveState.QUARANTINE);
            rebuildOpenIndex();
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] 주기 스윕 실패", ex);
        }
    }

    private void expireOne(GraveRecord g, long now) {
        try {
            if ("DELETE".equals(cfg.expireAction())) {
                boolean ok = db.transaction(conn -> repo.markExpiredBlobCleared(conn, g.id(), now));
                if (ok) {
                    hologram.removeQuietly(g);
                    tracker.onGraveClosed(g.id());
                    openIndex.remove(g.id());
                    audit(g.id(), "expired", null, null, "deleted");
                    plugin.getLogger().info("[Grave] id=" + g.id() + " owner=" + g.ownerName() + " action=expired deleted");
                    notifyOwner(g, "grave-expired-deleted", Map.of("id", String.valueOf(g.id())));
                }
                return;
            }
            List<ItemStack> items;
            try {
                items = deserializeBlob(repo.loadBlob(g.id()));
            } catch (RuntimeException ex) {
                quarantine(g.id(), "blob-corrupt-expire", now);
                return;
            }
            int needRows = GraveRepository.pendingRowsFor(items);
            int pendingRows = db.query(conn -> repo.countPendingRows(conn, g.ownerUuid()));
            if (pendingRows + needRows > cfg.pendingMaxRows()) {
                long newExpires = now + cfg.expiryDeferMinutes() * 60_000L;
                repo.deferExpiry(g.id(), newExpires, now);
                audit(g.id(), "deferred", null, null, "pending full " + (pendingRows + needRows) + ">" + cfg.pendingMaxRows());
                plugin.getLogger().info("[Grave] id=" + g.id() + " 만료 연기 — 대기 보관함 가득 참 (" + cfg.expiryDeferMinutes() + "분 뒤 재시도)");
                notifyOwner(g, "grave-expired-deferred", Map.of("id", String.valueOf(g.id()),
                        "minutes", String.valueOf(cfg.expiryDeferMinutes())));
                return;
            }
            boolean ok = db.transaction(conn -> repo.migrateExpired(conn, g.id(), g.ownerUuid(), items, now));
            if (ok) {
                hologram.removeQuietly(g);
                tracker.onGraveClosed(g.id());
                openIndex.remove(g.id());
                audit(g.id(), "expired", null, null, "pending rows=" + needRows);
                plugin.getLogger().info("[Grave] id=" + g.id() + " owner=" + g.ownerName() + " action=expired pending rows=" + needRows);
                notifyOwner(g, "grave-expired-pending", Map.of("id", String.valueOf(g.id()),
                        "stacks", String.valueOf(needRows)));
            }
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] 만료 처리 실패 id=" + g.id(), ex);
        }
    }

    public void setPlayerLookup(Function<UUID, Player> lookup) {
        this.playerLookup = lookup == null ? Bukkit::getPlayer : lookup;
    }

    private void notifyOwner(GraveRecord g, String key, Map<String, String> ph) {
        Function<UUID, Player> lookup = playerLookup;
        Player online = lookup == null ? Bukkit.getPlayer(g.ownerUuid()) : lookup.apply(g.ownerUuid());
        if (online != null && online.isOnline()) {
            plugin.configManager().send(online, key, ph);
        }
    }

    // ------------------------------------------------------------------
    // 관리자 명령 지원
    // ------------------------------------------------------------------

    /** 관리자 복구 — pending: 소유자 대기 보관함으로 INSERT + CLAIMED / discard: 상태만 CLAIMED(blob 유지). */
    public boolean adminRecover(long id, boolean pending) {
        long now = System.currentTimeMillis();
        try {
            GraveRecord g = repo.findMeta(id);
            if (g == null || g.state() != GraveState.QUARANTINE) {
                return false;
            }
            if (pending) {
                List<ItemStack> items = deserializeBlob(repo.loadBlob(id));
                int rows = db.transaction(conn -> {
                    if (!repo.markAdminRecovered(conn, id, "admin-recovered-pending", now)) {
                        return -1;
                    }
                    return GraveRepository.insertPendingStacks(conn, g.ownerUuid(), items, "grave:admin-recover:" + id, now);
                });
                if (rows < 0) {
                    return false;
                }
                audit(id, "recovered", null, null, "pending rows=" + rows);
            } else {
                if (!repo.markAdminDiscarded(id, "admin-discarded", now)) {
                    return false;
                }
                audit(id, "discarded", null, null, "discarded");
            }
            openIndex.remove(id);
            quarantineCount = repo.countByState(GraveState.QUARANTINE);
            return true;
        } catch (SQLException | RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] 관리자 복구 실패 id=" + id, ex);
            return false;
        }
    }

    public boolean adminPurge(long id) {
        try {
            GraveRecord g = repo.findMeta(id);
            if (g == null) {
                return false;
            }
            boolean ok = repo.deleteRow(id);
            if (ok) {
                hologram.removeQuietly(g);
                tracker.onGraveClosed(id);
                openIndex.remove(id);
                audit(id, "purged", null, null, "admin purge state=" + g.state());
                quarantineCount = repo.countByState(GraveState.QUARANTINE);
            }
            return ok;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] 관리자 삭제 실패 id=" + id, ex);
            return false;
        }
    }

    public boolean adminExpireNow(long id) {
        try {
            boolean ok = repo.setExpiresAt(id, System.currentTimeMillis() - 1L, System.currentTimeMillis());
            if (ok) {
                sweep();
            }
            return ok;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] 즉시 만료 실패 id=" + id, ex);
            return false;
        }
    }

    public int adminScan() {
        Set<Long> openIds = new java.util.HashSet<>(openIndex.keySet());
        int removed = hologram.cleanupOrphans(openIds);
        rebuildOpenIndex();
        return removed;
    }

    public boolean consumeBootQuarantinePending() {
        boolean v = bootQuarantinePending;
        bootQuarantinePending = false;
        return v;
    }

    /** 테스트·진단용: 회수 쿨다운(claim-cooldown-ms)을 즉시 해제합니다. */
    public void resetClaimCooldown(UUID playerId) {
        if (playerId != null) {
            claimCooldown.remove(playerId);
        }
    }

    /** 테스트·진단용: GravesX 감지 상태를 강제로 지정합니다(실서버는 pluginManager에서 자동 감지). */
    public void setGravesXDetectedForTest(boolean active) {
        this.gravesXActive = active;
    }

    public void audit(Long graveId, String action, UUID actorUuid, String actorName, String detail) {
        if (!cfg.auditEnabled()) {
            return;
        }
        repo.audit(graveId, action, actorUuid, actorName, detail);
    }

    // ------------------------------------------------------------------
    // 공용 유틸
    // ------------------------------------------------------------------

    public static List<ItemStack> deserializeBlob(byte[] blob) {
        if (blob == null || blob.length == 0) {
            return new ArrayList<>();
        }
        ItemStack[] arr = ItemStack.deserializeItemsFromBytes(blob);
        List<ItemStack> list = new ArrayList<>();
        if (arr != null) {
            for (ItemStack s : arr) {
                if (s != null && !s.getType().isAir()) {
                    list.add(s);
                }
            }
        }
        return list;
    }

    /** 테스트·진단용: 현재 OPEN 인덱스 크기. */
    public int indexSize() {
        return openIndex.size();
    }

    public CombatTracker combatTracker() {
        return plugin.getPortalService().combatTracker();
    }
}
