package com.roy.roycore.fish;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.attendance.AttendanceService;
import com.roy.roycore.config.ConfigManager;
import com.roy.roycore.title.TitleService;
import com.roy.roycore.util.Text;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * RoyCore 1.8.1 — 낚시 대어(cm) 기록 & 깜짝 낚임 서비스.
 *
 * <ul>
 *   <li><b>길이 분포</b>: {@code min + (max - min) * u^exponent} (u=0..1 균등, exponent 기본 2.0) —
 *       작은 쪽에 몰리고 큰 물고기일수록 급격히 드물어집니다(대어 약 5%, 전설어 약 1%).</li>
 *   <li><b>등급</b>: 어종 범위 안 비율 {@code big-percentile}(0.90) 이상 = 대어, {@code legendary-percentile}(0.98) 이상 = 전설어.</li>
 *   <li><b>기록</b>: DB {@code roycore_fish_records}(개인·어종별 최고 cm · 누적 마릿수) ·
 *       {@code roycore_fish_server_records}(어종별 서버 최고 기록 1명).</li>
 *   <li><b>깜짝 낚임</b>: 확률 {@code fishing.bonus-drops.chance}(기본 4%)로 코인 인플레 없는 소소한 보상 1개.
 *       열린 물({@code open-water}) 확인 + 플레이어별 쿨다운({@code bonus-cooldown-seconds}, 기본 30초).
 *       인벤이 가득 차면 출석 대기 보관함({@link AttendanceService#grantItemsSafely})으로 폴백합니다.</li>
 * </ul>
 */
public final class FishService {
    private static final Map<String, String> BONUS_LABELS = Map.of(
            "golden_apple", "황금 사과",
            "return_scroll", "귀환 주문서",
            "ego_fragment", "에고 파편",
            "name_tag", "네임태그",
            "experience_bottle", "경험치 병",
            "golden_carrot", "황금 당근"
    );

    /** TOP 목록 한 줄. */
    public record TopEntry(int rank, UUID playerUuid, String playerName, double bestCm, FishRarity rarity) {
    }

    /** 깜짝 낚임으로 지급한 보상 1종. */
    public record BonusDrop(String key, String displayName, List<ItemStack> items) {
    }

    private final RoyCorePlugin plugin;
    private final java.util.Random random = new java.util.Random();
    private Consumer<Component> broadcaster = Bukkit::broadcast;

    private volatile boolean enabled = true;
    private volatile boolean announceServerRecord = true;
    private volatile boolean announceFirstRecord = true;
    private volatile double exponent = 2.0;
    private volatile double bigPercentile = 0.90;
    private volatile double legendaryPercentile = 0.98;
    private volatile Map<FishSpecies, double[]> ranges = defaultRanges();
    private volatile boolean bonusEnabled = true;
    private volatile double bonusChance = 0.04;
    private volatile boolean bonusOpenWater = true;
    private volatile long bonusCooldownSeconds = 30L;
    private volatile Map<String, Double> bonusWeights = new LinkedHashMap<>();

    private final Map<UUID, Map<FishSpecies, FishRecord>> personal = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<FishSpecies, ServerFishRecord> serverRecords = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Long> bonusCooldownUntil = new java.util.concurrent.ConcurrentHashMap<>();

    public FishService(RoyCorePlugin plugin) {
        this.plugin = plugin;
        reloadSettings();
    }

    private static Map<FishSpecies, double[]> defaultRanges() {
        Map<FishSpecies, double[]> map = new EnumMap<>(FishSpecies.class);
        for (FishSpecies species : FishSpecies.values()) {
            map.put(species, new double[]{species.defaultMinCm(), species.defaultMaxCm()});
        }
        return map;
    }

    // ------------------------------------------------------------------
    // 설정
    // ------------------------------------------------------------------

    public void reloadSettings() {
        ConfigManager cfg = plugin.configManager();
        enabled = cfg.getBoolean("fishing.enabled", true);
        announceServerRecord = cfg.getBoolean("fishing.announce-server-record", true);
        announceFirstRecord = cfg.getBoolean("fishing.announce-first-record", true);
        exponent = clamp(cfg.getDouble("fishing.distribution.exponent", 2.0), 1.0, 10.0);
        bigPercentile = clamp(cfg.getDouble("fishing.rarity.big-percentile", 0.90), 0.01, 1.0);
        legendaryPercentile = clamp(cfg.getDouble("fishing.rarity.legendary-percentile", 0.98), 0.01, 1.0);
        if (legendaryPercentile < bigPercentile) {
            legendaryPercentile = bigPercentile;
        }
        Map<FishSpecies, double[]> loadedRanges = new EnumMap<>(FishSpecies.class);
        for (FishSpecies species : FishSpecies.values()) {
            double min = cfg.getDouble("fishing.species." + species.id() + ".min-cm", species.defaultMinCm());
            double max = cfg.getDouble("fishing.species." + species.id() + ".max-cm", species.defaultMaxCm());
            if (!(max > min) || !Double.isFinite(min) || !Double.isFinite(max)) {
                min = species.defaultMinCm();
                max = species.defaultMaxCm();
            }
            loadedRanges.put(species, new double[]{min, max});
        }
        ranges = loadedRanges;

        bonusEnabled = cfg.getBoolean("fishing.bonus-drops.enabled", true);
        bonusChance = clamp(cfg.getDouble("fishing.bonus-drops.chance", 0.04), 0.0, 1.0);
        bonusOpenWater = cfg.getBoolean("fishing.bonus-drops.open-water", true);
        bonusCooldownSeconds = Math.max(0L, cfg.getLong("fishing.bonus-drops.bonus-cooldown-seconds", 30L));
        Map<String, Double> weights = new LinkedHashMap<>();
        for (String key : List.of("golden_apple", "return_scroll", "ego_fragment", "name_tag", "experience_bottle", "golden_carrot")) {
            double weight = cfg.getDouble("fishing.bonus-drops.weights." + key, -1.0);
            if (weight < 0.0) {
                // config에 항목이 없으면 기본 가중치(아래 기본값)를 씁니다.
                weight = defaultWeight(key);
            }
            if (weight > 0.0) {
                weights.put(key, weight);
            }
        }
        bonusWeights = weights;
    }

    private static double defaultWeight(String key) {
        return switch (key) {
            case "golden_apple" -> 30.0;
            case "return_scroll" -> 25.0;
            case "ego_fragment" -> 10.0;
            case "name_tag" -> 15.0;
            case "experience_bottle" -> 10.0;
            case "golden_carrot" -> 10.0;
            default -> 0.0;
        };
    }

    public boolean enabled() {
        return enabled;
    }

    public boolean announceServerRecord() {
        return announceServerRecord;
    }

    public boolean announceFirstRecord() {
        return announceFirstRecord;
    }

    public double exponent() {
        return exponent;
    }

    public double bigPercentile() {
        return bigPercentile;
    }

    public double legendaryPercentile() {
        return legendaryPercentile;
    }

    public double minCm(FishSpecies species) {
        double[] range = ranges.get(species);
        return range == null ? species.defaultMinCm() : range[0];
    }

    public double maxCm(FishSpecies species) {
        double[] range = ranges.get(species);
        return range == null ? species.defaultMaxCm() : range[1];
    }

    public boolean bonusEnabled() {
        return bonusEnabled;
    }

    public double bonusChance() {
        return bonusChance;
    }

    public boolean bonusOpenWater() {
        return bonusOpenWater;
    }

    public long bonusCooldownSeconds() {
        return bonusCooldownSeconds;
    }

    public Map<String, Double> bonusWeights() {
        return Map.copyOf(bonusWeights);
    }

    /** 자동 검증에서 서버 전체 방송을 가로채기 위한 설정(기본은 {@link Bukkit#broadcast}). */
    public void setBroadcaster(Consumer<Component> broadcaster) {
        this.broadcaster = broadcaster == null ? Bukkit::broadcast : broadcaster;
    }

    // ------------------------------------------------------------------
    // DB 로드
    // ------------------------------------------------------------------

    public void load() {
        personal.clear();
        serverRecords.clear();
        bonusCooldownUntil.clear();
        try {
            plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT uuid, player_name, species, best_cm, best_at, catch_count FROM roycore_fish_records");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        UUID uuid = parseUuid(rs.getString("uuid"));
                        FishSpecies species = FishSpecies.fromId(rs.getString("species"));
                        if (uuid == null || species == null) {
                            continue;
                        }
                        FishRecord record = new FishRecord(
                                uuid,
                                rs.getString("player_name") == null ? "?" : rs.getString("player_name"),
                                species,
                                rs.getDouble("best_cm"),
                                rs.getLong("best_at"),
                                rs.getInt("catch_count"));
                        personal.computeIfAbsent(uuid, k -> new EnumMap<>(FishSpecies.class)).put(species, record);
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT species, best_cm, holder_uuid, holder_name, achieved_at FROM roycore_fish_server_records");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        FishSpecies species = FishSpecies.fromId(rs.getString("species"));
                        if (species == null) {
                            continue;
                        }
                        serverRecords.put(species, new ServerFishRecord(
                                species,
                                rs.getDouble("best_cm"),
                                parseUuid(rs.getString("holder_uuid")),
                                rs.getString("holder_name") == null ? "?" : rs.getString("holder_name"),
                                rs.getLong("achieved_at")));
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "낚시 기록 불러오기 실패", ex);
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
    // 조회
    // ------------------------------------------------------------------

    public FishRecord personalRecord(UUID uuid, FishSpecies species) {
        if (uuid == null || species == null) {
            return null;
        }
        Map<FishSpecies, FishRecord> map = personal.get(uuid);
        return map == null ? null : map.get(species);
    }

    public ServerFishRecord serverRecord(FishSpecies species) {
        return species == null ? null : serverRecords.get(species);
    }

    public int catchCount(UUID uuid, FishSpecies species) {
        FishRecord record = personalRecord(uuid, species);
        return record == null ? 0 : record.catchCount();
    }

    /** 해당 어종의 개인 최고 기록 상위 {@code limit}명. */
    public List<TopEntry> top(FishSpecies species, int limit) {
        List<FishRecord> rows = new ArrayList<>();
        if (species != null) {
            for (Map<FishSpecies, FishRecord> map : personal.values()) {
                FishRecord record = map.get(species);
                if (record != null) {
                    rows.add(record);
                }
            }
        }
        rows.sort(Comparator.comparingDouble(FishRecord::bestCm).reversed()
                .thenComparingLong(FishRecord::bestAt));
        int max = Math.max(0, Math.min(limit, rows.size()));
        List<TopEntry> result = new ArrayList<>(max);
        for (int i = 0; i < max; i++) {
            FishRecord r = rows.get(i);
            result.add(new TopEntry(i + 1, r.playerUuid(), r.playerName(), r.bestCm(), rarityOf(species, r.bestCm())));
        }
        return result;
    }

    public int recordCount() {
        int count = 0;
        for (Map<FishSpecies, FishRecord> map : personal.values()) {
            count += map.size();
        }
        return count;
    }

    public int serverRecordCount() {
        return serverRecords.size();
    }

    // ------------------------------------------------------------------
    // 길이·등급 계산
    // ------------------------------------------------------------------

    /** 0.1 cm 단위로 반올림. */
    public static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    public static String formatCm(double cm) {
        return String.format(Locale.ROOT, "%.1f", round1(cm));
    }

    /** 어종 범위 안 비율(0..1)로 등급을 정합니다. */
    public FishRarity rarityOf(FishSpecies species, double cm) {
        double min = minCm(species);
        double max = maxCm(species);
        double frac = max <= min ? 1.0 : clamp((cm - min) / (max - min), 0.0, 1.0);
        if (frac >= legendaryPercentile) {
            return FishRarity.LEGENDARY;
        }
        if (frac >= bigPercentile) {
            return FishRarity.BIG;
        }
        return FishRarity.NORMAL;
    }

    /** 분포(제곱 편향)로 길이를 하나 뽑습니다 — 0.1 cm 단위. */
    public double rollCm(FishSpecies species) {
        return rollCm(species, random);
    }

    /** 시드 고정 난수로 길이를 뽑습니다(자동 검증용). */
    public double rollCm(FishSpecies species, java.util.Random rng) {
        double min = minCm(species);
        double max = maxCm(species);
        double u = Math.max(0.0, Math.min(0.999999999, rng.nextDouble()));
        double frac = Math.pow(u, exponent);
        return round1(min + (max - min) * frac);
    }

    private static double clamp(double value, double min, double max) {
        if (Double.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    /** 등급의 색 포함 MiniMessage 문자열 (config messages.* 우선). */
    public String rarityTag(FishRarity rarity) {
        if (rarity == null) {
            return "";
        }
        return plugin.configManager().getString("messages." + rarity.messageKey(), rarity.defaultMini());
    }

    // ------------------------------------------------------------------
    // 기록 저장
    // ------------------------------------------------------------------

    /**
     * 낚시 한 번을 기록합니다. 개인 최고 기록·누적 마릿수·서버 최고 기록을 갱신하고,
     * 서버 신기록이면 방송하며, 칭호 조건(첫 기록·대어·서버 신기록)을 확인합니다.
     * DB 오류 시 null.
     */
    public FishCatchResult recordCatch(Player player, FishSpecies species, double rawCm) {
        if (player == null || species == null || !enabled) {
            return null;
        }
        double cm = round1(clamp(rawCm, minCm(species), maxCm(species)));
        FishRarity rarity = rarityOf(species, cm);
        long now = System.currentTimeMillis();
        UUID uuid = player.getUniqueId();
        String name = player.getName() == null ? "?" : player.getName();

        FishRecord prev = personalRecord(uuid, species);
        ServerFishRecord prevServer = serverRecords.get(species);
        boolean hadAnyRecordBefore = personal.values().stream().anyMatch(m -> !m.isEmpty());
        boolean newPersonal = prev == null || cm > prev.bestCm() + 1e-9;
        boolean newServer = prevServer == null || cm > prevServer.bestCm() + 1e-9;
        boolean firstServer = newServer && prevServer == null;

        FishRecord updated = new FishRecord(
                uuid,
                name,
                species,
                newPersonal ? cm : prev.bestCm(),
                newPersonal ? now : prev.bestAt(),
                (prev == null ? 0 : prev.catchCount()) + 1);
        ServerFishRecord updatedServer = newServer
                ? new ServerFishRecord(species, cm, uuid, name, now)
                : prevServer;

        try {
            plugin.getDatabaseManager().transaction(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_fish_records(uuid, player_name, species, best_cm, best_at, catch_count) "
                                + "VALUES(?, ?, ?, ?, ?, 1) "
                                + "ON CONFLICT(uuid, species) DO UPDATE SET "
                                + "player_name = excluded.player_name, "
                                + "best_cm = CASE WHEN excluded.best_cm > roycore_fish_records.best_cm "
                                + "THEN excluded.best_cm ELSE roycore_fish_records.best_cm END, "
                                + "best_at = CASE WHEN excluded.best_cm > roycore_fish_records.best_cm "
                                + "THEN excluded.best_at ELSE roycore_fish_records.best_at END, "
                                + "catch_count = roycore_fish_records.catch_count + 1")) {
                    ps.setString(1, uuid.toString());
                    ps.setString(2, name);
                    ps.setString(3, species.id());
                    ps.setDouble(4, newPersonal ? cm : prev.bestCm());
                    ps.setLong(5, newPersonal ? now : prev.bestAt());
                    ps.executeUpdate();
                }
                if (newServer && updatedServer != null) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO roycore_fish_server_records(species, best_cm, holder_uuid, holder_name, achieved_at) "
                                    + "VALUES(?, ?, ?, ?, ?) "
                                    + "ON CONFLICT(species) DO UPDATE SET best_cm = excluded.best_cm, "
                                    + "holder_uuid = excluded.holder_uuid, holder_name = excluded.holder_name, "
                                    + "achieved_at = excluded.achieved_at")) {
                        ps.setString(1, species.id());
                        ps.setDouble(2, updatedServer.bestCm());
                        ps.setString(3, updatedServer.holderUuid() == null ? null : updatedServer.holderUuid().toString());
                        ps.setString(4, updatedServer.holderName());
                        ps.setLong(5, updatedServer.achievedAt());
                        ps.executeUpdate();
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "낚시 기록 저장 실패: player=" + name + ", species=" + species.id(), ex);
            return null;
        }

        personal.computeIfAbsent(uuid, k -> new EnumMap<>(FishSpecies.class)).put(species, updated);
        if (newServer) {
            serverRecords.put(species, updatedServer);
        }

        FishCatchResult result = new FishCatchResult(
                species,
                cm,
                rarity,
                newPersonal,
                prev == null ? -1.0 : prev.bestCm(),
                updated.catchCount(),
                newServer,
                firstServer,
                prevServer == null ? -1.0 : prevServer.bestCm(),
                prevServer == null ? null : prevServer.holderName());

        ConfigManager cfg = plugin.configManager();
        if (newServer && announceServerRecord && (!firstServer || announceFirstRecord)) {
            Map<String, String> ph = new LinkedHashMap<>();
            ph.put("player", name);
            ph.put("species", species.displayName());
            ph.put("cm", formatCm(cm));
            ph.put("rarity", rarityTag(rarity));
            Component message = cfg.msg("fish-server-record-broadcast", ph);
            if (message != null) {
                broadcaster.accept(message);
            }
        }
        if (newPersonal) {
            Map<String, String> ph = new LinkedHashMap<>();
            ph.put("species", species.displayName());
            ph.put("cm", formatCm(cm));
            ph.put("rarity", rarityTag(rarity));
            ph.put("previous", prev == null ? "—" : formatCm(prev.bestCm()));
            cfg.send(player, "fish-personal-best", ph);
        }

        TitleService titles = plugin.getTitleService();
        if (titles != null) {
            titles.onFishCatch(player, !hadAnyRecordBefore, rarity.isBig(), newServer);
        }
        return result;
    }

    /**
     * 낚인 물고기 아이템에 PDC({@code fish_length_cm}, {@code fish_species}, {@code fish_catcher})와
     * 로어(길이·등급)를 붙여 새 ItemStack으로 돌려줍니다. 기존 로어는 유지합니다.
     */
    public ItemStack decorateCaughtFish(ItemStack stack, FishSpecies species, double rawCm, Player catcher) {
        if (stack == null || species == null || catcher == null) {
            return stack;
        }
        double cm = round1(clamp(rawCm, minCm(species), maxCm(species)));
        ItemStack copy = stack.clone();
        ItemMeta meta = copy.getItemMeta();
        if (meta == null) {
            return copy;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(plugin.getKeys().fishLengthCm(), PersistentDataType.DOUBLE, cm);
        pdc.set(plugin.getKeys().fishSpecies(), PersistentDataType.STRING, species.id());
        pdc.set(plugin.getKeys().fishCatcher(), PersistentDataType.STRING, catcher.getUniqueId().toString());

        List<Component> lore = new ArrayList<>();
        List<Component> existing = meta.lore();
        if (existing != null) {
            lore.addAll(existing);
        }
        ConfigManager cfg = plugin.configManager();
        String lengthFormat = cfg.getString("messages.fish-lore-length", "<gray>📏 크기: <white>{cm} cm</white></gray>");
        String rarityFormat = cfg.getString("messages.fish-lore-rarity", "<gray>등급: {rarity}</gray>");
        lore.add(Text.parse(lengthFormat, Map.of("cm", formatCm(cm))));
        lore.add(Text.parse(rarityFormat, Map.of("rarity", rarityTag(rarityOf(species, cm)))));
        meta.lore(lore);
        copy.setItemMeta(meta);
        return copy;
    }

    /** PDC에서 길이(cm)를 읽습니다. 없으면 -1. */
    public double readLengthCm(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return -1.0;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return -1.0;
        }
        Double value = meta.getPersistentDataContainer().get(plugin.getKeys().fishLengthCm(), PersistentDataType.DOUBLE);
        return value == null ? -1.0 : value;
    }

    /** PDC에서 어종을 읽습니다. 없으면 null. */
    public FishSpecies readSpecies(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        return FishSpecies.fromId(meta.getPersistentDataContainer().get(plugin.getKeys().fishSpecies(), PersistentDataType.STRING));
    }

    /** PDC에서 낚은 사람 UUID를 읽습니다. 없으면 null. */
    public UUID readCatcher(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        return parseUuid(meta.getPersistentDataContainer().get(plugin.getKeys().fishCatcher(), PersistentDataType.STRING));
    }

    // ------------------------------------------------------------------
    // 깜짝 낚임 (bonus drops)
    // ------------------------------------------------------------------

    public long bonusCooldownRemaining(UUID uuid) {
        if (uuid == null) {
            return 0L;
        }
        Long until = bonusCooldownUntil.get(uuid);
        if (until == null) {
            return 0L;
        }
        long remaining = until - System.currentTimeMillis();
        if (remaining <= 0L) {
            bonusCooldownUntil.remove(uuid);
            return 0L;
        }
        return remaining;
    }

    public void clearBonusCooldown(UUID uuid) {
        if (uuid != null) {
            bonusCooldownUntil.remove(uuid);
        }
    }

    /**
     * 깜짝 낚임 판정·지급. 조건(활성·열린 물·쿨다운·확률)을 통과하면 보상 1종을 지급하고
     * {@code lucky_fish} 칭호 조건을 확인합니다. 지급하지 않았으면 null.
     */
    public BonusDrop tryBonusDrop(Player player, boolean inOpenWater) {
        if (!enabled || !bonusEnabled || player == null) {
            return null;
        }
        if (bonusOpenWater && !inOpenWater) {
            return null;
        }
        long now = System.currentTimeMillis();
        Long until = bonusCooldownUntil.get(player.getUniqueId());
        if (until != null && until > now) {
            return null;
        }
        if (random.nextDouble() >= bonusChance) {
            return null;
        }
        BonusDrop drop = pickBonusDrop();
        if (drop == null) {
            return null;
        }
        bonusCooldownUntil.put(player.getUniqueId(), now + bonusCooldownSeconds * 1000L);
        grantBonusItems(player, drop);
        plugin.configManager().send(player, "fish-bonus-drop", Map.of("item", drop.displayName()));
        try {
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9F, 1.4F);
        } catch (RuntimeException ignored) {
            // 소리 재생 실패 무시
        }
        TitleService titles = plugin.getTitleService();
        if (titles != null) {
            titles.onLuckyFish(player);
        }
        return drop;
    }

    private void grantBonusItems(Player player, BonusDrop drop) {
        AttendanceService attendance = plugin.getAttendanceService();
        if (attendance != null) {
            if (!attendance.grantItemsSafely(player, drop.items(), "fishing:bonus")) {
                plugin.getLogger().warning("깜짝 낚임 보상 지급 실패: player=" + player.getName() + ", item=" + drop.key());
            }
            return;
        }
        for (ItemStack item : drop.items()) {
            Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
            for (ItemStack rest : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rest);
            }
        }
    }

    /** 가중치로 보상 1종을 뽑습니다. 뽑을 수 있는 항목이 없으면 null. */
    public BonusDrop pickBonusDrop() {
        Map<String, Double> weights = bonusWeights;
        double total = 0.0;
        List<String> keys = new ArrayList<>();
        List<BonusDrop> drops = new ArrayList<>();
        for (Map.Entry<String, Double> entry : weights.entrySet()) {
            if (entry.getValue() == null || entry.getValue() <= 0.0) {
                continue;
            }
            BonusDrop drop = buildBonusDrop(entry.getKey());
            if (drop == null) {
                continue;
            }
            keys.add(entry.getKey());
            drops.add(drop);
            total += entry.getValue();
        }
        if (total <= 0.0 || drops.isEmpty()) {
            return null;
        }
        double roll = random.nextDouble() * total;
        double acc = 0.0;
        for (int i = 0; i < drops.size(); i++) {
            acc += weights.get(keys.get(i));
            if (roll < acc) {
                return drops.get(i);
            }
        }
        return drops.get(drops.size() - 1);
    }

    /** 보상 키 하나로 실제 지급 아이템을 만듭니다. 알 수 없는 키면 null. */
    public BonusDrop buildBonusDrop(String key) {
        if (key == null) {
            return null;
        }
        switch (key.toLowerCase(Locale.ROOT)) {
            case "golden_apple": {
                ItemStack item = new ItemStack(Material.GOLDEN_APPLE, 1);
                return new BonusDrop(key, BONUS_LABELS.get(key), List.of(item));
            }
            case "return_scroll": {
                if (plugin.getPortalItemFactory() == null) {
                    return null;
                }
                ItemStack scroll = plugin.getPortalItemFactory().createScroll(1);
                if (scroll == null || scroll.getType().isAir()) {
                    return null;
                }
                return new BonusDrop(key, displayNameOf(scroll, BONUS_LABELS.get(key)), List.of(scroll));
            }
            case "ego_fragment": {
                // RoyRPG가 있으면 에고 파편, 미설치·미기동·리플렉션 실패 시 네임태그로 안전 폴백.
                return egoFragmentDrop(createEgoFragment());
            }
            case "name_tag": {
                return new BonusDrop(key, BONUS_LABELS.get(key), List.of(new ItemStack(Material.NAME_TAG, 1)));
            }
            case "experience_bottle": {
                return new BonusDrop(key, BONUS_LABELS.get(key), List.of(new ItemStack(Material.EXPERIENCE_BOTTLE, 1)));
            }
            case "golden_carrot": {
                return new BonusDrop(key, BONUS_LABELS.get(key), List.of(new ItemStack(Material.GOLDEN_CARROT, 1)));
            }
            default:
                return null;
        }
    }

    /**
     * 에고 파편 보상: 에고 파편 아이템이 있으면 그대로, 없으면(미설치·실패) 네임태그로 안전 폴백합니다.
     */
    public BonusDrop egoFragmentDrop(ItemStack egoFragment) {
        if (egoFragment != null && !egoFragment.getType().isAir()) {
            return new BonusDrop("ego_fragment", displayNameOf(egoFragment, BONUS_LABELS.get("ego_fragment")), List.of(egoFragment));
        }
        return new BonusDrop("name_tag_fallback", "네임태그 (에고 파편 대체)", List.of(new ItemStack(Material.NAME_TAG, 1)));
    }

    private static String displayNameOf(ItemStack item, String fallback) {
        if (item != null && item.hasItemMeta()) {
            ItemMeta meta = item.getItemMeta();
            if (meta != null && meta.hasDisplayName()) {
                String plain = Text.plain(meta.displayName());
                if (plain != null && !plain.isBlank()) {
                    return plain;
                }
            }
        }
        return fallback == null ? "아이템" : fallback;
    }

    /**
     * RoyRPG 에고 파편 1개를 안전 리플렉션으로 만듭니다. RoyCore는 RoyRPG를 컴파일 의존하지 않습니다.
     * 미설치·미기동·API 변경·예외 시 null(호출부가 네임태그로 폴백).
     */
    private ItemStack createEgoFragment() {
        try {
            if (Bukkit.getPluginManager().getPlugin("RoyRPG") == null) {
                return null;
            }
            Class<?> pluginClass = Class.forName("com.roy.royrpg.RoyRPGPlugin");
            Object rpg = pluginClass.getMethod("instanceOrNull").invoke(null);
            if (rpg == null) {
                return null;
            }
            Object ego = pluginClass.getMethod("egoService").invoke(rpg);
            if (ego == null) {
                return null;
            }
            Object factory = ego.getClass().getMethod("items").invoke(ego);
            if (factory == null) {
                return null;
            }
            Object result = factory.getClass().getMethod("createItemStacks", String.class, int.class)
                    .invoke(factory, "fragment", 1);
            if (result instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof ItemStack stack) {
                return stack.clone();
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            plugin.getLogger().log(Level.FINE, "RoyRPG 에고 파편 생성 불가 — 네임태그로 폴백합니다: " + ex.getMessage());
        }
        return null;
    }
}
