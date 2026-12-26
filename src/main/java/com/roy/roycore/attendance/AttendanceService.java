package com.roy.roycore.attendance;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.database.DatabaseManager;
import com.roy.roycore.util.ItemUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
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

    private record DailyUpdate(AttendanceRecord record, boolean awarded, int gifts) {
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
    // Daily attendance
    // ------------------------------------------------------------------

    public AttendanceResult processDailyLogin(Player player) {
        UUID playerId = player.getUniqueId();
        String playerName = player.getName();
        LocalDate today = LocalDate.now(KST);
        long now = System.currentTimeMillis();
        long currentDailyCoins = dailyCoins;
        boolean currentAutoEnabled = autoConvertEnabled;
        long currentAutoThreshold = autoConvertCoinsPerGift;
        ItemStack currentAutoReward = autoConvertReward == null ? null : autoConvertReward.clone();
        NavigableMap<Integer, MilestoneReward> currentMilestones = milestones;

        synchronized (lock) {
            try {
                DailyUpdate update = database.transaction(conn -> {
                    AttendanceRecord record = selectRecord(conn, playerId);
                    if (record == null) {
                        ensureRow(conn, playerId, playerName, now);
                        record = new AttendanceRecord(playerId, playerName, null, 0, 0, 0, 0L, now);
                    }
                    if (today.equals(record.lastAttendanceDate())) {
                        return new DailyUpdate(record, false, 0);
                    }
                    boolean consecutive = record.lastAttendanceDate() != null
                            && record.lastAttendanceDate().equals(today.minusDays(1));
                    int newStreak = consecutive ? record.streak() + 1 : 1;
                    int newBest = Math.max(record.bestStreak(), newStreak);
                    int newTotal = record.totalDays() + 1;

                    MilestoneReward milestone = currentMilestones.get(newStreak);
                    long milestoneCoins = milestone == null ? 0L : milestone.bonusCoins();
                    long balance = record.balance() + currentDailyCoins + milestoneCoins;

                    int gifts = 0;
                    if (currentAutoEnabled && currentAutoReward != null && currentAutoThreshold > 0L
                            && balance >= currentAutoThreshold) {
                        long giftCount = balance / currentAutoThreshold;
                        gifts = (int) Math.min(giftCount, MAX_AUTO_CONVERT_PER_LOGIN);
                        balance -= gifts * currentAutoThreshold;
                    }

                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE roycore_attendance SET player_name = ?, last_attendance_date = ?, streak = ?, best_streak = ?, "
                                    + "total_days = ?, balance = ?, updated_at = ? WHERE player_uuid = ?"
                    )) {
                        ps.setString(1, playerName);
                        ps.setString(2, today.toString());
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
                                insertPending(conn, playerId, part, "milestone:" + newStreak, now);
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

                    AttendanceRecord after = new AttendanceRecord(
                            playerId,
                            playerName,
                            today,
                            newStreak,
                            newBest,
                            newTotal,
                            balance,
                            now
                    );
                    return new DailyUpdate(after, true, gifts);
                });

                AttendanceRecord after = update.record();
                cache.put(playerId, after);
                if (!update.awarded()) {
                    return new AttendanceResult(
                            false,
                            true,
                            today,
                            after.streak(),
                            after.bestStreak(),
                            after.totalDays(),
                            0L,
                            0L,
                            null,
                            0,
                            after.balance()
                    );
                }
                MilestoneReward triggered = currentMilestones.get(after.streak());
                long milestoneCoins = triggered == null ? 0L : triggered.bonusCoins();
                return new AttendanceResult(
                        true,
                        false,
                        today,
                        after.streak(),
                        after.bestStreak(),
                        after.totalDays(),
                        currentDailyCoins,
                        milestoneCoins,
                        triggered,
                        update.gifts(),
                        after.balance()
                );
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "일일 출석 처리 실패: " + playerId, ex);
                AttendanceRecord fallback = getRecord(playerId);
                return new AttendanceResult(
                        false,
                        false,
                        today,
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
     * Right-click with a tagged attendance coin deposits 1 coin (or the whole stack while sneaking).
     * Returns deposited amount, 0 when not a coin, -1 on failure.
     */
    public int depositHeldCoin(Player player, ItemStack held) {
        if (player == null || !isAttendanceCoin(held)) {
            return 0;
        }
        PlayerInventory inventory = player.getInventory();
        int count = player.isSneaking() ? held.getAmount() : 1;
        count = Math.min(count, held.getAmount());
        ItemStack remaining = held.clone();
        remaining.setAmount(held.getAmount() - count);
        ItemStack newHeld = remaining.getAmount() <= 0 ? new ItemStack(Material.AIR) : remaining;
        inventory.setItemInMainHand(newHeld);
        boolean added = addCoins(player.getUniqueId(), player.getName(), count, "deposit");
        if (!added) {
            inventory.setItemInMainHand(held);
            return -1;
        }
        return count;
    }
}
