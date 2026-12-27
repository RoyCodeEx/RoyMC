package com.roy.royrpg.bounty;

import com.roy.roycore.RoyCorePlugin;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.db.RoyRpgDatabase.BountyRow;
import com.roy.royrpg.protection.ProtectionGuard;
import com.roy.royrpg.quest.DailyQuest;
import com.roy.royrpg.quest.QuestService;
import com.roy.royrpg.quest.QuestType;
import com.roy.royrpg.special.SpecialElement;
import com.roy.royrpg.special.SpecialMobFactory;
import com.roy.royrpg.special.SpecialRole;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.7.0 A안 — 현상수배 퀘스트(ELITE_HUNT) + 🧭 토벌 나침반.
 *
 * <ul>
 *   <li>Frontier 월드에서 미달성 ELITE_HUNT 퀘스트를 클릭하면 플레이어 주변 120~250블록의 안전 지형
 *       (물·용암·블록 내부·보호 구역 회피, 청크 안전 로드)에 전용 정예 1마리를 확정 소환하고
 *       {@code 🧭 토벌 나침반}(Material.COMPASS · PDC {@code roymc:bounty_compass} · CompassMeta 로데스톤)을 지급합니다.</li>
 *   <li>나침반을 주손/보조손에 들고 있으면 {@code bounty.actionbar-interval-ticks}(15틱)마다
 *       액션바 {@code 🧭 [정예] 화염 좌비 · 북동쪽 142m} (다른 월드면 {@code 🧭 [정예] 화염 좌비 · Frontier}).</li>
 *   <li>대상 정예 30블록 이내 진입 시 {@code setGlowing(true)} + 알림 1회.</li>
 *   <li>대상 처치(또는 ELITE_HUNT 달성) 시 나침반 자동 회수 + 행 정리. 대상이 사라졌으면 나침반 우클릭으로
 *       새 안전 지점에 재추적(재소환, 쿨타임 60초).</li>
 *   <li>저장: {@code royrpg_bounties}(uuid PK, quest_day, mob_uuid, world, x, y, z, label, active) — 재접속·재시작 유지.</li>
 * </ul>
 */
public final class BountyService implements Listener {
    /** 토벌 나침반 PDC 키 — 값은 quest_day 문자열. */
    public static final NamespacedKey PDC_BOUNTY_COMPASS = new NamespacedKey("roymc", "bounty_compass");

    /** 현상수배 요청 결과. */
    public enum RequestResult {
        SPAWNED, RETRACKED, ALREADY_ACTIVE, COOLDOWN, FRONTIER_REQUIRED, DISABLED, QUEST_NOT_ACTIVE, SPAWN_FAILED
    }

    /** 나침반 우클릭 결과. */
    public enum UseResult {
        ACTIVE, RETRACKED, COOLDOWN, FRONTIER_REQUIRED, NO_BOUNTY, DISABLED
    }

    private final RoyRPGPlugin plugin;
    private final SpecialMobFactory factory;
    private final Map<UUID, BountyRow> bounties = new ConcurrentHashMap<>();
    private final java.util.Set<UUID> nearbyNotified = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastRetrackAt = new ConcurrentHashMap<>();
    /** online 플레이어 조회. 자동 검증에서는 가짜 플레이어로 교체합니다. */
    private volatile Function<UUID, Player> playerLookup = Bukkit::getPlayer;
    private volatile BukkitTask task;

    public BountyService(RoyRPGPlugin plugin, SpecialMobFactory factory) {
        this.plugin = plugin;
        this.factory = factory;
    }

    /** 자동 검증용 플레이어 조회 교체. null이면 기본(Bukkit.getPlayer)으로 되돌립니다. */
    public void setPlayerLookup(Function<UUID, Player> lookup) {
        this.playerLookup = lookup == null ? Bukkit::getPlayer : lookup;
    }

    private Player onlinePlayer(UUID id) {
        if (id == null) {
            return null;
        }
        Player player;
        try {
            player = playerLookup.apply(id);
        } catch (RuntimeException ex) {
            player = null;
        }
        return player != null && player.isOnline() ? player : null;
    }

    // ------------------------------------------------------------------
    // 생명주기
    // ------------------------------------------------------------------

    /** 기동 시 DB(royrpg_bounties)의 활성 행을 캐시에 올립니다. */
    public void load() {
        bounties.clear();
        nearbyNotified.clear();
        if (plugin.database() == null) {
            return;
        }
        for (BountyRow row : plugin.database().loadBounties()) {
            if (row != null && row.uuid() != null && row.active()) {
                bounties.put(row.uuid(), row);
            }
        }
    }

    public void start() {
        restartTask();
    }

    public void restartTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        long interval = plugin.rpgConfig().bountyActionbarIntervalTicks();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        nearbyNotified.clear();
        lastRetrackAt.clear();
    }

    public boolean isTaskRunning() {
        return task != null && !task.isCancelled();
    }

    public BountyRow bountyOf(UUID playerId) {
        return playerId == null ? null : bounties.get(playerId);
    }

    public int activeCount() {
        return bounties.size();
    }

    // ------------------------------------------------------------------
    // 주기 틱: 근접 발광 + 액션바 방향/거리
    // ------------------------------------------------------------------

    /** 경량 타이머 — 활성 토벌이 있는 온라인 플레이어만 순회합니다. */
    public void tick() {
        for (UUID id : new ArrayList<>(bounties.keySet())) {
            Player player = onlinePlayer(id);
            if (player == null) {
                continue;
            }
            BountyRow row = bounties.get(id);
            if (row == null || !row.active()) {
                nearbyNotified.remove(id);
                continue;
            }
            // 날짜가 바뀐 잔여 행 정리
            if (row.questDay() == null || !row.questDay().equals(plugin.questService().currentQuestDay())) {
                clearBounty(id, row, true);
                continue;
            }
            checkProximity(player);
            if (holdsCompass(player)) {
                updateActionBar(player);
            }
        }
    }

    /**
     * 플레이어가 토벌 나침반을 손(주손/보조손)에 들고 있으면 액션바에 방향·거리를 표시합니다.
     * 다른 월드면 {@code 🧭 [정예] 화염 좌비 · Frontier}, 대상이 사라졌으면 재추적 안내를 표시합니다.
     */
    public boolean updateActionBar(Player player) {
        if (player == null || !player.isOnline()) {
            return false;
        }
        BountyRow row = bounties.get(player.getUniqueId());
        if (row == null || !row.active() || !holdsCompass(player)) {
            return false;
        }
        String raw = actionBarText(player, row);
        try {
            player.sendActionBar(Msg.parse(raw, Map.of()));
        } catch (RuntimeException ex) {
            return false;
        }
        return true;
    }

    /** 액션바 MiniMessage 원문(테스트·문서용). */
    public String actionBarText(Player player, BountyRow row) {
        var cfg = plugin.rpgConfig();
        String label = row.label() == null ? "정예" : row.label();
        World world = player == null ? null : player.getWorld();
        if (world == null || row.world() == null || !world.getName().equalsIgnoreCase(row.world())) {
            return cfg.bountyActionbarOtherWorldFormat()
                    .replace("{label}", label)
                    .replace("{world}", row.world() == null ? "?" : row.world());
        }
        LivingEntity target = liveTarget(row);
        if (target == null) {
            return cfg.bountyActionbarMissingFormat().replace("{label}", label);
        }
        Location pl = player.getLocation();
        Location tl = target.getLocation();
        double dx = tl.getX() - pl.getX();
        double dz = tl.getZ() - pl.getZ();
        String direction = directionLabel(dx, dz);
        int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        return cfg.bountyActionbarFormat()
                .replace("{label}", label)
                .replace("{direction}", direction)
                .replace("{distance}", String.valueOf(distance));
    }

    /**
     * 근접 연출: 대상 정예가 같은 월드 30블록 이내면 setGlowing(true) + 첫 진입 때 짧은 알림 1회.
     * 범위를 벗어나면 발광을 해제하고 다시 진입할 때 알림이 나오게 초기화합니다.
     */
    public boolean checkProximity(Player player) {
        if (player == null || !player.isOnline()) {
            return false;
        }
        UUID id = player.getUniqueId();
        BountyRow row = bounties.get(id);
        if (row == null || !row.active()) {
            return false;
        }
        LivingEntity target = liveTarget(row);
        boolean near = false;
        if (target != null && player.getWorld() != null && player.getWorld().equals(target.getWorld())) {
            double radius = plugin.rpgConfig().bountyGlowRadius();
            try {
                double distSq = player.getLocation().distanceSquared(target.getLocation());
                near = distSq <= radius * radius;
            } catch (IllegalArgumentException ignored) {
                near = false;
            }
        }
        if (near) {
            try {
                target.setGlowing(true);
            } catch (RuntimeException ignored) {
                // 발광 설정 실패 무시
            }
            if (nearbyNotified.add(id)) {
                Msg.send(player, plugin, "bounty-nearby-notify",
                        Map.of("label", row.label() == null ? "정예" : row.label()));
            }
            return true;
        }
        if (nearbyNotified.remove(id)) {
            LivingEntity current = liveTarget(row);
            if (current != null) {
                try {
                    current.setGlowing(false);
                } catch (RuntimeException ignored) {
                    // 발광 해제 실패 무시
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 8방위 한글 + 거리
    // ------------------------------------------------------------------

    /** Minecraft 좌표(dx, dz) 기준 8방위 한글 — 북 = -Z, 동 = +X. 예: "북동쪽". */
    public static String directionLabel(double dx, double dz) {
        if (Math.abs(dx) < 1e-9 && Math.abs(dz) < 1e-9) {
            return "현재 위치";
        }
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        if (angle < 0.0) {
            angle += 360.0;
        }
        int index = (int) Math.floor((angle + 22.5) / 45.0) % 8;
        return switch (index) {
            case 0 -> "북쪽";
            case 1 -> "북동쪽";
            case 2 -> "동쪽";
            case 3 -> "남동쪽";
            case 4 -> "남쪽";
            case 5 -> "남서쪽";
            case 6 -> "서쪽";
            default -> "북서쪽";
        };
    }

    public static int horizontalDistance(Location from, Location to) {
        if (from == null || to == null) {
            return 0;
        }
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        return (int) Math.round(Math.sqrt(dx * dx + dz * dz));
    }

    // ------------------------------------------------------------------
    // 요청: 퀘스트/게시판 클릭 → 현상수배 소환 + 나침반 지급
    // ------------------------------------------------------------------

    /**
     * ELITE_HUNT 퀘스트를 클릭했을 때 호출 — Frontier 월드에서만 동작합니다.
     * 이미 대상이 있으면 나침반 좌표만 갱신, 대상이 사라졌으면 쿨타임(60초) 확인 후 재소환합니다.
     */
    public RequestResult requestBounty(Player player, DailyQuest quest) {
        var cfg = plugin.rpgConfig();
        if (!cfg.specialEnabled() || !cfg.bountyEnabled()) {
            if (player != null) {
                Msg.send(player, plugin, "bounty-disabled", Map.of());
            }
            return RequestResult.DISABLED;
        }
        if (player == null || quest == null || quest.type() != QuestType.ELITE_HUNT
                || quest.claimed() || quest.completed()) {
            return RequestResult.QUEST_NOT_ACTIVE;
        }
        if (!isFrontier(player)) {
            Msg.send(player, plugin, "bounty-frontier-required", Map.of());
            return RequestResult.FRONTIER_REQUIRED;
        }
        UUID id = player.getUniqueId();
        String questDay = plugin.questService().questDayOf(player);
        BountyRow existing = bounties.get(id);
        if (existing != null && existing.active() && String.valueOf(existing.questDay()).equals(questDay)) {
            if (liveTarget(existing) != null) {
                giveOrUpdateCompass(player, existing);
                sendBountyMessage(player, existing, "bounty-already-active");
                return RequestResult.ALREADY_ACTIVE;
            }
            return tryRetrack(player, questDay);
        }
        if (existing != null) {
            clearBounty(id, existing, true);
        }
        BountyRow row = spawnBounty(player, questDay);
        if (row == null) {
            Msg.send(player, plugin, "bounty-spawn-failed", Map.of());
            return RequestResult.SPAWN_FAILED;
        }
        bounties.put(id, row);
        plugin.database().saveBounty(row);
        giveOrUpdateCompass(player, row);
        sendBountyMessage(player, row, "bounty-received");
        return RequestResult.SPAWNED;
    }

    /** 나침반 우클릭 — 대상이 사라졌으면 쿨타임(60초) 확인 후 새 안전 지점에 재추적(재소환). */
    public UseResult useCompass(Player player) {
        var cfg = plugin.rpgConfig();
        if (!cfg.specialEnabled() || !cfg.bountyEnabled()) {
            if (player != null) {
                Msg.send(player, plugin, "bounty-disabled", Map.of());
            }
            return UseResult.DISABLED;
        }
        if (player == null) {
            return UseResult.NO_BOUNTY;
        }
        if (!isFrontier(player)) {
            Msg.send(player, plugin, "bounty-frontier-required", Map.of());
            return UseResult.FRONTIER_REQUIRED;
        }
        UUID id = player.getUniqueId();
        BountyRow row = bounties.get(id);
        String questDay = plugin.questService().questDayOf(player);
        if (row == null || !row.active() || row.questDay() == null || !row.questDay().equals(questDay)) {
            Msg.send(player, plugin, "bounty-not-active", Map.of());
            return UseResult.NO_BOUNTY;
        }
        DailyQuest quest = plugin.questService().quest(player, QuestService.SLOT_RANDOM);
        if (quest == null || quest.type() != QuestType.ELITE_HUNT || quest.claimed() || quest.completed()) {
            clearBounty(id, row, true);
            Msg.send(player, plugin, "bounty-not-active", Map.of());
            return UseResult.NO_BOUNTY;
        }
        if (liveTarget(row) != null) {
            giveOrUpdateCompass(player, row);
            sendBountyMessage(player, row, "bounty-already-active");
            return UseResult.ACTIVE;
        }
        return switch (tryRetrack(player, questDay)) {
            case RETRACKED -> UseResult.RETRACKED;
            case COOLDOWN -> UseResult.COOLDOWN;
            case FRONTIER_REQUIRED -> UseResult.FRONTIER_REQUIRED;
            case DISABLED -> UseResult.DISABLED;
            default -> UseResult.NO_BOUNTY;
        };
    }

    private RequestResult tryRetrack(Player player, String questDay) {
        long cooldown = plugin.rpgConfig().bountyRetrackCooldownMillis();
        long last = lastRetrackAt.getOrDefault(player.getUniqueId(), 0L);
        long elapsed = System.currentTimeMillis() - last;
        if (last > 0L && elapsed >= 0L && elapsed < cooldown) {
            long remainSeconds = Math.max(1L, (long) Math.ceil((cooldown - elapsed) / 1000.0));
            Msg.send(player, plugin, "bounty-retrack-cooldown", Map.of("seconds", String.valueOf(remainSeconds)));
            return RequestResult.COOLDOWN;
        }
        BountyRow fresh = spawnBounty(player, questDay);
        if (fresh == null) {
            Msg.send(player, plugin, "bounty-spawn-failed", Map.of());
            return RequestResult.SPAWN_FAILED;
        }
        bounties.put(player.getUniqueId(), fresh);
        plugin.database().saveBounty(fresh);
        lastRetrackAt.put(player.getUniqueId(), System.currentTimeMillis());
        giveOrUpdateCompass(player, fresh);
        sendBountyMessage(player, fresh, "bounty-retracked");
        return RequestResult.RETRACKED;
    }

    private void sendBountyMessage(Player player, BountyRow row, String messageKey) {
        String label = row.label() == null ? "정예" : row.label();
        String direction = "-";
        int distance = 0;
        LivingEntity target = liveTarget(row);
        if (target != null && player.getWorld() != null && player.getWorld().equals(target.getWorld())) {
            Location pl = player.getLocation();
            Location tl = target.getLocation();
            double dx = tl.getX() - pl.getX();
            double dz = tl.getZ() - pl.getZ();
            direction = directionLabel(dx, dz);
            distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        }
        Msg.send(player, plugin, messageKey, Map.of(
                "label", label,
                "direction", direction,
                "distance", String.valueOf(distance)));
    }

    // ------------------------------------------------------------------
    // 소환: 120~250블록 안전 지형
    // ------------------------------------------------------------------

    private BountyRow spawnBounty(Player player, String questDay) {
        World world = player.getWorld();
        if (world == null) {
            return null;
        }
        var cfg = plugin.rpgConfig();
        double min = cfg.bountyMinDistance();
        double max = cfg.bountyMaxDistance();
        Location origin = player.getLocation();
        int attempts = cfg.bountySpawnAttempts();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < attempts; i++) {
            double dist = min + rng.nextDouble() * Math.max(0.0, max - min);
            double angle = rng.nextDouble() * Math.PI * 2.0;
            double tx = origin.getX() + Math.cos(angle) * dist;
            double tz = origin.getZ() + Math.sin(angle) * dist;
            Location safe = findSafeSpawn(world, tx, tz);
            if (safe == null) {
                continue;
            }
            if (ProtectionGuard.isProtected(plugin, safe)) {
                continue; // 마을·복귀 반경 등 보호 구역 회피
            }
            SpecialRole role = SpecialRole.random(rng);
            SpecialElement element = SpecialElement.random(rng);
            EntityType type = pickType(role, rng);
            LivingEntity spawned = factory.spawnElite(safe, type, role, element, player.getUniqueId());
            if (spawned == null) {
                continue;
            }
            Location loc = spawned.getLocation();
            return new BountyRow(player.getUniqueId(), questDay, spawned.getUniqueId(),
                    world.getName(), loc.getX(), loc.getY(), loc.getZ(), factory.shortLabel(spawned), true);
        }
        return null;
    }

    /**
     * 지정한 x,z 열에서 안전한 지면을 찾습니다 — 청크 안전 로드 후 최고 블록이 물/용암/비고체가 아닌
     * 고체 지면이고, 그 위 2칸이 비어 있을 때만 스폰 위치(y+1)를 돌려줍니다. 실패하면 null.
     */
    public Location findSafeSpawn(World world, double tx, double tz) {
        int bx = (int) Math.floor(tx);
        int bz = (int) Math.floor(tz);
        int cx = bx >> 4;
        int cz = bz >> 4;
        try {
            if (!world.isChunkLoaded(cx, cz)) {
                world.getChunkAt(cx, cz, true); // 청크 안전 로드
            }
        } catch (RuntimeException ex) {
            return null;
        }
        Block highest;
        try {
            highest = world.getHighestBlockAt(bx, bz);
        } catch (RuntimeException ex) {
            return null;
        }
        if (highest == null) {
            return null;
        }
        Material ground = highest.getType();
        if (!ground.isSolid() || ground.isAir() || highest.isLiquid()) {
            return null;
        }
        if (ground == Material.BEDROCK || ground == Material.MAGMA_BLOCK || ground == Material.CACTUS
                || ground == Material.CAMPFIRE || ground == Material.SOUL_CAMPFIRE
                || ground == Material.SWEET_BERRY_BUSH || ground == Material.POWDER_SNOW
                || ground == Material.FIRE || ground == Material.SOUL_FIRE) {
            return null;
        }
        int y = highest.getY();
        if (y <= world.getMinHeight() + 4 || y + 2 >= world.getMaxHeight()) {
            return null; // 바닥(베드록)뿐인 빈 열·월드 밖 높이는 피합니다
        }
        Block above1 = world.getBlockAt(bx, y + 1, bz);
        Block above2 = world.getBlockAt(bx, y + 2, bz);
        if (!above1.isPassable() || above1.isLiquid() || !above2.isPassable() || above2.isLiquid()) {
            return null; // 블록 내부·물·용암 회피
        }
        return new Location(world, bx + 0.5, y + 1.0, bz + 0.5);
    }

    private EntityType pickType(SpecialRole role, ThreadLocalRandom rng) {
        if (role == SpecialRole.SNIPER) {
            return SpecialMobFactory.RANGED_TYPES.get(rng.nextInt(SpecialMobFactory.RANGED_TYPES.size()));
        }
        return SpecialMobFactory.MELEE_TYPES.get(rng.nextInt(SpecialMobFactory.MELEE_TYPES.size()));
    }

    public boolean isFrontier(Player player) {
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        return core != null && player != null && player.getWorld() != null && core.isFrontierWorld(player.getWorld());
    }

    // ------------------------------------------------------------------
    // 🧭 토벌 나침반 아이템
    // ------------------------------------------------------------------

    public boolean isBountyCompass(ItemStack item) {
        if (item == null || item.getType() != Material.COMPASS || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        try {
            return meta.getPersistentDataContainer().has(PDC_BOUNTY_COMPASS, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 🧭 토벌 나침반 1개 — CompassMeta.setLodestone + setLodestoneTracked(false) 로 정확한 방향 지시. */
    public ItemStack createCompass(BountyRow row) {
        ItemStack item = new ItemStack(Material.COMPASS, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        meta.displayName(Msg.parse(plugin.rpgConfig().bountyCompassName(), Map.of()));
        List<Component> lore = new ArrayList<>();
        String label = row.label() == null ? "정예" : row.label();
        lore.add(Msg.parse("<gray>토벌 대상: <yellow>[정예] " + label + "</yellow></gray>", Map.of()));
        lore.add(Msg.parse("<gray>위치: <white>" + Math.round(row.x()) + ", " + Math.round(row.y()) + ", "
                + Math.round(row.z()) + " · " + row.world() + "</white></gray>", Map.of()));
        lore.add(Msg.parse("<dark_gray>손에 들면 방향·거리를 표시합니다.</dark_gray>", Map.of()));
        lore.add(Msg.parse("<dark_gray>우클릭 → 대상이 사라졌을 때 재추적 (" +
                Math.max(0L, plugin.rpgConfig().bountyRetrackCooldownMillis() / 1000L) + "초)</dark_gray>", Map.of()));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(PDC_BOUNTY_COMPASS, PersistentDataType.STRING,
                row.questDay() == null ? "1" : row.questDay());
        if (meta instanceof CompassMeta compass) {
            World world = Bukkit.getWorld(row.world());
            if (world != null) {
                // CompassMeta 로데스톤은 블록 좌표(정수)로 저장되므로 바닥 좌표를 내림해 고정합니다.
                compass.setLodestone(new Location(world, Math.floor(row.x()), Math.floor(row.y()), Math.floor(row.z())));
                compass.setLodestoneTracked(false);
            }
        }
        item.setItemMeta(meta);
        return item;
    }

    /** 이미 토벌 나침반을 가지고 있으면 좌표·로어를 갱신(이미 있으면 좌표 갱신), 없으면 새로 지급합니다. */
    public boolean giveOrUpdateCompass(Player player, BountyRow row) {
        if (player == null || row == null) {
            return false;
        }
        PlayerInventory inventory = player.getInventory();
        if (inventory == null) {
            return false;
        }
        ItemStack compass = createCompass(row);
        int size = inventory.getSize();
        for (int slot = 0; slot < size; slot++) {
            ItemStack existing = inventory.getItem(slot);
            if (isBountyCompass(existing)) {
                inventory.setItem(slot, compass);
                return true;
            }
        }
        try {
            Map<Integer, ItemStack> leftover = inventory.addItem(compass);
            if (leftover != null && !leftover.isEmpty()) {
                World world = player.getWorld();
                if (world != null) {
                    world.dropItemNaturally(player.getLocation(), compass);
                }
            }
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 인벤토리의 모든 🧭 토벌 나침반을 회수하고 회수 개수를 돌려줍니다. */
    public int removeCompass(Player player) {
        if (player == null) {
            return 0;
        }
        PlayerInventory inventory = player.getInventory();
        if (inventory == null) {
            return 0;
        }
        int removed = 0;
        int size = inventory.getSize();
        for (int slot = 0; slot < size; slot++) {
            try {
                if (isBountyCompass(inventory.getItem(slot))) {
                    inventory.setItem(slot, null);
                    removed++;
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        return removed;
    }

    public int countCompass(Player player) {
        if (player == null) {
            return 0;
        }
        PlayerInventory inventory = player.getInventory();
        if (inventory == null) {
            return 0;
        }
        int count = 0;
        int size = inventory.getSize();
        for (int slot = 0; slot < size; slot++) {
            try {
                if (isBountyCompass(inventory.getItem(slot))) {
                    count++;
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        return count;
    }

    public boolean holdsCompass(Player player) {
        if (player == null) {
            return false;
        }
        PlayerInventory inventory = player.getInventory();
        if (inventory == null) {
            return false;
        }
        try {
            return isBountyCompass(inventory.getItemInMainHand())
                    || isBountyCompass(inventory.getItemInOffHand());
        } catch (RuntimeException ex) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // 종료 처리: 대상 처치 · ELITE_HUNT 완성 · 초기화
    // ------------------------------------------------------------------

    /**
     * 현상수배 전용 정예(PDC roymc:bounty_owner)가 죽었을 때 SpecialMobListener가 호출합니다.
     * 행·나침반을 정리하고, 소유자의 ELITE_HUNT가 달성됐으면 토벌 완료, 아니면 대상 분실을 알립니다.
     */
    public void onBountyTargetKilled(Entity entity, Player killer) {
        if (entity == null) {
            return;
        }
        UUID ownerId = SpecialMobFactory.bountyOwnerOf(entity);
        if (ownerId == null) {
            return;
        }
        BountyRow row = bounties.get(ownerId);
        boolean matches = row != null && entity.getUniqueId().equals(row.mobUuid());
        if (row != null && !matches) {
            return; // 재추적 전 옛 대상이 늦게 죽은 경우 — 현재 행은 유지
        }
        if (row != null) {
            bounties.remove(ownerId);
            plugin.database().deleteBounty(ownerId);
        }
        nearbyNotified.remove(ownerId);
        Player owner = onlinePlayer(ownerId);
        String label = factory.shortLabel(entity);
        if (owner != null) {
            removeCompass(owner);
            DailyQuest quest = plugin.questService().quest(owner, QuestService.SLOT_RANDOM);
            boolean questDone = quest != null && quest.type() == QuestType.ELITE_HUNT && quest.completed();
            if (questDone) {
                Msg.send(owner, plugin, "bounty-complete", Map.of("label", label));
            } else {
                Msg.send(owner, plugin, "bounty-target-lost", Map.of("label", label));
            }
        }
    }

    /** ELITE_HUNT 퀘스트가 막 달성됐을 때 QuestService가 호출 — 나침반 자동 회수 + 잔여 타깃 정리. */
    public void onEliteHuntCompleted(Player player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueId();
        BountyRow row = bounties.remove(id);
        nearbyNotified.remove(id);
        if (row != null) {
            plugin.database().deleteBounty(id);
            despawnTarget(row);
        }
        removeCompass(player);
    }

    /** 관리자 초기화(/royrpg reset all|full, /roy 전체 초기화) — 현상수배 행·나침반·대상 정리. */
    public void resetPlayer(UUID playerId) {
        if (playerId == null) {
            return;
        }
        BountyRow row = bounties.remove(playerId);
        nearbyNotified.remove(playerId);
        lastRetrackAt.remove(playerId);
        plugin.database().deleteBounty(playerId);
        Player player = onlinePlayer(playerId);
        if (player != null) {
            removeCompass(player);
        }
        if (row != null) {
            despawnTarget(row);
        }
    }

    private void clearBounty(UUID id, BountyRow row, boolean despawn) {
        bounties.remove(id);
        nearbyNotified.remove(id);
        plugin.database().deleteBounty(id);
        Player player = onlinePlayer(id);
        if (player != null) {
            removeCompass(player);
        }
        if (despawn && row != null) {
            despawnTarget(row);
        }
    }

    private void despawnTarget(BountyRow row) {
        if (row == null) {
            return;
        }
        LivingEntity target = liveTarget(row);
        if (target == null) {
            return;
        }
        UUID owner = SpecialMobFactory.bountyOwnerOf(target);
        if (owner == null || owner.equals(row.uuid())) {
            try {
                target.remove();
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    // ------------------------------------------------------------------
    // 접속 / 호흡 / 재접속·사망 대비
    // ------------------------------------------------------------------

    /** 접속·리스폰 시 호출 — 활성 토벌이 있으면 나침반을 다시 챙겨 줍니다(사망으로 잃은 경우 포함). */
    public void onJoin(Player player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueId();
        BountyRow row = bounties.get(id);
        if (row == null || !row.active()) {
            removeCompass(player);
            return;
        }
        String questDay = plugin.questService().questDayOf(player);
        if (row.questDay() == null || !row.questDay().equals(questDay)) {
            clearBounty(id, row, true);
            return;
        }
        DailyQuest quest = plugin.questService().quest(player, QuestService.SLOT_RANDOM);
        if (quest == null || quest.type() != QuestType.ELITE_HUNT || quest.claimed() || quest.completed()) {
            clearBounty(id, row, true);
            return;
        }
        giveOrUpdateCompass(player, row);
    }

    public void onQuit(Player player) {
        if (player != null) {
            nearbyNotified.remove(player.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        onJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        onJoin(event.getPlayer());
    }

    /** 🧭 토벌 나침반 우클릭 → 재추적. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (!isBountyCompass(event.getItem())) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        useCompass(player);
    }

    private LivingEntity liveTarget(BountyRow row) {
        if (row == null || row.mobUuid() == null) {
            return null;
        }
        Entity entity;
        try {
            entity = Bukkit.getEntity(row.mobUuid());
        } catch (RuntimeException ex) {
            entity = null;
        }
        if (entity instanceof LivingEntity living && living.isValid() && !living.isDead()
                && SpecialMobFactory.isSpecial(living)) {
            return living;
        }
        return null;
    }
}
