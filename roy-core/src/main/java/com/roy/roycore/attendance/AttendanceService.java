package com.roy.roycore.attendance;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.database.DatabaseManager;
import com.roy.roycore.util.ItemUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Attendance and coin balance service backed by SQLite.
 *
 * <p>Daily rewards are credited to the SQLite balance first, so a full inventory
 * can never lose coins. Physical coin items are PDC-tagged and can only be created
 * by withdrawing from the balance (or configured rewards/purchases).</p>
 *
 * <p>Public API for sibling plugins (RoyRPG / RoyVisual):
 * {@link #getBalance(UUID)}, {@link #addCoins(UUID, String, long, String)},
 * {@link #trySpendCoins(UUID, long)}, {@link #grantItemSafely(Player, ItemStack, String)}.</p>
 */
public final class AttendanceService {
    public static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final String COIN_TAG_VERSION = "v1";
    private static final int MAX_AUTO_CONVERT_PER_LOGIN = 10_000;

    private final RoyCorePlugin plugin;
    private final DatabaseManager database;
    private final Map<UUID, AttendanceRecord> cache = new ConcurrentHashMap<>();
    private final Object lock = new Object();

    private long dailyCoins = 5L;
    private int withdrawMaxPerCommand = 576;
    private NavigableMap<Integer, MilestoneReward> milestones = new TreeMap<>();
    private boolean autoConvertEnabled;
    private long autoConvertCoinsPerGift = 100L;
    private ItemStack autoConvertReward;
    private boolean calendarMilestoneRequireNoMissed = true;

    private Material coinMaterial = Material.GOLD_NUGGET;
    private String coinDisplayName = "<gold><bold>출석 코인</bold></gold>";
    private List<String> coinLore = List.of();
    private boolean coinGlow = true;
    private int coinCustomModelData = -1;
    private int coinMaxStackSize = 64;

    public enum WithdrawResult {
        SUCCESS,
        INSUFFICIENT,
        INVALID_AMOUNT,
        ERROR
    }

    private record PendingRow(long id, byte[] data) {
    }

    public AttendanceService(RoyCorePlugin plugin, DatabaseManager database) {
        this.plugin = plugin;
        this.database = database;
    }

    // ------------------------------------------------------------------
    // Settings / lifecycle
    // ------------------------------------------------------------------

    public void load() {
        cache.clear();
    }

    public void reloadSettings() {
        var cfg = plugin.configManager();
        var raw = cfg.raw();
        dailyCoins = Math.max(0L, raw.getLong("attendance.daily-coins", 5L));
        withdrawMaxPerCommand = Math.max(1, raw.getInt("attendance.withdraw.max-per-command", 576));

        Material material = cfg.getMaterial("attendance.coin.material", Material.GOLD_NUGGET);
        if (material.isAir() || !material.isItem()) {
            plugin.getLogger().warning("attendance.coin.material이 아이템이 아니어서 GOLD_NUGGET으로 대체합니다: " + material);
            material = Material.GOLD_NUGGET;
        }
        coinMaterial = material;
        coinDisplayName = raw.getString("attendance.coin.display-name", "<gold><bold>출석 코인</bold></gold>");
        coinLore = List.copyOf(raw.getStringList("attendance.coin.lore"));
        coinGlow = raw.getBoolean("attendance.coin.glow", true);
        coinCustomModelData = raw.getInt("attendance.coin.custom-model-data", -1);
        coinMaxStackSize = Math.max(1, Math.min(64, raw.getInt("attendance.coin.max-stack-size", 64)));

        NavigableMap<Integer, MilestoneReward> parsedMilestones = new TreeMap<>();
        ConfigurationSection milestoneRoot = raw.getConfigurationSection("attendance.milestones");
        if (milestoneRoot != null) {
            for (String key : milestoneRoot.getKeys(false)) {
                int day;
                try {
                    day = Integer.parseInt(key.trim());
                } catch (NumberFormatException ex) {
                    plugin.getLogger().warning("attendance.milestones의 키 '" + key + "'가 숫자가 아니라 건너뜁니다.");
                    continue;
                }
                if (day <= 0) {
                    continue;
                }
                ConfigurationSection section = milestoneRoot.getConfigurationSection(key);
                if (section == null) {
                    continue;
                }
                long bonusCoins = Math.max(0L, section.getLong("bonus-coins", 0L));
                List<ItemStack> items = new ArrayList<>();
                for (Map<?, ?> itemMap : section.getMapList("bonus-items")) {
                    Material itemMaterial = Material.matchMaterial(ItemUtil.readString(itemMap.get("material"), "STONE"));
                    if (itemMaterial == null || itemMaterial.isAir() || !itemMaterial.isItem()) {
                        plugin.getLogger().warning("출석 마일스톤 " + day + "일 bonus-items의 Material이 올바르지 않습니다: " + itemMap.get("material"));
                        continue;
                    }
                    int amount = Math.max(1, ItemUtil.readInt(itemMap.get("amount"), 1));
                    String displayName = itemMap.get("display-name") instanceof String text ? text : null;
                    List<String> lore = ItemUtil.readStringList(itemMap.get("lore"));
                    boolean glow = ItemUtil.readBoolean(itemMap.get("glow"), false);
                    int customModelData = ItemUtil.readInt(itemMap.get("custom-model-data"), -1);
                    items.add(ItemUtil.create(
                            itemMaterial,
                            amount,
                            displayName,
                            lore,
                            glow,
                            customModelData,
                            false,
                            Map.of("day", String.valueOf(day))
                    ));
                }
                String message = section.getString("message", "");
                parsedMilestones.put(day, new MilestoneReward(day, bonusCoins, items, message));
            }
        }
        milestones = parsedMilestones;

        calendarMilestoneRequireNoMissed = raw.getBoolean("attendance.calendar.milestone-require-no-missed", true);

        autoConvertEnabled = raw.getBoolean("attendance.auto-convert.enabled", false);
        autoConvertCoinsPerGift = Math.max(1L, raw.getLong("attendance.auto-convert.coins-per-gift", 100L));
        autoConvertReward = null;
        if (autoConvertEnabled) {
            ConfigurationSection rewardSection = raw.getConfigurationSection("attendance.auto-convert.reward");
            if (rewardSection == null) {
                plugin.getLogger().warning("attendance.auto-convert.enabled=true 이지만 reward 설정이 없어 자동 교환을 끕니다.");
                autoConvertEnabled = false;
            } else {
                Material rewardMaterial = Material.matchMaterial(rewardSection.getString("material", "DIAMOND"));
                if (rewardMaterial == null || rewardMaterial.isAir() || !rewardMaterial.isItem()) {
                    plugin.getLogger().warning("attendance.auto-convert.reward.material이 올바르지 않아 자동 교환을 끕니다.");
                    autoConvertEnabled = false;
                } else {
                    autoConvertReward = ItemUtil.create(
                            rewardMaterial,
                            Math.max(1, rewardSection.getInt("amount", 1)),
                            rewardSection.getString("display-name", null),
                            rewardSection.getStringList("lore"),
                            rewardSection.getBoolean("glow", false),
                            rewardSection.getInt("custom-model-data", -1),
                            false,
                            Map.of()
                    );
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Public balance API
    // ------------------------------------------------------------------

    public AttendanceRecord getRecord(UUID playerId) {
        AttendanceRecord cached = cache.get(playerId);
        if (cached != null) {
            return cached;
        }
        synchronized (lock) {
            cached = cache.get(playerId);
            if (cached != null) {
                return cached;
            }
            try {
                AttendanceRecord loaded = database.query(conn -> selectRecord(conn, playerId));
                if (loaded != null) {
                    cache.put(playerId, loaded);
                    return loaded;
                }
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "출석 기록 조회 실패: " + playerId, ex);
            }
            return new AttendanceRecord(playerId, "", null, 0, 0, 0, 0L, 0L);
        }
    }

    public long getBalance(UUID playerId) {
        return getRecord(playerId).balance();
    }

    // ------------------------------------------------------------------
    // 1.3.0 관리자 초기화 (처음 접속한 캐릭터처럼 — 인벤토리 아이템은 건드리지 않음)
    // ------------------------------------------------------------------

    /**
     * 1.3.0 관리자 출석 초기화: 출석 기록·달력 시즌 시작일·연속/누적 출석·오늘 수령 기록을
     * '오늘 처음 접속한 캐릭터'와 똑같이 되돌립니다. 코인 잔액은 그대로 둡니다({@link #resetCoins(UUID)} 참고).
     *
     * <p>달력 상태 행을 오늘 날짜의 첫 접속일로 다시 넣기 때문에, 이후 달력 조회 시
     * 새 1시즌 1일차(TODAY)로 시작합니다. 대기 보관함(pending rewards)과 인벤토리는 건드리지 않습니다.</p>
     */
    public boolean resetAttendance(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        synchronized (lock) {
            try {
                long now = System.currentTimeMillis();
                String today = LocalDate.now(KST).toString();
                database.transaction(conn -> {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "DELETE FROM roycore_attendance_calendar WHERE player_uuid = ?")) {
                        ps.setString(1, playerId.toString());
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "DELETE FROM roycore_attendance_calendar_state WHERE player_uuid = ?")) {
                        ps.setString(1, playerId.toString());
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE roycore_attendance SET last_attendance_date = NULL, streak = 0, best_streak = 0, "
                                    + "total_days = 0, updated_at = ? WHERE player_uuid = ?")) {
                        ps.setLong(1, now);
                        ps.setString(2, playerId.toString());
                        ps.executeUpdate();
                    }
                    // 새 시즌 시작일 = 오늘(처음 접속한 날) → 재조회 시 1일차
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT OR REPLACE INTO roycore_attendance_calendar_state (player_uuid, first_join_date, updated_at) "
                                    + "VALUES (?, ?, ?)")) {
                        ps.setString(1, playerId.toString());
                        ps.setString(2, today);
                        ps.setLong(3, now);
                        ps.executeUpdate();
                    }
                    return null;
                });
                // 캐시를 비워 다음 조회가 DB의 초기화된 기록을 읽도록 합니다.
                cache.remove(playerId);
                return true;
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "출석 초기화 실패: " + playerId, ex);
                return false;
            }
        }
    }

    /** 1.3.0 관리자 코인 초기화: 출석 코인 잔액을 0으로 되돌립니다. 출석 기록·인벤토리는 건드리지 않습니다. */
    public boolean resetCoins(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        synchronized (lock) {
            try {
                long now = System.currentTimeMillis();
                database.execute(conn -> {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE roycore_attendance SET balance = 0, updated_at = ? WHERE player_uuid = ?")) {
                        ps.setLong(1, now);
                        ps.setString(2, playerId.toString());
                        ps.executeUpdate();
                    }
                });
                updateCacheBalance(playerId, 0L);
                return true;
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "코인 초기화 실패: " + playerId, ex);
                return false;
            }
        }
    }

    /** 1.3.0 관리자 전체 초기화: 출석 + 코인 잔액을 모두 0/새 1일차 상태로 되돌립니다. (인벤토리 아이템은 그대로) */
    public boolean resetAll(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        boolean attendance = resetAttendance(playerId);
        boolean coins = resetCoins(playerId);
        return attendance && coins;
    }

    public boolean addCoins(UUID playerId, long amount, String reason) {
        return addCoins(playerId, null, amount, reason);
    }

    /** Adds coins to the safe balance. Public API also used by sibling plugins. */
    public boolean addCoins(UUID playerId, String playerName, long amount, String reason) {
        if (playerId == null || amount <= 0L) {
            return false;
        }
        synchronized (lock) {
            try {
                long now = System.currentTimeMillis();
                long newBalance = database.transaction(conn -> {
                    ensureRow(conn, playerId, playerName, now);
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE roycore_attendance SET balance = balance + ?, updated_at = ? WHERE player_uuid = ?"
                    )) {
                        ps.setLong(1, amount);
                        ps.setLong(2, now);
                        ps.setString(3, playerId.toString());
                        ps.executeUpdate();
                    }
                    return selectBalance(conn, playerId);
                });
                updateCacheBalance(playerId, newBalance);
                return true;
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "출석 코인 적립 실패: " + playerId, ex);
                return false;
            }
        }
    }

    /**
     * Atomically checks and deducts coins. Returns false when balance is insufficient.
     * Public API for AttendanceShop and sibling plugins.
     */
    public boolean trySpendCoins(UUID playerId, long cost) {
        if (playerId == null || cost < 0L) {
            return false;
        }
        if (cost == 0L) {
            return true;
        }
        synchronized (lock) {
            try {
                long now = System.currentTimeMillis();
                Long newBalance = database.transaction(conn -> {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE roycore_attendance SET balance = balance - ?, updated_at = ? WHERE player_uuid = ? AND balance >= ?"
                    )) {
                        ps.setLong(1, cost);
                        ps.setLong(2, now);
                        ps.setString(3, playerId.toString());
                        ps.setLong(4, cost);
                        int updated = ps.executeUpdate();
                        if (updated == 0) {
                            return null;
                        }
                    }
                    return selectBalance(conn, playerId);
                });
                if (newBalance == null) {
                    return false;
                }
                updateCacheBalance(playerId, newBalance);
                return true;
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "출석 코인 차감 실패: " + playerId, ex);
                return false;
            }
        }
    }

    /** 출석 달력의 마일스톤(예: 7일·30일) 보너스가 '놓친 날 X 없음'을 요구하는 설정인지. */
    public boolean isCalendarMilestoneRequireNoMissed() {
        return calendarMilestoneRequireNoMissed;
    }

    /** 하루 기본 출석 코인 (달력 안내용). */
    public long getDailyCoins() {
        return dailyCoins;
    }

    /** 지정한 시즌 일차(예: 7, 30)에 설정된 마일스톤 보상. 없으면 null. */
    public MilestoneReward getMilestone(int day) {
        return milestones.get(day);
    }

    private static String safeName(String playerName) {
        return playerName == null ? "" : playerName;
    }

    private void updateCacheBalance(UUID playerId, long newBalance) {
        cache.computeIfPresent(playerId, (key, record) -> record.withBalance(newBalance));
    }

    private AttendanceRecord selectRecord(Connection conn, UUID playerId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT player_name, last_attendance_date, streak, best_streak, total_days, balance, updated_at "
                        + "FROM roycore_attendance WHERE player_uuid = ?"
        )) {
            ps.setString(1, playerId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                String dateText = rs.getString("last_attendance_date");
                LocalDate date = dateText == null || dateText.isBlank() ? null : LocalDate.parse(dateText);
                return new AttendanceRecord(
                        playerId,
                        rs.getString("player_name"),
                        date,
                        rs.getInt("streak"),
                        rs.getInt("best_streak"),
                        rs.getInt("total_days"),
                        rs.getLong("balance"),
                        rs.getLong("updated_at")
                );
            }
        }
    }

    private long selectBalance(Connection conn, UUID playerId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT balance FROM roycore_attendance WHERE player_uuid = ?"
        )) {
            ps.setString(1, playerId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong("balance") : 0L;
            }
        }
    }

    private void ensureRow(Connection conn, UUID playerId, String playerName, long now) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT OR IGNORE INTO roycore_attendance (player_uuid, player_name, last_attendance_date, streak, best_streak, total_days, balance, updated_at) "
                        + "VALUES (?, ?, NULL, 0, 0, 0, 0, ?)"
        )) {
            ps.setString(1, playerId.toString());
            ps.setString(2, playerName == null || playerName.isBlank() ? "" : playerName);
            ps.setLong(3, now);
            ps.executeUpdate();
        }
        if (playerName != null && !playerName.isBlank()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE roycore_attendance SET player_name = ?, updated_at = ? WHERE player_uuid = ? AND player_name <> ?"
            )) {
                ps.setString(1, playerName);
                ps.setLong(2, now);
                ps.setString(3, playerId.toString());
                ps.setString(4, playerName);
                ps.executeUpdate();
            }
        }
    }

    // ------------------------------------------------------------------
    // Daily attendance calendar (1~30 day season, KST)
    // ------------------------------------------------------------------

    /** 시즌(30일) 안에서의 위치 계산 결과. */
    public record CyclePosition(
            LocalDate firstJoinDate,
            LocalDate cycleStartDate,
            LocalDate cycleEndDate,
            int cycleNumber,
            int dayNum
    ) {
    }

    private record CalendarRow(String status, long claimedAt) {
    }

    /**
     * 개인 첫 접속일을 1일차로 하는 30일 시즌의 오늘 위치를 계산합니다.
     * 30일이 지나면 다음 시즌 1일차로 자동으로 넘어갑니다. (순수 계산 — 테스트 가능)
     */
    public static CyclePosition cyclePosition(LocalDate firstJoinDate, LocalDate today) {
        LocalDate day = today == null ? LocalDate.now(KST) : today;
        LocalDate first = firstJoinDate == null ? day : firstJoinDate;
        if (first.isAfter(day)) {
            first = day;
        }
        long elapsed = ChronoUnit.DAYS.between(first, day);
        long cycleIndex = Math.floorDiv(elapsed, 30L);
        LocalDate cycleStart = first.plusDays(cycleIndex * 30L);
        int dayNum = (int) (elapsed - cycleIndex * 30L) + 1;
        LocalDate cycleEnd = cycleStart.plusDays(29L);
        int cycleNumber = (int) cycleIndex + 1;
        return new CyclePosition(first, cycleStart, cycleEnd, cycleNumber, dayNum);
    }

    /** 플레이어의 첫 접속 시각(서버 기록)을 KST 날짜로 바꿉니다. 기록이 없으면 null. */
    public static LocalDate firstJoinDateOf(Player player) {
        if (player == null) {
            return null;
        }
        long firstPlayed = player.getFirstPlayed();
        if (firstPlayed <= 0L) {
            return null;
        }
        return Instant.ofEpochMilli(firstPlayed).atZone(KST).toLocalDate();
    }

    /**
     * 1.2.0부터 일일 보상은 접속 시 자동 지급되지 않고 출석 달력에서 클릭해 받습니다.
     * 이 메서드는 호환을 위해 남겨 두었으며, 달력 상태만 준비하고 보상은 지급하지 않습니다.
     */
    @Deprecated
    public AttendanceResult processDailyLogin(Player player) {
        CalendarSnapshot snapshot = getCalendar(player);
        return new AttendanceResult(
                false,
                snapshot.todayClaimed(),
                snapshot.today(),
                snapshot.streak(),
                snapshot.bestStreak(),
                snapshot.totalDays(),
                0L,
                0L,
                null,
                0,
                snapshot.balance()
        );
    }

    /** 달력 GUI/자동 오픈에서 쓰는 현재 플레이어의 달력 정보. (상태 준비 + 지난 날 X 반영) */
    public CalendarSnapshot getCalendar(Player player) {
        if (player == null) {
            throw new IllegalArgumentException("player");
        }
        return getCalendar(player.getUniqueId(), player.getName(), LocalDate.now(KST), firstJoinDateOf(player));
    }

    /**
     * 달력 정보를 조회합니다. 첫 접속일 상태가 없으면 {@code firstJoinHint}(없으면 오늘)을
     * 첫 접속일로 저장하고, 오늘 이전의 못 받은 날은 자동으로 MISSED(X)로 기록합니다.
     */
    public CalendarSnapshot getCalendar(UUID playerId, String playerName, LocalDate today, LocalDate firstJoinHint) {
        if (playerId == null) {
            throw new IllegalArgumentException("playerId");
        }
        LocalDate day = today == null ? LocalDate.now(KST) : today;
        long now = System.currentTimeMillis();
        synchronized (lock) {
            try {
                return database.transaction(conn -> {
                    LocalDate first = ensureCalendarState(conn, playerId, day, firstJoinHint, now);
                    CyclePosition pos = cyclePosition(first, day);
                    markMissedDays(conn, playerId, pos.cycleStartDate(), pos.dayNum(), now);
                    return buildSnapshot(conn, playerId, playerName, first, pos, day);
                });
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "출석 달력 조회 실패: " + playerId, ex);
                AttendanceRecord record = getRecord(playerId);
                CyclePosition pos = cyclePosition(firstJoinHint == null ? day : firstJoinHint, day);
                List<CalendarDay> fallbackDays = new ArrayList<>(30);
                for (int d = 1; d <= 30; d++) {
                    CalendarDayStatus status = d < pos.dayNum() ? CalendarDayStatus.MISSED
                            : d == pos.dayNum() ? CalendarDayStatus.TODAY : CalendarDayStatus.UPCOMING;
                    fallbackDays.add(new CalendarDay(d, pos.cycleStartDate().plusDays(d - 1L), status, 0L, milestones.containsKey(d)));
                }
                return new CalendarSnapshot(
                        playerId,
                        record.playerName().isBlank() ? safeName(playerName) : record.playerName(),
                        pos.firstJoinDate(),
                        pos.cycleStartDate(),
                        pos.cycleEndDate(),
                        pos.cycleNumber(),
                        day,
                        pos.dayNum(),
                        false,
                        0,
                        Math.max(0, pos.dayNum() - 1),
                        record.streak(),
                        record.bestStreak(),
                        record.totalDays(),
                        record.balance(),
                        List.copyOf(fallbackDays)
                );
            }
        }
    }

    /** 오늘 보상을 이미 받았는지. */
    public boolean isTodayClaimed(Player player) {
        return player != null && getCalendar(player).todayClaimed();
    }

    /** 출석 달력 GUI에서 오늘 칸을 클릭했을 때 호출하는 수령 처리. */
    public CalendarClaimResult claimToday(Player player) {
        if (player == null) {
            throw new IllegalArgumentException("player");
        }
        return claimToday(player.getUniqueId(), player.getName(), LocalDate.now(KST), firstJoinDateOf(player));
    }

    /**
     * 오늘(달력 해당 일차) 보상을 한 번만 지급합니다.
     *
     * <p>같은 트랜잭션 안에서 달력 행을 CLAIMED로 바꾸고, 기본 코인 + 마일스톤 보너스 코인을
     * 잔액에 더하며, 마일스톤 아이템은 대기 보관함에 넣습니다. 이미 오늘 받았으면
     * {@link ClaimStatus#ALREADY_CLAIMED}를 돌려주고 아무것도 지급하지 않습니다.</p>
     */
    public CalendarClaimResult claimToday(UUID playerId, String playerName, LocalDate today, LocalDate firstJoinHint) {
        if (playerId == null) {
            throw new IllegalArgumentException("playerId");
        }
        LocalDate day = today == null ? LocalDate.now(KST) : today;
        long now = System.currentTimeMillis();
        long currentDaily = dailyCoins;
        boolean currentAutoEnabled = autoConvertEnabled;
        long currentAutoThreshold = autoConvertCoinsPerGift;
        ItemStack currentAutoReward = autoConvertReward == null ? null : autoConvertReward.clone();
        NavigableMap<Integer, MilestoneReward> currentMilestones = milestones;
        boolean requireNoMissed = calendarMilestoneRequireNoMissed;

        synchronized (lock) {
            try {
                CalendarClaimResult result = database.transaction(conn -> {
                    LocalDate first = ensureCalendarState(conn, playerId, day, firstJoinHint, now);
                    CyclePosition pos = cyclePosition(first, day);
                    markMissedDays(conn, playerId, pos.cycleStartDate(), pos.dayNum(), now);

                    CalendarRow existing = selectCalendarRow(conn, playerId, pos.cycleStartDate(), pos.dayNum());
                    if (existing != null && "CLAIMED".equals(existing.status())) {
                        AttendanceRecord rec = selectRecord(conn, playerId);
                        if (rec == null) {
                            rec = new AttendanceRecord(playerId, safeName(playerName), null, 0, 0, 0, 0L, now);
                        }
                        return new CalendarClaimResult(
                                ClaimStatus.ALREADY_CLAIMED,
                                day,
                                pos.cycleStartDate(),
                                pos.cycleNumber(),
                                pos.dayNum(),
                                rec.streak(),
                                rec.bestStreak(),
                                rec.totalDays(),
                                0L,
                                0L,
                                null,
                                0,
                                rec.balance()
                        );
                    }

                    AttendanceRecord record = selectRecord(conn, playerId);
                    if (record == null || (playerName != null && !playerName.isBlank() && !playerName.equals(record.playerName()))) {
                        ensureRow(conn, playerId, playerName, now);
                        AttendanceRecord refreshed = selectRecord(conn, playerId);
                        if (refreshed != null) {
                            record = refreshed;
                        } else if (record == null) {
                            record = new AttendanceRecord(playerId, safeName(playerName), null, 0, 0, 0, 0L, now);
                        }
                    }

                    boolean sameDay = day.equals(record.lastAttendanceDate());
                    boolean consecutive = record.lastAttendanceDate() != null
                            && record.lastAttendanceDate().equals(day.minusDays(1));
                    int newStreak = sameDay ? Math.max(1, record.streak())
                            : consecutive ? record.streak() + 1 : 1;
                    int newBest = Math.max(record.bestStreak(), newStreak);
                    int newTotal = sameDay ? record.totalDays() : record.totalDays() + 1;

                    // 마일스톤: 이번 시즌 dayNum 일차가 마일스톤 날일 때.
                    // milestone-require-no-missed=true면 1일차~오늘 사이에 X(놓침)가 없을 때만 지급합니다.
                    boolean milestoneEligible = !requireNoMissed
                            || countCalendarStatus(conn, playerId, pos.cycleStartDate(), pos.dayNum(), "MISSED") == 0;
                    MilestoneReward milestone = milestoneEligible ? currentMilestones.get(pos.dayNum()) : null;
                    long milestoneCoins = milestone == null ? 0L : milestone.bonusCoins();

                    long balance = record.balance() + currentDaily + milestoneCoins;
                    int gifts = 0;
                    if (currentAutoEnabled && currentAutoReward != null && currentAutoThreshold > 0L
                            && balance >= currentAutoThreshold) {
                        long giftCount = balance / currentAutoThreshold;
                        gifts = (int) Math.min(giftCount, MAX_AUTO_CONVERT_PER_LOGIN);
                        balance -= gifts * currentAutoThreshold;
                    }

                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO roycore_attendance_calendar (player_uuid, cycle_start_date, day_num, status, claimed_at) "
                                    + "VALUES (?, ?, ?, 'CLAIMED', ?) "
                                    + "ON CONFLICT(player_uuid, cycle_start_date, day_num) "
                                    + "DO UPDATE SET status = 'CLAIMED', claimed_at = excluded.claimed_at"
                    )) {
                        ps.setString(1, playerId.toString());
                        ps.setString(2, pos.cycleStartDate().toString());
                        ps.setInt(3, pos.dayNum());
                        ps.setLong(4, now);
                        ps.executeUpdate();
                    }

                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE roycore_attendance SET player_name = ?, last_attendance_date = ?, streak = ?, best_streak = ?, "
                                    + "total_days = ?, balance = ?, updated_at = ? WHERE player_uuid = ?"
                    )) {
                        ps.setString(1, playerName == null || playerName.isBlank() ? record.playerName() : playerName);
                        ps.setString(2, day.toString());
                        ps.setInt(3, newStreak);
                        ps.setInt(4, newBest);
                        ps.setInt(5, newTotal);
                        ps.setLong(6, balance);
                        ps.setLong(7, now);
                        ps.setString(8, playerId.toString());
                        ps.executeUpdate();
                    }

                    if (milestone != null) {
                        for (ItemStack item : milestone.bonusItems()) {
                            for (ItemStack part : ItemUtil.splitStack(item.clone())) {
                                insertPending(conn, playerId, part, "milestone:" + pos.dayNum(), now);
                            }
                        }
                    }
                    if (gifts > 0 && currentAutoReward != null) {
                        for (int i = 0; i < gifts; i++) {
                            for (ItemStack part : ItemUtil.splitStack(currentAutoReward.clone())) {
                                insertPending(conn, playerId, part, "attendance:auto-convert", now);
                            }
                        }
                    }

                    return new CalendarClaimResult(
                            ClaimStatus.SUCCESS,
                            day,
                            pos.cycleStartDate(),
                            pos.cycleNumber(),
                            pos.dayNum(),
                            newStreak,
                            newBest,
                            newTotal,
                            currentDaily,
                            milestoneCoins,
                            milestone,
                            gifts,
                            balance
                    );
                });

                if (result.status() == ClaimStatus.SUCCESS) {
                    cache.put(playerId, new AttendanceRecord(
                            playerId,
                            playerName == null || playerName.isBlank() ? safeName(playerName) : playerName,
                            day,
                            result.streak(),
                            result.bestStreak(),
                            result.totalDays(),
                            result.balance(),
                            now
                    ));
                    // 1.8.1: 칭호 'attend_7 (📅 성실한 주민)'·'attend_30 (💎 개근상)' — 누적 출석 일수 점검
                    if (plugin.getTitleService() != null) {
                        plugin.getTitleService().onAttendanceTotal(playerId, result.totalDays());
                    }
                } else if (result.status() == ClaimStatus.ALREADY_CLAIMED) {
                    AttendanceRecord cached = cache.get(playerId);
                    if (cached != null) {
                        cache.put(playerId, cached.withBalance(result.balance()));
                    }
                }
                return result;
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "출석 달력 보상 수령 실패: " + playerId, ex);
                AttendanceRecord fallback = getRecord(playerId);
                return new CalendarClaimResult(
                        ClaimStatus.ERROR,
                        day,
                        null,
                        0,
                        0,
                        fallback.streak(),
                        fallback.bestStreak(),
                        fallback.totalDays(),
                        0L,
                        0L,
                        null,
                        0,
                        fallback.balance()
                );
            }
        }
    }

    private LocalDate ensureCalendarState(Connection conn, UUID playerId, LocalDate today, LocalDate firstJoinHint, long now) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT first_join_date FROM roycore_attendance_calendar_state WHERE player_uuid = ?"
        )) {
            ps.setString(1, playerId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String text = rs.getString("first_join_date");
                    if (text != null && !text.isBlank()) {
                        try {
                            return LocalDate.parse(text);
                        } catch (RuntimeException ignored) {
                            // 손상된 날짜 문자열은 아래에서 다시 저장합니다.
                        }
                    }
                }
            }
        }
        LocalDate first = firstJoinHint == null ? today : firstJoinHint;
        if (first.isAfter(today)) {
            first = today;
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT OR REPLACE INTO roycore_attendance_calendar_state (player_uuid, first_join_date, updated_at) VALUES (?, ?, ?)"
        )) {
            ps.setString(1, playerId.toString());
            ps.setString(2, first.toString());
            ps.setLong(3, now);
            ps.executeUpdate();
        }
        return first;
    }

    /** 오늘 이전의 못 받은 날(1~dayNum-1)을 MISSED(X)로 기록합니다. 이미 행이 있으면 건드리지 않습니다. */
    private void markMissedDays(Connection conn, UUID playerId, LocalDate cycleStart, int dayNum, long now) throws SQLException {
        if (dayNum <= 1) {
            return;
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT OR IGNORE INTO roycore_attendance_calendar (player_uuid, cycle_start_date, day_num, status, claimed_at) "
                        + "VALUES (?, ?, ?, 'MISSED', 0)"
        )) {
            for (int d = 1; d < dayNum; d++) {
                ps.setString(1, playerId.toString());
                ps.setString(2, cycleStart.toString());
                ps.setInt(3, d);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private CalendarRow selectCalendarRow(Connection conn, UUID playerId, LocalDate cycleStart, int dayNum) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT status, claimed_at FROM roycore_attendance_calendar "
                        + "WHERE player_uuid = ? AND cycle_start_date = ? AND day_num = ?"
        )) {
            ps.setString(1, playerId.toString());
            ps.setString(2, cycleStart.toString());
            ps.setInt(3, dayNum);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new CalendarRow(rs.getString("status"), rs.getLong("claimed_at"));
            }
        }
    }

    private Map<Integer, CalendarRow> selectCalendarRows(Connection conn, UUID playerId, LocalDate cycleStart) throws SQLException {
        Map<Integer, CalendarRow> rows = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT day_num, status, claimed_at FROM roycore_attendance_calendar "
                        + "WHERE player_uuid = ? AND cycle_start_date = ?"
        )) {
            ps.setString(1, playerId.toString());
            ps.setString(2, cycleStart.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.put(rs.getInt("day_num"), new CalendarRow(rs.getString("status"), rs.getLong("claimed_at")));
                }
            }
        }
        return rows;
    }

    private int countCalendarStatus(Connection conn, UUID playerId, LocalDate cycleStart, int maxDay, String status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) AS amount FROM roycore_attendance_calendar "
                        + "WHERE player_uuid = ? AND cycle_start_date = ? AND day_num <= ? AND status = ?"
        )) {
            ps.setString(1, playerId.toString());
            ps.setString(2, cycleStart.toString());
            ps.setInt(3, maxDay);
            ps.setString(4, status);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt("amount") : 0;
            }
        }
    }

    private CalendarSnapshot buildSnapshot(
            Connection conn,
            UUID playerId,
            String playerName,
            LocalDate firstJoin,
            CyclePosition pos,
            LocalDate today
    ) throws SQLException {
        Map<Integer, CalendarRow> rows = selectCalendarRows(conn, playerId, pos.cycleStartDate());
        List<CalendarDay> days = new ArrayList<>(30);
        int claimedCount = 0;
        int missedCount = 0;
        for (int d = 1; d <= 30; d++) {
            CalendarRow row = rows.get(d);
            boolean claimed = row != null && "CLAIMED".equals(row.status());
            CalendarDayStatus status;
            long claimedAt = 0L;
            if (d < pos.dayNum()) {
                if (claimed) {
                    status = CalendarDayStatus.CLAIMED;
                    claimedAt = row.claimedAt();
                    claimedCount++;
                } else {
                    status = CalendarDayStatus.MISSED;
                    missedCount++;
                }
            } else if (d == pos.dayNum()) {
                if (claimed) {
                    status = CalendarDayStatus.CLAIMED;
                    claimedAt = row.claimedAt();
                    claimedCount++;
                } else {
                    status = CalendarDayStatus.TODAY;
                }
            } else {
                status = CalendarDayStatus.UPCOMING;
            }
            days.add(new CalendarDay(
                    d,
                    pos.cycleStartDate().plusDays(d - 1L),
                    status,
                    claimedAt,
                    milestones.containsKey(d)
            ));
        }

        AttendanceRecord record = selectRecord(conn, playerId);
        if (record == null) {
            record = new AttendanceRecord(playerId, safeName(playerName), null, 0, 0, 0, 0L, System.currentTimeMillis());
        }
        cache.put(playerId, record);
        boolean todayClaimed = days.get(pos.dayNum() - 1).status() == CalendarDayStatus.CLAIMED;
        return new CalendarSnapshot(
                playerId,
                record.playerName().isBlank() ? safeName(playerName) : record.playerName(),
                firstJoin,
                pos.cycleStartDate(),
                pos.cycleEndDate(),
                pos.cycleNumber(),
                today,
                pos.dayNum(),
                todayClaimed,
                claimedCount,
                missedCount,
                record.streak(),
                record.bestStreak(),
                record.totalDays(),
                record.balance(),
                List.copyOf(days)
        );
    }

    // ------------------------------------------------------------------
    // Pending reward queue (prevents full-inventory loss)
    // ------------------------------------------------------------------

    public boolean grantItemSafely(Player player, ItemStack item, String source) {
        return grantItemsSafely(player, item == null ? List.of() : List.of(item), source);
    }

    public boolean grantItemsSafely(Player player, List<ItemStack> items, String source) {
        if (player == null || items == null || items.isEmpty()) {
            return true;
        }
        synchronized (lock) {
            try {
                database.transaction(conn -> {
                    long now = System.currentTimeMillis();
                    for (ItemStack item : items) {
                        if (item == null) {
                            continue;
                        }
                        for (ItemStack part : ItemUtil.splitStack(item.clone())) {
                            insertPending(conn, player.getUniqueId(), part, source == null ? "reward" : source, now);
                        }
                    }
                    return null;
                });
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "보상 대기열 저장 실패: " + player.getUniqueId(), ex);
                return false;
            }
        }
        claimPendingRewards(player);
        return true;
    }

    public int getPendingCount(UUID playerId) {
        if (playerId == null) {
            return 0;
        }
        try {
            return database.query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) AS amount FROM roycore_pending_rewards WHERE player_uuid = ?"
                )) {
                    ps.setString(1, playerId.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getInt("amount") : 0;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "보상 대기열 개수 조회 실패: " + playerId, ex);
            return 0;
        }
    }

    /**
     * Counts queued pending-reward item units matching the predicate (e.g. to enforce
     * one-per-player limits before an inventory-full reward is queued).
     */
    public int countPendingItems(UUID playerId, java.util.function.Predicate<ItemStack> matcher) {
        if (playerId == null || matcher == null) {
            return 0;
        }
        try {
            return database.query(conn -> {
                int count = 0;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT item_data FROM roycore_pending_rewards WHERE player_uuid = ?"
                )) {
                    ps.setString(1, playerId.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            try {
                                ItemStack item = ItemStack.deserializeBytes(rs.getBytes("item_data"));
                                if (item != null && !item.getType().isAir() && matcher.test(item)) {
                                    count += Math.max(1, item.getAmount());
                                }
                            } catch (RuntimeException ignored) {
                                // 손상된 대기 아이템은 건너뜁니다.
                            }
                        }
                    }
                }
                return count;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "보상 대기열 아이템 조회 실패: " + playerId, ex);
            return 0;
        }
    }

    /** Attempts to move pending rewards into the player's inventory. Remaining items stay queued. */
    public int claimPendingRewards(Player player) {
        if (player == null || !player.isOnline()) {
            return 0;
        }
        synchronized (lock) {
            try {
                List<PendingRow> rows = database.query(conn -> {
                    List<PendingRow> list = new ArrayList<>();
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT id, item_data FROM roycore_pending_rewards WHERE player_uuid = ? ORDER BY id LIMIT 128"
                    )) {
                        ps.setString(1, player.getUniqueId().toString());
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                list.add(new PendingRow(rs.getLong("id"), rs.getBytes("item_data")));
                            }
                        }
                    }
                    return list;
                });
                int claimed = 0;
                for (PendingRow row : rows) {
                    ItemStack item;
                    try {
                        item = ItemStack.deserializeBytes(row.data());
                    } catch (RuntimeException ex) {
                        plugin.getLogger().log(Level.WARNING, "대기 보상 아이템 역직렬화 실패, 항목을 삭제합니다. id=" + row.id(), ex);
                        deletePending(row.id());
                        continue;
                    }
                    if (item == null || item.getType().isAir()) {
                        deletePending(row.id());
                        continue;
                    }
                    int originalAmount = item.getAmount();
                    Map<Integer, ItemStack> leftover = player.getInventory().addItem(item.clone());
                    if (leftover.isEmpty()) {
                        deletePending(row.id());
                        claimed++;
                        continue;
                    }
                    ItemStack remaining = leftover.values().iterator().next();
                    if (remaining.getAmount() == originalAmount) {
                        // 인벤토리에 자리가 없습니다. 나머지는 다음 접속/명령에서 다시 시도합니다.
                        break;
                    }
                    updatePendingData(row.id(), remaining.serializeAsBytes());
                    claimed++;
                }
                return claimed;
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "대기 보상 수령 실패: " + player.getUniqueId(), ex);
                return 0;
            }
        }
    }

    private void insertPending(Connection conn, UUID playerId, ItemStack item, String source, long now) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO roycore_pending_rewards (player_uuid, item_data, source, created_at) VALUES (?, ?, ?, ?)"
        )) {
            ps.setString(1, playerId.toString());
            ps.setBytes(2, item.serializeAsBytes());
            ps.setString(3, source);
            ps.setLong(4, now);
            ps.executeUpdate();
        }
    }

    private void deletePending(long id) {
        try {
            database.execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM roycore_pending_rewards WHERE id = ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "대기 보상 항목 삭제 실패: id=" + id, ex);
        }
    }

    private void updatePendingData(long id, byte[] data) {
        try {
            database.execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE roycore_pending_rewards SET item_data = ? WHERE id = ?"
                )) {
                    ps.setBytes(1, data);
                    ps.setLong(2, id);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "대기 보상 항목 갱신 실패: id=" + id, ex);
        }
    }

    // ------------------------------------------------------------------
    // Coins: withdraw / deposit / item helpers
    // ------------------------------------------------------------------

    public WithdrawResult withdrawCoins(Player player, int amount) {
        if (player == null || amount <= 0 || amount > withdrawMaxPerCommand) {
            return WithdrawResult.INVALID_AMOUNT;
        }
        List<ItemStack> coinStacks = createCoinStacks(amount);
        synchronized (lock) {
            try {
                Long newBalance = database.transaction(conn -> {
                    long now = System.currentTimeMillis();
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE roycore_attendance SET balance = balance - ?, updated_at = ? WHERE player_uuid = ? AND balance >= ?"
                    )) {
                        ps.setLong(1, amount);
                        ps.setLong(2, now);
                        ps.setString(3, player.getUniqueId().toString());
                        ps.setLong(4, amount);
                        int updated = ps.executeUpdate();
                        if (updated == 0) {
                            return null;
                        }
                    }
                    for (ItemStack stack : coinStacks) {
                        insertPending(conn, player.getUniqueId(), stack, "withdraw", now);
                    }
                    return selectBalance(conn, player.getUniqueId());
                });
                if (newBalance == null) {
                    return WithdrawResult.INSUFFICIENT;
                }
                updateCacheBalance(player.getUniqueId(), newBalance);
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "출석 코인 출금 실패: " + player.getUniqueId(), ex);
                return WithdrawResult.ERROR;
            }
        }
        claimPendingRewards(player);
        return WithdrawResult.SUCCESS;
    }

    public boolean isAttendanceCoin(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        String tag = meta.getPersistentDataContainer().get(plugin.getKeys().attendanceCoin(), PersistentDataType.STRING);
        return COIN_TAG_VERSION.equals(tag);
    }

    public ItemStack createCoinItem(int amount) {
        ItemStack item = ItemUtil.create(
                coinMaterial,
                amount,
                coinDisplayName,
                coinLore,
                coinGlow,
                coinCustomModelData,
                false,
                Map.of()
        );
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(plugin.getKeys().attendanceCoin(), PersistentDataType.STRING, COIN_TAG_VERSION);
            meta.getPersistentDataContainer().set(plugin.getKeys().attendanceCoinValue(), PersistentDataType.INTEGER, 1);
            meta.setMaxStackSize(coinMaxStackSize);
            item.setItemMeta(meta);
        }
        return item;
    }

    private List<ItemStack> createCoinStacks(int totalAmount) {
        return ItemUtil.splitStack(createCoinItem(1), totalAmount, Math.min(64, coinMaxStackSize));
    }

    /**
     * 우클릭 한 번에 입금할 개수. 일반 우클릭은 1개, 쉬프트+우클릭은 들고 있는 전부.
     * (순수 계산 — 자동 검증용으로 공개)
     */
    public static int depositCount(int heldAmount, boolean sneaking) {
        if (heldAmount <= 0) {
            return 0;
        }
        return sneaking ? heldAmount : 1;
    }

    /**
     * Right-click with a tagged attendance coin deposits 1 coin (or the whole stack while sneaking).
     * Returns deposited amount, 0 when not a coin, -1 on failure.
     *
     * <p>호환용: 주 손(HAND) 기준으로 입금합니다.</p>
     */
    public int depositHeldCoin(Player player, ItemStack held) {
        return depositHeldCoin(player, held, EquipmentSlot.HAND);
    }

    /**
     * 지정한 손(HAND/OFF_HAND)에 든 출석 코인을 그 손의 실제 아이템에서 차감하고 잔액에 넣습니다.
     * 잔액 적립에 실패하면 차감했던 아이템을 원래 손에 그대로 되돌립니다.
     * Returns deposited amount, 0 when the slot/held item is not a coin, -1 on failure.
     */
    public int depositHeldCoin(Player player, ItemStack held, EquipmentSlot slot) {
        if (player == null || slot == null || !isAttendanceCoin(held)) {
            return 0;
        }
        if (slot != EquipmentSlot.HAND && slot != EquipmentSlot.OFF_HAND) {
            return 0;
        }
        PlayerInventory inventory = player.getInventory();
        boolean offHand = slot == EquipmentSlot.OFF_HAND;
        ItemStack current = offHand ? inventory.getItemInOffHand() : inventory.getItemInMainHand();
        if (current == null || !isAttendanceCoin(current)) {
            return 0;
        }
        int count = Math.min(depositCount(current.getAmount(), player.isSneaking()), current.getAmount());
        if (count <= 0) {
            return 0;
        }
        ItemStack remaining = current.clone();
        remaining.setAmount(current.getAmount() - count);
        ItemStack newHeld = remaining.getAmount() <= 0 ? new ItemStack(Material.AIR) : remaining;
        setHandItem(inventory, offHand, newHeld);
        boolean added = addCoins(player.getUniqueId(), player.getName(), count, "deposit");
        if (!added) {
            setHandItem(inventory, offHand, current);
            return -1;
        }
        return count;
    }

    private static void setHandItem(PlayerInventory inventory, boolean offHand, ItemStack item) {
        if (offHand) {
            inventory.setItemInOffHand(item);
        } else {
            inventory.setItemInMainHand(item);
        }
    }
}
