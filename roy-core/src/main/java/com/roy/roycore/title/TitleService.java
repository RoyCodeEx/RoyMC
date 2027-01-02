package com.roy.roycore.title;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.attendance.AttendanceRecord;
import com.roy.roycore.attendance.AttendanceService;
import com.roy.roycore.config.ConfigManager;
import com.roy.roycore.cozy.CozyService;
import com.roy.roycore.cozy.CozyStatus;
import com.roy.roycore.util.Text;
import com.roy.roycore.zone.ZoneService;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

/**
 * RoyCore 1.8.1 — 업적 칭호 서비스.
 *
 * <ul>
 *   <li><b>칭호 12종</b>: config.yml {@code titles.definitions.*} 로 표시 이름·조건 문구·아이콘 편집 가능.
 *       기본 12종 — newcomer(기본 지급) · homeowner(구역 생성) · cozy_starter(Lv.1) · cozy_master(Lv.5) ·
 *       angler_first(첫 물고기 기록) · angler_big(대어) · angler_legend(서버 신기록) · attend_7 · attend_30 ·
 *       first_ticket(방문권 발행/사용) · lucky_fish(깜짝 낚임) · veteran(OP 지급·예비).</li>
 *   <li><b>DB</b>: {@code roycore_player_titles}(uuid, title_id, unlocked_at) · {@code roycore_active_title}(uuid, title_id).</li>
 *   <li><b>자동 해금</b>: 접속 시(기본 칭호 + 구역·아늑함·출석 상태 재점검) · 해당 이벤트 발생 시(구역 생성·아늑함 등급·
 *       출석 누적·대어/신기록·방문권·깜짝 낚임). 중복 해금 없음 · 해금 시 짧은 축하 메시지 + 효과음.</li>
 *   <li><b>표시</b>: 채팅 접두사({@code [칭호] }, AsyncChatEvent 렌더러 래핑 — 미착용 시 무변경) ·
 *       탭 리스트({@code playerListName}, {@code titles.show-in-tablist} 로 끔).</li>
 * </ul>
 */
public final class TitleService {
    public static final String TITLE_NEWCOMER = "newcomer";
    public static final String TITLE_HOMEOWNER = "homeowner";
    public static final String TITLE_COZY_STARTER = "cozy_starter";
    public static final String TITLE_COZY_MASTER = "cozy_master";
    public static final String TITLE_ANGLER_FIRST = "angler_first";
    public static final String TITLE_ANGLER_BIG = "angler_big";
    public static final String TITLE_ANGLER_LEGEND = "angler_legend";
    public static final String TITLE_ATTEND_7 = "attend_7";
    public static final String TITLE_ATTEND_30 = "attend_30";
    public static final String TITLE_FIRST_TICKET = "first_ticket";
    public static final String TITLE_LUCKY_FISH = "lucky_fish";
    public static final String TITLE_VETERAN = "veteran";

    private static final List<TitleDefinition> BUILTIN = List.of(
            new TitleDefinition(TITLE_NEWCOMER, "🌱 새싹 모험가", "서버 최초 접속 시 자동 해금", Material.OAK_SAPLING, true),
            new TitleDefinition(TITLE_HOMEOWNER, "🏡 마을의 주인", "개인 구역(zone) 생성", Material.OAK_DOOR, false),
            new TitleDefinition(TITLE_COZY_STARTER, "🕯️ 아늑한 집주인", "아늑함 Lv.1 이상 달성", Material.CANDLE, false),
            new TitleDefinition(TITLE_COZY_MASTER, "👑 명가의 건축가", "아늑함 Lv.5 달성", Material.GOLD_BLOCK, false),
            new TitleDefinition(TITLE_ANGLER_FIRST, "🎣 낚시 입문자", "물고기 첫 기록 달성", Material.FISHING_ROD, false),
            new TitleDefinition(TITLE_ANGLER_BIG, "🐟 대어 사냥꾼", "대어 등급 1회 낚음", Material.COD, false),
            new TitleDefinition(TITLE_ANGLER_LEGEND, "🏆 전설의 강태공", "어종별 서버 신기록 경신", Material.NETHER_STAR, false),
            new TitleDefinition(TITLE_ATTEND_7, "📅 성실한 주민", "누적 출석 7일", Material.CLOCK, false),
            new TitleDefinition(TITLE_ATTEND_30, "💎 개근상", "누적 출석 30일", Material.DIAMOND, false),
            new TitleDefinition(TITLE_FIRST_TICKET, "🎫 열린 대문", "방문권 발행 또는 사용 1회", Material.PAPER, false),
            new TitleDefinition(TITLE_LUCKY_FISH, "🍀 행운의 입질", "깜짝 낚임 1회", Material.RABBIT_FOOT, false),
            new TitleDefinition(TITLE_VETERAN, "⚔️ 베테랑", "OP 지급 (조건 연동 예비)", Material.NETHERITE_SWORD, false)
    );

    private final RoyCorePlugin plugin;
    private volatile boolean enabled = true;
    private volatile boolean showInTablist = true;
    private volatile Map<String, TitleDefinition> definitions = new LinkedHashMap<>();
    private volatile String chatFormat = "<gray>[</gray>{title}<gray>]</gray> ";
    private volatile String tabFormat = "<gray>[</gray>{title}<gray>]</gray> ";
    private volatile Function<UUID, Player> onlineLookup = Bukkit::getPlayer;
    private volatile Function<String, Player> nameLookup = Bukkit::getPlayerExact;

    private final Map<UUID, Set<String>> unlocked = new ConcurrentHashMap<>();
    private final Map<UUID, String> active = new ConcurrentHashMap<>();
    private final Set<UUID> tabApplied = ConcurrentHashMap.newKeySet();
    private final Set<UUID> knownPlayers = ConcurrentHashMap.newKeySet();

    public TitleService(RoyCorePlugin plugin) {
        this.plugin = plugin;
        reloadSettings();
    }

    // ------------------------------------------------------------------
    // 설정·조회
    // ------------------------------------------------------------------

    public void reloadSettings() {
        ConfigManager cfg = plugin.configManager();
        enabled = cfg.getBoolean("titles.enabled", true);
        showInTablist = cfg.getBoolean("titles.show-in-tablist", true);
        chatFormat = cfg.getString("titles.chat-format", "<gray>[</gray>{title}<gray>]</gray> ");
        tabFormat = cfg.getString("titles.tab-format", "<gray>[</gray>{title}<gray>]</gray> ");
        Map<String, TitleDefinition> loaded = new LinkedHashMap<>();
        ConfigurationSection root = cfg.raw() == null ? null : cfg.raw().getConfigurationSection("titles.definitions");
        if (root != null) {
            for (String rawId : root.getKeys(false)) {
                String id = rawId.toLowerCase(Locale.ROOT);
                ConfigurationSection section = root.getConfigurationSection(rawId);
                if (section == null) {
                    continue;
                }
                String display = section.getString("display", id);
                String condition = section.getString("condition", "");
                Material icon = cfg.getMaterial("titles.definitions." + rawId + ".icon", Material.NAME_TAG);
                boolean defaultUnlocked = section.getBoolean("default", false);
                loaded.put(id, new TitleDefinition(id, display, condition, icon, defaultUnlocked));
            }
        }
        if (loaded.isEmpty()) {
            for (TitleDefinition def : BUILTIN) {
                loaded.put(def.id(), def);
            }
        }
        definitions = loaded;
    }

    public boolean enabled() {
        return enabled;
    }

    public boolean showInTablist() {
        return showInTablist;
    }

    public List<TitleDefinition> definitions() {
        return new ArrayList<>(definitions.values());
    }

    public List<String> titleIds() {
        return new ArrayList<>(definitions.keySet());
    }

    public TitleDefinition definition(String titleId) {
        if (titleId == null) {
            return null;
        }
        return definitions.get(titleId.trim().toLowerCase(Locale.ROOT));
    }

    public void setOnlinePlayerLookup(Function<UUID, Player> lookup) {
        this.onlineLookup = lookup == null ? Bukkit::getPlayer : lookup;
    }

    public void setNameLookup(Function<String, Player> lookup) {
        this.nameLookup = lookup == null ? Bukkit::getPlayerExact : lookup;
    }

    public Player onlinePlayer(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        try {
            Player p = onlineLookup.apply(uuid);
            if (p != null) {
                return p;
            }
        } catch (RuntimeException ignored) {
            // 조회 실패 시 Bukkit 기본 조회로 폴백
        }
        return Bukkit.getPlayer(uuid);
    }

    /** 온라인 플레이어를 이름으로 찾습니다(OP grant/revoke 대상 조회). */
    public Player findOnlineByName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            Player p = nameLookup.apply(name);
            if (p != null) {
                return p;
            }
        } catch (RuntimeException ignored) {
            // 폴백
        }
        return Bukkit.getPlayerExact(name);
    }

    public Set<String> unlockedTitles(UUID uuid) {
        if (uuid == null) {
            return Set.of();
        }
        Set<String> set = unlocked.get(uuid);
        return set == null ? Set.of() : Set.copyOf(set);
    }

    public boolean isUnlocked(UUID uuid, String titleId) {
        if (uuid == null || titleId == null) {
            return false;
        }
        Set<String> set = unlocked.get(uuid);
        return set != null && set.contains(titleId.trim().toLowerCase(Locale.ROOT));
    }

    public String activeTitleId(UUID uuid) {
        return uuid == null ? null : active.get(uuid);
    }

    /** 장착 중인 칭호의 표시 문자열(MiniMessage). 없으면 null. */
    public String activeDisplay(UUID uuid) {
        String id = activeTitleId(uuid);
        if (id == null) {
            return null;
        }
        TitleDefinition def = definition(id);
        return def == null ? null : def.display();
    }

    // ------------------------------------------------------------------
    // DB 로드
    // ------------------------------------------------------------------

    public void load() {
        unlocked.clear();
        active.clear();
        tabApplied.clear();
        try {
            plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("SELECT uuid, title_id FROM roycore_player_titles");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        UUID uuid = parseUuid(rs.getString("uuid"));
                        String titleId = normalize(rs.getString("title_id"));
                        if (uuid != null && titleId != null) {
                            unlocked.computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet()).add(titleId);
                        }
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement("SELECT uuid, title_id FROM roycore_active_title");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        UUID uuid = parseUuid(rs.getString("uuid"));
                        String titleId = normalize(rs.getString("title_id"));
                        if (uuid != null && titleId != null) {
                            active.put(uuid, titleId);
                        }
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "칭호 데이터 불러오기 실패", ex);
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

    private static String normalize(String titleId) {
        if (titleId == null || titleId.isBlank()) {
            return null;
        }
        return titleId.trim().toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------
    // 해금 (자동 조건)
    // ------------------------------------------------------------------

    /**
     * 칭호를 해금합니다.
     *
     * @return 1 = 새로 해금 · 0 = 이미 보유 · -1 = 알 수 없는 칭호이거나 DB 오류
     */
    public int unlockInternal(UUID uuid, String rawTitleId, boolean notify) {
        if (!enabled || uuid == null) {
            return -1;
        }
        String titleId = normalize(rawTitleId);
        TitleDefinition def = definition(titleId);
        if (def == null) {
            return -1;
        }
        Set<String> set = unlocked.computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet());
        if (set.contains(titleId)) {
            return 0;
        }
        long now = System.currentTimeMillis();
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT OR IGNORE INTO roycore_player_titles(uuid, title_id, unlocked_at) VALUES(?, ?, ?)")) {
                    ps.setString(1, uuid.toString());
                    ps.setString(2, titleId);
                    ps.setLong(3, now);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "칭호 해금 저장 실패: uuid=" + uuid + ", title=" + titleId, ex);
            return -1;
        }
        if (!set.add(titleId)) {
            return 0;
        }
        if (notify) {
            Player online = onlinePlayer(uuid);
            if (online != null) {
                plugin.configManager().send(online, "title-unlocked", Map.of("title", def.display()));
                try {
                    online.playSound(online.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7F, 1.2F);
                } catch (RuntimeException ignored) {
                    // 소리 재생 실패 무시
                }
            }
        }
        return 1;
    }

    public boolean unlock(Player player, String titleId) {
        return player != null && unlockInternal(player.getUniqueId(), titleId, true) == 1;
    }

    /** 접속 시: 기본 지급 칭호 + 현재 상태(구역·아늑함·출석)로 조건 재점검 + 탭 표시 갱신. */
    public void checkJoin(Player player) {
        if (!enabled || player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        for (TitleDefinition def : definitions.values()) {
            if (def.defaultUnlocked()) {
                unlockInternal(uuid, def.id(), true);
            }
        }
        ZoneService zones = plugin.getZoneService();
        if (zones != null) {
            boolean owns = zones.allZones().stream().anyMatch(zone -> zone.isOwner(uuid));
            if (owns) {
                unlockInternal(uuid, TITLE_HOMEOWNER, true);
            }
        }
        CozyService cozy = plugin.getCozyService();
        if (cozy != null) {
            CozyStatus status = cozy.statusForPlayer(player);
            if (status != null) {
                onCozyTier(uuid, status.tier);
            }
        }
        AttendanceService attendance = plugin.getAttendanceService();
        if (attendance != null) {
            AttendanceRecord record = attendance.getRecord(uuid);
            if (record != null) {
                onAttendanceTotal(uuid, record.totalDays());
            }
        }
        updateDisplay(player);
    }

    public void onZoneCreated(Player owner) {
        if (owner != null) {
            unlockInternal(owner.getUniqueId(), TITLE_HOMEOWNER, true);
        }
    }

    public void onCozyTier(UUID ownerUuid, int tier) {
        if (ownerUuid == null) {
            return;
        }
        if (tier >= 1) {
            unlockInternal(ownerUuid, TITLE_COZY_STARTER, true);
        }
        if (tier >= 5) {
            unlockInternal(ownerUuid, TITLE_COZY_MASTER, true);
        }
    }

    public void onAttendanceTotal(UUID uuid, int totalDays) {
        if (uuid == null) {
            return;
        }
        if (totalDays >= 7) {
            unlockInternal(uuid, TITLE_ATTEND_7, true);
        }
        if (totalDays >= 30) {
            unlockInternal(uuid, TITLE_ATTEND_30, true);
        }
    }

    public void onFishCatch(Player player, boolean firstEverRecord, boolean bigRarity, boolean newServerRecord) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        if (firstEverRecord) {
            unlockInternal(uuid, TITLE_ANGLER_FIRST, true);
        }
        if (bigRarity) {
            unlockInternal(uuid, TITLE_ANGLER_BIG, true);
        }
        if (newServerRecord) {
            unlockInternal(uuid, TITLE_ANGLER_LEGEND, true);
        }
    }

    public void onTicket(Player player) {
        if (player != null) {
            unlockInternal(player.getUniqueId(), TITLE_FIRST_TICKET, true);
        }
    }

    public void onLuckyFish(Player player) {
        if (player != null) {
            unlockInternal(player.getUniqueId(), TITLE_LUCKY_FISH, true);
        }
    }

    // ------------------------------------------------------------------
    // 장착·해제 · OP 지급/회수
    // ------------------------------------------------------------------

    public boolean equip(Player player, String rawTitleId) {
        if (!enabled || player == null) {
            return false;
        }
        String titleId = normalize(rawTitleId);
        if (definition(titleId) == null || !isUnlocked(player.getUniqueId(), titleId)) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_active_title(uuid, title_id) VALUES(?, ?) "
                                + "ON CONFLICT(uuid) DO UPDATE SET title_id = excluded.title_id")) {
                    ps.setString(1, uuid.toString());
                    ps.setString(2, titleId);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "칭호 장착 저장 실패: uuid=" + uuid + ", title=" + titleId, ex);
            return false;
        }
        active.put(uuid, titleId);
        updateDisplay(player);
        return true;
    }

    /** 장착 해제. 해제할 칭호가 있었으면 true. */
    public boolean unequip(Player player) {
        if (player == null) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        String previous = active.get(uuid);
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM roycore_active_title WHERE uuid = ?")) {
                    ps.setString(1, uuid.toString());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "칭호 해제 저장 실패: uuid=" + uuid, ex);
            return false;
        }
        active.remove(uuid);
        updateDisplay(player);
        return previous != null;
    }

    /**
     * OP 지급(강제 해금).
     *
     * @return 1 = 새로 지급 · 0 = 이미 보유 · -1 = 알 수 없는 칭호이거나 DB 오류
     */
    public int grant(UUID uuid, String rawTitleId) {
        if (uuid == null) {
            return -1;
        }
        return unlockInternal(uuid, rawTitleId, true);
    }

    /**
     * OP 회수(해금 기록 삭제 · 장착 중이었으면 함께 해제).
     *
     * @return 1 = 회수 · 0 = 보유하지 않음 · -1 = 알 수 없는 칭호이거나 DB 오류
     */
    public int revoke(UUID uuid, String rawTitleId) {
        if (uuid == null) {
            return -1;
        }
        String titleId = normalize(rawTitleId);
        if (definition(titleId) == null) {
            return -1;
        }
        int deleted;
        try {
            deleted = plugin.getDatabaseManager().transaction(conn -> {
                int rows;
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM roycore_player_titles WHERE uuid = ? AND title_id = ?")) {
                    ps.setString(1, uuid.toString());
                    ps.setString(2, titleId);
                    rows = ps.executeUpdate();
                }
                if (rows > 0) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "DELETE FROM roycore_active_title WHERE uuid = ? AND title_id = ?")) {
                        ps.setString(1, uuid.toString());
                        ps.setString(2, titleId);
                        ps.executeUpdate();
                    }
                }
                return rows;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "칭호 회수 저장 실패: uuid=" + uuid + ", title=" + titleId, ex);
            return -1;
        }
        Set<String> set = unlocked.get(uuid);
        if (set != null) {
            set.remove(titleId);
        }
        if (deleted == 0) {
            return 0;
        }
        boolean activeChanged = false;
        if (titleId.equals(active.get(uuid))) {
            active.remove(uuid);
            activeChanged = true;
        }
        if (activeChanged) {
            Player online = onlinePlayer(uuid);
            if (online != null) {
                updateDisplay(online);
            }
        }
        return 1;
    }

    // ------------------------------------------------------------------
    // 표시 (채팅 접두사 · 탭 리스트)
    // ------------------------------------------------------------------

    /** 칭호 표시 문자열을 넣은 접두사 Component. 장착 칭호가 없으면 null. */
    public Component chatPrefix(UUID uuid) {
        String display = activeDisplay(uuid);
        if (display == null) {
            return null;
        }
        return Text.parse(chatFormat, Map.of("title", display));
    }

    /** 탭 리스트용 접두사 Component. */
    public Component tabPrefix(UUID uuid) {
        String display = activeDisplay(uuid);
        if (display == null) {
            return null;
        }
        return Text.parse(tabFormat, Map.of("title", display));
    }

    /** 탭 리스트 이름을 칭호에 맞게 갱신합니다(칭호 없음·비활성·설정 끔이면 기본 이름으로 복원). */
    public void updateDisplay(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        knownPlayers.add(uuid);
        Component prefix = enabled && showInTablist ? tabPrefix(uuid) : null;
        if (prefix == null) {
            if (tabApplied.remove(uuid)) {
                try {
                    player.playerListName(null);
                } catch (RuntimeException ignored) {
                    // 표시 초기화 실패 무시
                }
            }
            return;
        }
        Component base = player.displayName();
        if (base == null) {
            base = Component.text(player.getName() == null ? "?" : player.getName());
        }
        player.playerListName(prefix.append(base));
        tabApplied.add(uuid);
    }

    public void refreshOnlineDisplays() {
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            seen.add(player.getUniqueId());
            updateDisplay(player);
        }
        // Bukkit 온라인 목록 밖(커스텀 온라인 조회·테스트)으로 표시를 적용했던 플레이어도 함께 갱신합니다.
        for (UUID uuid : new ArrayList<>(knownPlayers)) {
            if (seen.contains(uuid)) {
                continue;
            }
            Player player = onlinePlayer(uuid);
            if (player != null && player.isOnline()) {
                updateDisplay(player);
            } else {
                knownPlayers.remove(uuid);
            }
        }
    }

    public void clearTabState() {
        tabApplied.clear();
        knownPlayers.clear();
    }
}
