package com.roy.roycore.cozy;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.attendance.DailyFreeClaimService;
import com.roy.roycore.config.ConfigManager;
import com.roy.roycore.util.Text;
import com.roy.roycore.zone.Zone;
import com.roy.roycore.zone.ZoneService;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.GlowItemFrame;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;

/**
 * RoyCore 1.8.0 — Homestead Phase 1: 아늑함(Cozy) 등급 · 침대 앵커 · 모닥불 회복 배율 · 외출 보너스 4종.
 *
 * <ul>
 *   <li><b>침대 앵커</b>: 구역당 1개(발 위치 기준). 본인 구역 침대에서 취침 성공(미지정 시 자동 등록) ·
 *       GUI 「현재 침대 앵커 등록」 · {@code /roycore cozy anchor}. 앵커 침대(머리/발 어느 쪽이든)가 부서지거나
 *       폭발하면 즉시 해제(등급·점수 초기화, 소유자 안내).</li>
 *   <li><b>스캔</b>: 앵커 중심 X/Z ±12 · Y -4..+8(25×13×25=8,125블록), 구역 밖 제외, 언로드 청크는 건너뛰고
 *       강제 로드 금지. 틱당 {@code cozy.scan.blocks-per-tick}(기본 2,000)블록 분할. 상시·주기 스캔 없음 —
 *       ㉠ 본인 구역 침대 취침 성공 직후 ㉡ 수동 {@code /roycore cozy scan}·GUI 재측정(60초 쿨다운)
 *       ㉢ 하루 첫 코지 월드(기본 Homestead) 입장 시 1회.</li>
 *   <li><b>점수(총 100)</b>: 지붕·채광 10(필수) + 조명 4×5 + 가구·수납·작업 3×10 + 장식·식물 2×10 + 구조 다양성 2×10.
 *       지붕 미달 시 Lv.0 고정. 등급 Lv.0 터전 / 20 오두막 / 38 아늑한 집 / 54 포근한 집 / 70 정든 거처 / 85 명가의 저택.</li>
 *   <li><b>모닥불 회복 배율</b>: Lv.1~5 = 1.10 / 1.15 / 1.20 / 1.30 / 1.40 (소유자·멤버 공유) — RoyRPG {@code CampfireRestService}가
 *       {@link #getCampfireMultiplier(UUID)} 로 곱합니다.</li>
 *   <li><b>외출 보너스 4종</b>(ATTACK · DEFENSE · MOBILITY · XP[Lv.5 전용]): Lv.2+ 본인 구역 침대 취침 성공으로
 *       충전된 '선택 가능' 플래그 + 하루 {@code daily-uses}(기본 2, 05:00 KST 경계) 제한. 지속 20분(Lv.5 30분).
 *       만료 · 사망 · 탑 입장({@link #clearActiveBoon(UUID)}) 시 해제, 재접속 시 남은 시간만큼 유지.</li>
 * </ul>
 *
 * <p>DB 테이블 {@code roycore_cozy_status} — 구역당 1행, 구역 삭제 시 FK CASCADE. 플러그인 제거 시 월드 무손상(DB만).</p>
 */
public final class CozyService implements CozyApi {
    /** 스캔 시작 계기. */
    public enum ScanTrigger {
        SLEEP, MANUAL, ENTRY
    }

    public static final int TIER_MIN = 0;
    public static final int TIER_MAX = 5;
    public static final String[] TIER_LABELS = {"터전", "오두막", "아늑한 집", "포근한 집", "정든 거처", "명가의 저택"};
    /** 기본 등급 문턱(1~5). */
    public static final int[] DEFAULT_TIER_SCORES = {0, 20, 38, 54, 70, 85};
    /** 기본 모닥불 회복 배율(0~5). */
    public static final double[] DEFAULT_REST_MULTIPLIERS = {1.00, 1.10, 1.15, 1.20, 1.30, 1.40};

    private final RoyCorePlugin plugin;
    private final Map<Integer, CozyStatus> statuses = new ConcurrentHashMap<>();
    private final Map<Integer, ScanJob> activeScans = new ConcurrentHashMap<>();
    private final Map<Integer, Long> lastManualScanAt = new ConcurrentHashMap<>();
    private final Map<String, String> firstEntryDayKey = new ConcurrentHashMap<>();
    private final Map<UUID, Double> xpFraction = new ConcurrentHashMap<>();
    private final NamespacedKey attackModifierKey;
    private final NamespacedKey defenseModifierKey;
    private final NamespacedKey mobilityModifierKey;
    private volatile CozyClassifier classifier = CozyClassifier.defaults();
    private BukkitTask expireTask;
    /** 자동 검증용 — 온라인 플레이어 조회 훅(기본 Bukkit::getPlayer · ZoneService와 같은 패턴). */
    private java.util.function.Function<UUID, Player> onlinePlayerLookup = Bukkit::getPlayer;

    public CozyService(RoyCorePlugin plugin) {
        this.plugin = plugin;
        this.attackModifierKey = new NamespacedKey(plugin, "cozy_boon_attack");
        this.defenseModifierKey = new NamespacedKey(plugin, "cozy_boon_defense");
        this.mobilityModifierKey = new NamespacedKey(plugin, "cozy_boon_mobility");
    }

    // ------------------------------------------------------------------
    // 수명 주기 · 설정
    // ------------------------------------------------------------------

    /** 자동 검증용 — 온라인 플레이어 조회 훅 교체. */
    public void setOnlinePlayerLookup(java.util.function.Function<UUID, Player> lookup) {
        this.onlinePlayerLookup = lookup != null ? lookup : Bukkit::getPlayer;
    }

    /** 온라인 플레이어 조회(테스트 훅 경유). */
    public Player onlinePlayer(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        try {
            Player p = onlinePlayerLookup == null ? null : onlinePlayerLookup.apply(uuid);
            if (p != null) {
                return p;
            }
        } catch (RuntimeException ignored) {
            // 훅 실패 시 Bukkit 조회로 폴백
        }
        return Bukkit.getPlayer(uuid);
    }

    public void load() {
        reloadClassifier();
        statuses.clear();
        try {
            plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT zone_id, owner_uuid, world, anchor_x, anchor_y, anchor_z, score, tier, has_roof, "
                                + "last_scan_at, boon_type, boon_expires_at, boon_day_key, boon_uses_today, boon_ready, "
                                + "detail_json, updated_at FROM roycore_cozy_status");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        UUID owner = parseUuid(rs.getString("owner_uuid"));
                        if (owner == null) {
                            continue;
                        }
                        CozyStatus st = new CozyStatus(rs.getInt("zone_id"), owner, rs.getString("world"));
                        Object ax = rs.getObject("anchor_x");
                        Object ay = rs.getObject("anchor_y");
                        Object az = rs.getObject("anchor_z");
                        if (ax != null && ay != null && az != null) {
                            st.anchorX = rs.getInt("anchor_x");
                            st.anchorY = rs.getInt("anchor_y");
                            st.anchorZ = rs.getInt("anchor_z");
                        }
                        st.score = rs.getInt("score");
                        st.tier = clampTier(rs.getInt("tier"));
                        st.hasRoof = rs.getInt("has_roof") != 0;
                        st.lastScanAt = rs.getLong("last_scan_at");
                        st.boonType = rs.getString("boon_type");
                        st.boonExpiresAt = rs.getLong("boon_expires_at");
                        st.boonDayKey = rs.getString("boon_day_key");
                        st.boonUsesToday = rs.getInt("boon_uses_today");
                        st.boonReady = rs.getInt("boon_ready") != 0;
                        st.detail = CozyDetail.fromJson(rs.getString("detail_json"));
                        st.updatedAt = rs.getLong("updated_at");
                        statuses.put(st.zoneId, st);
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "아늑함 데이터(roycore_cozy_status) 불러오기 실패", ex);
        }
    }

    public void start() {
        if (expireTask != null) {
            expireTask.cancel();
        }
        expireTask = Bukkit.getScheduler().runTaskTimer(plugin, this::expireSweepSafe, 20L, 20L);
    }

    public void shutdown() {
        if (expireTask != null) {
            expireTask.cancel();
            expireTask = null;
        }
        for (ScanJob job : new ArrayList<>(activeScans.values())) {
            job.cancel();
        }
        activeScans.clear();
        xpFraction.clear();
    }

    public void reloadSettings() {
        reloadClassifier();
    }

    private void reloadClassifier() {
        ConfigManager cfg = plugin.configManager();
        classifier = new CozyClassifier(
                listOr(cfg, "cozy.categories.light", CozyClassifier.DEFAULT_LIGHT),
                listOr(cfg, "cozy.categories.furniture", CozyClassifier.DEFAULT_FURNITURE),
                listOr(cfg, "cozy.categories.decoration", CozyClassifier.DEFAULT_DECORATION),
                listOr(cfg, "cozy.categories.structure", CozyClassifier.DEFAULT_STRUCTURE),
                listOr(cfg, "cozy.categories.decoration-entities", CozyClassifier.DEFAULT_DECORATION_ENTITIES));
    }

    private static List<String> listOr(ConfigManager cfg, String path, List<String> fallback) {
        List<String> list = cfg.getStringList(path);
        if (list == null || list.isEmpty()) {
            return fallback;
        }
        return list;
    }

    public CozyClassifier classifier() {
        return classifier;
    }

    public boolean enabled() {
        return plugin.configManager().getBoolean("cozy.enabled", true);
    }

    public List<String> cozyWorlds() {
        List<String> list = plugin.configManager().getStringList("cozy.worlds");
        if (list == null || list.isEmpty()) {
            return List.of("Homestead");
        }
        List<String> cleaned = new ArrayList<>();
        for (String name : list) {
            if (name != null && !name.isBlank()) {
                cleaned.add(name.trim());
            }
        }
        return cleaned.isEmpty() ? List.of("Homestead") : cleaned;
    }

    public boolean isCozyWorld(String worldName) {
        if (worldName == null) {
            return false;
        }
        for (String name : cozyWorlds()) {
            if (name.equalsIgnoreCase(worldName.trim())) {
                return true;
            }
        }
        return false;
    }

    public int dayResetHour() {
        return clamp(plugin.configManager().getInt("cozy.day-reset-hour", DailyFreeClaimService.RESET_HOUR), 0, 23);
    }

    public String currentDayKey() {
        return DailyFreeClaimService.dayKey(System.currentTimeMillis(), dayResetHour());
    }

    public int scanRadius() {
        return clamp(plugin.configManager().getInt("cozy.scan.radius", 12), 1, 32);
    }

    public int scanYBelow() {
        return clamp(plugin.configManager().getInt("cozy.scan.y-below", 4), 0, 32);
    }

    public int scanYAbove() {
        return clamp(plugin.configManager().getInt("cozy.scan.y-above", 8), 1, 32);
    }

    public int blocksPerTick() {
        return clamp(plugin.configManager().getInt("cozy.scan.blocks-per-tick", 2000), 50, 20000);
    }

    public int scanCooldownSeconds() {
        return clamp(plugin.configManager().getInt("cozy.scan.cooldown-seconds", 60), 0, 3600);
    }

    public boolean scanOnFirstEntry() {
        return plugin.configManager().getBoolean("cozy.scan.scan-on-first-homestead-entry", true);
    }

    public boolean skipUnloadedChunks() {
        return plugin.configManager().getBoolean("cozy.scan.skip-unloaded-chunks", true);
    }

    public int roofCoverageRadius() {
        return clamp(plugin.configManager().getInt("cozy.roof.coverage-radius", 4), 1, 12);
    }

    public double roofMinCoverage() {
        return clampD(plugin.configManager().getDouble("cozy.roof.min-coverage", 0.6), 0.0, 1.0);
    }

    public int roofMinBlockLight() {
        return clamp(plugin.configManager().getInt("cozy.roof.min-block-light", 7), 0, 15);
    }

    public int roofPoints() {
        return clamp(plugin.configManager().getInt("cozy.points.roof", 10), 0, 100);
    }

    public int perKind(CozyClassifier.Category category) {
        String key = categoryKey(category);
        int fallback = switch (category) {
            case LIGHT -> 4;
            case FURNITURE -> 3;
            case DECORATION -> 2;
            case STRUCTURE -> 2;
        };
        return clamp(plugin.configManager().getInt("cozy.points." + key + ".per-kind", fallback), 0, 100);
    }

    public int maxKinds(CozyClassifier.Category category) {
        String key = categoryKey(category);
        int fallback = switch (category) {
            case LIGHT -> 5;
            case FURNITURE -> 10;
            case DECORATION -> 10;
            case STRUCTURE -> 10;
        };
        return clamp(plugin.configManager().getInt("cozy.points." + key + ".max-kinds", fallback), 0, 100);
    }

    private static String categoryKey(CozyClassifier.Category category) {
        return switch (category) {
            case LIGHT -> "light";
            case FURNITURE -> "furniture";
            case DECORATION -> "decoration";
            case STRUCTURE -> "structure";
        };
    }

    public int tierMinScore(int tier) {
        if (tier <= 0) {
            return 0;
        }
        int t = clamp(tier, 1, TIER_MAX);
        return clamp(plugin.configManager().getInt("cozy.tiers." + t + ".min-score", DEFAULT_TIER_SCORES[t]), 1, 1000);
    }

    public double restMultiplier(int tier) {
        if (tier <= 0 || !enabled()) {
            return 1.0;
        }
        int t = clamp(tier, 1, TIER_MAX);
        return clampD(plugin.configManager().getDouble("cozy.tiers." + t + ".rest-heal-multiplier",
                DEFAULT_REST_MULTIPLIERS[t]), 0.1, 10.0);
    }

    /** 점수 → 등급(1~5, 문턱 미달이면 0). 지붕 미달 판정은 호출부에서 tier=0 고정. */
    public int tierForScore(int score) {
        for (int t = TIER_MAX; t >= 1; t--) {
            if (score >= tierMinScore(t)) {
                return t;
            }
        }
        return 0;
    }

    public String tierLabel(int tier) {
        return TIER_LABELS[clampTier(tier)];
    }

    public String tierText(int tier) {
        int t = clampTier(tier);
        return "Lv." + t + " " + TIER_LABELS[t];
    }

    public int boonMinTier() {
        return clamp(plugin.configManager().getInt("cozy.boon.min-tier", 2), 0, TIER_MAX);
    }

    public int boonDurationSeconds() {
        return clamp(plugin.configManager().getInt("cozy.boon.duration-seconds", 1200), 1, 86400);
    }

    public int boonMaxTierDurationSeconds() {
        return clamp(plugin.configManager().getInt("cozy.boon.max-tier-duration-seconds", 1800), 1, 86400);
    }

    public int boonDailyUses() {
        return clamp(plugin.configManager().getInt("cozy.boon.daily-uses", 2), 0, 100);
    }

    public double boonAttackPercent() {
        return clampD(plugin.configManager().getDouble("cozy.boon.attack-percent", 5.0), 0.0, 500.0);
    }

    public double boonDefenseMaxHealth() {
        return clampD(plugin.configManager().getDouble("cozy.boon.defense-max-health", 2.0), 0.0, 100.0);
    }

    public double boonDefenseDamageReductionPercent() {
        return clampD(plugin.configManager().getDouble("cozy.boon.defense-damage-reduction-percent", 5.0), 0.0, 95.0);
    }

    public double boonMobilitySpeedPercent() {
        return clampD(plugin.configManager().getDouble("cozy.boon.mobility-speed-percent", 5.0), 0.0, 500.0);
    }

    public double boonMobilityHungerReductionPercent() {
        return clampD(plugin.configManager().getDouble("cozy.boon.mobility-hunger-reduction-percent", 20.0), 0.0, 100.0);
    }

    public double boonXpPercent() {
        return clampD(plugin.configManager().getDouble("cozy.boon.xp-percent", 10.0), 0.0, 500.0);
    }

    public int boonXpMinTier() {
        return clamp(plugin.configManager().getInt("cozy.boon.xp-min-tier", 5), 0, TIER_MAX);
    }

    public boolean boonRemoveInTower() {
        return plugin.configManager().getBoolean("cozy.boon.remove-in-tower", true);
    }

    /** 외출 보너스별 최소 등급(XP는 Lv.5 전용, 나머지는 cozy.boon.min-tier). */
    public int minTierFor(CozyBoon boon) {
        return boon == CozyBoon.XP ? Math.max(boonMinTier(), boonXpMinTier()) : boonMinTier();
    }

    /** 등급별 지속 시간(초) — Lv.5는 30분(1800초), 그 외 20분(1200초). */
    public int durationSecondsFor(int tier) {
        return clampTier(tier) >= TIER_MAX ? boonMaxTierDurationSeconds() : boonDurationSeconds();
    }

    // ------------------------------------------------------------------
    // 구역 · 상태 조회
    // ------------------------------------------------------------------

    private ZoneService zoneService() {
        return plugin.getZoneService();
    }

    /** 플레이어가 현재 서 있는 월드가 코지 월드이고 그 곳에 본인 소유 구역이 있으면 반환. (앵커 등록용) */
    public Zone ownedZoneHere(Player player) {
        if (player == null || player.getWorld() == null || zoneService() == null) {
            return null;
        }
        if (!isCozyWorld(player.getWorld().getName())) {
            return null;
        }
        return zoneService().zoneOwnedInWorld(player, player.getWorld());
    }

    /** 플레이어가 소유한 코지 월드 구역(기본 Homestead). GUI·외출 보너스 기준. */
    public Zone findCozyZone(Player player) {
        if (player == null || zoneService() == null) {
            return null;
        }
        return ownedZoneInCozyWorlds(player.getUniqueId());
    }

    public Zone ownedZoneInCozyWorlds(UUID ownerUuid) {
        if (ownerUuid == null || zoneService() == null) {
            return null;
        }
        for (String world : cozyWorlds()) {
            Zone zone = zoneService().zoneOwnedInWorld(ownerUuid, world);
            if (zone != null) {
                return zone;
            }
        }
        return null;
    }

    /** 구역의 아늑함 상태(없으면 생성해 DB에 기록). 구역이 사라졌으면 null. */
    public CozyStatus statusOf(Zone zone) {
        if (zone == null || zoneService() == null || zoneService().zoneById(zone.id()) == null) {
            return null;
        }
        CozyStatus st = statuses.get(zone.id());
        if (st == null) {
            st = new CozyStatus(zone.id(), zone.ownerUuid(), zone.world());
            statuses.put(zone.id(), st);
            save(st);
        }
        return st;
    }

    /** 플레이어 홈 구역의 상태(소유 구역이 없으면 null). */
    public CozyStatus statusForPlayer(Player player) {
        Zone zone = findCozyZone(player);
        return zone == null ? null : statusOf(zone);
    }

    public CozyStatus statusByZoneId(int zoneId) {
        return statuses.get(zoneId);
    }

    public Collection<CozyStatus> allStatuses() {
        return List.copyOf(statuses.values());
    }

    private void save(CozyStatus st) {
        if (st == null) {
            return;
        }
        if (zoneService() == null || zoneService().zoneById(st.zoneId) == null) {
            statuses.remove(st.zoneId);
            return;
        }
        st.updatedAt = System.currentTimeMillis();
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_cozy_status (zone_id, owner_uuid, world, anchor_x, anchor_y, anchor_z, "
                                + "score, tier, has_roof, last_scan_at, boon_type, boon_expires_at, boon_day_key, "
                                + "boon_uses_today, boon_ready, detail_json, updated_at) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                                + "ON CONFLICT(zone_id) DO UPDATE SET owner_uuid=excluded.owner_uuid, "
                                + "world=excluded.world, anchor_x=excluded.anchor_x, anchor_y=excluded.anchor_y, "
                                + "anchor_z=excluded.anchor_z, score=excluded.score, tier=excluded.tier, "
                                + "has_roof=excluded.has_roof, last_scan_at=excluded.last_scan_at, "
                                + "boon_type=excluded.boon_type, boon_expires_at=excluded.boon_expires_at, "
                                + "boon_day_key=excluded.boon_day_key, boon_uses_today=excluded.boon_uses_today, "
                                + "boon_ready=excluded.boon_ready, detail_json=excluded.detail_json, "
                                + "updated_at=excluded.updated_at")) {
                    ps.setInt(1, st.zoneId);
                    ps.setString(2, st.ownerUuid.toString());
                    ps.setString(3, st.world);
                    if (st.anchorX != null && st.anchorY != null && st.anchorZ != null) {
                        ps.setInt(4, st.anchorX);
                        ps.setInt(5, st.anchorY);
                        ps.setInt(6, st.anchorZ);
                    } else {
                        ps.setNull(4, Types.INTEGER);
                        ps.setNull(5, Types.INTEGER);
                        ps.setNull(6, Types.INTEGER);
                    }
                    ps.setInt(7, st.score);
                    ps.setInt(8, clampTier(st.tier));
                    ps.setInt(9, st.hasRoof ? 1 : 0);
                    ps.setLong(10, st.lastScanAt);
                    if (st.boonType == null) {
                        ps.setNull(11, Types.VARCHAR);
                    } else {
                        ps.setString(11, st.boonType);
                    }
                    ps.setLong(12, st.boonExpiresAt);
                    if (st.boonDayKey == null) {
                        ps.setNull(13, Types.VARCHAR);
                    } else {
                        ps.setString(13, st.boonDayKey);
                    }
                    ps.setInt(14, st.boonUsesToday);
                    ps.setInt(15, st.boonReady ? 1 : 0);
                    ps.setString(16, st.detail == null ? null : st.detail.toJson());
                    ps.setLong(17, st.updatedAt);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "아늑함 상태 저장 실패: zoneId=" + st.zoneId, ex);
        }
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
    // 침대 앵커 등록 · 자동 해제
    // ------------------------------------------------------------------

    /** 침대 블록(머리/발 어느 쪽이든) → 발(foot) 블록으로 정규화. 침대가 아니면 null. */
    public static Block footOf(Block bedBlock) {
        if (bedBlock == null) {
            return null;
        }
        BlockData data = bedBlock.getBlockData();
        if (!(data instanceof Bed bed)) {
            return null;
        }
        if (bed.getPart() == Bed.Part.HEAD) {
            return bedBlock.getRelative(bed.getFacing().getOppositeFace());
        }
        return bedBlock;
    }

    /** 플레이어가 서 있는 칸·발밑·바라보는 블록(6칸) 중 본인 구역 안 침대를 찾습니다. */
    public Block findAnchorBed(Player player, Zone zone) {
        if (player == null || zone == null || player.getWorld() == null) {
            return null;
        }
        World world = player.getWorld();
        String worldName = world.getName();
        if (!zone.world().equalsIgnoreCase(worldName)) {
            return null;
        }
        Location loc = player.getLocation();
        List<Block> candidates = new ArrayList<>(5);
        candidates.add(world.getBlockAt(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
        candidates.add(world.getBlockAt(loc.getBlockX(), loc.getBlockY() - 1, loc.getBlockZ()));
        candidates.add(world.getBlockAt(loc.getBlockX(), loc.getBlockY() - 2, loc.getBlockZ()));
        try {
            Block target = player.getTargetBlockExact(6);
            if (target != null) {
                candidates.add(target);
            }
        } catch (RuntimeException ignored) {
            // 테스트 환경 등에서 target 조회가 없을 수 있음
        }
        for (Block block : candidates) {
            if (block == null || !(block.getBlockData() instanceof Bed)) {
                continue;
            }
            if (!zone.contains(worldName, block.getX(), block.getZ())) {
                continue;
            }
            return block;
        }
        return null;
    }

    /** 「현재 침대 앵커 등록」 — 본인 구역 안 침대를 앵커로 저장합니다(미등록·변경 모두). */
    public boolean registerAnchor(Player player) {
        if (player == null) {
            return false;
        }
        if (!enabled()) {
            send(player, "cozy-disabled", Map.of());
            return false;
        }
        Zone zone = ownedZoneHere(player);
        if (zone == null) {
            send(player, "cozy-anchor-no-zone", Map.of("world", player.getWorld() == null ? "?" : player.getWorld().getName()));
            return false;
        }
        Block bed = findAnchorBed(player, zone);
        Block foot = footOf(bed);
        if (foot == null) {
            send(player, "cozy-anchor-not-bed", Map.of());
            return false;
        }
        CozyStatus st = statusOf(zone);
        if (st == null) {
            send(player, "cozy-db-error", Map.of());
            return false;
        }
        st.anchorX = foot.getX();
        st.anchorY = foot.getY();
        st.anchorZ = foot.getZ();
        save(st);
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("world", zone.world());
        ph.put("x", String.valueOf(foot.getX()));
        ph.put("y", String.valueOf(foot.getY()));
        ph.put("z", String.valueOf(foot.getZ()));
        send(player, "cozy-anchor-registered", ph);
        return true;
    }

    /** 본인 구역 침대에서 취침 성공 시 호출 — 미지정이면 자동 등록 후 스캔, Lv.2+면 외출 보너스 충전. */
    public void handleBedSleep(Player player, Block bedBlock) {
        if (player == null || bedBlock == null || !enabled()) {
            return;
        }
        World world = bedBlock.getWorld();
        if (world == null || !isCozyWorld(world.getName())) {
            return;
        }
        if (!(bedBlock.getBlockData() instanceof Bed)) {
            return;
        }
        Zone zone = zoneService() == null ? null : zoneService().zoneAt(world, bedBlock.getX(), bedBlock.getZ());
        if (zone == null || !zone.isOwner(player.getUniqueId())) {
            return;
        }
        CozyStatus st = statusOf(zone);
        if (st == null) {
            return;
        }
        if (!st.hasAnchor()) {
            Block foot = footOf(bedBlock);
            if (foot != null) {
                st.anchorX = foot.getX();
                st.anchorY = foot.getY();
                st.anchorZ = foot.getZ();
                save(st);
            }
        }
        final int zoneId = zone.id();
        final UUID sleeperId = player.getUniqueId();
        requestScan(zone, ScanTrigger.SLEEP, player, () -> chargeBoonAfterSleep(zoneId, sleeperId));
    }

    private void chargeBoonAfterSleep(int zoneId, UUID sleeperId) {
        Zone zone = zoneService() == null ? null : zoneService().zoneById(zoneId);
        if (zone == null) {
            return;
        }
        CozyStatus st = statuses.get(zoneId);
        if (st == null || !st.hasAnchor()) {
            return;
        }
        if (st.tier < boonMinTier()) {
            return;
        }
        st.boonReady = true;
        save(st);
        Player owner = sleeperId == null ? null : onlinePlayer(sleeperId);
        if (owner == null || !owner.isOnline()) {
            owner = onlinePlayer(st.ownerUuid);
        }
        if (owner != null && owner.isOnline()) {
            Map<String, String> ph = new LinkedHashMap<>();
            ph.put("tier", String.valueOf(st.tier));
            ph.put("remaining", String.valueOf(remainingUses(st)));
            ph.put("limit", String.valueOf(boonDailyUses()));
            send(owner, "cozy-boon-ready", ph);
        }
    }

    /** 블록이 부서지거나 폭발했을 때 — 앵커 침대(머리/발 어느 쪽이든)면 앵커 자동 해제. */
    public boolean handleBlockRemoved(Block block) {
        if (block == null || block.getWorld() == null || zoneService() == null) {
            return false;
        }
        World world = block.getWorld();
        if (!isCozyWorld(world.getName())) {
            return false;
        }
        Zone zone = zoneService().zoneAt(world, block.getX(), block.getZ());
        if (zone == null) {
            return false;
        }
        CozyStatus st = statuses.get(zone.id());
        if (st == null || !st.hasAnchor()) {
            return false;
        }
        boolean hit = block.getX() == st.anchorX && block.getY() == st.anchorY && block.getZ() == st.anchorZ;
        if (!hit && block.getBlockData() instanceof Bed bed) {
            Block partner = bed.getPart() == Bed.Part.FOOT
                    ? block.getRelative(bed.getFacing())
                    : block.getRelative(bed.getFacing().getOppositeFace());
            hit = partner.getX() == st.anchorX && partner.getY() == st.anchorY && partner.getZ() == st.anchorZ;
        }
        if (!hit) {
            return false;
        }
        clearAnchor(zone, st, true);
        return true;
    }

    /** 앵커 해제(등급·점수 초기화 + 진행 중 스캔 취소 + 소유자 안내). */
    private void clearAnchor(Zone zone, CozyStatus st, boolean notify) {
        st.clearAnchor();
        save(st);
        ScanJob job = activeScans.get(zone.id());
        if (job != null) {
            job.cancel();
        }
        if (notify) {
            Player owner = onlinePlayer(st.ownerUuid);
            if (owner != null && owner.isOnline()) {
                send(owner, "cozy-anchor-cleared", Map.of("world", zone.world()));
            }
        }
    }

    // ------------------------------------------------------------------
    // 스캔 (틱당 2,000블록 분할 · 상시/주기 스캔 없음)
    // ------------------------------------------------------------------

    /** 수동 스캔(/roycore cozy scan · GUI 재측정) — 60초 쿨다운. */
    public boolean manualScan(Player player) {
        if (player == null) {
            return false;
        }
        if (!enabled()) {
            send(player, "cozy-disabled", Map.of());
            return false;
        }
        Zone zone = findCozyZone(player);
        if (zone == null) {
            send(player, "cozy-anchor-no-zone", Map.of("world", player.getWorld() == null ? "?" : player.getWorld().getName()));
            return false;
        }
        CozyStatus st = statusOf(zone);
        if (st == null || !st.hasAnchor()) {
            send(player, "cozy-scan-no-anchor", Map.of());
            return false;
        }
        long now = System.currentTimeMillis();
        long cooldownMs = scanCooldownSeconds() * 1000L;
        long remainingMs = manualCooldownRemainingMillis(zone.id());
        if (remainingMs > 0) {
            long seconds = (remainingMs + 999L) / 1000L;
            send(player, "cozy-scan-cooldown", Map.of("seconds", String.valueOf(seconds)));
            return false;
        }
        if (activeScans.containsKey(zone.id())) {
            send(player, "cozy-scan-started", Map.of());
            return false;
        }
        lastManualScanAt.put(zone.id(), now);
        send(player, "cozy-scan-started", Map.of());
        return requestScan(zone, ScanTrigger.MANUAL, player, null);
    }

    public long manualCooldownRemainingMillis(int zoneId) {
        Long last = lastManualScanAt.get(zoneId);
        if (last == null) {
            return 0L;
        }
        long cooldownMs = scanCooldownSeconds() * 1000L;
        if (cooldownMs <= 0L) {
            return 0L;
        }
        long elapsed = System.currentTimeMillis() - last;
        return elapsed >= cooldownMs ? 0L : cooldownMs - elapsed;
    }

    public boolean isScanning(int zoneId) {
        return activeScans.containsKey(zoneId);
    }

    /**
     * 스캔 요청 — 이미 진행 중이면 콜백만 덧붙이고 false.
     *
     * @param onDone 스캔 완료 후 실행할 콜백(없으면 null). 진행 중 스캔에 붙인 콜백도 완료 시 실행됩니다.
     */
    public boolean requestScan(Zone zone, ScanTrigger trigger, Player requester, Runnable onDone) {
        if (zone == null || zoneService() == null) {
            return false;
        }
        CozyStatus st = statuses.get(zone.id());
        if (st == null) {
            st = statusOf(zone);
        }
        if (st == null || !st.hasAnchor()) {
            return false;
        }
        ScanJob running = activeScans.get(zone.id());
        if (running != null) {
            if (onDone != null) {
                running.callbacks.add(onDone);
            }
            return false;
        }
        World world = Bukkit.getWorld(zone.world());
        if (world == null) {
            return false;
        }
        ScanJob job = new ScanJob(zone, st.anchorX, st.anchorY, st.anchorZ, world,
                trigger == null ? ScanTrigger.MANUAL : trigger,
                requester == null ? null : requester.getUniqueId());
        if (onDone != null) {
            job.callbacks.add(onDone);
        }
        activeScans.put(zone.id(), job);
        job.task = Bukkit.getScheduler().runTaskTimer(plugin, job::tickSafe, 1L, 1L);
        return true;
    }

    /** 자동 검증용 — 틱 예약 없이 한 번에 끝까지 스캔합니다. */
    public boolean scanNowForTest(int zoneId, ScanTrigger trigger) {
        if (zoneService() == null) {
            return false;
        }
        Zone zone = zoneService().zoneById(zoneId);
        if (zone == null) {
            return false;
        }
        CozyStatus st = statuses.get(zoneId);
        if (st == null) {
            st = statusOf(zone);
        }
        if (st == null || !st.hasAnchor()) {
            return false;
        }
        if (activeScans.containsKey(zoneId)) {
            return false;
        }
        World world = Bukkit.getWorld(zone.world());
        if (world == null) {
            return false;
        }
        ScanJob job = new ScanJob(zone, st.anchorX, st.anchorY, st.anchorZ, world,
                trigger == null ? ScanTrigger.MANUAL : trigger, null);
        activeScans.put(zoneId, job);
        int guard = 0;
        while (!job.finished && guard < 5_000_000) {
            if (!job.stepBlock()) {
                job.finishJob();
                break;
            }
            guard++;
        }
        return job.finished;
    }

    /** 하루 첫 코지 월드 입장 시 1회 스캔. */
    public void maybeFirstEntryScan(Player player) {
        if (player == null || !enabled() || !scanOnFirstEntry() || zoneService() == null) {
            return;
        }
        World world = player.getWorld();
        if (world == null || !isCozyWorld(world.getName())) {
            return;
        }
        Zone zone = zoneService().zoneOwnedInWorld(player, world);
        if (zone == null) {
            return;
        }
        CozyStatus st = statusOf(zone);
        if (st == null || !st.hasAnchor()) {
            return;
        }
        String today = currentDayKey();
        String key = player.getUniqueId() + ":" + zone.id();
        if (today.equals(firstEntryDayKey.get(key))) {
            return;
        }
        firstEntryDayKey.put(key, today);
        requestScan(zone, ScanTrigger.ENTRY, player, null);
    }

    /** 한 번의 분할 스캔 작업. */
    private final class ScanJob {
        final Zone zone;
        final int anchorX;
        final int anchorY;
        final int anchorZ;
        final World world;
        final ScanTrigger trigger;
        final UUID requesterId;
        final List<Runnable> callbacks = new CopyOnWriteArrayList<>();
        final int minX;
        final int maxX;
        final int minZ;
        final int maxZ;
        final int yMin;
        final int yCount;
        final int covRadius;
        final int columnCount;
        final int width;
        final Set<String> lightFamilies = new LinkedHashSet<>();
        final Set<String> furnitureFamilies = new LinkedHashSet<>();
        final Set<String> decorationFamilies = new LinkedHashSet<>();
        final Set<String> structureFamilies = new LinkedHashSet<>();
        int colIndex;
        int yStep;
        boolean colLoaded;
        boolean colSolid;
        int coverageTotal;
        int coverageCovered;
        boolean anchorCovered;
        boolean partial;
        boolean finished;
        BukkitTask task;

        ScanJob(Zone zone, int anchorX, int anchorY, int anchorZ, World world, ScanTrigger trigger, UUID requesterId) {
            this.zone = zone;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.anchorZ = anchorZ;
            this.world = world;
            this.trigger = trigger;
            this.requesterId = requesterId;
            int radius = scanRadius();
            this.minX = Math.max(zone.minX(), anchorX - radius);
            this.maxX = Math.min(zone.maxX(), anchorX + radius);
            this.minZ = Math.max(zone.minZ(), anchorZ - radius);
            this.maxZ = Math.min(zone.maxZ(), anchorZ + radius);
            int lo = Math.max(world.getMinHeight(), anchorY - scanYBelow());
            int hi = Math.min(world.getMaxHeight() - 1, anchorY + scanYAbove());
            this.yMin = lo;
            this.yCount = Math.max(1, hi - lo + 1);
            this.covRadius = roofCoverageRadius();
            this.width = Math.max(1, maxX - minX + 1);
            int depth = Math.max(1, maxZ - minZ + 1);
            this.columnCount = width * depth;
        }

        /** 블록 1개(또는 언로드 열 1개) 진행. 더 진행할 열이 없으면 false. */
        boolean stepBlock() {
            if (finished || colIndex >= columnCount) {
                return false;
            }
            int x = minX + (colIndex % width);
            int z = minZ + (colIndex / width);
            if (yStep == 0) {
                colLoaded = world.isChunkLoaded(x >> 4, z >> 4);
                colSolid = false;
                if (!colLoaded) {
                    partial = true;
                    boolean inCoverage = Math.abs(x - anchorX) <= covRadius && Math.abs(z - anchorZ) <= covRadius;
                    if (inCoverage && !skipUnloadedChunks()) {
                        coverageTotal++;
                    }
                    colIndex++;
                    return true;
                }
            }
            int y = yMin + yStep;
            Block block = world.getBlockAt(x, y, z);
            Material type = block.getType();
            if (!type.isAir()) {
                if (y > anchorY && type.isSolid()) {
                    colSolid = true;
                }
                CozyClassifier.Kind kind = classifier.classify(type);
                if (kind != null) {
                    switch (kind.category()) {
                        case LIGHT -> lightFamilies.add(kind.family());
                        case FURNITURE -> furnitureFamilies.add(kind.family());
                        case DECORATION -> decorationFamilies.add(kind.family());
                        case STRUCTURE -> structureFamilies.add(kind.family());
                    }
                }
            }
            yStep++;
            if (yStep >= yCount) {
                boolean inCoverage = Math.abs(x - anchorX) <= covRadius && Math.abs(z - anchorZ) <= covRadius;
                if (inCoverage) {
                    coverageTotal++;
                    if (colSolid) {
                        coverageCovered++;
                    }
                }
                if (x == anchorX && z == anchorZ) {
                    anchorCovered = colSolid;
                }
                colIndex++;
                yStep = 0;
            }
            return true;
        }

        void tickSafe() {
            if (finished) {
                return;
            }
            try {
                int budget = blocksPerTick();
                int steps = 0;
                while (steps < budget) {
                    if (!stepBlock()) {
                        finishJob();
                        return;
                    }
                    steps++;
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "아늑함 스캔 처리 실패: zoneId=" + zone.id(), ex);
                cancel();
            }
        }

        void finishJob() {
            if (finished) {
                return;
            }
            finished = true;
            if (task != null) {
                task.cancel();
                task = null;
            }
            activeScans.remove(zone.id(), this);
            try {
                completeScan(this);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "아늑함 스캔 결과 저장 실패: zoneId=" + zone.id(), ex);
            }
            for (Runnable callback : callbacks) {
                try {
                    callback.run();
                } catch (RuntimeException ex) {
                    plugin.getLogger().log(Level.WARNING, "아늑함 스캔 콜백 실패: zoneId=" + zone.id(), ex);
                }
            }
        }

        void cancel() {
            finished = true;
            if (task != null) {
                task.cancel();
                task = null;
            }
            activeScans.remove(zone.id(), this);
        }
    }

    private void completeScan(ScanJob job) {
        if (zoneService() == null) {
            return;
        }
        Zone zone = zoneService().zoneById(job.zone.id());
        if (zone == null) {
            return;
        }
        CozyStatus st = statuses.get(zone.id());
        if (st == null || !st.hasAnchor()) {
            return;
        }
        if (st.anchorX == null || st.anchorY == null || st.anchorZ == null
                || st.anchorX != job.anchorX || st.anchorY != job.anchorY || st.anchorZ != job.anchorZ) {
            return; // 스캔 도중 앵커가 바뀜
        }
        // 장식 엔티티(내용물 있는 액자 · 장비 있는 갑옷 거치대) 집계
        try {
            BoundingBox box = new BoundingBox(job.minX, job.yMin, job.minZ,
                    job.maxX + 1.0, job.yMin + job.yCount, job.maxZ + 1.0);
            for (Entity entity : job.world.getNearbyEntities(box)) {
                if (entity == null) {
                    continue;
                }
                Location el = entity.getLocation();
                if (el == null) {
                    continue;
                }
                if (el.getBlockX() < job.minX || el.getBlockX() > job.maxX
                        || el.getBlockZ() < job.minZ || el.getBlockZ() > job.maxZ
                        || el.getBlockY() < job.yMin || el.getBlockY() >= job.yMin + job.yCount) {
                    continue;
                }
                if (entity instanceof ItemFrame frame) {
                    ItemStack item = frame.getItem();
                    if (item != null && !item.getType().isAir()) {
                        String family = frame instanceof GlowItemFrame ? "GLOW_ITEM_FRAME" : "ITEM_FRAME";
                        if (classifier.isDecorationEntity(family)) {
                            job.decorationFamilies.add(family);
                        }
                    }
                } else if (entity instanceof ArmorStand stand) {
                    if (classifier.isDecorationEntity("ARMOR_STAND") && armorStandHasEquipment(stand)) {
                        job.decorationFamilies.add("ARMOR_STAND");
                    }
                }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.FINE, "장식 엔티티 집계 실패: zoneId=" + zone.id(), ex);
        }

        // 지붕 · 채광
        double coverage = job.coverageTotal <= 0 ? 0.0 : (double) job.coverageCovered / (double) job.coverageTotal;
        int anchorLight = 0;
        boolean anchorChunkLoaded = job.world.isChunkLoaded(job.anchorX >> 4, job.anchorZ >> 4);
        if (anchorChunkLoaded) {
            int maxY = Math.min(job.world.getMaxHeight() - 1, job.anchorY + 2);
            for (int y = Math.max(job.world.getMinHeight(), job.anchorY - 1); y <= maxY; y++) {
                anchorLight = Math.max(anchorLight, job.world.getBlockAt(job.anchorX, y, job.anchorZ).getLightFromBlocks());
            }
        }
        boolean roofOk = job.anchorCovered && coverage >= roofMinCoverage() && anchorLight >= roofMinBlockLight();

        // 범주별 점수
        int lightKinds = Math.min(job.lightFamilies.size(), maxKinds(CozyClassifier.Category.LIGHT));
        int lightPts = lightKinds * perKind(CozyClassifier.Category.LIGHT);
        int furnitureKinds = Math.min(job.furnitureFamilies.size(), maxKinds(CozyClassifier.Category.FURNITURE));
        int furniturePts = furnitureKinds * perKind(CozyClassifier.Category.FURNITURE);
        int decorationKinds = Math.min(job.decorationFamilies.size(), maxKinds(CozyClassifier.Category.DECORATION));
        int decorationPts = decorationKinds * perKind(CozyClassifier.Category.DECORATION);
        int structureKinds = Math.min(job.structureFamilies.size(), maxKinds(CozyClassifier.Category.STRUCTURE));
        int structurePts = structureKinds * perKind(CozyClassifier.Category.STRUCTURE);
        int roofPts = roofOk ? roofPoints() : 0;
        int score = roofPts + lightPts + furniturePts + decorationPts + structurePts;
        int tier = roofOk ? tierForScore(score) : 0;

        CozyDetail detail = new CozyDetail(roofOk, job.anchorCovered, coverage, anchorLight, job.partial,
                lightKinds, lightPts, furnitureKinds, furniturePts, decorationKinds, decorationPts,
                structureKinds, structurePts);
        long now = System.currentTimeMillis();
        st.score = score;
        st.tier = clampTier(tier);
        st.hasRoof = roofOk;
        st.lastScanAt = now;
        st.detail = detail;
        save(st);
        // 1.8.1: 칭호 'cozy_starter (Lv.1+)'·'cozy_master (Lv.5)' — 아늑함 등급 달성 시 자동 해금
        if (plugin.getTitleService() != null) {
            plugin.getTitleService().onCozyTier(zone.ownerUuid(), st.tier);
        }

        if (job.trigger == ScanTrigger.MANUAL) {
            Player requester = job.requesterId == null ? null : onlinePlayer(job.requesterId);
            if (requester != null && requester.isOnline()) {
                Map<String, String> ph = new LinkedHashMap<>();
                ph.put("tier", String.valueOf(st.tier));
                ph.put("tier_label", tierText(st.tier));
                ph.put("score", String.valueOf(score));
                ph.put("roof", roofOk ? "충족" : "미달");
                ph.put("coverage", String.valueOf(Math.round(coverage * 100.0)));
                ph.put("light", String.valueOf(anchorLight));
                send(requester, "cozy-scan-done", ph);
                if (detail.partial()) {
                    send(requester, "cozy-scan-partial", Map.of());
                }
            }
        }
    }

    private static boolean armorStandHasEquipment(ArmorStand stand) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            try {
                ItemStack item = stand.getItem(slot);
                if (item != null && !item.getType().isAir()) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // 슬롯 미지원 등은 무시
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 외출 보너스 4종
    // ------------------------------------------------------------------

    public CozyBoon activeBoonOf(CozyStatus st) {
        if (st == null || !st.isBoonActive(System.currentTimeMillis())) {
            return null;
        }
        return CozyBoon.byId(st.boonType);
    }

    public int usesToday(CozyStatus st) {
        return st == null ? 0 : st.usesOnDay(currentDayKey());
    }

    public int remainingUses(CozyStatus st) {
        return Math.max(0, boonDailyUses() - usesToday(st));
    }

    /** 발동 가능 여부와 막는 사유 키(가능하면 null). GUI 표시용. */
    public String boonBlockReason(CozyStatus st, CozyBoon boon) {
        if (boon == null) {
            return "cozy-boon-locked";
        }
        if (st == null) {
            return "cozy-boon-locked";
        }
        if (st.tier < boonMinTier()) {
            return "cozy-boon-locked";
        }
        if (st.tier < minTierFor(boon)) {
            return "cozy-boon-tier-locked";
        }
        if (remainingUses(st) <= 0) {
            return "cozy-boon-limit";
        }
        if (!st.boonReady) {
            return "cozy-boon-not-charged";
        }
        return null;
    }

    /**
     * 외출 보너스 선택 — Lv.2+ 본인 구역 · 취침 충전(boon_ready) · 오늘 {@code daily-uses} 미만.
     * 선택하면 충전 플래그가 소모되고 오늘 사용 횟수가 1 증가합니다.
     */
    public boolean activateBoon(Player player, CozyBoon boon) {
        if (player == null || boon == null) {
            return false;
        }
        if (!enabled()) {
            send(player, "cozy-disabled", Map.of());
            return false;
        }
        Zone zone = findCozyZone(player);
        CozyStatus st = zone == null ? null : statusOf(zone);
        if (st == null) {
            send(player, "cozy-boon-locked", Map.of("min_tier", String.valueOf(boonMinTier())));
            return false;
        }
        String reason = boonBlockReason(st, boon);
        if (reason != null) {
            Map<String, String> ph = new LinkedHashMap<>();
            ph.put("boon", boon.displayName());
            ph.put("min_tier", String.valueOf(minTierFor(boon)));
            ph.put("limit", String.valueOf(boonDailyUses()));
            ph.put("required_tier", String.valueOf(boonMinTier()));
            send(player, reason, ph);
            return false;
        }
        long now = System.currentTimeMillis();
        String today = currentDayKey();
        int used = st.usesOnDay(today);
        int limit = boonDailyUses();
        int durationSeconds = durationSecondsFor(st.tier);
        removeBoonEffects(player);
        st.boonType = boon.id();
        st.boonExpiresAt = now + durationSeconds * 1000L;
        st.boonDayKey = today;
        st.boonUsesToday = used + 1;
        st.boonReady = false;
        save(st);
        applyBoonEffects(player, boon);
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("boon", boon.displayName());
        ph.put("minutes", String.valueOf(Math.max(1, durationSeconds / 60)));
        ph.put("remaining", String.valueOf(Math.max(0, limit - (used + 1))));
        ph.put("limit", String.valueOf(limit));
        send(player, "cozy-boon-activated", ph);
        return true;
    }

    /** 활성 보너스 여부(만료 전). */
    public boolean isBoonActive(UUID playerId, CozyBoon boon) {
        if (playerId == null || boon == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        for (CozyStatus st : statuses.values()) {
            if (playerId.equals(st.ownerUuid) && st.isBoonActive(now) && boon.id().equalsIgnoreCase(st.boonType)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasActiveBoon(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        for (CozyStatus st : statuses.values()) {
            if (playerId.equals(st.ownerUuid) && st.isBoonActive(now)) {
                return true;
            }
        }
        return false;
    }

    public CozyBoon activeBoon(UUID playerId) {
        if (playerId == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        for (CozyStatus st : statuses.values()) {
            if (playerId.equals(st.ownerUuid) && st.isBoonActive(now)) {
                return CozyBoon.byId(st.boonType);
            }
        }
        return null;
    }

    /** 활성 보너스 남은 시간(ms) — 없으면 0. */
    public long boonRemainingMillis(UUID playerId) {
        if (playerId == null) {
            return 0L;
        }
        long now = System.currentTimeMillis();
        long max = 0L;
        for (CozyStatus st : statuses.values()) {
            if (playerId.equals(st.ownerUuid) && st.isBoonActive(now)) {
                max = Math.max(max, st.boonRemainingMillis(now));
            }
        }
        return max;
    }

    /**
     * 활성 외출 보너스 해제 API — RoyRPG 탑 입장 훅에서 호출합니다.
     * {@code cozy.boon.remove-in-tower: false}이면 아무것도 하지 않습니다.
     */
    @Override
    public boolean clearActiveBoon(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        if (!boonRemoveInTower()) {
            return false;
        }
        return clearActiveBoonInternal(playerId, null);
    }

    private boolean clearActiveBoonInternal(UUID playerId, String messageKey) {
        if (playerId == null) {
            return false;
        }
        boolean cleared = false;
        CozyBoon clearedBoon = null;
        for (CozyStatus st : statuses.values()) {
            if (!playerId.equals(st.ownerUuid) || st.boonType == null) {
                continue;
            }
            clearedBoon = CozyBoon.byId(st.boonType);
            st.boonType = null;
            st.boonExpiresAt = 0L;
            save(st);
            cleared = true;
        }
        Player player = onlinePlayer(playerId);
        if (player != null) {
            removeBoonEffects(player);
            xpFraction.remove(playerId);
            if (cleared && messageKey != null) {
                Map<String, String> ph = new LinkedHashMap<>();
                ph.put("boon", clearedBoon == null ? "외출 보너스" : clearedBoon.displayName());
                send(player, messageKey, ph);
            }
        }
        return cleared;
    }

    /** 만료된 외출 보너스 정리(1초 주기 태스크 + 자동 검증용). 처리 건수 반환. */
    public int expireSweep() {
        long now = System.currentTimeMillis();
        int expired = 0;
        for (Integer zoneId : new ArrayList<>(statuses.keySet())) {
            if (zoneService() == null || zoneService().zoneById(zoneId) == null) {
                statuses.remove(zoneId);
                ScanJob stale = activeScans.get(zoneId);
                if (stale != null) {
                    stale.cancel();
                }
                continue;
            }
            CozyStatus st = statuses.get(zoneId);
            if (st == null || st.boonType == null) {
                continue;
            }
            if (st.boonExpiresAt > now) {
                continue;
            }
            CozyBoon boon = CozyBoon.byId(st.boonType);
            st.boonType = null;
            st.boonExpiresAt = 0L;
            save(st);
            expired++;
            Player owner = onlinePlayer(st.ownerUuid);
            if (owner != null && owner.isOnline()) {
                removeBoonEffects(owner);
                xpFraction.remove(st.ownerUuid);
                Map<String, String> ph = new LinkedHashMap<>();
                ph.put("boon", boon == null ? "외출 보너스" : boon.displayName());
                send(owner, "cozy-boon-expired", ph);
            }
        }
        return expired;
    }

    private void expireSweepSafe() {
        try {
            expireSweep();
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "아늑함 외출 보너스 만료 정리 실패", ex);
        }
    }

    // ------------------------------------------------------------------
    // 보너스 효과(속성 · 경험치 · 허기 · 피해)
    // ------------------------------------------------------------------

    public void applyBoonEffects(Player player, CozyBoon boon) {
        if (player == null) {
            return;
        }
        removeBoonEffects(player);
        if (boon == null) {
            return;
        }
        try {
            switch (boon) {
                case ATTACK -> addModifier(player, Attribute.ATTACK_DAMAGE, attackModifierKey,
                        boonAttackPercent() / 100.0, AttributeModifier.Operation.ADD_SCALAR);
                case DEFENSE -> addModifier(player, Attribute.MAX_HEALTH, defenseModifierKey,
                        boonDefenseMaxHealth(), AttributeModifier.Operation.ADD_NUMBER);
                case MOBILITY -> addModifier(player, Attribute.MOVEMENT_SPEED, mobilityModifierKey,
                        boonMobilitySpeedPercent() / 100.0, AttributeModifier.Operation.ADD_SCALAR);
                case XP -> {
                    // 경험치 보너스는 PlayerExpChangeEvent 처리로 적용합니다.
                }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "외출 보너스 속성 적용 실패: " + player.getName(), ex);
        }
    }

    public void removeBoonEffects(Player player) {
        if (player == null) {
            return;
        }
        removeModifier(player, Attribute.ATTACK_DAMAGE, attackModifierKey);
        removeModifier(player, Attribute.MAX_HEALTH, defenseModifierKey);
        removeModifier(player, Attribute.MOVEMENT_SPEED, mobilityModifierKey);
    }

    private static void addModifier(Player player, Attribute attribute, NamespacedKey key, double amount,
                                    AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        instance.removeModifier(key);
        instance.addTransientModifier(new AttributeModifier(key, amount, operation));
    }

    private static void removeModifier(Player player, Attribute attribute, NamespacedKey key) {
        try {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null) {
                instance.removeModifier(key);
            }
        } catch (RuntimeException ignored) {
            // 속성 제거 실패가 다른 처리를 막지 않게
        }
    }

    /** 경험치 획득 +10% — 양수 경험치에 ×1.10, 소수점은 누적해 누락을 방지합니다. */
    public boolean handleExpChange(Player player, PlayerExpChangeEvent event) {
        if (player == null || event == null || event.getAmount() <= 0) {
            return false;
        }
        if (!isBoonActive(player.getUniqueId(), CozyBoon.XP)) {
            return false;
        }
        double percent = boonXpPercent();
        if (percent <= 0.0) {
            return false;
        }
        UUID id = player.getUniqueId();
        double total = event.getAmount() * (1.0 + percent / 100.0) + xpFraction.getOrDefault(id, 0.0);
        int newAmount = (int) Math.floor(total + 1e-9);
        double fraction = Math.max(0.0, total - newAmount);
        xpFraction.put(id, fraction);
        event.setAmount(newAmount);
        return true;
    }

    /** 허기 감소 -20% — 탈진(exhaustion) 증가량을 0.8배로 줄입니다. */
    public boolean handleExhaustion(Player player, EntityExhaustionEvent event) {
        if (player == null || event == null) {
            return false;
        }
        if (!isBoonActive(player.getUniqueId(), CozyBoon.MOBILITY)) {
            return false;
        }
        double percent = boonMobilityHungerReductionPercent();
        if (percent <= 0.0) {
            return false;
        }
        event.setExhaustion((float) (event.getExhaustion() * (1.0 - percent / 100.0)));
        return true;
    }

    /** 받는 피해 -5% — DEFENSE 보너스 활성 중 플레이어가 받는 피해를 곱합니다. */
    public boolean handleDamage(Player player, EntityDamageEvent event) {
        if (player == null || event == null) {
            return false;
        }
        if (!isBoonActive(player.getUniqueId(), CozyBoon.DEFENSE)) {
            return false;
        }
        double percent = boonDefenseDamageReductionPercent();
        if (percent <= 0.0) {
            return false;
        }
        event.setDamage(event.getDamage() * (1.0 - percent / 100.0));
        return true;
    }

    // ------------------------------------------------------------------
    // 접속 · 퇴장 · 사망
    // ------------------------------------------------------------------

    public void handleJoin(Player player) {
        if (player == null || !enabled()) {
            return;
        }
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        for (CozyStatus st : statuses.values()) {
            if (!id.equals(st.ownerUuid) || st.boonType == null) {
                continue;
            }
            if (st.boonExpiresAt > now) {
                CozyBoon boon = CozyBoon.byId(st.boonType);
                if (boon != null) {
                    applyBoonEffects(player, boon);
                } else {
                    st.boonType = null;
                    st.boonExpiresAt = 0L;
                    save(st);
                }
            } else {
                st.boonType = null;
                st.boonExpiresAt = 0L;
                save(st);
            }
        }
        maybeFirstEntryScan(player);
    }

    public void handleQuit(Player player) {
        if (player == null) {
            return;
        }
        removeBoonEffects(player);
        xpFraction.remove(player.getUniqueId());
    }

    public void handleDeath(Player player) {
        if (player == null) {
            return;
        }
        xpFraction.remove(player.getUniqueId());
        clearActiveBoonInternal(player.getUniqueId(), "cozy-boon-cleared");
    }

    // ------------------------------------------------------------------
    // CozyApi
    // ------------------------------------------------------------------

    @Override
    public int getHouseTier(UUID playerId) {
        if (playerId == null || !enabled() || zoneService() == null) {
            return 0;
        }
        Player online = onlinePlayer(playerId);
        if (online != null) {
            Zone here = zoneService().zoneAt(online.getLocation());
            if (here != null && (here.isOwner(playerId) || zoneService().member(here.id(), playerId) != null)) {
                CozyStatus st = statuses.get(here.id());
                return st == null ? 0 : clampTier(st.tier);
            }
        }
        Zone own = ownedZoneInCozyWorlds(playerId);
        if (own == null) {
            return 0;
        }
        CozyStatus st = statuses.get(own.id());
        return st == null ? 0 : clampTier(st.tier);
    }

    @Override
    public double getCampfireMultiplier(UUID playerId) {
        if (playerId == null || !enabled() || zoneService() == null) {
            return 1.0;
        }
        Player online = onlinePlayer(playerId);
        if (online == null) {
            return 1.0;
        }
        Zone zone = zoneService().zoneAt(online.getLocation());
        if (zone == null) {
            return 1.0;
        }
        if (!zone.isOwner(playerId) && zoneService().member(zone.id(), playerId) == null) {
            return 1.0;
        }
        CozyStatus st = statuses.get(zone.id());
        int tier = st == null ? 0 : clampTier(st.tier);
        return restMultiplier(tier);
    }

    // ------------------------------------------------------------------
    // 관리자 (/roycore cozy info · set-tier)
    // ------------------------------------------------------------------

    public void sendInfo(org.bukkit.command.CommandSender sender, UUID ownerUuid, String ownerName) {
        Zone zone = ownedZoneInCozyWorlds(ownerUuid);
        if (zone == null) {
            send(sender, "player-not-found", Map.of("player", ownerName == null ? "?" : ownerName));
            return;
        }
        CozyStatus st = statuses.get(zone.id());
        if (st == null) {
            st = statusOf(zone);
        }
        if (st == null) {
            send(sender, "cozy-db-error", Map.of());
            return;
        }
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("player", ownerName == null ? zone.ownerName() : ownerName);
        ph.put("world", zone.world());
        ph.put("tier", String.valueOf(st.tier));
        ph.put("tier_label", tierText(st.tier));
        ph.put("score", String.valueOf(st.score));
        ph.put("anchor", st.hasAnchor() ? (st.anchorX + ", " + st.anchorY + ", " + st.anchorZ) : "미등록");
        ph.put("roof", st.hasRoof ? "충족" : "미달");
        ph.put("boon", st.boonType == null ? "없음" : st.boonType);
        ph.put("used", String.valueOf(usesToday(st)));
        ph.put("limit", String.valueOf(boonDailyUses()));
        ph.put("ready", st.boonReady ? "충전됨" : "없음");
        send(sender, "cozy-info", ph);
    }

    public boolean setTierByAdmin(UUID ownerUuid, int tier) {
        if (ownerUuid == null) {
            return false;
        }
        Zone zone = ownedZoneInCozyWorlds(ownerUuid);
        if (zone == null) {
            return false;
        }
        CozyStatus st = statusOf(zone);
        if (st == null) {
            return false;
        }
        st.tier = clampTier(tier);
        save(st);
        if (plugin.getTitleService() != null) {
            plugin.getTitleService().onCozyTier(ownerUuid, st.tier);
        }
        return true;
    }

    // ------------------------------------------------------------------
    // 공용 헬퍼
    // ------------------------------------------------------------------

    public void send(org.bukkit.command.CommandSender sender, String key, Map<String, String> placeholders) {
        if (sender == null) {
            return;
        }
        try {
            plugin.configManager().send(sender, key, placeholders == null ? Map.of() : placeholders);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.FINE, "아늑함 메시지 전송 실패: " + key, ex);
        }
    }

    /** 보너스 요약 문구(설정 수치 반영). */
    public String boonSummary(CozyBoon boon) {
        if (boon == null) {
            return "";
        }
        String text = boon.summaryTemplate();
        text = text.replace("{value}", switch (boon) {
            case ATTACK -> trimNumber(boonAttackPercent());
            case DEFENSE -> trimNumber(boonDefenseDamageReductionPercent());
            case MOBILITY -> trimNumber(boonMobilitySpeedPercent());
            case XP -> trimNumber(boonXpPercent());
        });
        text = text.replace("{hp}", trimNumber(boonDefenseMaxHealth()));
        text = text.replace("{hunger}", trimNumber(boonMobilityHungerReductionPercent()));
        return text;
    }

    public static String trimNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-9) {
            return String.valueOf((long) Math.rint(value));
        }
        String s = String.format(Locale.ROOT, "%.2f", value);
        while (s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.endsWith(".")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    public static String formatDuration(long millis) {
        long totalSeconds = Math.max(0L, millis / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return String.format("%02d:%02d", minutes, seconds);
    }

    public static int clampTier(int tier) {
        return Math.max(TIER_MIN, Math.min(TIER_MAX, tier));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clampD(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    /** 플레이어 입력을 자리표시자에 넣을 때 MiniMessage 이스케이프. */
    public static String escape(String raw) {
        return Text.escapeTags(raw == null ? "" : raw);
    }
}
