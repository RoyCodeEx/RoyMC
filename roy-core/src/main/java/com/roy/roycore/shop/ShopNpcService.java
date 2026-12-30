package com.roy.roycore.shop;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.Text;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.UUID;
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
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 1.5.1 출석 상점 고정 NPC → 1.7.2 장식 전용 NPC(상호작용 OFF) + 마을 퀘스트 게시판 장식 NPC.
 *
 * <ul>
 *   <li>1.7.2부터 두 종류의 <b>장식 NPC</b>를 같은 구조({@link NpcKind})로 관리합니다.
 *       <ul>
 *         <li>{@link NpcKind#SHOP} — 출석 상점 NPC ({@code roycore_shop_npc}, id=1)</li>
 *         <li>{@link NpcKind#QUEST} — 마을 퀘스트 게시판 독서대 뒤 장식 NPC ({@code roycore_quest_npc}, id=1)</li>
 *       </ul></li>
 *   <li><b>상호작용 OFF</b>: NPC를 호버·우클릭해도 <b>아무 창도 열리지 않습니다</b>
 *       ({@link PlayerInteractEntityEvent}·{@link PlayerInteractAtEntityEvent} 둘 다 취소만 함).
 *       무적 · 무음 · AI OFF · 중력 OFF · 충돌 OFF라서 예쁘게 서 있기만 합니다.</li>
 *   <li>{@code /roycore shop|quest setnpc}: OP가 서 있는 위치·시선 방향에 NPC를 등록·소환합니다.</li>
 *   <li>{@code /roycore shop|quest setnpcname &lt;이름&gt;}: MiniMessage(색상) 이름을 DB에 영구 저장하고
 *       살아 있는 NPC에 즉시 적용합니다. 재시작·재소환 후에도 유지됩니다.</li>
 *   <li>{@code /roycore shop|quest removenpc}: 등록을 해제하고 엔티티를 제거합니다.</li>
 *   <li>좌표·이름은 SQLite에 저장되고, 서버 재시작·청크 재로드 후에도 주기 점검(5초)으로 유지됩니다
 *       (중복 소환 방지: 근처에 같은 종류의 PDC 태그 NPC가 있으면 새로 소환하지 않습니다).</li>
 * </ul>
 */
public final class ShopNpcService implements Listener {
    /** roycore_shop_npc 테이블의 고정 행 번호 (한 종류당 한 마리만 유지). */
    public static final int DEFAULT_NPC_ID = 1;

    /** 1.7.2: 이름 최대 길이(MiniMessage 원문 기준). */
    public static final int MAX_NAME_LENGTH = 256;

    /** @deprecated 1.7.2부터 NPC 상호작용 OFF라 디바운스가 쓰이지 않습니다. (호환용 상수) */
    @Deprecated
    public static final long REOPEN_DEBOUNCE_MS = 500L;

    /** @deprecated 1.7.2부터 NPC 상호작용 OFF라 힌트가 쓰이지 않습니다. (호환용 상수) */
    @Deprecated
    public static final long SNEAK_HINT_COOLDOWN_MS = 1500L;

    /** 1.7.2: 장식 NPC 종류. 종류마다 DB 테이블 · PDC 키 · config 경로 · 기본 이름이 다릅니다. */
    public enum NpcKind {
        SHOP(
                "shop",
                "roycore_shop_npc",
                "shop_npc",
                "shop.npc.enabled",
                "shop.npc.type",
                "shop.npc.name",
                "<green><bold>🛒 출석 상점 상인</bold></green>",
                Villager.Profession.LIBRARIAN,
                "출석 상점 NPC"
        ),
        QUEST(
                "quest",
                "roycore_quest_npc",
                "quest_npc",
                "quest.npc.enabled",
                "quest.npc.type",
                "quest.npc.name",
                "<gold><bold>📜 마을 퀘스트 안내원</bold></gold>",
                Villager.Profession.CARTOGRAPHER,
                "퀘스트 장식 NPC"
        );

        private final String key;
        private final String table;
        private final String pdcKeyName;
        private final String enabledPath;
        private final String typePath;
        private final String namePath;
        private final String defaultName;
        private final Villager.Profession defaultProfession;
        private final String label;

        NpcKind(String key, String table, String pdcKeyName, String enabledPath, String typePath,
                String namePath, String defaultName, Villager.Profession defaultProfession, String label) {
            this.key = key;
            this.table = table;
            this.pdcKeyName = pdcKeyName;
            this.enabledPath = enabledPath;
            this.typePath = typePath;
            this.namePath = namePath;
            this.defaultName = defaultName;
            this.defaultProfession = defaultProfession;
            this.label = label;
        }

        public String key() {
            return key;
        }

        /** 내부 상수 테이블 이름 (SQL에만 사용 · 사용자 입력이 아님). */
        public String table() {
            return table;
        }

        public String pdcKeyName() {
            return pdcKeyName;
        }

        public String enabledPath() {
            return enabledPath;
        }

        public String typePath() {
            return typePath;
        }

        public String namePath() {
            return namePath;
        }

        public String defaultName() {
            return defaultName;
        }

        public Villager.Profession defaultProfession() {
            return defaultProfession;
        }

        public String label() {
            return label;
        }

        /** "shop" / "quest" 문자열을 종류로 바꿉니다. 모르면 null. */
        public static NpcKind fromKey(String key) {
            if (key == null) {
                return null;
            }
            for (NpcKind kind : values()) {
                if (kind.key.equalsIgnoreCase(key)) {
                    return kind;
                }
            }
            return null;
        }
    }

    /** 상점 NPC 1마리의 저장 데이터. {@code registeredAt > 0}이면 활성입니다. */
    public record NpcData(
            String world,
            double x,
            double y,
            double z,
            float yaw,
            String registeredBy,
            long registeredAt,
            String customName
    ) {
        public boolean active() {
            return registeredAt > 0L && world != null && !world.isBlank();
        }
    }

    /** setnpcname 결과. */
    public enum NameResult { SUCCESS, NOT_SET, INVALID, FAILED }

    /** 종류별 캐시 상태. */
    private static final class Slot {
        final NpcKind kind;
        boolean set;
        String world;
        double x;
        double y;
        double z;
        float yaw;
        String registeredBy;
        String customName;
        UUID entityUuid;

        Slot(NpcKind kind) {
            this.kind = kind;
        }

        void clear() {
            set = false;
            world = null;
            registeredBy = null;
            customName = null;
        }
    }

    private final RoyCorePlugin plugin;
    private final Slot shopSlot = new Slot(NpcKind.SHOP);
    private final Slot questSlot = new Slot(NpcKind.QUEST);
    private BukkitTask ensureTask;

    public ShopNpcService(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    private Slot slot(NpcKind kind) {
        return kind == NpcKind.QUEST ? questSlot : shopSlot;
    }

    // ------------------------------------------------------------------
    // Load / save (roycore_shop_npc · roycore_quest_npc, id = 1)
    // ------------------------------------------------------------------

    /** DB에서 모든 종류의 장식 NPC(id=1)를 읽어 캐시에 올립니다. 없으면 미등록 상태입니다. */
    public void load() {
        for (NpcKind kind : NpcKind.values()) {
            loadKind(kind);
        }
    }

    /** 종류 하나를 DB에서 읽어 캐시에 올립니다. */
    private void loadKind(NpcKind kind) {
        Slot s = slot(kind);
        try {
            NpcData row = plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT world, x, y, z, yaw, registered_by, registered_at, custom_name "
                                + "FROM " + kind.table() + " WHERE id = ?")) {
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
                                    rs.getLong("registered_at"),
                                    rs.getString("custom_name"));
                        }
                    }
                }
                return null;
            });
            if (row != null && row.active()) {
                s.set = true;
                s.world = row.world();
                s.x = row.x();
                s.y = row.y();
                s.z = row.z();
                s.yaw = row.yaw();
                s.registeredBy = row.registeredBy();
                s.customName = row.customName();
            } else {
                s.clear();
            }
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, kind.label() + "(" + kind.table() + ") 정보 불러오기 실패", ex);
            s.clear();
        }
    }

    // ------------------------------------------------------------------
    // 주기 점검
    // ------------------------------------------------------------------

    public void start() {
        // 기동 시 월드/청크가 준비된 뒤 NPC를 확인하고, 이후 5초(100틱)마다 사라졌으면 다시 세웁니다.
        Bukkit.getScheduler().runTaskLater(plugin, () -> ensureNpc(), 20L);
        ensureTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> ensureNpc(), 100L, 100L);
    }

    public void stop() {
        if (ensureTask != null) {
            ensureTask.cancel();
            ensureTask = null;
        }
    }

    // ------------------------------------------------------------------
    // 좌표 · 이름 조회
    // ------------------------------------------------------------------

    public boolean hasNpc() {
        return hasNpc(NpcKind.SHOP);
    }

    public boolean hasNpc(NpcKind kind) {
        return kind != null && slot(kind).set;
    }

    public String registeredBy() {
        return registeredBy(NpcKind.SHOP);
    }

    public String registeredBy(NpcKind kind) {
        return kind == null ? null : slot(kind).registeredBy;
    }

    public Location npcLocation() {
        return npcLocation(NpcKind.SHOP);
    }

    public Location npcLocation(NpcKind kind) {
        if (kind == null) {
            return null;
        }
        Slot s = slot(kind);
        if (!s.set || s.world == null) {
            return null;
        }
        World world = Bukkit.getWorld(s.world);
        return world == null ? null : new Location(world, s.x, s.y, s.z, s.yaw, 0f);
    }

    public UUID npcEntityUuid() {
        return npcEntityUuid(NpcKind.SHOP);
    }

    public UUID npcEntityUuid(NpcKind kind) {
        return kind == null ? null : slot(kind).entityUuid;
    }

    /** setnpcname 으로 저장된 커스텀 이름 원문(MiniMessage). 없으면 null. */
    public String customName(NpcKind kind) {
        if (kind == null) {
            return null;
        }
        String raw = slot(kind).customName;
        return raw == null || raw.isBlank() ? null : raw;
    }

    /** 실제로 NPC에 표시할 이름 원문 — 커스텀 이름이 있으면 그것, 없으면 config 기본 이름. */
    public String resolvedNameRaw(NpcKind kind) {
        String custom = customName(kind);
        if (custom != null) {
            return custom;
        }
        String configured = plugin.configManager().getString(kind.namePath(), kind.defaultName());
        return configured == null || configured.isBlank() ? kind.defaultName() : configured;
    }

    /** config.yml의 {@code shop.npc.enabled} / {@code quest.npc.enabled} (기본 true). */
    public boolean npcEnabled(NpcKind kind) {
        return plugin.configManager().getBoolean(kind.enabledPath(), true);
    }

    /** @deprecated 1.7.2부터 NPC는 상호작용 OFF(장식 전용)라 Shift 조건이 쓰이지 않습니다. (호환용) */
    @Deprecated
    public boolean requireSneak() {
        return plugin.configManager().getBoolean("shop.npc.require-sneak", true);
    }

    // ------------------------------------------------------------------
    // 장식 NPC 엔티티 판별
    // ------------------------------------------------------------------

    /** 이 엔티티가 장식 NPC(출석 상점 또는 퀘스트)인지. */
    public boolean isDecorNpc(Entity entity) {
        return npcKindOf(entity) != null;
    }

    /** 이 엔티티가 출석 상점 NPC인지 (하위 호환). */
    public boolean isShopNpc(Entity entity) {
        return npcKindOf(entity) == NpcKind.SHOP;
    }

    /** 이 엔티티가 마을 퀘스트 장식 NPC인지. */
    public boolean isQuestNpc(Entity entity) {
        return npcKindOf(entity) == NpcKind.QUEST;
    }

    /** 엔티티 PDC로 장식 NPC 종류를 판별합니다. 아니면 null. */
    public NpcKind npcKindOf(Entity entity) {
        if (entity == null) {
            return null;
        }
        try {
            for (NpcKind kind : NpcKind.values()) {
                if (entity.getPersistentDataContainer().has(plugin.getKeys().get(kind.pdcKeyName()), PersistentDataType.STRING)) {
                    return kind;
                }
            }
        } catch (RuntimeException ex) {
            return null;
        }
        return null;
    }

    // ------------------------------------------------------------------
    // 상점 NPC 엔티티
    // ------------------------------------------------------------------

    /** 등록된 모든 종류의 NPC를 보장합니다 (없으면 소환, 있으면 UUID 기억 + 이름 동기화). */
    public void ensureNpc() {
        ensureNpc(NpcKind.SHOP);
        ensureNpc(NpcKind.QUEST);
    }

    /** 한 종류의 NPC를 보장합니다 (중복 소환 방지: 근처에 같은 종류의 PDC 태그 NPC가 있으면 재사용). */
    public void ensureNpc(NpcKind kind) {
        Slot s = slot(kind);
        if (!npcEnabled(kind) || !s.set) {
            return;
        }
        Location loc = npcLocation(kind);
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        World world = loc.getWorld();
        if (!world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
            return; // 청크가 로드되면 엔티티도 함께 복원됩니다
        }
        for (Entity nearby : world.getNearbyEntities(loc, 3.0, 4.0, 3.0)) {
            if (npcKindOf(nearby) == kind) {
                s.entityUuid = nearby.getUniqueId();
                syncName(kind, nearby);
                return;
            }
        }
        spawnNpc(kind, loc);
    }

    /** 살아 있는 NPC의 표시 이름을 현재 이름(커스텀 또는 config 기본)과 같게 맞춥니다. */
    private void syncName(NpcKind kind, Entity entity) {
        try {
            Component expected = Text.parse(resolvedNameRaw(kind));
            if (!expected.equals(entity.customName())) {
                entity.customName(expected);
            }
            if (entity instanceof LivingEntity living && !living.isCustomNameVisible()) {
                living.setCustomNameVisible(true);
            }
        } catch (RuntimeException ignored) {
            // 이름 갱신 실패는 NPC 유지에 영향 없음
        }
    }

    private EntityType resolveType(NpcKind kind) {
        String configuredType = plugin.configManager().getString(kind.typePath(), "VILLAGER");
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
        return type;
    }

    private void spawnNpc(NpcKind kind, Location loc) {
        Slot s = slot(kind);
        EntityType type = resolveType(kind);
        Entity spawned = loc.getWorld().spawnEntity(loc, type);
        if (!(spawned instanceof LivingEntity living)) {
            spawned.remove();
            plugin.getLogger().warning(kind.label() + " 타입이 LivingEntity가 아니어서 소환을 취소했습니다: " + type);
            return;
        }
        try {
            // 대장장이 NPC와 동일하게 무적 · 무음 · 고정 · 중력 OFF · 충돌 OFF (장식 전용 · 상호작용 OFF)
            living.setInvulnerable(true);
            living.setSilent(true);
            living.setPersistent(true);
            living.setGravity(false);
            living.setCollidable(false);
            living.customName(Text.parse(resolvedNameRaw(kind)));
            living.setCustomNameVisible(true);
            if (living instanceof Mob mob) {
                mob.setAI(false);
                mob.setAware(false);
                mob.setRemoveWhenFarAway(false);
            }
            if (living instanceof Villager villager) {
                try {
                    villager.setVillagerType(Villager.Type.PLAINS);
                    villager.setProfession(kind.defaultProfession());
                } catch (RuntimeException ignored) {
                    // 직업/타입 지정 실패는 NPC 동작에 영향 없음
                }
            }
            living.getPersistentDataContainer().set(plugin.getKeys().get(kind.pdcKeyName()), PersistentDataType.STRING, kind.key());
            living.setRotation(loc.getYaw(), loc.getPitch());
        } catch (RuntimeException ex) {
            plugin.getLogger().warning(kind.label() + " 설정 중 오류: " + ex.getMessage());
        }
        s.entityUuid = spawned.getUniqueId();
        plugin.getLogger().info(kind.label() + "를 소환했습니다: " + loc.getWorld().getName() + " "
                + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ());
    }

    private void removeNpcEntity(NpcKind kind) {
        Slot s = slot(kind);
        if (s.entityUuid != null) {
            Entity entity = Bukkit.getEntity(s.entityUuid);
            if (entity != null && npcKindOf(entity) == kind) {
                entity.remove();
            }
            s.entityUuid = null;
        }
        Location loc = npcLocation(kind);
        if (loc != null && loc.getWorld() != null) {
            World world = loc.getWorld();
            if (world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                for (Entity nearby : world.getNearbyEntities(loc, 4.0, 5.0, 4.0)) {
                    if (npcKindOf(nearby) == kind) {
                        nearby.remove();
                    }
                }
            }
        }
        // 다른 위치에 남은 같은 종류의 태그 NPC가 있으면 전 월드에서 정리
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (npcKindOf(entity) == kind) {
                    entity.remove();
                }
            }
        }
    }

    /** OP가 서 있는 위치(시선 방향 포함)에 상점 NPC를 등록·소환합니다. 저장 실패 시 null. */
    public Location setNpc(Player op) {
        return setNpc(NpcKind.SHOP, op);
    }

    /** OP가 서 있는 위치(시선 방향 포함)에 해당 종류의 장식 NPC를 등록·소환합니다. 저장 실패 시 null. */
    public Location setNpc(NpcKind kind, Player op) {
        if (op == null || kind == null) {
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
                // custom_name 은 일부러 UPDATE 대상에서 제외 — setnpc 로 위치만 옮겨도 저장해 둔 이름은 유지됩니다.
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO " + kind.table()
                                + "(id, world, x, y, z, yaw, registered_by, registered_at) "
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
            plugin.getLogger().log(Level.WARNING, kind.label() + " 좌표 저장 실패", ex);
            return null;
        }
        // 저장에 성공한 뒤에 기존 엔티티를 정리하고 새 위치에 소환합니다.
        removeNpcEntity(kind);
        Slot s = slot(kind);
        s.set = true;
        s.world = worldName;
        s.x = loc.getX();
        s.y = loc.getY();
        s.z = loc.getZ();
        s.yaw = loc.getYaw();
        s.registeredBy = by;
        Location pending = npcLocation(kind);
        if (pending != null && pending.getWorld() != null
                && pending.getWorld().isChunkLoaded(pending.getBlockX() >> 4, pending.getBlockZ() >> 4)) {
            spawnNpc(kind, pending);
        }
        return loc;
    }

    /** 등록된 장식 NPC를 해제하고 엔티티·DB 행을 제거합니다. */
    public boolean removeNpc() {
        return removeNpc(NpcKind.SHOP);
    }

    /** 해당 종류의 장식 NPC를 해제하고 엔티티·DB 행을 제거합니다. */
    public boolean removeNpc(NpcKind kind) {
        if (kind == null) {
            return false;
        }
        boolean had = slot(kind).set;
        removeNpcEntity(kind);
        slot(kind).clear();
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM " + kind.table() + " WHERE id = ?")) {
                    ps.setInt(1, DEFAULT_NPC_ID);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, kind.label() + " 등록 해제 저장 실패", ex);
        }
        return had;
    }

    /**
     * 1.7.2: 장식 NPC 이름을 MiniMessage 원문(공백 포함)으로 바꿔 DB에 영구 저장하고
     * 살아 있는 NPC에 즉시 적용합니다. 재시작·재소환 후에도 유지됩니다.
     */
    public NameResult setNpcName(NpcKind kind, String rawName) {
        if (kind == null || rawName == null) {
            return NameResult.INVALID;
        }
        String name = rawName.trim();
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            return NameResult.INVALID;
        }
        Slot s = slot(kind);
        if (!s.set) {
            return NameResult.NOT_SET;
        }
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE " + kind.table() + " SET custom_name = ? WHERE id = ?")) {
                    ps.setString(1, name);
                    ps.setInt(2, DEFAULT_NPC_ID);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, kind.label() + " 이름 저장 실패", ex);
            return NameResult.FAILED;
        }
        s.customName = name;
        applyNameToLiveEntity(kind);
        return NameResult.SUCCESS;
    }

    /** 살아 있는 NPC 엔티티의 표시 이름을 즉시 갱신합니다. */
    private void applyNameToLiveEntity(NpcKind kind) {
        Slot s = slot(kind);
        Entity found = null;
        if (s.entityUuid != null) {
            Entity byUuid = Bukkit.getEntity(s.entityUuid);
            if (byUuid != null && npcKindOf(byUuid) == kind) {
                found = byUuid;
            }
        }
        if (found == null) {
            Location loc = npcLocation(kind);
            if (loc != null && loc.getWorld() != null
                    && loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                for (Entity nearby : loc.getWorld().getNearbyEntities(loc, 4.0, 5.0, 4.0)) {
                    if (npcKindOf(nearby) == kind) {
                        found = nearby;
                        s.entityUuid = nearby.getUniqueId();
                        break;
                    }
                }
            }
        }
        if (found != null) {
            syncName(kind, found);
        }
    }

    // ------------------------------------------------------------------
    // 리스너 — 1.7.2: 상호작용 OFF (장식 전용 · 어떤 창도 열지 않음) · 피해 무시
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();
        if (entity == null || !isDecorNpc(entity)) {
            return;
        }
        // 1.7.2: 장식 NPC는 상호작용 OFF — 주민 거래창·상점 창 모두 열지 않고 이벤트만 취소합니다.
        event.setCancelled(true);
        debugNpcInteract(event, event.getPlayer(), entity, "decoration_only");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent event) {
        Entity entity = event.getRightClicked();
        if (entity == null || !isDecorNpc(entity)) {
            return;
        }
        // 1.7.2: 호버/정밀 우클릭 이벤트도 취소만 합니다 (창 열림 없음).
        event.setCancelled(true);
    }

    /** 1.5.2: 상호작용 진단용 1줄 콘솔 로그. config {@code debug.npc-interact-log}로 끌 수 있습니다(기본 ON). */
    private void debugNpcInteract(PlayerInteractEntityEvent event, Player player, Entity entity, String skipped) {
        if (!plugin.configManager().getBoolean("debug.npc-interact-log", true) || player == null) {
            return;
        }
        Location loc = entity.getLocation();
        ItemStack mainHand = player.getInventory() == null ? null : player.getInventory().getItemInMainHand();
        Material held = mainHand == null ? Material.AIR : mainHand.getType();
        plugin.getLogger().info(String.format(Locale.ROOT,
                "[NPC-DEBUG] decor kind=%s event=%s player=%s hand=%s sneak=%s held=%s entity=%s loc=%.2f,%.2f,%.2f skipped=%s",
                npcKindOf(entity), event.getClass().getSimpleName(), player.getName(), event.getHand(), player.isSneaking(), held,
                entity.getUniqueId(), loc.getX(), loc.getY(), loc.getZ(), skipped));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onNpcDamage(EntityDamageEvent event) {
        if (isDecorNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }
}
