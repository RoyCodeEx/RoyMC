package com.roy.roycore.shop;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.Text;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 1.5.1 출석 상점 고정 NPC. 1.5.2: 500ms 재오픈 디바운스 + [NPC-DEBUG] 1줄 진단 로그.
 *
 * <ul>
 *   <li>{@code /roycore shop setnpc} (OP · {@code roycore.admin}): OP가 서 있는 위치에 상점 NPC를 등록·소환합니다.
 *       Citizens을 쓰지 않고 RoyRPG 대장장이 NPC({@code EgoNpcService})와 같은 방식으로
 *       <b>무적 · 무음 · AI OFF · 중력 OFF</b> 고정 Villager를 직접 소환합니다.</li>
 *   <li>{@code /roycore shop removenpc}: 등록을 해제하고 엔티티를 제거합니다.</li>
 *   <li>우클릭(주손만)하면 {@code /attendance shop}과 똑같은 출석 상점 GUI({@code AttendanceShop})가 열립니다.</li>
 *   <li>좌표는 SQLite {@code roycore_shop_npc}(id = 1)에 저장되고, 서버 재시작·청크 재로드 후에도
 *       주기 점검(5초)으로 유지됩니다.</li>
 * </ul>
 */
public final class ShopNpcService implements Listener {
    /** roycore_shop_npc 테이블의 고정 행 번호 (한 마리만 유지). */
    public static final int DEFAULT_NPC_ID = 1;

    /** 1.5.2: 같은 플레이어가 500ms 안에 다시 우클릭(또는 호버 이벤트)해도 GUI는 한 번만 엽니다. */
    public static final long REOPEN_DEBOUNCE_MS = 500L;

    /** 1.6.0: Shift 없이 우클릭했을 때 보여 주는 액션바 힌트의 플레이어별 쿨다운(1.5초). */
    public static final long SNEAK_HINT_COOLDOWN_MS = 1500L;

    /** 1.5.2: 마지막 오픈 시각이 이보다 오래된 항목은 다음 호출 때 정리합니다. */
    private static final long LAST_OPEN_RETENTION_MS = 10_000L;

    /** 상점 NPC 1마리의 저장 데이터. {@code registeredAt > 0}이면 활성입니다. */
    public record NpcData(
            String world,
            double x,
            double y,
            double z,
            float yaw,
            String registeredBy,
            long registeredAt
    ) {
        public boolean active() {
            return registeredAt > 0L && world != null && !world.isBlank();
        }
    }

    private final RoyCorePlugin plugin;
    private boolean npcSet;
    private String npcWorld;
    private double npcX;
    private double npcY;
    private double npcZ;
    private float npcYaw;
    private String registeredBy;
    private UUID npcEntityUuid;
    private BukkitTask ensureTask;
    /** 1.5.2: 플레이어별 마지막 GUI 오픈 시각(ms) — 500ms 디바운스용 인메모리 맵. */
    private final Map<UUID, Long> lastOpenMs = new ConcurrentHashMap<>();
    /** 1.6.0: 플레이어별 마지막 'Shift + 우클릭' 힌트 시각(ms) — 힌트 도배 방지 쿨다운. */
    private final Map<UUID, Long> lastHintMs = new ConcurrentHashMap<>();

    public ShopNpcService(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // Load / save (roycore_shop_npc, id = 1)
    // ------------------------------------------------------------------

    /** DB에서 상점 NPC(id=1)를 읽어 캐시에 올립니다. 없으면 미등록 상태입니다. */
    public void load() {
        try {
            NpcData row = plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT world, x, y, z, yaw, registered_by, registered_at "
                                + "FROM roycore_shop_npc WHERE id = ?")) {
                    ps.setInt(1, DEFAULT_NPC_ID);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return new NpcData(
                                    rs.getString("world"),
                                    rs.getDouble("x"),
                                    rs.getDouble("y"),
                                    rs.getDouble("z"),
                                    (float) rs.getDouble("yaw"),
                                    rs.getString("registered_by"),
                                    rs.getLong("registered_at"));
                        }
                    }
                }
                return null;
            });
            if (row != null && row.active()) {
                npcSet = true;
                npcWorld = row.world();
                npcX = row.x();
                npcY = row.y();
                npcZ = row.z();
                npcYaw = row.yaw();
                registeredBy = row.registeredBy();
            } else {
                clearCache();
            }
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "출석 상점 NPC(roycore_shop_npc) 정보 불러오기 실패", ex);
            clearCache();
        }
    }

    private void clearCache() {
        npcSet = false;
        npcWorld = null;
        registeredBy = null;
    }

    // ------------------------------------------------------------------
    // 주기 점검
    // ------------------------------------------------------------------

    public void start() {
        // 기동 시 월드/청크가 준비된 뒤 NPC를 확인하고, 이후 5초(100틱)마다 사라졌으면 다시 세웁니다.
        Bukkit.getScheduler().runTaskLater(plugin, this::ensureNpc, 20L);
        ensureTask = Bukkit.getScheduler().runTaskTimer(plugin, this::ensureNpc, 100L, 100L);
    }

    public void stop() {
        if (ensureTask != null) {
            ensureTask.cancel();
            ensureTask = null;
        }
    }

    // ------------------------------------------------------------------
    // 좌표 조회
    // ------------------------------------------------------------------

    public boolean hasNpc() {
        return npcSet;
    }

    public String registeredBy() {
        return registeredBy;
    }

    public Location npcLocation() {
        if (!npcSet || npcWorld == null) {
            return null;
        }
        World world = Bukkit.getWorld(npcWorld);
        return world == null ? null : new Location(world, npcX, npcY, npcZ, npcYaw, 0f);
    }

    public UUID npcEntityUuid() {
        return npcEntityUuid;
    }

    /** config.yml의 {@code shop.npc.enabled} (기본 true). */
    private boolean npcEnabled() {
        return plugin.configManager().getBoolean("shop.npc.enabled", true);
    }

    /** 1.6.0: config.yml {@code shop.npc.require-sneak} (기본 true — 키가 없어도 true로 동작). */
    public boolean requireSneak() {
        return plugin.configManager().getBoolean("shop.npc.require-sneak", true);
    }

    // ------------------------------------------------------------------
    // 상점 NPC 엔티티
    // ------------------------------------------------------------------

    /** 이 엔티티가 고정 상점 NPC인지 (PDC roycore:shop_npc). */
    public boolean isShopNpc(Entity entity) {
        if (entity == null) {
            return false;
        }
        try {
            return entity.getPersistentDataContainer().has(plugin.getKeys().shopNpc(), PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 등록된 위치에 NPC를 보장합니다 (없으면 소환, 있으면 UUID 기억). */
    public void ensureNpc() {
        if (!npcEnabled() || !npcSet) {
            return;
        }
        Location loc = npcLocation();
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        World world = loc.getWorld();
        if (!world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
            return; // 청크가 로드되면 엔티티도 함께 복원됩니다
        }
        for (Entity nearby : world.getNearbyEntities(loc, 3.0, 4.0, 3.0)) {
            if (isShopNpc(nearby)) {
                npcEntityUuid = nearby.getUniqueId();
                return;
            }
        }
        spawnNpc(loc);
    }

    private void spawnNpc(Location loc) {
        String configuredType = plugin.configManager().getString("shop.npc.type", "VILLAGER");
        EntityType type;
        try {
            type = EntityType.valueOf(configuredType == null ? "VILLAGER"
                    : configuredType.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            type = EntityType.VILLAGER;
        }
        if (!type.isAlive() || !type.isSpawnable()) {
            type = EntityType.VILLAGER;
        }
        Entity spawned = loc.getWorld().spawnEntity(loc, type);
        if (!(spawned instanceof LivingEntity living)) {
            spawned.remove();
            plugin.getLogger().warning("상점 NPC 타입이 LivingEntity가 아니어서 소환을 취소했습니다: " + type);
            return;
        }
        try {
            // 대장장이 NPC와 동일하게 무적 · 무음 · 고정 · 중력 OFF
            living.setInvulnerable(true);
            living.setSilent(true);
            living.setPersistent(true);
            living.setGravity(false);
            living.setCollidable(false);
            String name = plugin.configManager().getString("shop.npc.name", "<green><bold>🛒 출석 상점 상인</bold></green>");
            living.customName(Text.parse(name));
            living.setCustomNameVisible(true);
            if (living instanceof Mob mob) {
                mob.setAI(false);
                mob.setAware(false);
                mob.setRemoveWhenFarAway(false);
            }
            if (living instanceof Villager villager) {
                try {
                    villager.setVillagerType(Villager.Type.PLAINS);
                    villager.setProfession(Villager.Profession.LIBRARIAN);
                } catch (RuntimeException ignored) {
                    // 직업/타입 지정 실패는 NPC 동작에 영향 없음
                }
            }
            living.getPersistentDataContainer().set(plugin.getKeys().shopNpc(), PersistentDataType.STRING, "shop");
            living.setRotation(loc.getYaw(), loc.getPitch());
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("상점 NPC 설정 중 오류: " + ex.getMessage());
        }
        npcEntityUuid = spawned.getUniqueId();
        plugin.getLogger().info("출석 상점 NPC를 소환했습니다: " + loc.getWorld().getName() + " "
                + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ());
    }

    private void removeNpcEntity() {
        if (npcEntityUuid != null) {
            Entity entity = Bukkit.getEntity(npcEntityUuid);
            if (entity != null && isShopNpc(entity)) {
                entity.remove();
            }
            npcEntityUuid = null;
        }
        Location loc = npcLocation();
        if (loc != null && loc.getWorld() != null) {
            World world = loc.getWorld();
            if (world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                for (Entity nearby : world.getNearbyEntities(loc, 4.0, 5.0, 4.0)) {
                    if (isShopNpc(nearby)) {
                        nearby.remove();
                    }
                }
            }
        }
        // 다른 위치에 남은 태그 NPC가 있으면 전 월드에서 정리
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (isShopNpc(entity)) {
                    entity.remove();
                }
            }
        }
    }

    /** OP가 서 있는 위치에 출석 상점 NPC를 등록·소환합니다. 저장 실패 시 null. */
    public Location setNpc(Player op) {
        if (op == null) {
            return null;
        }
        Location loc = op.getLocation().clone();
        World world = loc.getWorld();
        if (world == null) {
            return null;
        }
        String worldName = world.getName();
        String by = op.getName() == null ? "admin" : op.getName();
        long now = System.currentTimeMillis();
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_shop_npc(id, world, x, y, z, yaw, registered_by, registered_at) "
                                + "VALUES(?, ?, ?, ?, ?, ?, ?, ?) "
                                + "ON CONFLICT(id) DO UPDATE SET world = excluded.world, x = excluded.x, "
                                + "y = excluded.y, z = excluded.z, yaw = excluded.yaw, "
                                + "registered_by = excluded.registered_by, registered_at = excluded.registered_at")) {
                    ps.setInt(1, DEFAULT_NPC_ID);
                    ps.setString(2, worldName);
                    ps.setDouble(3, loc.getX());
                    ps.setDouble(4, loc.getY());
                    ps.setDouble(5, loc.getZ());
                    ps.setDouble(6, loc.getYaw());
                    ps.setString(7, by);
                    ps.setLong(8, now);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "상점 NPC 좌표 저장 실패", ex);
            return null;
        }
        // 저장에 성공한 뒤에 기존 엔티티를 정리하고 새 위치에 소환합니다.
        removeNpcEntity();
        npcSet = true;
        npcWorld = worldName;
        npcX = loc.getX();
        npcY = loc.getY();
        npcZ = loc.getZ();
        npcYaw = loc.getYaw();
        registeredBy = by;
        Location pending = npcLocation();
        if (pending != null && pending.getWorld() != null
                && pending.getWorld().isChunkLoaded(pending.getBlockX() >> 4, pending.getBlockZ() >> 4)) {
            spawnNpc(pending);
        }
        return loc;
    }

    /** 등록된 상점 NPC를 해제하고 엔티티·DB 행을 제거합니다. */
    public boolean removeNpc() {
        boolean had = npcSet;
        removeNpcEntity();
        clearCache();
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM roycore_shop_npc WHERE id = ?")) {
                    ps.setInt(1, DEFAULT_NPC_ID);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "상점 NPC 등록 해제 저장 실패", ex);
        }
        return had;
    }

    // ------------------------------------------------------------------
    // 리스너 — 우클릭으로 출석 상점 GUI 열기 · 피해 무시
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();
        if (entity == null || !isShopNpc(entity)) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        // 1.5.2: 오프핸드 우클릭은 무시(로그 skipped=offhand).
        if (event.getHand() != EquipmentSlot.HAND) {
            debugNpcInteract(event, player, entity, "offhand");
            return;
        }
        // 1.6.0: require-sneak=true면 Shift(웅크리기) 없이는 열지 않습니다. (호버 오픈 방지)
        if (requireSneak() && !player.isSneaking()) {
            debugNpcInteract(event, player, entity, "no_sneak");
            sendSneakHint(player);
            return;
        }
        // 1.5.2: 500ms 재오픈 디바운스 — 커서만 대거나 연속 우클릭할 때 GUI가 여러 번 열리지 않게 합니다.
        long now = System.currentTimeMillis();
        pruneLastOpen(now);
        Long last = lastOpenMs.get(player.getUniqueId());
        if (last != null && now - last < REOPEN_DEBOUNCE_MS) {
            debugNpcInteract(event, player, entity, "cooldown");
            return;
        }
        lastOpenMs.put(player.getUniqueId(), now);
        debugNpcInteract(event, player, entity, "ok");
        // /attendance shop 명령과 같은 권한 검사 후, 같은 출석 상점 GUI를 엽니다.
        if (!player.hasPermission("roycore.attendance.shop")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return;
        }
        plugin.getAttendanceShop().open(player);
    }

    /** 1.6.0: 'Shift + 우클릭으로 열기' 액션바 힌트 — 플레이어별 1.5초 쿨다운으로 도배를 막습니다. */
    private void sendSneakHint(Player player) {
        long now = System.currentTimeMillis();
        pruneLastOpen(now);
        UUID id = player.getUniqueId();
        Long last = lastHintMs.get(id);
        if (last != null && now - last < SNEAK_HINT_COOLDOWN_MS) {
            return;
        }
        lastHintMs.put(id, now);
        Component hint = plugin.configManager().rawMsg("shop-npc-sneak-hint", Map.of());
        try {
            player.sendActionBar(hint);
        } catch (RuntimeException ignored) {
            // 액션바 전송 실패는 상호작용을 막지 않음
        }
    }

    /** 1.5.2: 호버 오픈 제보 진단용 1줄 콘솔 로그. config {@code debug.npc-interact-log}로 끌 수 있습니다(기본 ON). */
    private void debugNpcInteract(PlayerInteractEntityEvent event, Player player, Entity entity, String skipped) {
        if (!plugin.configManager().getBoolean("debug.npc-interact-log", true)) {
            return;
        }
        Location loc = entity.getLocation();
        ItemStack mainHand = player.getInventory() == null ? null : player.getInventory().getItemInMainHand();
        Material held = mainHand == null ? Material.AIR : mainHand.getType();
        plugin.getLogger().info(String.format(Locale.ROOT,
                "[NPC-DEBUG] shop event=%s player=%s hand=%s sneak=%s held=%s entity=%s loc=%.2f,%.2f,%.2f skipped=%s",
                event.getClass().getSimpleName(), player.getName(), event.getHand(), player.isSneaking(), held,
                entity.getUniqueId(), loc.getX(), loc.getY(), loc.getZ(), skipped));
    }

    /** 오래된 디바운스·힌트 기록을 정리합니다 (연결 종료를 놓친 플레이어의 메모리 누수 방지). */
    private void pruneLastOpen(long now) {
        if (!lastOpenMs.isEmpty()) {
            lastOpenMs.entrySet().removeIf(entry -> now - entry.getValue() >= LAST_OPEN_RETENTION_MS);
        }
        if (!lastHintMs.isEmpty()) {
            lastHintMs.entrySet().removeIf(entry -> now - entry.getValue() >= LAST_OPEN_RETENTION_MS);
        }
    }

    /** 1.5.2: 연결 종료 시 디바운스 기록 정리. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (event.getPlayer() != null) {
            lastOpenMs.remove(event.getPlayer().getUniqueId());
            lastHintMs.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onNpcDamage(EntityDamageEvent event) {
        if (isShopNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }
}
