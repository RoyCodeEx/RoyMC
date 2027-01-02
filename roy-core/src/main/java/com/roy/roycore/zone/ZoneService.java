package com.roy.roycore.zone;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.attendance.AttendanceService;
import com.roy.roycore.util.ItemUtil;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 1.7.0 개인 구역 보호(Personal Zone / Claim) 서비스.
 *
 * <ul>
 *   <li>저장: SQLite {@code roycore_zones}(소유자·월드·슬롯 1:N · X·Z 경계 · 확장 크기 · 입구),
 *       {@code roycore_zone_members}, {@code roycore_zone_visits}(1회용 방문권으로 열린 1시간 문 권한),
 *       {@code roycore_zone_tickets}(발행/사용 기록 · 일일 발행 한도 집계), {@code roycore_zone_settings}(OP GUI 설정값).</li>
 *   <li>Y 무제한: X·Z 사각형만 저장합니다.</li>
 *   <li>성능: 구역이 걸친 모든 청크({@code chunkX, chunkZ})에 등록하는 2D 청크 인덱스 캐시를 유지하고
 *       생성·확장·이전·삭제 시 즉시 갱신합니다.</li>
 *   <li>경계 진입: 권한 없는 외부인은 입구(미설정/불안전 시 구역 바로 밖 안전지대 → 월드 스폰)로 자동 텔포.
 *       강제 텔포 1초 쿨타임과 동일 안내 메시지 2초 쿨타임을 분리 적용합니다.</li>
 * </ul>
 */
public final class ZoneService {
    /** 표시 미리보기 반복 횟수(10틱 간격 → 약 3초). */
    public static final int PREVIEW_REPEATS = 6;
    /** 미리보기 파티클 간격(틱). */
    public static final long PREVIEW_PERIOD_TICKS = 10L;

    /** 1.7.3 경계 벽 미리보기 지속 시간(틱) — 약 5초. */
    public static final int BOUNDARY_DURATION_TICKS = 100;
    /** 1.7.3 경계 벽 미리보기 반짝임 갱신 주기(틱) — 0.5초. */
    public static final long BOUNDARY_PERIOD_TICKS = 10L;
    /** 1.7.3 경계 벽 미리보기 기본 쿨타임(ms) — 2초(같은 플레이어 연속 요청 차단). */
    public static final long BOUNDARY_COOLDOWN_MS = 2000L;

    public enum Code {
        SUCCESS,
        WORLD_NOT_ALLOWED,
        SELECTION_MISSING,
        SELECTION_WORLD_MISMATCH,
        SELECTION_TOO_LARGE,
        LIMIT_REACHED,
        OVERLAP_ZONE,
        NEAR_SPAWN,
        WORLDGUARD_OVERLAP,
        MAX_SIZE_REACHED,
        INSUFFICIENT_COINS,
        NOT_FOUND,
        NOT_OWNER,
        INVALID_TARGET,
        ENTRANCE_INSIDE_OWN_ZONE,
        ENTRANCE_INSIDE_OTHER_ZONE,
        ENTRANCE_UNSAFE,
        ENTRANCE_WRONG_WORLD,
        TICKET_DAILY_LIMIT,
        TICKET_INVALID,
        TICKET_ALREADY_USED,
        TICKET_ZONE_GONE,
        TICKET_OWN_ZONE,
        PLAYER_NOT_FOUND,
        PREVIEW_COOLDOWN,
        SIGN_NOT_IN_ZONE,
        SIGN_OWN_ZONE,
        SIGN_NO_PERMISSION,
        SIGN_LENGTH,
        SIGN_BANNED,
        SIGN_COOLDOWN,
        DB_ERROR
    }

    public record Result(Code code, Map<String, String> placeholders) {
        public static Result ok() {
            return new Result(Code.SUCCESS, Map.of());
        }

        public static Result ok(Map<String, String> placeholders) {
            return new Result(Code.SUCCESS, placeholders == null ? Map.of() : placeholders);
        }

        public static Result of(Code code) {
            return new Result(code, Map.of());
        }

        public static Result of(Code code, Map<String, String> placeholders) {
            return new Result(code, placeholders == null ? Map.of() : placeholders);
        }

        public boolean success() {
            return code == Code.SUCCESS;
        }
    }

    public static String messageKey(Code code) {
        return switch (code) {
            case SUCCESS -> null;
            case WORLD_NOT_ALLOWED -> "zone-world-not-allowed";
            case SELECTION_MISSING -> "zone-selection-missing";
            case SELECTION_WORLD_MISMATCH -> "zone-selection-world-mismatch";
            case SELECTION_TOO_LARGE -> "zone-selection-too-large";
            case LIMIT_REACHED -> "zone-limit-reached";
            case OVERLAP_ZONE -> "zone-overlap-zone";
            case NEAR_SPAWN -> "zone-near-spawn";
            case WORLDGUARD_OVERLAP -> "zone-worldguard-overlap";
            case MAX_SIZE_REACHED -> "zone-max-size-reached";
            case INSUFFICIENT_COINS -> "zone-expand-insufficient";
            case NOT_FOUND -> "zone-not-found";
            case NOT_OWNER -> "zone-not-owner";
            case INVALID_TARGET -> "zone-invalid-target";
            case ENTRANCE_INSIDE_OWN_ZONE -> "zone-entrance-inside-own";
            case ENTRANCE_INSIDE_OTHER_ZONE -> "zone-entrance-inside-other";
            case ENTRANCE_UNSAFE -> "zone-entrance-unsafe";
            case ENTRANCE_WRONG_WORLD -> "zone-entrance-wrong-world";
            case TICKET_DAILY_LIMIT -> "zone-ticket-daily-limit";
            case TICKET_INVALID -> "zone-ticket-invalid";
            case TICKET_ALREADY_USED -> "zone-ticket-already-used";
            case TICKET_ZONE_GONE -> "zone-ticket-zone-gone";
            case TICKET_OWN_ZONE -> "zone-ticket-own-zone";
            case PLAYER_NOT_FOUND -> "player-not-found";
            case PREVIEW_COOLDOWN -> "zone-boundary-cooldown";
            case SIGN_NOT_IN_ZONE -> "zone-sign-not-in-zone";
            case SIGN_OWN_ZONE -> "zone-sign-own";
            case SIGN_NO_PERMISSION -> "zone-sign-no-permission";
            case SIGN_LENGTH -> "zone-sign-length";
            case SIGN_BANNED -> "zone-sign-banned";
            case SIGN_COOLDOWN -> "zone-sign-cooldown";
            case DB_ERROR -> "zone-db-error";
        };
    }

    /** 상호작용 분류: 문 계열(방문권·문 열기 권한) / 상자·설비(상자 열기 권한) / 그 외(소유자·OP만). */
    public enum InteractKind { DOOR, CONTAINER, OTHER }

    /** OP GUI로 조절 가능한 설정 항목. 값은 DB(roycore_zone_settings) 오버라이드 → 없으면 config.yml. */
    public enum SettingKey {
        BASE_SIZE("base_size", "기본 크기", "zones.base-size", 16, 4, 128, 2, "칸", Material.GRASS_BLOCK),
        EXPAND_STEP("expand_step", "확장 크기", "zones.expand-step", 4, 1, 32, 1, "칸", Material.EMERALD),
        EXPAND_COST("expand_cost", "확장 코인 비용", "zones.expand-cost", 10, 0, 1000, 1, "코인", Material.GOLD_INGOT),
        MAX_SIZE("max_size", "최대 크기", "zones.max-size", 64, 8, 256, 4, "칸", Material.DIAMOND_BLOCK),
        TICKET_DAILY_LIMIT("ticket_daily_limit", "일일 방문권 발행 한도", "zones.ticket-daily-limit", 5, 0, 100, 1, "장", Material.NAME_TAG),
        TICKET_DURATION("ticket_duration_minutes", "방문권 유지 시간", "zones.ticket-duration-minutes", 60, 1, 1440, 10, "분", Material.CLOCK),
        SPAWN_RADIUS("spawn_protect_radius", "스폰 보호 반경", "zones.spawn-protect-radius", 24, 0, 256, 4, "블록", Material.COMPASS);

        public final String dbKey;
        public final String label;
        public final String configPath;
        public final int defaultValue;
        public final int min;
        public final int max;
        public final int step;
        public final String unit;
        public final Material icon;

        SettingKey(String dbKey, String label, String configPath, int defaultValue, int min, int max, int step,
                   String unit, Material icon) {
            this.dbKey = dbKey;
            this.label = label;
            this.configPath = configPath;
            this.defaultValue = defaultValue;
            this.min = min;
            this.max = max;
            this.step = step;
            this.unit = unit;
            this.icon = icon;
        }

        public static SettingKey byDbKey(String key) {
            if (key == null) {
                return null;
            }
            for (SettingKey k : values()) {
                if (k.dbKey.equalsIgnoreCase(key)) {
                    return k;
                }
            }
            return null;
        }
    }

    public record Member(UUID playerUuid, String playerName, boolean canOpenDoors, boolean canOpenChests) {
    }

    /** 꼭짓점 선택(플레이어당 1개, 메모리 보관). Y는 저장하되 판정에는 X·Z만 사용합니다. */
    public static final class Selection {
        public String worldName;
        public boolean hasPos1;
        public int x1;
        public int y1;
        public int z1;
        public boolean hasPos2;
        public int x2;
        public int y2;
        public int z2;

        public boolean complete() {
            return hasPos1 && hasPos2;
        }

        public boolean inWorld(String world) {
            return worldName != null && worldName.equalsIgnoreCase(world);
        }

        public void reset(String world) {
            worldName = world;
            hasPos1 = false;
            hasPos2 = false;
        }
    }

    /** 상자·설비로 취급하는 블록들 (Tag로 못 찾는 것 보강). */
    private static final Set<Material> CONTAINER_BLOCKS = materials(
            "CHEST", "TRAPPED_CHEST", "ENDER_CHEST", "BARREL", "FURNACE", "BLAST_FURNACE", "SMOKER", "HOPPER",
            "DISPENSER", "DROPPER", "BREWING_STAND", "CRAFTING_TABLE", "ENCHANTING_TABLE", "GRINDSTONE", "STONECUTTER",
            "SMITHING_TABLE", "LOOM", "CARTOGRAPHY_TABLE", "FLETCHING_TABLE", "LECTERN", "BEACON", "JUKEBOX",
            "NOTE_BLOCK", "COMPOSTER", "CAMPFIRE", "SOUL_CAMPFIRE", "BEEHIVE", "BEE_NEST", "FLOWER_POT",
            "DECORATED_POT", "CHISELED_BOOKSHELF", "CRAFTER", "RESPAWN_ANCHOR", "CAULDRON", "WATER_CAULDRON",
            "LAVA_CAULDRON", "POWDER_SNOW_CAULDRON", "CHISELED_BOOKSHELF");

    private static Set<Material> materials(String... names) {
        Set<Material> set = new HashSet<>();
        for (String name : names) {
            Material m = Material.matchMaterial(name);
            if (m != null) {
                set.add(m);
            }
        }
        return set;
    }

    private final RoyCorePlugin plugin;
    private final WorldGuardHook worldGuardHook;

    /** zone id → Zone (불변 레코드 교체 방식). */
    private final Map<Integer, Zone> zones = new ConcurrentHashMap<>();
    /** 월드(소문자) → (chunkKey → 구역 목록). 구역이 걸친 모든 청크에 등록. */
    private final Map<String, Map<Long, List<Zone>>> chunkIndex = new ConcurrentHashMap<>();
    /** zone id → (멤버 UUID → Member). */
    private final Map<Integer, Map<UUID, Member>> members = new ConcurrentHashMap<>();
    /** zone id → (플레이어 UUID → 만료 시각 ms). 방문권으로 열린 임시 '문 열기' 권한. */
    private final Map<Integer, Map<UUID, Long>> visits = new ConcurrentHashMap<>();
    /** DB 설정 오버라이드. */
    private final Map<String, Integer> settingOverrides = new ConcurrentHashMap<>();
    /** 플레이어별 꼭짓점 선택. */
    private final Map<UUID, Selection> selections = new ConcurrentHashMap<>();
    /** 강제 텔포 1초 쿨타임. */
    private final Map<UUID, Long> lastTeleportAt = new ConcurrentHashMap<>();
    /** 동일 안내 메시지 2초 쿨타임: "uuid|messageKey" → 마지막 전송 시각. */
    private final Map<String, Long> messageThrottle = new ConcurrentHashMap<>();
    /** 텔레포트 재귀 방지 가드. */
    private final Set<UUID> teleportGuards = ConcurrentHashMap.newKeySet();
    /** 미리보기 반복 작업. */
    private final Map<UUID, BukkitTask> previewTasks = new ConcurrentHashMap<>();
    /** 1.7.4: 방문권 입장 알림을 이미 보낸 방문권 만료 시각 (key = zoneId:playerUuid). */
    private final Map<String, Long> visitNoticeSent = new ConcurrentHashMap<>();
    /** 1.7.4: 온라인 플레이어 조회 — 기본은 Bukkit.getPlayer, 자동 검증에서 교체할 수 있습니다. */
    private java.util.function.Function<UUID, Player> onlinePlayerLookup = Bukkit::getPlayer;
    /** 1.7.3 경계 벽 미리보기 쿨타임: 플레이어 UUID → 마지막 표시 시각(ms). */
    private final Map<UUID, Long> boundaryLastAt = new ConcurrentHashMap<>();

    private BukkitTask expireTask;

    public ZoneService(RoyCorePlugin plugin) {
        this.plugin = plugin;
        this.worldGuardHook = new WorldGuardHook(plugin);
    }

    public WorldGuardHook worldGuardHook() {
        return worldGuardHook;
    }

    /** 1.7.4: 자동 검증용 — 온라인 플레이어 조회를 교체합니다 (기본 Bukkit.getPlayer). */
    public void setOnlinePlayerLookup(java.util.function.Function<UUID, Player> lookup) {
        this.onlinePlayerLookup = lookup == null ? Bukkit::getPlayer : lookup;
    }

    /** 1.7.4: 온라인 플레이어 조회 (교체된 조회 함수 → Bukkit.getPlayer 폴백). */
    public Player onlinePlayer(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        try {
            Player found = onlinePlayerLookup.apply(uuid);
            if (found != null) {
                return found;
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        try {
            return Bukkit.getPlayer(uuid);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 로드 · 시작 · 종료
    // ------------------------------------------------------------------

    public void load() {
        zones.clear();
        members.clear();
        visits.clear();
        settingOverrides.clear();
        visitNoticeSent.clear();
        try {
            plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, owner_uuid, owner_name, world, slot, min_x, min_z, max_x, max_z, unlocked_size, "
                                + "entrance_world, entrance_x, entrance_y, entrance_z, entrance_yaw, entrance_pitch, "
                                + "created_at, updated_at FROM roycore_zones");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Zone.Entrance entrance = null;
                        Object ex = rs.getObject("entrance_x");
                        if (ex != null) {
                            String eworld = rs.getString("entrance_world");
                            if (eworld == null || eworld.isBlank()) {
                                eworld = rs.getString("world");
                            }
                            entrance = new Zone.Entrance(
                                    eworld,
                                    rs.getDouble("entrance_x"),
                                    rs.getDouble("entrance_y"),
                                    rs.getDouble("entrance_z"),
                                    rs.getFloat("entrance_yaw"),
                                    rs.getFloat("entrance_pitch"));
                        }
                        Zone zone = new Zone(
                                rs.getInt("id"),
                                parseUuid(rs.getString("owner_uuid")),
                                rs.getString("owner_name"),
                                rs.getString("world"),
                                rs.getInt("slot"),
                                rs.getInt("min_x"),
                                rs.getInt("min_z"),
                                rs.getInt("max_x"),
                                rs.getInt("max_z"),
                                rs.getInt("unlocked_size"),
                                entrance,
                                rs.getLong("created_at"),
                                rs.getLong("updated_at"));
                        if (zone.ownerUuid() != null) {
                            zones.put(zone.id(), zone);
                        }
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT zone_id, player_uuid, player_name, can_open_doors, can_open_chests FROM roycore_zone_members");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        UUID uuid = parseUuid(rs.getString("player_uuid"));
                        if (uuid == null) {
                            continue;
                        }
                        Member member = new Member(uuid, rs.getString("player_name"),
                                rs.getInt("can_open_doors") != 0, rs.getInt("can_open_chests") != 0);
                        members.computeIfAbsent(rs.getInt("zone_id"), k -> new ConcurrentHashMap<>()).put(uuid, member);
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT zone_id, player_uuid, expires_at FROM roycore_zone_visits");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        UUID uuid = parseUuid(rs.getString("player_uuid"));
                        if (uuid == null) {
                            continue;
                        }
                        visits.computeIfAbsent(rs.getInt("zone_id"), k -> new ConcurrentHashMap<>())
                                .put(uuid, rs.getLong("expires_at"));
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT setting_key, value FROM roycore_zone_settings");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        SettingKey key = SettingKey.byDbKey(rs.getString("setting_key"));
                        if (key != null) {
                            settingOverrides.put(key.dbKey, rs.getInt("value"));
                        }
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 구역 데이터(roycore_zones) 불러오기 실패", ex);
        }
        rebuildIndex();
    }

    /** /roycore reload 시: config 값은 매번 다시 읽으므로 DB 오버라이드만 다시 올립니다. */
    public void reloadSettings() {
        settingOverrides.clear();
        try {
            plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("SELECT setting_key, value FROM roycore_zone_settings");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        SettingKey key = SettingKey.byDbKey(rs.getString("setting_key"));
                        if (key != null) {
                            settingOverrides.put(key.dbKey, rs.getInt("value"));
                        }
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 구역 설정(roycore_zone_settings) 불러오기 실패", ex);
        }
    }

    public void start() {
        int period = Math.max(20, plugin.configManager().getInt("zones.expire-check-period-ticks", 100));
        expireTask = Bukkit.getScheduler().runTaskTimer(plugin, this::processExpiredVisitsSafely, period, period);
    }

    public void shutdown() {
        if (expireTask != null) {
            expireTask.cancel();
            expireTask = null;
        }
        for (UUID id : new ArrayList<>(previewTasks.keySet())) {
            cancelPreview(id);
        }
        selections.clear();
        lastTeleportAt.clear();
        messageThrottle.clear();
        teleportGuards.clear();
        boundaryLastAt.clear();
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 설정
    // ------------------------------------------------------------------

    public List<String> allowedWorlds() {
        try {
            var raw = plugin.configManager().raw();
            if (raw == null || !raw.contains("zones.worlds")) {
                return List.of("Homestead", "Frontier");
            }
            List<String> list = raw.getStringList("zones.worlds");
            if (list == null) {
                return List.of();
            }
            List<String> cleaned = new ArrayList<>();
            for (String name : list) {
                if (name != null && !name.isBlank()) {
                    cleaned.add(name.trim());
                }
            }
            return cleaned;
        } catch (RuntimeException ex) {
            return List.of("Homestead", "Frontier");
        }
    }

    public boolean isAllowedWorld(World world) {
        return isAllowedWorld(world == null ? null : world.getName());
    }

    public boolean isAllowedWorld(String worldName) {
        if (worldName == null) {
            return false;
        }
        for (String allowed : allowedWorlds()) {
            if (allowed.equalsIgnoreCase(worldName.trim())) {
                return true;
            }
        }
        return false;
    }

    public int value(SettingKey key) {
        Integer override = settingOverrides.get(key.dbKey);
        int raw;
        if (override != null) {
            raw = override;
        } else {
            raw = plugin.configManager().getInt(key.configPath, key.defaultValue);
        }
        return Math.max(key.min, Math.min(key.max, raw));
    }

    /** OP GUI: delta만큼 조절(범위·상호 제약 적용) 후 DB에 저장. 반환값은 적용된 값. */
    public int adjustSetting(SettingKey key, int delta) {
        int current = value(key);
        int next = Math.max(key.min, Math.min(key.max, current + delta));
        if (key == SettingKey.BASE_SIZE) {
            next = Math.min(next, value(SettingKey.MAX_SIZE));
        } else if (key == SettingKey.MAX_SIZE) {
            next = Math.max(next, value(SettingKey.BASE_SIZE));
        }
        if (next == current) {
            return current;
        }
        final int applied = next;
        try {
            long now = System.currentTimeMillis();
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_zone_settings(setting_key, value, updated_at) VALUES(?, ?, ?) "
                                + "ON CONFLICT(setting_key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at")) {
                    ps.setString(1, key.dbKey);
                    ps.setInt(2, applied);
                    ps.setLong(3, now);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 구역 설정 저장 실패: " + key.dbKey, ex);
            return current;
        }
        settingOverrides.put(key.dbKey, next);
        return next;
    }

    public void resetSettings() {
        settingOverrides.clear();
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM roycore_zone_settings")) {
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 구역 설정 초기화 실패", ex);
        }
    }

    public int baseSize() {
        return value(SettingKey.BASE_SIZE);
    }

    public int expandStep() {
        return value(SettingKey.EXPAND_STEP);
    }

    public int expandCost() {
        return value(SettingKey.EXPAND_COST);
    }

    public int maxSize() {
        return value(SettingKey.MAX_SIZE);
    }

    public int ticketDailyLimit() {
        return value(SettingKey.TICKET_DAILY_LIMIT);
    }

    public int ticketDurationMinutes() {
        return value(SettingKey.TICKET_DURATION);
    }

    public int spawnProtectRadius() {
        return value(SettingKey.SPAWN_RADIUS);
    }

    public int perWorldLimit() {
        return Math.max(1, plugin.configManager().getInt("zones.per-world-limit", 1));
    }

    public boolean trapdoorAllowed() {
        return plugin.configManager().getBoolean("zones.ticket-trapdoor-allowed", true);
    }

    public boolean protectExplosions() {
        return plugin.configManager().getBoolean("zones.protect-explosions", true);
    }

    public long teleportCooldownMillis() {
        return Math.max(0, plugin.configManager().getInt("zones.teleport-cooldown-ms", 1000));
    }

    public long messageCooldownMillis() {
        return Math.max(0, plugin.configManager().getInt("zones.message-cooldown-ms", 2000));
    }

    // ------------------------------------------------------------------
    // 청크 인덱스 캐시 (구역이 걸친 모든 청크에 등록)
    // ------------------------------------------------------------------

    private static String worldKey(String world) {
        return world == null ? "" : world.toLowerCase(Locale.ROOT);
    }

    private static long chunkKey(int cx, int cz) {
        return (((long) cx) << 32) | (cz & 0xffffffffL);
    }

    private void rebuildIndex() {
        chunkIndex.clear();
        for (Zone zone : zones.values()) {
            indexAdd(zone);
        }
    }

    private void indexAdd(Zone zone) {
        Map<Long, List<Zone>> worldMap = chunkIndex.computeIfAbsent(worldKey(zone.world()), k -> new ConcurrentHashMap<>());
        int minCx = Math.floorDiv(zone.minX(), 16);
        int maxCx = Math.floorDiv(zone.maxX(), 16);
        int minCz = Math.floorDiv(zone.minZ(), 16);
        int maxCz = Math.floorDiv(zone.maxZ(), 16);
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                List<Zone> list = worldMap.computeIfAbsent(chunkKey(cx, cz), k -> new CopyOnWriteArrayList<>());
                list.add(zone);
            }
        }
    }

    private void indexRemove(Zone zone) {
        Map<Long, List<Zone>> worldMap = chunkIndex.get(worldKey(zone.world()));
        if (worldMap == null) {
            return;
        }
        int minCx = Math.floorDiv(zone.minX(), 16);
        int maxCx = Math.floorDiv(zone.maxX(), 16);
        int minCz = Math.floorDiv(zone.minZ(), 16);
        int maxCz = Math.floorDiv(zone.maxZ(), 16);
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                long key = chunkKey(cx, cz);
                List<Zone> list = worldMap.get(key);
                if (list != null) {
                    list.removeIf(z -> z.id() == zone.id());
                    if (list.isEmpty()) {
                        worldMap.remove(key, list);
                    }
                }
            }
        }
    }

    /** 경계·크기·입구가 바뀐 구역으로 교체: 인덱스는 옛 경계 기준으로 제거 후 새 경계로 등록. */
    private void replaceZone(Zone oldZone, Zone newZone) {
        indexRemove(oldZone);
        zones.put(newZone.id(), newZone);
        indexAdd(newZone);
    }

    /** 블록 좌표 (x, z)가 속한 구역 (없으면 null). 청크 인덱스로 O(1) 조회 후 사각형 판정. */
    public Zone zoneAt(World world, int x, int z) {
        if (world == null) {
            return null;
        }
        Map<Long, List<Zone>> worldMap = chunkIndex.get(worldKey(world.getName()));
        if (worldMap == null) {
            return null;
        }
        List<Zone> list = worldMap.get(chunkKey(Math.floorDiv(x, 16), Math.floorDiv(z, 16)));
        if (list == null) {
            return null;
        }
        for (Zone zone : list) {
            if (zone.contains(world.getName(), x, z)) {
                return zone;
            }
        }
        return null;
    }

    public Zone zoneAt(Location location) {
        if (location == null || location.getWorld() == null) {
            return null;
        }
        return zoneAt(location.getWorld(), location.getBlockX(), location.getBlockZ());
    }

    public Zone zoneById(int id) {
        return zones.get(id);
    }

    public Collection<Zone> allZones() {
        return List.copyOf(zones.values());
    }

    public int zoneCount() {
        return zones.size();
    }

    public Zone zoneOwnedInWorld(UUID ownerUuid, String worldName) {
        if (ownerUuid == null || worldName == null) {
            return null;
        }
        for (Zone zone : zones.values()) {
            if (zone.isOwner(ownerUuid) && zone.world().equalsIgnoreCase(worldName)) {
                return zone;
            }
        }
        return null;
    }

    public Zone zoneOwnedInWorld(Player player, World world) {
        if (player == null || world == null) {
            return null;
        }
        return zoneOwnedInWorld(player.getUniqueId(), world.getName());
    }

    public Zone findOverlapZone(String worldName, int minX, int minZ, int maxX, int maxZ, int excludeZoneId) {
        for (Zone zone : zones.values()) {
            if (zone.id() == excludeZoneId) {
                continue;
            }
            if (zone.intersects(worldName, minX, minZ, maxX, maxZ)) {
                return zone;
            }
        }
        return null;
    }

    /** 지정한 청크가 이 구역의 인덱스에 등록되어 있는지 (자동 검증·진단용). */
    public boolean isIndexedAt(int zoneId, String worldName, int chunkX, int chunkZ) {
        Map<Long, List<Zone>> worldMap = chunkIndex.get(worldKey(worldName));
        if (worldMap == null) {
            return false;
        }
        List<Zone> list = worldMap.get(chunkKey(chunkX, chunkZ));
        if (list == null) {
            return false;
        }
        for (Zone zone : list) {
            if (zone.id() == zoneId) {
                return true;
            }
        }
        return false;
    }

    /** 진단용: 인덱스에 남아 있는 구역 참조 수(월드 전체). */
    public int indexEntryCount() {
        int count = 0;
        for (Map<Long, List<Zone>> worldMap : chunkIndex.values()) {
            for (List<Zone> list : worldMap.values()) {
                count += list.size();
            }
        }
        return count;
    }

    /** 진단용: 한 구역이 청크 인덱스에 등록된 참조 수(걸친 청크 수와 같아야 함 · 중복 등록 확인). */
    public int indexCountFor(int zoneId) {
        int count = 0;
        for (Map<Long, List<Zone>> worldMap : chunkIndex.values()) {
            for (List<Zone> list : worldMap.values()) {
                for (Zone zone : list) {
                    if (zone.id() == zoneId) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    // ------------------------------------------------------------------
    // 좌표 계산 · 안전 판정
    // ------------------------------------------------------------------

    /** 두 꼭짓점의 중앙을 기준으로 size×size 정사각형 경계 [minX, minZ, maxX, maxZ]를 만듭니다. */
    public static int[] centeredBounds(int x1, int x2, int z1, int z2, int size) {
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minZ = Math.min(z1, z2);
        int maxZ = Math.max(z1, z2);
        int midX2 = minX + maxX + 1;
        int midZ2 = minZ + maxZ + 1;
        int nMinX = Math.floorDiv(midX2 - size, 2);
        int nMinZ = Math.floorDiv(midZ2 - size, 2);
        return new int[]{nMinX, nMinZ, nMinX + size - 1, nMinZ + size - 1};
    }

    /** 구역 사각형과 월드 스폰 사이의 최단 거리(블록). */
    public static double distanceToSpawn(World world, int minX, int minZ, int maxX, int maxZ) {
        Location spawn = world.getSpawnLocation();
        double sx = spawn.getX();
        double sz = spawn.getZ();
        double dx = 0.0;
        if (sx < minX) {
            dx = minX - sx;
        } else if (sx > maxX + 1.0) {
            dx = sx - (maxX + 1.0);
        }
        double dz = 0.0;
        if (sz < minZ) {
            dz = minZ - sz;
        } else if (sz > maxZ + 1.0) {
            dz = sz - (maxZ + 1.0);
        }
        return Math.hypot(dx, dz);
    }

    /** 안전지대: 발밑 고체(공기·액체 아님) + 발·머리 2칸 통과 가능(공기 또는 비고체). */
    public static boolean isSafeStanding(World world, int x, int y, int z) {
        if (world == null) {
            return false;
        }
        if (y <= world.getMinHeight() || y >= world.getMaxHeight() - 1) {
            return false;
        }
        Material below = world.getBlockAt(x, y - 1, z).getType();
        Material foot = world.getBlockAt(x, y, z).getType();
        Material head = world.getBlockAt(x, y + 1, z).getType();
        return isSolidGround(below) && isPassable(foot) && isPassable(head);
    }

    private static boolean isSolidGround(Material type) {
        return type != null && !type.isAir() && !isLiquid(type) && type.isSolid();
    }

    private static boolean isLiquid(Material type) {
        return type == Material.WATER || type == Material.LAVA;
    }

    private static boolean isPassable(Material type) {
        if (type == null || type.isAir()) {
            return true;
        }
        return !type.isSolid() && !isLiquid(type);
    }

    // ------------------------------------------------------------------
    // 꼭짓점 선택 · 미리보기
    // ------------------------------------------------------------------

    public Selection selection(UUID playerId) {
        return playerId == null ? null : selections.get(playerId);
    }

    public void clearSelection(Player player) {
        if (player == null) {
            return;
        }
        selections.remove(player.getUniqueId());
        cancelPreview(player.getUniqueId());
        plugin.configManager().send(player, "zone-selection-cleared", Map.of());
    }

    /** 메시지 없이 선택·미리보기만 지웁니다 (GUI 새로고침·테스트용). */
    public void clearSelectionQuietly(UUID playerId) {
        if (playerId == null) {
            return;
        }
        selections.remove(playerId);
        cancelPreview(playerId);
    }

    public void selectPos(Player player, Block block, int pos) {
        if (player == null || block == null || block.getWorld() == null) {
            return;
        }
        UUID id = player.getUniqueId();
        String worldName = block.getWorld().getName();
        Selection sel = selections.computeIfAbsent(id, k -> new Selection());
        if (!sel.inWorld(worldName)) {
            sel.reset(worldName);
        }
        if (pos == 1) {
            sel.hasPos1 = true;
            sel.x1 = block.getX();
            sel.y1 = block.getY();
            sel.z1 = block.getZ();
        } else {
            sel.hasPos2 = true;
            sel.x2 = block.getX();
            sel.y2 = block.getY();
            sel.z2 = block.getZ();
        }
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("pos", String.valueOf(pos));
        ph.put("world", worldName);
        ph.put("x", String.valueOf(block.getX()));
        ph.put("y", String.valueOf(block.getY()));
        ph.put("z", String.valueOf(block.getZ()));
        plugin.configManager().send(player, "zone-pos-set", ph);
        if (sel.complete()) {
            announceAndPreviewSelection(player, sel);
        }
    }

    private int selectionZoneSize(UUID playerId, String worldName) {
        Zone owned = zoneOwnedInWorld(playerId, worldName);
        return owned != null ? owned.unlockedSize() : baseSize();
    }

    private void announceAndPreviewSelection(Player player, Selection sel) {
        World world = Bukkit.getWorld(sel.worldName);
        if (world == null) {
            return;
        }
        int size = selectionZoneSize(player.getUniqueId(), sel.worldName);
        int xLen = Math.abs(sel.x2 - sel.x1) + 1;
        int zLen = Math.abs(sel.z2 - sel.z1) + 1;
        if (xLen <= size && zLen <= size) {
            int[] b = centeredBounds(sel.x1, sel.x2, sel.z1, sel.z2, size);
            Map<String, String> ph = new LinkedHashMap<>();
            ph.put("minX", String.valueOf(b[0]));
            ph.put("minZ", String.valueOf(b[1]));
            ph.put("maxX", String.valueOf(b[2]));
            ph.put("maxZ", String.valueOf(b[3]));
            ph.put("size", String.valueOf(size));
            plugin.configManager().send(player, "zone-pos-both-ready", ph);
            startPreview(player, world, b[0], b[1], b[2], b[3]);
        } else {
            int minX = Math.min(sel.x1, sel.x2);
            int maxX = Math.max(sel.x1, sel.x2);
            int minZ = Math.min(sel.z1, sel.z2);
            int maxZ = Math.max(sel.z1, sel.z2);
            Map<String, String> ph = new LinkedHashMap<>();
            ph.put("size", String.valueOf(size));
            ph.put("xLen", String.valueOf(xLen));
            ph.put("zLen", String.valueOf(zLen));
            plugin.configManager().send(player, "zone-pos-too-large-hint", ph);
            startPreview(player, world, minX, minZ, maxX, maxZ);
        }
    }

    /** /roycore zone preview — 현재 선택 영역을 파티클 경계 기둥으로 다시 보여 줍니다. */
    public Result preview(Player player) {
        if (player == null) {
            return Result.of(Code.SELECTION_MISSING);
        }
        Selection sel = selections.get(player.getUniqueId());
        if (sel == null || !sel.complete()) {
            return fail(player, Code.SELECTION_MISSING, Map.of());
        }
        World world = Bukkit.getWorld(sel.worldName);
        if (world == null) {
            return fail(player, Code.SELECTION_WORLD_MISMATCH, Map.of());
        }
        int size = selectionZoneSize(player.getUniqueId(), sel.worldName);
        int xLen = Math.abs(sel.x2 - sel.x1) + 1;
        int zLen = Math.abs(sel.z2 - sel.z1) + 1;
        int minX;
        int maxX;
        int minZ;
        int maxZ;
        if (xLen <= size && zLen <= size) {
            int[] b = centeredBounds(sel.x1, sel.x2, sel.z1, sel.z2, size);
            minX = b[0];
            minZ = b[1];
            maxX = b[2];
            maxZ = b[3];
        } else {
            minX = Math.min(sel.x1, sel.x2);
            maxX = Math.max(sel.x1, sel.x2);
            minZ = Math.min(sel.z1, sel.z2);
            maxZ = Math.max(sel.z1, sel.z2);
        }
        startPreview(player, world, minX, minZ, maxX, maxZ);
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("minX", String.valueOf(minX));
        ph.put("minZ", String.valueOf(minZ));
        ph.put("maxX", String.valueOf(maxX));
        ph.put("maxZ", String.valueOf(maxZ));
        plugin.configManager().send(player, "zone-preview-done", ph);
        return Result.ok(ph);
    }

    public void startPreview(Player player, World world, int minX, int minZ, int maxX, int maxZ) {
        if (player == null || world == null) {
            return;
        }
        UUID id = player.getUniqueId();
        cancelPreview(id);
        int baseY = player.getLocation().getBlockY();
        int[] ticks = {0};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (ticks[0] >= PREVIEW_REPEATS || !player.isOnline()) {
                BukkitTask task = previewTasks.remove(id);
                if (task != null) {
                    task.cancel();
                }
                return;
            }
            ticks[0]++;
            drawPreview(world, minX, minZ, maxX, maxZ, baseY);
        }, 0L, PREVIEW_PERIOD_TICKS);
        previewTasks.put(id, holder[0]);
    }

    public void cancelPreview(UUID playerId) {
        if (playerId == null) {
            return;
        }
        BukkitTask task = previewTasks.remove(playerId);
        if (task != null) {
            task.cancel();
        }
    }

    // ------------------------------------------------------------------
    // 1.7.3 — 구역 경계 벽 미리보기 (/roycore zone show · 생성/확장/이전 자동)
    // ------------------------------------------------------------------

    /**
     * /roycore zone show — 경계를 미리 볼 구역을 고릅니다.
     * 이 월드의 <b>본인 구역</b>이 있으면 그 구역, 없으면 현재 서 있는 <b>방문 중인 구역</b>을 사용합니다.
     */
    public Result showBoundary(Player player) {
        if (player == null) {
            return Result.of(Code.NOT_FOUND);
        }
        World world = player.getWorld();
        if (world == null) {
            return fail(player, Code.NOT_FOUND, Map.of());
        }
        Zone zone = zoneOwnedInWorld(player.getUniqueId(), world.getName());
        if (zone == null) {
            Location loc = player.getLocation();
            zone = loc == null ? null : zoneAt(world, loc.getBlockX(), loc.getBlockZ());
        }
        if (zone == null) {
            return fail(player, Code.NOT_FOUND, Map.of());
        }
        return showBoundary(player, zone);
    }

    /** 지정 구역의 X·Z 4면 경계 벽 + 모서리 기둥을 약 5초간 반짝이며 보여 줍니다(쿨타임 적용). */
    public Result showBoundary(Player player, Zone zone) {
        if (player == null || zone == null) {
            return Result.of(Code.NOT_FOUND);
        }
        World world = Bukkit.getWorld(zone.world());
        if (world == null) {
            return fail(player, Code.SELECTION_WORLD_MISMATCH, Map.of());
        }
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        long cooldown = Math.max(0L, plugin.configManager().getLong("zones.boundary.cooldown-ms", BOUNDARY_COOLDOWN_MS));
        Long last = boundaryLastAt.get(id);
        if (last != null && cooldown > 0 && now - last < cooldown) {
            long remainMs = cooldown - (now - last);
            long seconds = Math.max(1L, (remainMs + 999L) / 1000L);
            return fail(player, Code.PREVIEW_COOLDOWN, Map.of("seconds", String.valueOf(seconds)));
        }
        startBoundaryPreview(player, world, zone.minX(), zone.minZ(), zone.maxX(), zone.maxZ());
        Map<String, String> ph = boundsPh(zone.world(), zone.minX(), zone.minZ(), zone.maxX(), zone.maxZ(), zone.unlockedSize());
        plugin.configManager().send(player, "zone-boundary-shown", ph);
        return Result.ok(ph);
    }

    /**
     * 1.7.3 — X·Z 4면 경계 벽(플레이어 Y 기준 ±{@code zones.boundary.half-height}칸)과
     * 모서리 기둥(위로 {@code zones.boundary.pillar-top}칸까지 솟아 Y 무제한 보호를 표시)을
     * 약 5초(100틱) 동안 반짝이며 보여 줍니다.
     *
     * <ul>
     *   <li>파티클은 {@code player.spawnParticle} 로 <b>해당 플레이어에게만</b> 전송합니다(서버 전체 브로드캐스트 금지).</li>
     *   <li>같은 플레이어의 기존 미리보기/경계 태스크는 취소해 중복 실행을 막습니다.</li>
     *   <li>쿨타임({@code zones.boundary.cooldown-ms}, 기본 2000ms)은 수동 {@code /roycore zone show} 에만 적용되고,
     *       생성·확장·이전 직후 자동 표시는 항상 실행됩니다(연속 동작이므로 기존 태스크만 교체).</li>
     * </ul>
     */
    public void startBoundaryPreview(Player player, World world, int minX, int minZ, int maxX, int maxZ) {
        if (player == null || world == null) {
            return;
        }
        UUID id = player.getUniqueId();
        cancelPreview(id); // 기존 선택 미리보기·경계 미리보기 태스크 중복 취소
        boundaryLastAt.put(id, System.currentTimeMillis());
        int baseY = player.getLocation() == null ? 64 : player.getLocation().getBlockY();
        int totalFrames = (int) Math.max(1L, BOUNDARY_DURATION_TICKS / BOUNDARY_PERIOD_TICKS); // 10프레임 × 10틱 ≈ 5초
        int[] frame = {0};
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (frame[0] >= totalFrames || !player.isOnline()) {
                cancelPreview(id);
                return;
            }
            drawBoundary(player, world, minX, minZ, maxX, maxZ, baseY, frame[0]);
            frame[0]++;
        }, 1L, BOUNDARY_PERIOD_TICKS);
        previewTasks.put(id, holder[0]);
    }

    /**
     * 경계 벽 한 프레임을 그립니다. 반환값은 전송한 파티클 개수(자동 검증용).
     * 짝수 프레임은 END_ROD, 홀수 프레임(반짝임)은 END_ROD + GLOW 를 섞습니다.
     */
    public int drawBoundary(Player player, World world, int minX, int minZ, int maxX, int maxZ, int baseY, int frame) {
        if (player == null || world == null) {
            return 0;
        }
        int half = Math.max(1, Math.min(16, plugin.configManager().getInt("zones.boundary.half-height", 4)));
        int pillarTop = Math.max(half + 1, Math.min(24, plugin.configManager().getInt("zones.boundary.pillar-top", 8)));
        int step = Math.max(1, Math.min(8, plugin.configManager().getInt("zones.boundary.step", 2)));
        boolean twinkle = (frame % 2 == 1);
        int y0 = baseY - half;
        int y1 = baseY + half;
        int sent = 0;
        try {
            // X·Z 4면 벽
            for (int x = minX; x <= maxX; x += step) {
                sent += boundaryColumn(player, x, minZ, y0, y1, twinkle, false);
                sent += boundaryColumn(player, x, maxZ, y0, y1, twinkle, false);
            }
            for (int z = minZ; z <= maxZ; z += step) {
                sent += boundaryColumn(player, minX, z, y0, y1, twinkle, false);
                sent += boundaryColumn(player, maxX, z, y0, y1, twinkle, false);
            }
            // 모서리 기둥 — 벽 위로 더 솟아 Y 무제한 보호를 직관적으로 보여 준다
            sent += boundaryColumn(player, minX, minZ, y0, baseY + pillarTop, twinkle, true);
            sent += boundaryColumn(player, maxX, minZ, y0, baseY + pillarTop, twinkle, true);
            sent += boundaryColumn(player, minX, maxZ, y0, baseY + pillarTop, twinkle, true);
            sent += boundaryColumn(player, maxX, maxZ, y0, baseY + pillarTop, twinkle, true);
        } catch (RuntimeException ex) {
            return sent;
        }
        return sent;
    }

    /** 한 칸 기둥(세로)에 파티클을 쏩니다. 기둥(pillar)은 꼭대기에 GLOW 를 더해 강조합니다. */
    private int boundaryColumn(Player player, int x, int z, int y0, int y1, boolean twinkle, boolean pillar) {
        int sent = 0;
        for (int y = y0; y <= y1; y++) {
            player.spawnParticle(Particle.END_ROD, x + 0.5, y + 0.5, z + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
            sent++;
            if (twinkle && (y % 3 == 0)) {
                player.spawnParticle(Particle.GLOW, x + 0.5, y + 0.5, z + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
                sent++;
            }
            if (pillar && y >= y1 - 2) {
                player.spawnParticle(Particle.GLOW, x + 0.5, y + 0.5, z + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
                sent++;
            }
        }
        return sent;
    }

    /**
     * 사각형 둘레에 파티클 경계 기둥을 세웁니다. 기준 높이에서 위로 {@code zones.preview.height}칸.
     * 반환값은 뿌린 파티클 개수(자동 검증용).
     */
    public int drawPreview(World world, int minX, int minZ, int maxX, int maxZ, int baseY) {
        if (world == null) {
            return 0;
        }
        int height = Math.max(2, Math.min(32, plugin.configManager().getInt("zones.preview.height", 10)));
        int step = Math.max(1, plugin.configManager().getInt("zones.preview.step", 2));
        Set<Long> columns = new HashSet<>();
        int points = 0;
        for (int x = minX; x <= maxX; x += step) {
            points += drawColumn(world, x, minZ, baseY, height, columns);
            points += drawColumn(world, x, maxZ, baseY, height, columns);
        }
        points += drawColumn(world, maxX, minZ, baseY, height, columns);
        points += drawColumn(world, maxX, maxZ, baseY, height, columns);
        for (int z = minZ; z <= maxZ; z += step) {
            points += drawColumn(world, minX, z, baseY, height, columns);
            points += drawColumn(world, maxX, z, baseY, height, columns);
        }
        points += drawColumn(world, minX, maxZ, baseY, height, columns);
        return points;
    }

    private int drawColumn(World world, int x, int z, int baseY, int height, Set<Long> seen) {
        long key = (((long) x) << 32) | (z & 0xffffffffL);
        if (!seen.add(key)) {
            return 0;
        }
        try {
            for (int i = 0; i < height; i++) {
                world.spawnParticle(Particle.END_ROD, x + 0.5, baseY - 1 + i, z + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
            }
            return height;
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    // ------------------------------------------------------------------
    // 지팡이(지정 막대) · 방문권 아이템
    // ------------------------------------------------------------------

    public ItemStack createWandItem() {
        ItemStack item = ItemUtil.create(Material.BLAZE_ROD, 1,
                "<gradient:#f59e0b:#facc15><bold>🪄 구역 지정 막대</bold></gradient>",
                List.of(
                        "<gray>좌클릭: <white>1번 꼭짓점</white></gray>",
                        "<gray>우클릭: <white>2번 꼭짓점</white></gray>",
                        "<gray>Y는 무시되고 X·Z 사각형 기둥으로 만들어집니다.</gray>",
                        "<dark_gray>PDC 서명이 붙은 RoyCore 전용 도구</dark_gray>"),
                true, -1, false, Map.of());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(plugin.getKeys().zoneWand(), PersistentDataType.STRING, "1");
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isZoneWand(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        try {
            return meta.getPersistentDataContainer().has(plugin.getKeys().zoneWand(), PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public void giveWand(Player player) {
        if (player == null) {
            return;
        }
        giveItem(player, createWandItem());
        plugin.configManager().send(player, "zone-wand-given", Map.of());
    }

    public boolean isTicket(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        try {
            return meta.getPersistentDataContainer().has(plugin.getKeys().zoneTicket(), PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public ItemStack createTicketItem(Zone zone, String ticketUid) {
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("owner", zone.ownerName());
        ph.put("world", zone.world());
        ph.put("minutes", String.valueOf(ticketDurationMinutes()));
        ph.put("uid", ticketUid.length() > 8 ? ticketUid.substring(0, 8) : ticketUid);
        ItemStack item = ItemUtil.create(Material.PAPER, 1,
                "<gradient:#f59e0b:#ef4444><bold>🎫 구역 방문권</bold></gradient>",
                List.of(
                        "<gray>{owner}님의 개인 구역 1회 방문권</gray>",
                        "<gray>우클릭하면 1장이 소모되고 <yellow>{minutes}분</yellow> 동안</gray>",
                        "<gray>입장과 <white>문·울타리 문</white> 열기만 허용됩니다.</gray>",
                        "<dark_gray>상자·설비·건축은 허용되지 않습니다.</dark_gray>",
                        "<dark_gray>1회용 · 다른 구역에는 쓸 수 없음 · 발급 #{uid}</dark_gray>"),
                true, -1, false, ph);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(plugin.getKeys().zoneTicket(), PersistentDataType.STRING, "1");
            pdc.set(plugin.getKeys().zoneTicketZone(), PersistentDataType.STRING, String.valueOf(zone.id()));
            pdc.set(plugin.getKeys().zoneTicketIssuer(), PersistentDataType.STRING, zone.ownerUuid().toString());
            pdc.set(plugin.getKeys().zoneTicketUid(), PersistentDataType.STRING, ticketUid);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void giveItem(Player player, ItemStack item) {
        if (player == null || item == null) {
            return;
        }
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        if (leftover != null) {
            for (ItemStack rest : leftover.values()) {
                try {
                    player.getWorld().dropItemNaturally(player.getLocation(), rest);
                } catch (RuntimeException ignored) {
                    // 드롭 실패는 무시 (테스트 환경 등)
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 구역 생성 · 확장 · 이전 · 삭제 · 입구
    // ------------------------------------------------------------------

    public Result create(Player player) {
        if (player == null) {
            return Result.of(Code.SELECTION_MISSING);
        }
        UUID id = player.getUniqueId();
        Selection sel = selections.get(id);
        if (sel == null || !sel.complete()) {
            return fail(player, Code.SELECTION_MISSING, Map.of());
        }
        World world = Bukkit.getWorld(sel.worldName);
        if (world == null) {
            return fail(player, Code.SELECTION_WORLD_MISMATCH, Map.of());
        }
        if (!isAllowedWorld(world)) {
            return fail(player, Code.WORLD_NOT_ALLOWED, Map.of(
                    "world", world.getName(),
                    "worlds", String.join(", ", allowedWorlds())));
        }
        int size = baseSize();
        int xLen = Math.abs(sel.x2 - sel.x1) + 1;
        int zLen = Math.abs(sel.z2 - sel.z1) + 1;
        if (xLen > size || zLen > size) {
            return fail(player, Code.SELECTION_TOO_LARGE, Map.of(
                    "xLen", String.valueOf(xLen), "zLen", String.valueOf(zLen), "size", String.valueOf(size)));
        }
        int owned = 0;
        for (Zone z : zones.values()) {
            if (z.isOwner(id) && z.world().equalsIgnoreCase(world.getName())) {
                owned++;
            }
        }
        if (owned >= perWorldLimit()) {
            return fail(player, Code.LIMIT_REACHED, Map.of("limit", String.valueOf(perWorldLimit())));
        }
        int[] b = centeredBounds(sel.x1, sel.x2, sel.z1, sel.z2, size);
        Result check = validatePlacement(world, b[0], b[1], b[2], b[3], -1);
        if (check != null) {
            sendResult(player, check);
            return check;
        }
        int slot = firstFreeSlot(id, world.getName());
        long now = System.currentTimeMillis();
        final int fx = b[0];
        final int fz = b[1];
        final int fx2 = b[2];
        final int fz2 = b[3];
        final int fslot = slot;
        int newId;
        try {
            newId = plugin.getDatabaseManager().transaction(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_zones(owner_uuid, owner_name, world, slot, min_x, min_z, max_x, max_z, "
                                + "unlocked_size, created_at, updated_at) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, id.toString());
                    ps.setString(2, player.getName());
                    ps.setString(3, world.getName());
                    ps.setInt(4, fslot);
                    ps.setInt(5, fx);
                    ps.setInt(6, fz);
                    ps.setInt(7, fx2);
                    ps.setInt(8, fz2);
                    ps.setInt(9, size);
                    ps.setLong(10, now);
                    ps.setLong(11, now);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (keys.next()) {
                            return keys.getInt(1);
                        }
                    }
                }
                return -1;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 구역 생성 저장 실패", ex);
            return fail(player, Code.DB_ERROR, Map.of());
        }
        if (newId <= 0) {
            return fail(player, Code.DB_ERROR, Map.of());
        }
        Zone zone = new Zone(newId, id, player.getName(), world.getName(), slot, b[0], b[1], b[2], b[3], size,
                null, now, now);
        zones.put(newId, zone);
        indexAdd(zone);
        selections.remove(id);
        cancelPreview(id);
        Map<String, String> ph = boundsPh(world.getName(), b[0], b[1], b[2], b[3], size);
        plugin.configManager().send(player, "zone-created", ph);
        // 1.8.1: 칭호 'homeowner (🏡 마을의 주인)' — 개인 구역 생성 시 자동 해금
        if (plugin.getTitleService() != null) {
            plugin.getTitleService().onZoneCreated(player);
        }
        // 1.7.3 — 구역 생성 직후 X·Z 4면 경계 벽 + 모서리 기둥을 약 5초간 자동 미리보기
        startBoundaryPreview(player, world, b[0], b[1], b[2], b[3]);
        Map<String, String> res = new LinkedHashMap<>(ph);
        res.put("id", String.valueOf(newId));
        return Result.ok(res);
    }

    /** 확장/이전 공통 배치 검증: 다른 구역 겹침 → 스폰 보호 반경 → WorldGuard 겹침. 통과하면 null. */
    public Result validatePlacement(World world, int minX, int minZ, int maxX, int maxZ, int excludeZoneId) {
        Zone overlap = findOverlapZone(world.getName(), minX, minZ, maxX, maxZ, excludeZoneId);
        if (overlap != null) {
            return Result.of(Code.OVERLAP_ZONE, Map.of("owner", overlap.ownerName()));
        }
        int radius = spawnProtectRadius();
        if (radius > 0) {
            double dist = distanceToSpawn(world, minX, minZ, maxX, maxZ);
            if (dist < radius) {
                return Result.of(Code.NEAR_SPAWN, Map.of(
                        "distance", String.valueOf((int) Math.floor(dist)),
                        "radius", String.valueOf(radius)));
            }
        }
        String region = worldGuardHook.findOverlappingRegion(world, minX, minZ, maxX, maxZ);
        if (region != null) {
            return Result.of(Code.WORLDGUARD_OVERLAP, Map.of("region", region));
        }
        return null;
    }

    private int firstFreeSlot(UUID ownerUuid, String worldName) {
        Set<Integer> used = new HashSet<>();
        for (Zone z : zones.values()) {
            if (z.isOwner(ownerUuid) && z.world().equalsIgnoreCase(worldName)) {
                used.add(z.slot());
            }
        }
        int slot = 0;
        while (used.contains(slot)) {
            slot++;
        }
        return slot;
    }

    public Result expand(Player player) {
        if (player == null) {
            return Result.of(Code.NOT_FOUND);
        }
        UUID id = player.getUniqueId();
        World cur = player.getWorld();
        Zone zone = cur == null ? null : zoneOwnedInWorld(id, cur.getName());
        if (zone == null) {
            return fail(player, Code.NOT_FOUND, Map.of());
        }
        int max = maxSize();
        if (zone.unlockedSize() >= max) {
            return fail(player, Code.MAX_SIZE_REACHED, Map.of("max", String.valueOf(max)));
        }
        int newSize = Math.min(max, zone.unlockedSize() + expandStep());
        int grow = newSize - zone.unlockedSize();
        int growMin = grow / 2;
        int growMax = grow - growMin;
        int nMinX = zone.minX() - growMin;
        int nMaxX = zone.maxX() + growMax;
        int nMinZ = zone.minZ() - growMin;
        int nMaxZ = zone.maxZ() + growMax;
        World world = Bukkit.getWorld(zone.world());
        if (world == null) {
            return fail(player, Code.DB_ERROR, Map.of());
        }
        Result check = validatePlacement(world, nMinX, nMinZ, nMaxX, nMaxZ, zone.id());
        if (check != null) {
            sendResult(player, check);
            return check;
        }
        int cost = expandCost();
        boolean adminFree = isZoneAdmin(player);
        boolean paid = false;
        if (!adminFree && cost > 0) {
            AttendanceService attendance = plugin.getAttendanceService();
            long balance = attendance == null ? 0L : attendance.getBalance(id);
            if (attendance == null || !attendance.trySpendCoins(id, cost)) {
                Result r = Result.of(Code.INSUFFICIENT_COINS, Map.of(
                        "cost", String.valueOf(cost), "balance", String.valueOf(balance)));
                sendResult(player, r);
                return r;
            }
            paid = true;
        }
        long now = System.currentTimeMillis();
        Zone.Entrance entrance = zone.entrance();
        boolean entranceCleared = false;
        if (entrance != null) {
            Location loc = new Location(world, entrance.x(), entrance.y(), entrance.z(), entrance.yaw(), entrance.pitch());
            if (!isValidExitLocation(world, nMinX, nMinZ, nMaxX, nMaxZ, loc)) {
                entrance = null;
                entranceCleared = true;
            }
        }
        Zone updated = zone.withBounds(nMinX, nMinZ, nMaxX, nMaxZ, newSize, entrance, now);
        if (!updateBoundsInDb(updated)) {
            if (paid) {
                AttendanceService attendance = plugin.getAttendanceService();
                if (attendance != null) {
                    attendance.addCoins(id, player.getName(), cost, "zone-expand-refund");
                }
            }
            return fail(player, Code.DB_ERROR, Map.of());
        }
        replaceZone(zone, updated);
        String costText = adminFree ? "OP 무료 테스트 (코인 차감 없음)" : (cost == 0 ? "무료" : "-" + cost + " 코인");
        Map<String, String> ph = boundsPh(zone.world(), nMinX, nMinZ, nMaxX, nMaxZ, newSize);
        ph.put("cost", String.valueOf(adminFree ? 0 : cost));
        ph.put("costText", costText);
        plugin.configManager().send(player, "zone-expanded", ph);
        // 1.7.3 — 확장 직후 새 경계를 약 5초간 자동 미리보기
        startBoundaryPreview(player, world, nMinX, nMinZ, nMaxX, nMaxZ);
        if (entranceCleared) {
            plugin.configManager().send(player, "zone-entrance-cleared", Map.of());
        }
        Map<String, String> res = new LinkedHashMap<>(ph);
        res.put("newSize", String.valueOf(newSize));
        res.put("paid", String.valueOf(paid));
        res.put("entranceCleared", String.valueOf(entranceCleared));
        return Result.ok(res);
    }

    public Result setEntrance(Player player) {
        if (player == null) {
            return Result.of(Code.NOT_FOUND);
        }
        UUID id = player.getUniqueId();
        World cur = player.getWorld();
        Zone zone = cur == null ? null : zoneOwnedInWorld(id, cur.getName());
        if (zone == null) {
            return fail(player, Code.NOT_FOUND, Map.of());
        }
        Location loc = player.getLocation();
        World world = loc.getWorld();
        if (world == null || !zone.world().equalsIgnoreCase(world.getName())) {
            return fail(player, Code.ENTRANCE_WRONG_WORLD, Map.of());
        }
        int bx = loc.getBlockX();
        int by = loc.getBlockY();
        int bz = loc.getBlockZ();
        if (zone.contains(zone.world(), bx, bz)) {
            return fail(player, Code.ENTRANCE_INSIDE_OWN_ZONE, Map.of());
        }
        Zone other = zoneAt(world, bx, bz);
        if (other != null) {
            return fail(player, Code.ENTRANCE_INSIDE_OTHER_ZONE, Map.of("owner", other.ownerName()));
        }
        if (!isSafeStanding(world, bx, by, bz)) {
            return fail(player, Code.ENTRANCE_UNSAFE, Map.of());
        }
        Zone.Entrance entrance = new Zone.Entrance(world.getName(), loc.getX(), loc.getY(), loc.getZ(),
                loc.getYaw(), loc.getPitch());
        Zone updated = zone.withEntrance(entrance, System.currentTimeMillis());
        if (!updateEntranceInDb(updated)) {
            return fail(player, Code.DB_ERROR, Map.of());
        }
        replaceZone(zone, updated);
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("world", world.getName());
        ph.put("x", String.valueOf(bx));
        ph.put("y", String.valueOf(by));
        ph.put("z", String.valueOf(bz));
        plugin.configManager().send(player, "zone-entrance-set", ph);
        return Result.ok(ph);
    }

    public Result move(Player player) {
        if (player == null) {
            return Result.of(Code.NOT_FOUND);
        }
        UUID id = player.getUniqueId();
        World cur = player.getWorld();
        Zone zone = cur == null ? null : zoneOwnedInWorld(id, cur.getName());
        if (zone == null) {
            return fail(player, Code.NOT_FOUND, Map.of());
        }
        Selection sel = selections.get(id);
        if (sel == null || !sel.complete()) {
            return fail(player, Code.SELECTION_MISSING, Map.of());
        }
        if (!sel.inWorld(zone.world())) {
            return fail(player, Code.SELECTION_WORLD_MISMATCH, Map.of());
        }
        World world = Bukkit.getWorld(zone.world());
        if (world == null) {
            return fail(player, Code.SELECTION_WORLD_MISMATCH, Map.of());
        }
        int size = zone.unlockedSize();
        int xLen = Math.abs(sel.x2 - sel.x1) + 1;
        int zLen = Math.abs(sel.z2 - sel.z1) + 1;
        if (xLen > size || zLen > size) {
            return fail(player, Code.SELECTION_TOO_LARGE, Map.of(
                    "xLen", String.valueOf(xLen), "zLen", String.valueOf(zLen), "size", String.valueOf(size)));
        }
        int[] b = centeredBounds(sel.x1, sel.x2, sel.z1, sel.z2, size);
        Result check = validatePlacement(world, b[0], b[1], b[2], b[3], zone.id());
        if (check != null) {
            sendResult(player, check);
            return check;
        }
        Zone.Entrance entrance = zone.entrance();
        boolean entranceCleared = false;
        if (entrance != null) {
            Location loc = new Location(world, entrance.x(), entrance.y(), entrance.z(), entrance.yaw(), entrance.pitch());
            if (!isValidExitLocation(world, b[0], b[1], b[2], b[3], loc)) {
                entrance = null;
                entranceCleared = true;
            }
        }
        Zone updated = zone.withBounds(b[0], b[1], b[2], b[3], zone.unlockedSize(), entrance, System.currentTimeMillis());
        if (!updateBoundsInDb(updated)) {
            return fail(player, Code.DB_ERROR, Map.of());
        }
        replaceZone(zone, updated);
        selections.remove(id);
        cancelPreview(id);
        Map<String, String> ph = boundsPh(zone.world(), b[0], b[1], b[2], b[3], size);
        plugin.configManager().send(player, "zone-moved", ph);
        // 1.7.3 — 이전 직후 새 경계를 약 5초간 자동 미리보기
        startBoundaryPreview(player, world, b[0], b[1], b[2], b[3]);
        if (entranceCleared) {
            plugin.configManager().send(player, "zone-entrance-cleared", Map.of());
        }
        Map<String, String> res = new LinkedHashMap<>(ph);
        res.put("entranceCleared", String.valueOf(entranceCleared));
        return Result.ok(res);
    }

    public Result deleteOwned(Player player) {
        if (player == null) {
            return Result.of(Code.NOT_FOUND);
        }
        World cur = player.getWorld();
        Zone zone = cur == null ? null : zoneOwnedInWorld(player.getUniqueId(), cur.getName());
        if (zone == null) {
            return fail(player, Code.NOT_FOUND, Map.of());
        }
        String worldName = zone.world();
        String sizeText = zone.sizeText();
        if (!deleteZone(zone.id())) {
            return fail(player, Code.DB_ERROR, Map.of());
        }
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("world", worldName);
        ph.put("size", sizeText);
        plugin.configManager().send(player, "zone-deleted", ph);
        return Result.ok(ph);
    }

    /** 구역 삭제(소유자 삭제·OP 강제 삭제 공용). 멤버·방문 기록·방문권·구역 행을 지우고 인덱스를 갱신합니다. */
    public boolean deleteZone(int zoneId) {
        Zone zone = zones.get(zoneId);
        if (zone == null) {
            return false;
        }
        try {
            plugin.getDatabaseManager().transaction(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM roycore_zone_members WHERE zone_id = ?")) {
                    ps.setInt(1, zoneId);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM roycore_zone_visits WHERE zone_id = ?")) {
                    ps.setInt(1, zoneId);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM roycore_zone_tickets WHERE zone_id = ?")) {
                    ps.setInt(1, zoneId);
                    ps.executeUpdate();
                }
                // 1.7.4: 방명록·부재 중 방문 기록도 함께 삭제
                ZoneGuestbookService guestbook = plugin.getZoneGuestbook();
                if (guestbook != null) {
                    guestbook.deleteAllForZone(conn, zoneId);
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM roycore_zones WHERE id = ?")) {
                    ps.setInt(1, zoneId);
                    ps.executeUpdate();
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 구역 삭제 저장 실패: id=" + zoneId, ex);
            return false;
        }
        indexRemove(zone);
        zones.remove(zoneId);
        members.remove(zoneId);
        visits.remove(zoneId);
        visitNoticeSent.keySet().removeIf(key -> key.startsWith(zoneId + ":"));
        return true;
    }

    private boolean updateBoundsInDb(Zone zone) {
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE roycore_zones SET min_x = ?, min_z = ?, max_x = ?, max_z = ?, unlocked_size = ?, "
                                + "entrance_world = ?, entrance_x = ?, entrance_y = ?, entrance_z = ?, entrance_yaw = ?, "
                                + "entrance_pitch = ?, updated_at = ? WHERE id = ?")) {
                    ps.setInt(1, zone.minX());
                    ps.setInt(2, zone.minZ());
                    ps.setInt(3, zone.maxX());
                    ps.setInt(4, zone.maxZ());
                    ps.setInt(5, zone.unlockedSize());
                    bindEntrance(ps, 6, zone.entrance());
                    ps.setLong(12, zone.updatedAt());
                    ps.setInt(13, zone.id());
                    ps.executeUpdate();
                }
            });
            return true;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 구역 경계 저장 실패: id=" + zone.id(), ex);
            return false;
        }
    }

    private boolean updateEntranceInDb(Zone zone) {
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE roycore_zones SET entrance_world = ?, entrance_x = ?, entrance_y = ?, entrance_z = ?, "
                                + "entrance_yaw = ?, entrance_pitch = ?, updated_at = ? WHERE id = ?")) {
                    bindEntrance(ps, 1, zone.entrance());
                    ps.setLong(7, zone.updatedAt());
                    ps.setInt(8, zone.id());
                    ps.executeUpdate();
                }
            });
            return true;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 구역 입구 저장 실패: id=" + zone.id(), ex);
            return false;
        }
    }

    private static void bindEntrance(PreparedStatement ps, int start, Zone.Entrance entrance) throws SQLException {
        if (entrance == null) {
            for (int i = 0; i < 6; i++) {
                ps.setObject(start + i, null);
            }
            return;
        }
        ps.setString(start, entrance.world());
        ps.setDouble(start + 1, entrance.x());
        ps.setDouble(start + 2, entrance.y());
        ps.setDouble(start + 3, entrance.z());
        ps.setFloat(start + 4, entrance.yaw());
        ps.setFloat(start + 5, entrance.pitch());
    }

    // ------------------------------------------------------------------
    // 멤버 · 권한
    // ------------------------------------------------------------------

    public Member member(int zoneId, UUID playerId) {
        Map<UUID, Member> map = members.get(zoneId);
        return map == null || playerId == null ? null : map.get(playerId);
    }

    public Map<UUID, Member> membersOf(int zoneId) {
        Map<UUID, Member> map = members.get(zoneId);
        return map == null ? Map.of() : new LinkedHashMap<>(map);
    }

    public Result addMember(Player owner, int zoneId, UUID targetUuid, String targetName) {
        Zone zone = zones.get(zoneId);
        if (zone == null) {
            return fail(owner, Code.NOT_FOUND, Map.of());
        }
        if (owner == null || !zone.isOwner(owner.getUniqueId())) {
            return fail(owner, Code.NOT_OWNER, Map.of());
        }
        if (targetUuid == null || targetUuid.equals(zone.ownerUuid())) {
            return fail(owner, Code.INVALID_TARGET, Map.of());
        }
        String name = targetName == null || targetName.isBlank() ? targetUuid.toString().substring(0, 8) : targetName;
        Member existing = member(zoneId, targetUuid);
        Member member = existing != null ? existing : new Member(targetUuid, name, false, false);
        if (!upsertMember(zoneId, member)) {
            return fail(owner, Code.DB_ERROR, Map.of());
        }
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("player", member.playerName());
        ph.put("added", String.valueOf(existing == null));
        if (existing == null) {
            plugin.configManager().send(owner, "zone-member-added", ph);
        }
        return Result.ok(ph);
    }

    public Result toggleMemberDoor(Player owner, int zoneId, UUID memberUuid) {
        Member member = member(zoneId, memberUuid);
        Zone zone = zones.get(zoneId);
        if (zone == null) {
            return fail(owner, Code.NOT_FOUND, Map.of());
        }
        if (owner == null || !zone.isOwner(owner.getUniqueId())) {
            return fail(owner, Code.NOT_OWNER, Map.of());
        }
        if (member == null) {
            return fail(owner, Code.INVALID_TARGET, Map.of());
        }
        Member updated = new Member(member.playerUuid(), member.playerName(), !member.canOpenDoors(), member.canOpenChests());
        if (!upsertMember(zoneId, updated)) {
            return fail(owner, Code.DB_ERROR, Map.of());
        }
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("player", updated.playerName());
        ph.put("state", updated.canOpenDoors() ? "ON" : "OFF");
        plugin.configManager().send(owner, "zone-member-door-toggled", ph);
        return Result.ok(ph);
    }

    public Result toggleMemberChest(Player owner, int zoneId, UUID memberUuid) {
        Member member = member(zoneId, memberUuid);
        Zone zone = zones.get(zoneId);
        if (zone == null) {
            return fail(owner, Code.NOT_FOUND, Map.of());
        }
        if (owner == null || !zone.isOwner(owner.getUniqueId())) {
            return fail(owner, Code.NOT_OWNER, Map.of());
        }
        if (member == null) {
            return fail(owner, Code.INVALID_TARGET, Map.of());
        }
        Member updated = new Member(member.playerUuid(), member.playerName(), member.canOpenDoors(), !member.canOpenChests());
        if (!upsertMember(zoneId, updated)) {
            return fail(owner, Code.DB_ERROR, Map.of());
        }
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("player", updated.playerName());
        ph.put("state", updated.canOpenChests() ? "ON" : "OFF");
        plugin.configManager().send(owner, "zone-member-chest-toggled", ph);
        return Result.ok(ph);
    }

    public Result removeMember(Player owner, int zoneId, UUID memberUuid) {
        Zone zone = zones.get(zoneId);
        if (zone == null) {
            return fail(owner, Code.NOT_FOUND, Map.of());
        }
        if (owner == null || !zone.isOwner(owner.getUniqueId())) {
            return fail(owner, Code.NOT_OWNER, Map.of());
        }
        Member member = member(zoneId, memberUuid);
        if (member == null) {
            return fail(owner, Code.INVALID_TARGET, Map.of());
        }
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM roycore_zone_members WHERE zone_id = ? AND player_uuid = ?")) {
                    ps.setInt(1, zoneId);
                    ps.setString(2, memberUuid.toString());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 구역 멤버 제거 실패", ex);
            return fail(owner, Code.DB_ERROR, Map.of());
        }
        Map<UUID, Member> map = members.get(zoneId);
        if (map != null) {
            map.remove(memberUuid);
            if (map.isEmpty()) {
                members.remove(zoneId, map);
            }
        }
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("player", member.playerName());
        plugin.configManager().send(owner, "zone-member-removed", ph);
        return Result.ok(ph);
    }

    private boolean upsertMember(int zoneId, Member member) {
        try {
            long now = System.currentTimeMillis();
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_zone_members(zone_id, player_uuid, player_name, can_open_doors, can_open_chests, updated_at) "
                                + "VALUES(?, ?, ?, ?, ?, ?) ON CONFLICT(zone_id, player_uuid) DO UPDATE SET "
                                + "player_name = excluded.player_name, can_open_doors = excluded.can_open_doors, "
                                + "can_open_chests = excluded.can_open_chests, updated_at = excluded.updated_at")) {
                    ps.setInt(1, zoneId);
                    ps.setString(2, member.playerUuid().toString());
                    ps.setString(3, member.playerName());
                    ps.setInt(4, member.canOpenDoors() ? 1 : 0);
                    ps.setInt(5, member.canOpenChests() ? 1 : 0);
                    ps.setLong(6, now);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 구역 멤버 저장 실패", ex);
            return false;
        }
        members.computeIfAbsent(zoneId, k -> new ConcurrentHashMap<>()).put(member.playerUuid(), member);
        return true;
    }

    // ------------------------------------------------------------------
    // 방문권 발행 · 사용 · 만료
    // ------------------------------------------------------------------

    private static long dayStartMillis(long now) {
        ZonedDateTime z = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), AttendanceService.KST);
        return z.toLocalDate().atStartOfDay(AttendanceService.KST).toInstant().toEpochMilli();
    }

    public int ticketIssuedToday(UUID issuerUuid, long now) {
        if (issuerUuid == null) {
            return 0;
        }
        long start = dayStartMillis(now);
        long end = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(start), AttendanceService.KST)
                .plusDays(1).toInstant().toEpochMilli();
        try {
            return plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) AS c FROM roycore_zone_tickets WHERE issuer_uuid = ? AND issued_at >= ? AND issued_at < ?")) {
                    ps.setString(1, issuerUuid.toString());
                    ps.setLong(2, start);
                    ps.setLong(3, end);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getInt("c") : 0;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "방문권 발행 수 조회 실패", ex);
            return 0;
        }
    }

    /** 주인 GUI·명령어에서 무료 발행. target이 null이면 주인 인벤토리로 발행(직접 전달용). */
    public Result issueTicket(Player owner, Zone zone, Player target) {
        if (owner == null || zone == null) {
            return Result.of(Code.NOT_FOUND);
        }
        if (!zone.isOwner(owner.getUniqueId())) {
            return fail(owner, Code.NOT_OWNER, Map.of());
        }
        long now = System.currentTimeMillis();
        int limit = ticketDailyLimit();
        int issuedBefore = ticketIssuedToday(owner.getUniqueId(), now);
        if (issuedBefore >= limit) {
            return fail(owner, Code.TICKET_DAILY_LIMIT, Map.of(
                    "limit", String.valueOf(limit), "issued", String.valueOf(issuedBefore)));
        }
        Player receiver = target != null ? target : owner;
        String uid = UUID.randomUUID().toString();
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_zone_tickets(ticket_uid, zone_id, issuer_uuid, issued_at, issued_to) VALUES(?, ?, ?, ?, ?)")) {
                    ps.setString(1, uid);
                    ps.setInt(2, zone.id());
                    ps.setString(3, owner.getUniqueId().toString());
                    ps.setLong(4, now);
                    ps.setString(5, receiver.getUniqueId().toString());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "방문권 발행 저장 실패", ex);
            return fail(owner, Code.DB_ERROR, Map.of());
        }
        giveItem(receiver, createTicketItem(zone, uid));
        int issued = ticketIssuedToday(owner.getUniqueId(), now);
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("target", receiver.getName());
        ph.put("owner", zone.ownerName());
        ph.put("issued", String.valueOf(issued));
        ph.put("limit", String.valueOf(limit));
        ph.put("remaining", String.valueOf(Math.max(0, limit - issued)));
        ph.put("minutes", String.valueOf(ticketDurationMinutes()));
        ph.put("uid", uid.substring(0, 8));
        plugin.configManager().send(owner, "zone-ticket-issued", ph);
        if (receiver != owner && !receiver.getUniqueId().equals(owner.getUniqueId())) {
            plugin.configManager().send(receiver, "zone-ticket-received", ph);
        }
        // 1.8.1: 칭호 'first_ticket (🎫 열린 대문)' — 방문권 발행 1회
        if (plugin.getTitleService() != null) {
            plugin.getTitleService().onTicket(owner);
        }
        return Result.ok(ph);
    }

    /** 방문권 아이템 사용: 1장 소모 + 구역 1시간 문 열기 권한(DB·캐시). 다른 구역·중복 사용 불가. */
    public Result redeemTicket(Player player, ItemStack item) {
        if (player == null || !isTicket(item)) {
            return Result.of(Code.TICKET_INVALID);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return Result.of(Code.TICKET_INVALID);
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String uid = pdc.get(plugin.getKeys().zoneTicketUid(), PersistentDataType.STRING);
        String zoneIdRaw = pdc.get(plugin.getKeys().zoneTicketZone(), PersistentDataType.STRING);
        String issuerRaw = pdc.get(plugin.getKeys().zoneTicketIssuer(), PersistentDataType.STRING);
        if (uid == null || uid.isBlank() || zoneIdRaw == null || issuerRaw == null) {
            return rejectedTicket(player, Code.TICKET_INVALID);
        }
        int zoneId;
        try {
            zoneId = Integer.parseInt(zoneIdRaw.trim());
        } catch (NumberFormatException ex) {
            return rejectedTicket(player, Code.TICKET_INVALID);
        }
        Zone zone = zones.get(zoneId);
        if (zone == null) {
            return rejectedTicket(player, Code.TICKET_ZONE_GONE);
        }
        if (!zone.ownerUuid().toString().equals(issuerRaw)) {
            return rejectedTicket(player, Code.TICKET_INVALID);
        }
        if (zone.isOwner(player.getUniqueId())) {
            return rejectedTicket(player, Code.TICKET_OWN_ZONE);
        }
        final String fuid = uid;
        final String fissuer = issuerRaw;
        final int fzoneId = zoneId;
        final long now = System.currentTimeMillis();
        int outcome;
        try {
            outcome = plugin.getDatabaseManager().transaction(conn -> {
                boolean exists = false;
                boolean redeemed = false;
                int dbZone = -1;
                String dbIssuer = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT zone_id, issuer_uuid, redeemed_at FROM roycore_zone_tickets WHERE ticket_uid = ?")) {
                    ps.setString(1, fuid);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            exists = true;
                            dbZone = rs.getInt("zone_id");
                            dbIssuer = rs.getString("issuer_uuid");
                            redeemed = rs.getObject("redeemed_at") != null;
                        }
                    }
                }
                if (!exists || dbZone != fzoneId || !fissuer.equals(dbIssuer)) {
                    return 1;
                }
                if (redeemed) {
                    return 2;
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE roycore_zone_tickets SET redeemed_at = ?, redeemed_by = ? WHERE ticket_uid = ? AND redeemed_at IS NULL")) {
                    ps.setLong(1, now);
                    ps.setString(2, player.getUniqueId().toString());
                    ps.setString(3, fuid);
                    return ps.executeUpdate() > 0 ? 0 : 2;
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "방문권 사용 처리 실패", ex);
            return rejectedTicket(player, Code.DB_ERROR);
        }
        if (outcome == 1) {
            return rejectedTicket(player, Code.TICKET_INVALID);
        }
        if (outcome == 2) {
            return rejectedTicket(player, Code.TICKET_ALREADY_USED);
        }
        int minutes = ticketDurationMinutes();
        long expires = now + minutes * 60_000L;
        grantVisit(zoneId, player.getUniqueId(), expires, uid);
        consumeHeldTicket(player, item);
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("owner", zone.ownerName());
        ph.put("minutes", String.valueOf(minutes));
        ph.put("expiresAt", String.valueOf(expires));
        plugin.configManager().send(player, "zone-ticket-used", ph);
        // 1.8.1: 칭호 'first_ticket (🎫 열린 대문)' — 방문권 사용 1회
        if (plugin.getTitleService() != null) {
            plugin.getTitleService().onTicket(player);
        }
        Player onlineOwner = findOnlinePlayer(zone.ownerUuid());
        if (onlineOwner != null) {
            Map<String, String> ownerPh = new LinkedHashMap<>();
            ownerPh.put("player", player.getName());
            ownerPh.put("minutes", String.valueOf(minutes));
            plugin.configManager().send(onlineOwner, "zone-ticket-notify-owner", ownerPh);
        }
        return Result.ok(ph);
    }

    private Result rejectedTicket(Player player, Code code) {
        Result r = Result.of(code);
        sendResult(player, r);
        return r;
    }

    private void consumeHeldTicket(Player player, ItemStack item) {
        try {
            if (player.getGameMode() == org.bukkit.GameMode.CREATIVE) {
                return; // 크리에이티브는 아이템을 소모하지 않음 (DB 1회용 기록으로 중복 사용은 막힘)
            }
            int amount = item.getAmount();
            if (amount <= 1) {
                player.getInventory().setItemInMainHand(null);
            } else {
                item.setAmount(amount - 1);
                player.getInventory().setItemInMainHand(item);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "방문권 아이템 소모 처리 실패", ex);
        }
    }

    public boolean visitActive(int zoneId, UUID playerId, long now) {
        if (playerId == null) {
            return false;
        }
        Map<UUID, Long> map = visits.get(zoneId);
        if (map == null) {
            return false;
        }
        Long expires = map.get(playerId);
        return expires != null && expires > now;
    }

    public Long visitExpiresAt(int zoneId, UUID playerId) {
        Map<UUID, Long> map = visits.get(zoneId);
        return map == null || playerId == null ? null : map.get(playerId);
    }

    public Map<UUID, Long> visitsOf(int zoneId) {
        Map<UUID, Long> map = visits.get(zoneId);
        return map == null ? Map.of() : new LinkedHashMap<>(map);
    }

    public boolean grantVisit(int zoneId, UUID playerId, long expiresAt, String ticketUid) {
        if (playerId == null) {
            return false;
        }
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_zone_visits(zone_id, player_uuid, expires_at, ticket_uid) VALUES(?, ?, ?, ?) "
                                + "ON CONFLICT(zone_id, player_uuid) DO UPDATE SET "
                                + "expires_at = MAX(expires_at, excluded.expires_at), ticket_uid = excluded.ticket_uid")) {
                    ps.setInt(1, zoneId);
                    ps.setString(2, playerId.toString());
                    ps.setLong(3, expiresAt);
                    ps.setString(4, ticketUid);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "구역 방문 권한 저장 실패", ex);
            return false;
        }
        visits.computeIfAbsent(zoneId, k -> new ConcurrentHashMap<>())
                .merge(playerId, expiresAt, Math::max);
        return true;
    }

    public boolean revokeVisit(int zoneId, UUID playerId) {
        if (playerId == null) {
            return false;
        }
        boolean had;
        Map<UUID, Long> map = visits.get(zoneId);
        if (map == null) {
            had = false;
        } else {
            had = map.remove(playerId) != null;
            if (map.isEmpty()) {
                visits.remove(zoneId, map);
            }
        }
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM roycore_zone_visits WHERE zone_id = ? AND player_uuid = ?")) {
                    ps.setInt(1, zoneId);
                    ps.setString(2, playerId.toString());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "구역 방문 권한 삭제 실패", ex);
            return false;
        }
        return had;
    }

    /** 캐시에 만료 시각이 지난 항목이 있을 때만 DB·캐시에서 제거. 제거했으면 true. */
    public boolean removeVisitIfExpired(int zoneId, UUID playerId, long now) {
        if (playerId == null) {
            return false;
        }
        Map<UUID, Long> map = visits.get(zoneId);
        if (map == null) {
            return false;
        }
        Long expires = map.get(playerId);
        if (expires == null || expires > now) {
            return false;
        }
        map.remove(playerId);
        if (map.isEmpty()) {
            visits.remove(zoneId, map);
        }
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM roycore_zone_visits WHERE zone_id = ? AND player_uuid = ? AND expires_at <= ?")) {
                    ps.setInt(1, zoneId);
                    ps.setString(2, playerId.toString());
                    ps.setLong(3, now);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "만료된 구역 방문 권한 삭제 실패", ex);
        }
        return true;
    }

    /**
     * 만료된 방문권을 회수합니다. 온라인 플레이어가 실제로 그 구역 안(같은 월드)에 서 있을 때만 입구로 텔포하고,
     * 이미 구역 밖이거나 다른 월드면 권한만 조용히 회수합니다.
     */
    public boolean handleVisitExpiry(Player player, int zoneId, long now) {
        if (player == null) {
            return false;
        }
        boolean removed = removeVisitIfExpired(zoneId, player.getUniqueId(), now);
        Zone zone = zones.get(zoneId);
        if (zone == null) {
            return false;
        }
        Location loc = player.getLocation();
        if (loc == null || loc.getWorld() == null) {
            return false;
        }
        boolean inside = zone.contains(zone.world(), loc.getBlockX(), loc.getBlockZ())
                && loc.getWorld().getName().equalsIgnoreCase(zone.world());
        if (inside && !canEnter(zone, player)) {
            forceExit(player, zone, removed ? "zone-visit-expired" : "zone-entry-denied");
            return true;
        }
        return false;
    }

    /** 스케줄러 본체: 만료된 모든 방문 권한을 처리합니다. 반환값은 처리 수. */
    public int processExpiredVisits(long now) {
        int processed = 0;
        for (Integer zoneId : new ArrayList<>(visits.keySet())) {
            Map<UUID, Long> map = visits.get(zoneId);
            if (map == null) {
                continue;
            }
            for (Map.Entry<UUID, Long> entry : new ArrayList<>(map.entrySet())) {
                if (entry.getValue() > now) {
                    continue;
                }
                UUID uuid = entry.getKey();
                Player online = findOnlinePlayer(uuid);
                if (online != null && online.isOnline()) {
                    if (handleVisitExpiry(online, zoneId, now)) {
                        processed++;
                    }
                } else if (removeVisitIfExpired(zoneId, uuid, now)) {
                    processed++;
                }
            }
        }
        return processed;
    }

    private void processExpiredVisitsSafely() {
        try {
            processExpiredVisits(System.currentTimeMillis());
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "방문권 만료 점검 중 오류", ex);
        }
    }

    private Player findOnlinePlayer(UUID uuid) {
        return onlinePlayer(uuid);
    }

    // ------------------------------------------------------------------
    // 접근 권한 · 상호작용 분류
    // ------------------------------------------------------------------

    /** OP 예외: OP(isOp) 또는 roycore.admin 권한자는 모든 구역 제한에서 예외입니다. */
    public boolean isZoneAdmin(Player player) {
        if (player == null) {
            return false;
        }
        try {
            return player.isOp() || player.hasPermission("roycore.admin");
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 구역 안에 들어갈 수 있는지: 소유자·OP·멤버(권한 무관)·활성 방문권 보유자. */
    public boolean canEnter(Zone zone, Player player) {
        if (zone == null || player == null) {
            return true;
        }
        UUID id = player.getUniqueId();
        if (zone.isOwner(id) || isZoneAdmin(player)) {
            return true;
        }
        if (member(zone.id(), id) != null) {
            return true;
        }
        return visitActive(zone.id(), id, System.currentTimeMillis());
    }

    public InteractKind classify(Material type) {
        if (type == null) {
            return InteractKind.OTHER;
        }
        if (Tag.DOORS.isTagged(type) || Tag.FENCE_GATES.isTagged(type)) {
            return InteractKind.DOOR;
        }
        if (Tag.TRAPDOORS.isTagged(type)) {
            return trapdoorAllowed() ? InteractKind.DOOR : InteractKind.OTHER;
        }
        if (Tag.SHULKER_BOXES.isTagged(type) || Tag.ANVIL.isTagged(type) || CONTAINER_BLOCKS.contains(type)) {
            return InteractKind.CONTAINER;
        }
        return InteractKind.OTHER;
    }

    /** 블록 상호작용 허용 여부. 문 계열은 문 열기 권한(또는 방문권), 상자·설비는 상자 열기 권한만. 그 외는 소유자·OP만. */
    public boolean canInteract(Zone zone, Player player, Block block) {
        if (zone == null || player == null || block == null) {
            return true;
        }
        UUID id = player.getUniqueId();
        if (zone.isOwner(id) || isZoneAdmin(player)) {
            return true;
        }
        InteractKind kind = classify(block.getType());
        Member member = member(zone.id(), id);
        if (kind == InteractKind.DOOR) {
            if (member != null && member.canOpenDoors()) {
                return true;
            }
            return visitActive(zone.id(), id, System.currentTimeMillis());
        }
        if (kind == InteractKind.CONTAINER) {
            return member != null && member.canOpenChests();
        }
        return false;
    }

    /** 엔티티 상호작용 허용 여부 (액자·갑옷 거치대·상자 카트 등). 상자 권한 멤버는 저장 수레만 허용. */
    public boolean canInteractEntity(Zone zone, Player player, Entity entity) {
        if (zone == null || player == null) {
            return true;
        }
        UUID id = player.getUniqueId();
        if (zone.isOwner(id) || isZoneAdmin(player)) {
            return true;
        }
        Member member = member(zone.id(), id);
        if (member != null && member.canOpenChests() && entity != null) {
            return entity instanceof StorageMinecart || entity instanceof ChestBoat;
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 강제 텔포 · 입구/안전지대 폴백
    // ------------------------------------------------------------------

    /** 경계 진입이 거부된 순간 처리. force=false면 1초 쿨타임 동안 텔포를 건너뛰고(메시지 2초 쿨타임 별도). */
    public void handleBoundaryDenied(Player player, Zone zone, boolean force) {
        if (player == null || zone == null) {
            return;
        }
        long now = System.currentTimeMillis();
        UUID id = player.getUniqueId();
        long cooldown = teleportCooldownMillis();
        Long last = lastTeleportAt.get(id);
        boolean cooledDown = last == null || now - last >= cooldown;
        Map<String, String> ph = Map.of("owner", zone.ownerName());
        if (!force && !cooledDown) {
            sendThrottled(player, "zone-entry-denied", ph, now);
            return;
        }
        lastTeleportAt.put(id, now);
        Location dest = resolveExitLocation(zone, player);
        if (dest != null) {
            teleportGuarded(player, dest);
        }
        sendThrottled(player, "zone-entry-denied", ph, now);
    }

    /** 쿨타임과 무관하게 구역 밖(입구 → 안전지대 → 월드 스폰)으로 내보냅니다. */
    public boolean forceExit(Player player, Zone zone, String messageKey) {
        if (player == null || zone == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        lastTeleportAt.put(player.getUniqueId(), now);
        Location dest = resolveExitLocation(zone, player);
        boolean ok = dest != null && teleportGuarded(player, dest);
        sendThrottled(player, messageKey, Map.of("owner", zone.ownerName()), now);
        return ok;
    }

    /** 입구 → (유효하지 않으면) 구역 바로 밖 안전지대 → 월드 스폰 순서로 탈출 위치를 정합니다. */
    public Location resolveExitLocation(Zone zone, Player player) {
        World world = Bukkit.getWorld(zone.world());
        if (world == null) {
            return null;
        }
        Zone.Entrance entrance = zone.entrance();
        if (entrance != null && entrance.world() != null && entrance.world().equalsIgnoreCase(zone.world())) {
            Location loc = new Location(world, entrance.x(), entrance.y(), entrance.z(), entrance.yaw(), entrance.pitch());
            if (isValidExitLocation(world, zone.minX(), zone.minZ(), zone.maxX(), zone.maxZ(), loc)) {
                return loc;
            }
        }
        Location safe = findSafeSpotOutside(zone);
        if (safe != null) {
            return safe;
        }
        return world.getSpawnLocation().clone();
    }

    /** 입구/탈출지 검증: 같은 월드 + 구역 바깥 + 다른 구역 바깥 + 안전지대(발밑 고체·머리 2칸 여유). */
    public boolean isValidExitLocation(World world, int minX, int minZ, int maxX, int maxZ, Location loc) {
        if (world == null || loc == null) {
            return false;
        }
        if (loc.getWorld() == null || !loc.getWorld().getName().equalsIgnoreCase(world.getName())) {
            return false;
        }
        if (!Double.isFinite(loc.getX()) || !Double.isFinite(loc.getY()) || !Double.isFinite(loc.getZ())) {
            return false;
        }
        int bx = loc.getBlockX();
        int bz = loc.getBlockZ();
        if (bx >= minX && bx <= maxX && bz >= minZ && bz <= maxZ) {
            return false; // 구역 안
        }
        Zone other = zoneAt(world, bx, bz);
        if (other != null) {
            return false; // 다른 구역 안
        }
        return isSafeStanding(world, bx, loc.getBlockY(), bz);
    }

    /** 구역 바로 바깥(1~4칸 바깥 둘레)에서 가장 먼저 찾은 안전지대. 없으면 null. */
    public Location findSafeSpotOutside(Zone zone) {
        World world = Bukkit.getWorld(zone.world());
        if (world == null) {
            return null;
        }
        for (int ring = 1; ring <= 4; ring++) {
            int zNorth = zone.minZ() - ring;
            for (int x = zone.minX() - ring; x <= zone.maxX() + ring; x++) {
                Location loc = safeSpotColumn(world, x, zNorth);
                if (loc != null) {
                    return loc;
                }
            }
            int zSouth = zone.maxZ() + ring;
            for (int x = zone.minX() - ring; x <= zone.maxX() + ring; x++) {
                Location loc = safeSpotColumn(world, x, zSouth);
                if (loc != null) {
                    return loc;
                }
            }
            int xWest = zone.minX() - ring;
            for (int z = zone.minZ() - ring; z <= zone.maxZ() + ring; z++) {
                Location loc = safeSpotColumn(world, xWest, z);
                if (loc != null) {
                    return loc;
                }
            }
            int xEast = zone.maxX() + ring;
            for (int z = zone.minZ() - ring; z <= zone.maxZ() + ring; z++) {
                Location loc = safeSpotColumn(world, xEast, z);
                if (loc != null) {
                    return loc;
                }
            }
        }
        return null;
    }

    private Location safeSpotColumn(World world, int x, int z) {
        try {
            if (zoneAt(world, x, z) != null) {
                return null;
            }
            int top = world.getHighestBlockYAt(x, z);
            int y = top + 1;
            if (isSafeStanding(world, x, y, z)) {
                return new Location(world, x + 0.5, y, z + 0.5);
            }
        } catch (RuntimeException ignored) {
            // 청크 로드 실패 등은 건너뜁니다.
        }
        return null;
    }

    public boolean teleportGuarded(Player player, Location destination) {
        if (player == null || destination == null) {
            return false;
        }
        UUID id = player.getUniqueId();
        teleportGuards.add(id);
        try {
            return player.teleport(destination);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "구역 텔레포트 실패: " + player.getName(), ex);
            return false;
        } finally {
            teleportGuards.remove(id);
        }
    }

    public boolean isTeleportGuarded(UUID playerId) {
        return playerId != null && teleportGuards.contains(playerId);
    }

    public long lastTeleportAt(UUID playerId) {
        Long v = playerId == null ? null : lastTeleportAt.get(playerId);
        return v == null ? -1L : v;
    }

    /** 동일 안내 메시지 2초 쿨타임. 실제로 보냈으면 true. */
    public boolean sendThrottled(Player player, String messageKey, Map<String, String> placeholders, long now) {
        if (player == null) {
            return false;
        }
        long cooldown = messageCooldownMillis();
        if (cooldown > 0) {
            String key = player.getUniqueId() + "|" + messageKey;
            Long last = messageThrottle.get(key);
            if (last != null && now - last < cooldown) {
                return false;
            }
            messageThrottle.put(key, now);
        }
        plugin.configManager().send(player, messageKey, placeholders == null ? Map.of() : placeholders);
        return true;
    }

    // ------------------------------------------------------------------
    // 1.7.4 방문권 입장 알림 (온라인 주인 채팅 / 오프라인은 DB 기록 → 다음 접속 요약)
    // ------------------------------------------------------------------

    /**
     * 방문권으로 구역에 입장한 외부인을 감지해 주인에게 알리거나 DB에 기록합니다.
     *
     * <ul>
     *   <li>대상: 소유자·OP·멤버가 아니고 활성 방문권을 가진 플레이어.</li>
     *   <li>진입 판정: 이전 위치({@code from})가 같은 구역 밖(또는 {@code null})에서 구역 안으로 들어온 순간만.</li>
     *   <li>중복 방지: 같은 방문권 기간({@code expiresAt})에는 1회만 알립니다.</li>
     * </ul>
     */
    public void handleVisitEntry(Player visitor, Zone zone, Location from) {
        if (visitor == null || zone == null) {
            return;
        }
        UUID id = visitor.getUniqueId();
        if (id == null || zone.isOwner(id) || isZoneAdmin(visitor) || member(zone.id(), id) != null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!visitActive(zone.id(), id, now)) {
            return;
        }
        if (from != null && from.getWorld() != null) {
            boolean fromSameZone = from.getWorld().getName().equalsIgnoreCase(zone.world())
                    && zone.contains(zone.world(), from.getBlockX(), from.getBlockZ());
            if (fromSameZone) {
                return; // 이미 구역 안 → 입장 전환이 아님
            }
        }
        Long expires = visitExpiresAt(zone.id(), id);
        if (expires == null) {
            return;
        }
        String key = zone.id() + ":" + id;
        Long sent = visitNoticeSent.get(key);
        if (sent != null && sent.equals(expires)) {
            return;
        }
        visitNoticeSent.put(key, expires);
        ZoneGuestbookService guestbook = plugin.getZoneGuestbook();
        if (guestbook != null) {
            guestbook.notifyVisitEntry(visitor, zone);
        }
    }

    /** 같은 방문권으로 이미 입장 알림을 보냈는지 (자동 검증용). */
    public boolean visitNoticeSent(int zoneId, UUID visitorUuid) {
        return visitorUuid != null && visitNoticeSent.containsKey(zoneId + ":" + visitorUuid);
    }

    // ------------------------------------------------------------------
    // 접속 · 퇴장 처리
    // ------------------------------------------------------------------

    /**
     * 접속(PlayerJoinEvent) 시: 부재 중 방문 기록이 있으면 1회 요약 알림을 보내고, 만료된 방문 권한을 회수하며,
     * 접속 위치가 권한 없는 구역 안(같은 월드)일 때만 입구로 텔포합니다.
     */
    public void handleJoin(Player player) {
        if (player == null) {
            return;
        }
        // 1.7.4: 주인 접속 → 오프라인 동안의 방문 기록 요약 알림 (1회)
        ZoneGuestbookService guestbook = plugin.getZoneGuestbook();
        if (guestbook != null) {
            guestbook.handleOwnerJoin(player);
        }
        UUID id = player.getUniqueId();
        lastTeleportAt.remove(id);
        long now = System.currentTimeMillis();
        Set<Integer> expiredZones = new HashSet<>();
        for (Integer zoneId : new ArrayList<>(visits.keySet())) {
            Map<UUID, Long> map = visits.get(zoneId);
            if (map == null) {
                continue;
            }
            Long expires = map.get(id);
            if (expires != null && expires <= now && removeVisitIfExpired(zoneId, id, now)) {
                expiredZones.add(zoneId);
            }
        }
        Location loc = player.getLocation();
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        Zone zone = zoneAt(loc.getWorld(), loc.getBlockX(), loc.getBlockZ());
        if (zone == null) {
            return;
        }
        if (canEnter(zone, player)) {
            // 방문권으로 구역 안에서 재접속한 경우도 입장으로 안내합니다(같은 방문권 기간이면 1회).
            handleVisitEntry(player, zone, null);
            return;
        }
        forceExit(player, zone, expiredZones.contains(zone.id()) ? "zone-visit-expired" : "zone-entry-denied");
    }

    /** 퇴장 시 플레이어 관련 캐시 정리(미리보기·쿨타임 흔적). 선택 꼭짓점은 유지. */
    public void handleQuit(Player player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueId();
        cancelPreview(id);
        lastTeleportAt.remove(id);
        String prefix = id + "|";
        messageThrottle.keySet().removeIf(key -> key.startsWith(prefix));
    }

    // ------------------------------------------------------------------
    // 방문자 강제 퇴장
    // ------------------------------------------------------------------

    public Result kickVisitor(Player owner, Zone zone, Player target) {
        if (zone == null) {
            return fail(owner, Code.NOT_FOUND, Map.of());
        }
        if (owner == null || !zone.isOwner(owner.getUniqueId())) {
            return fail(owner, Code.NOT_OWNER, Map.of());
        }
        if (target == null) {
            return fail(owner, Code.PLAYER_NOT_FOUND, Map.of("player", "?"));
        }
        if (zone.isOwner(target.getUniqueId())) {
            return fail(owner, Code.INVALID_TARGET, Map.of());
        }
        revokeVisit(zone.id(), target.getUniqueId());
        Location loc = target.getLocation();
        boolean inside = loc != null && loc.getWorld() != null
                && loc.getWorld().getName().equalsIgnoreCase(zone.world())
                && zone.contains(zone.world(), loc.getBlockX(), loc.getBlockZ());
        if (inside) {
            forceExit(target, zone, "zone-kicked-target");
        }
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("player", target.getName());
        ph.put("inside", String.valueOf(inside));
        plugin.configManager().send(owner, "zone-kick-success", ph);
        return Result.ok(ph);
    }

    // ------------------------------------------------------------------
    // 수동 및 결과 전송 도우미
    // ------------------------------------------------------------------

    public void sendResult(CommandSender sender, Result result) {
        if (sender == null || result == null || result.code() == Code.SUCCESS) {
            return;
        }
        String key = messageKey(result.code());
        if (key != null) {
            plugin.configManager().send(sender, key, result.placeholders());
        }
    }

    private Result fail(Player player, Code code, Map<String, String> placeholders) {
        Result r = Result.of(code, placeholders);
        sendResult(player, r);
        return r;
    }

    private static Map<String, String> boundsPh(String world, int minX, int minZ, int maxX, int maxZ, int size) {
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("world", world);
        ph.put("minX", String.valueOf(minX));
        ph.put("minZ", String.valueOf(minZ));
        ph.put("maxX", String.valueOf(maxX));
        ph.put("maxZ", String.valueOf(maxZ));
        ph.put("size", String.valueOf(size));
        return ph;
    }

    /** /roycore info · 상태 표시용 한 줄 요약. */
    public String infoText(Zone zone) {
        if (zone == null) {
            return "미등록";
        }
        Map<String, String> ph = infoPlaceholders(zone);
        return "구역: " + ph.get("world") + " X " + ph.get("minX") + "~" + ph.get("maxX")
                + " · Z " + ph.get("minZ") + "~" + ph.get("maxZ")
                + " (" + ph.get("size") + "×" + ph.get("size") + ") · 입구 " + ph.get("entrance")
                + " · 멤버 " + ph.get("members") + "명";
    }

    public Map<String, String> infoPlaceholders(Zone zone) {
        Map<String, String> ph = new HashMap<>();
        if (zone == null) {
            return ph;
        }
        ph.put("world", zone.world());
        ph.put("minX", String.valueOf(zone.minX()));
        ph.put("minZ", String.valueOf(zone.minZ()));
        ph.put("maxX", String.valueOf(zone.maxX()));
        ph.put("maxZ", String.valueOf(zone.maxZ()));
        ph.put("size", String.valueOf(zone.unlockedSize()));
        ph.put("width", String.valueOf(zone.width()));
        ph.put("depth", String.valueOf(zone.depth()));
        ph.put("owner", zone.ownerName());
        ph.put("members", String.valueOf(membersOf(zone.id()).size()));
        Zone.Entrance e = zone.entrance();
        ph.put("entrance", e == null ? "미설정"
                : e.world() + " " + (int) Math.floor(e.x()) + ", " + (int) Math.floor(e.y()) + ", " + (int) Math.floor(e.z()));
        int max = maxSize();
        int next = Math.min(max, zone.unlockedSize() + expandStep());
        ph.put("nextSize", String.valueOf(next));
        ph.put("maxSize", String.valueOf(max));
        ph.put("expandCost", String.valueOf(expandCost()));
        return ph;
    }
}
