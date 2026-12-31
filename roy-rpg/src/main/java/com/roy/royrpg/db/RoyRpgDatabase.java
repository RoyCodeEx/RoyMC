package com.roy.royrpg.db;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.database.DatabaseManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.plugin.Plugin;

/**
 * RoyRPG persistence using RoyCore's shared SQLite connection.
 * All tables are prefixed with {@code royrpg_}.
 */
public final class RoyRpgDatabase {
    private static final String[] SCHEMA = {
            """
            CREATE TABLE IF NOT EXISTS royrpg_weapon_proficiency (
                player_uuid TEXT NOT NULL,
                category TEXT NOT NULL,
                level INTEGER NOT NULL DEFAULT 1,
                xp INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (player_uuid, category)
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS royrpg_jobs (
                player_uuid TEXT NOT NULL,
                job TEXT NOT NULL,
                level INTEGER NOT NULL DEFAULT 1,
                xp INTEGER NOT NULL DEFAULT 0,
                mastered INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (player_uuid, job)
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS royrpg_player_job (
                player_uuid TEXT PRIMARY KEY,
                active_job TEXT,
                last_switch_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS royrpg_daily_coins (
                player_uuid TEXT NOT NULL,
                day TEXT NOT NULL,
                coins INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (player_uuid, day)
            )
            """,
            // 0.4.0: 개인별 UI 토글 (사이드바·XP 보스바, 기본 모두 1=ON)
            // 0.5.1: 사이드바 표시 항목 4개 개별 토글 컬럼 추가 (sb_job·sb_skill·sb_coins·sb_quests, 기본 1=ON)
            // 0.6.0: 파티원 표시 토글 컬럼 추가 (sb_party, 기본 1=ON)
            // 0.7.0: 스킬 모드(F 체인 ON/OFF) 마지막 저장값 컬럼 추가 (skill_mode, 기본 0=OFF — 최초 접속 OFF, 이후 마지막 저장값 유지)
            """
            CREATE TABLE IF NOT EXISTS royrpg_player_settings (
                player_uuid TEXT PRIMARY KEY,
                sidebar INTEGER NOT NULL DEFAULT 1,
                xp_bar INTEGER NOT NULL DEFAULT 1,
                sb_job INTEGER NOT NULL DEFAULT 1,
                sb_skill INTEGER NOT NULL DEFAULT 1,
                sb_coins INTEGER NOT NULL DEFAULT 1,
                sb_quests INTEGER NOT NULL DEFAULT 1,
                sb_party INTEGER NOT NULL DEFAULT 1,
                skill_mode INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """,
            // 0.6.0: 파티 (party.persist: true일 때 재시작·재접속 후에도 유지)
            """
            CREATE TABLE IF NOT EXISTS royrpg_parties (
                party_id TEXT PRIMARY KEY,
                leader_uuid TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS royrpg_party_members (
                party_id TEXT NOT NULL,
                uuid TEXT PRIMARY KEY,
                joined_at INTEGER NOT NULL
            )
            """,
            // 0.8.0: royrpg_daily_quests에 horn_granted 컬럼 추가 (WAVE_CLEAR 퀘스트 뿔피리 1회 지급 플래그)
            """
            CREATE TABLE IF NOT EXISTS royrpg_daily_quests (
                uuid TEXT NOT NULL,
                quest_day TEXT NOT NULL,
                slot INTEGER NOT NULL,
                quest_type TEXT NOT NULL,
                target_id TEXT NOT NULL,
                target_name TEXT NOT NULL,
                goal INTEGER NOT NULL,
                progress INTEGER NOT NULL DEFAULT 0,
                reward INTEGER NOT NULL,
                claimed INTEGER NOT NULL DEFAULT 0,
                horn_granted INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (uuid, quest_day, slot)
            )
            """,
            // 0.12.1: 일일 퀘스트 리롤 메타 (하루 1회 무료 리롤 사용 여부·횟수 — 재접속·재시작 후 중복 리롤 방지)
            """
            CREATE TABLE IF NOT EXISTS royrpg_daily_quest_meta (
                uuid TEXT NOT NULL,
                quest_day TEXT NOT NULL,
                reroll_used INTEGER NOT NULL DEFAULT 0,
                reroll_count INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (uuid, quest_day)
            )
            """,
            // 0.7.0: 현상수배(ELITE_HUNT) — 플레이어별 활성 토벌 1건 (재접속·재시작 유지)
            """
            CREATE TABLE IF NOT EXISTS royrpg_bounties (
                uuid TEXT PRIMARY KEY,
                quest_day TEXT NOT NULL,
                mob_uuid TEXT,
                world TEXT,
                x REAL,
                y REAL,
                z REAL,
                label TEXT,
                active INTEGER NOT NULL DEFAULT 1
            )
            """,
            // 0.7.0: 정예 처치 출석 코인 일일 캡 (보조직업 royrpg_daily_coins와 분리 — special.max-daily-coins)
            """
            CREATE TABLE IF NOT EXISTS royrpg_special_coins (
                player_uuid TEXT NOT NULL,
                day TEXT NOT NULL,
                coins INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (player_uuid, day)
            )
            """,
            // 0.8.0: 웨이브 클리어 출석 코인 일일 캡 (보조직업·정예 캡과 분리 — wave.rewards.daily-coin-cap)
            """
            CREATE TABLE IF NOT EXISTS royrpg_wave_coins (
                player_uuid TEXT NOT NULL,
                day TEXT NOT NULL,
                coins INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (player_uuid, day)
            )
            """,
            // 0.9.0: 무한의 탑 일일 도전 횟수 (tower.daily-entries: 2 — KST 날짜 키)
            """
            CREATE TABLE IF NOT EXISTS royrpg_tower_daily (
                player_uuid TEXT NOT NULL,
                day TEXT NOT NULL,
                entries INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (player_uuid, day)
            )
            """,
            // 0.9.0: 무한의 탑 체크포인트·최고 층수 — 솔로(scope SOLO, scope_id '')와 파티(scope PARTY, scope_id partyId) 분리 저장
            """
            CREATE TABLE IF NOT EXISTS royrpg_tower_progress (
                player_uuid TEXT NOT NULL,
                scope TEXT NOT NULL,
                scope_id TEXT NOT NULL DEFAULT '',
                checkpoint_floor INTEGER NOT NULL DEFAULT 0,
                best_floor INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (player_uuid, scope, scope_id)
            )
            """,
            // 0.9.0: 무한의 탑 출석 코인 일일 캡 (tower.rewards.daily-coin-cap: 15 — 보조직업·정예·웨이브 캡과 분리)
            """
            CREATE TABLE IF NOT EXISTS royrpg_tower_coins (
                player_uuid TEXT NOT NULL,
                day TEXT NOT NULL,
                coins INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (player_uuid, day)
            )
            """,
            // 0.9.0: 무한의 탑 층 최초 돌파 보너스 (플레이어별 층 1회)
            """
            CREATE TABLE IF NOT EXISTS royrpg_tower_first_clear (
                player_uuid TEXT NOT NULL,
                floor INTEGER NOT NULL,
                cleared_at INTEGER NOT NULL,
                PRIMARY KEY (player_uuid, floor)
            )
            """,
            // 0.10.0: 에고 등록 오브젝트 — 대장장이 NPC(id='npc') · 강화 모루(id='anvil')
            """
            CREATE TABLE IF NOT EXISTS royrpg_ego_objects (
                id TEXT PRIMARY KEY,
                world TEXT NOT NULL,
                x REAL NOT NULL,
                y REAL NOT NULL,
                z REAL NOT NULL,
                yaw REAL NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """,
            // 0.10.0: 사망으로 분리한 에고 무기 임시 보관 (ItemStack.serializeItemsAsBytes · 리스폰/재접속 복구)
            """
            CREATE TABLE IF NOT EXISTS royrpg_ego_pending (
                player_uuid TEXT PRIMARY KEY,
                items BLOB NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """,
            // 0.12.2: 에고 설정 값 (대장장이 NPC 이름 등) — k/v 문자열 영구 저장
            """
            CREATE TABLE IF NOT EXISTS royrpg_ego_settings (
                k TEXT PRIMARY KEY,
                v TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """,
            // 0.14.0: 무한의 탑 마일스톤 최초 1회 영구 기록 (플레이어별 1회) —
            //   기존 royrpg_tower_first_clear(player_uuid, floor, cleared_at: 층별 최초 돌파 보상)와 별개 테이블.
            //   milestone: "floor_10_ego_ticket" (10층 최초 클리어 → 에고 무기 선택 교환권)
            """
            CREATE TABLE IF NOT EXISTS royrpg_tower_milestones (
                player_uuid TEXT NOT NULL,
                milestone TEXT NOT NULL,
                claimed_at INTEGER NOT NULL,
                PRIMARY KEY (player_uuid, milestone)
            )
            """
    }; 

    public record WeaponRow(String category, int level, int xp) {
    }

    public record JobRow(String job, int level, int xp, boolean mastered) {
    }

    public record PlayerJobRow(String activeJob, long lastSwitchAt) {
    }

    /** 0.4.0 개인별 UI 토글 행. 0.5.1: 사이드바 항목 4개(sbJob·sbSkill·sbCoins·sbQuests) 추가. 0.6.0: sbParty 추가. 0.7.0: skillMode(스킬 모드 마지막 저장값) 추가. */
    public record PlayerSettingsRow(boolean sidebar, boolean xpBar,
                                    boolean sbJob, boolean sbSkill, boolean sbCoins, boolean sbQuests,
                                    boolean sbParty, boolean skillMode) {
    }

    /** 0.6.0 파티 행 (royrpg_parties). */
    public record PartyRow(String partyId, UUID leaderUuid, long createdAt) {
    }

    /** 0.6.0 파티원 행 (royrpg_party_members). */
    public record PartyMemberRow(String partyId, UUID uuid, long joinedAt) {
    }

    /** 0.5.0 일일 퀘스트 행 (royrpg_daily_quests). 0.8.0: hornGranted(WAVE_CLEAR 뿔피리 지급 플래그) 추가. */
    public record DailyQuestRow(
            int slot,
            String questType,
            String targetId,
            String targetName,
            int goal,
            int progress,
            int reward,
            boolean claimed,
            boolean hornGranted
    ) {
        /** 0.7.1 이하 호환 생성자 (hornGranted=false). */
        public DailyQuestRow(int slot, String questType, String targetId, String targetName,
                             int goal, int progress, int reward, boolean claimed) {
            this(slot, questType, targetId, targetName, goal, progress, reward, claimed, false);
        }
    }

    /** 0.12.1 일일 퀘스트 리롤 메타 행 (royrpg_daily_quest_meta) — rerollUsed(사용 여부) · rerollCount(사용 횟수). */
    public record DailyQuestMetaRow(boolean rerollUsed, int rerollCount) {
    }

    /** 0.10.0 에고 오브젝트 행 (royrpg_ego_objects) — 대장장이 NPC · 강화 모루 좌표. */
    public record EgoObjectRow(String world, double x, double y, double z, float yaw) {
    }

    /** 0.7.0 현상수배 행 (royrpg_bounties) — 플레이어별 활성 토벌 1건. */
    public record BountyRow(
            UUID uuid,
            String questDay,
            UUID mobUuid,
            String world,
            double x,
            double y,
            double z,
            String label,
            boolean active
    ) {
    }

    private final Plugin plugin;

    public RoyRpgDatabase(Plugin plugin) {
        this.plugin = plugin;
    }

    private DatabaseManager db() {
        return RoyCorePlugin.getInstance().getDatabaseManager();
    }

    /** 0.5.1/0.6.0: 기존 royrpg_player_settings 테이블에 부족한 사이드바 항목 컬럼을 안전하게 추가합니다. */
    private static final String[] SETTINGS_SIDEBAR_COLUMNS = {"sb_job", "sb_skill", "sb_coins", "sb_quests", "sb_party"};
    /** 0.7.0: 스킬 모드 저장 컬럼 — 기본 0(OFF). 기존 행은 그대로 두고 컬럼만 추가합니다. */
    private static final String[] SETTINGS_OFF_DEFAULT_COLUMNS = {"skill_mode"};

    public void initializeSchema() throws SQLException {
        db().execute(conn -> {
            try (Statement statement = conn.createStatement()) {
                for (String sql : SCHEMA) {
                    statement.execute(sql.trim());
                }
            }
        });
        migrateSettingsColumns();
        migrateDailyQuestColumns();
    }

    /**
     * 0.8.0 마이그레이션: 0.5.0~0.7.1에서 만든 royrpg_daily_quests 테이블에는 horn_granted 컬럼이 없습니다.
     * 기존 행은 그대로 두고 빠진 컬럼만 ALTER TABLE ADD COLUMN(기본값 0=미지급)으로 추가합니다. (기존 DB 손실 0건)
     */
    private void migrateDailyQuestColumns() throws SQLException {
        db().execute(conn -> {
            java.util.Set<String> existing = new java.util.HashSet<>();
            try (Statement statement = conn.createStatement();
                 ResultSet rs = statement.executeQuery("PRAGMA table_info(royrpg_daily_quests)")) {
                while (rs.next()) {
                    existing.add(rs.getString("name"));
                }
            }
            if (!existing.contains("horn_granted")) {
                try (Statement statement = conn.createStatement()) {
                    statement.execute("ALTER TABLE royrpg_daily_quests ADD COLUMN horn_granted INTEGER NOT NULL DEFAULT 0");
                }
                plugin.getLogger().info("royrpg_daily_quests 테이블에 horn_granted 컬럼을 추가했습니다. (기본 0=미지급)");
            }
        });
    }

    /**
     * 0.5.1/0.6.0 마이그레이션: 0.4.0~0.5.0에서 만든 royrpg_player_settings 테이블에는
     * sb_job·sb_skill·sb_coins·sb_quests·sb_party 컬럼이 없습니다. 기존 행은 그대로 두고
     * 빠진 컬럼만 ALTER TABLE ADD COLUMN(기본값 1=ON)으로 추가합니다. (기존 DB 손실 0건)
     */
    private void migrateSettingsColumns() throws SQLException {
        db().execute(conn -> {
            java.util.Set<String> existing = new java.util.HashSet<>();
            try (Statement statement = conn.createStatement();
                 ResultSet rs = statement.executeQuery("PRAGMA table_info(royrpg_player_settings)")) {
                while (rs.next()) {
                    existing.add(rs.getString("name"));
                }
            }
            try (Statement statement = conn.createStatement()) {
                for (String column : SETTINGS_SIDEBAR_COLUMNS) {
                    if (!existing.contains(column)) {
                        statement.execute("ALTER TABLE royrpg_player_settings ADD COLUMN "
                                + column + " INTEGER NOT NULL DEFAULT 1");
                        plugin.getLogger().info("royrpg_player_settings 테이블에 " + column + " 컬럼을 추가했습니다. (기본 1=ON)");
                    }
                }
                for (String column : SETTINGS_OFF_DEFAULT_COLUMNS) {
                    if (!existing.contains(column)) {
                        statement.execute("ALTER TABLE royrpg_player_settings ADD COLUMN "
                                + column + " INTEGER NOT NULL DEFAULT 0");
                        plugin.getLogger().info("royrpg_player_settings 테이블에 " + column + " 컬럼을 추가했습니다. (기본 0=OFF)");
                    }
                }
            }
        });
    }

    // ------------------------------------------------------------------
    // Weapon proficiency
    // ------------------------------------------------------------------

    public List<WeaponRow> loadWeaponRows(UUID playerId) {
        try {
            return db().query(conn -> {
                List<WeaponRow> rows = new ArrayList<>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT category, level, xp FROM royrpg_weapon_proficiency WHERE player_uuid = ?")) {
                    ps.setString(1, playerId.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            rows.add(new WeaponRow(rs.getString("category"), rs.getInt("level"), rs.getInt("xp")));
                        }
                    }
                }
                return rows;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "무기 숙련도 불러오기 실패: " + playerId, ex);
            return List.of();
        }
    }

    public void saveWeapon(UUID playerId, String category, int level, int xp) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_weapon_proficiency(player_uuid, category, level, xp, updated_at) "
                                + "VALUES(?, ?, ?, ?, ?) "
                                + "ON CONFLICT(player_uuid, category) DO UPDATE SET "
                                + "level = excluded.level, xp = excluded.xp, updated_at = excluded.updated_at")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, category);
                    ps.setInt(3, level);
                    ps.setInt(4, xp);
                    ps.setLong(5, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "무기 숙련도 저장 실패: " + playerId + " / " + category, ex);
        }
    }

    // ------------------------------------------------------------------
    // Jobs
    // ------------------------------------------------------------------

    public List<JobRow> loadJobRows(UUID playerId) {
        try {
            return db().query(conn -> {
                List<JobRow> rows = new ArrayList<>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT job, level, xp, mastered FROM royrpg_jobs WHERE player_uuid = ?")) {
                    ps.setString(1, playerId.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            rows.add(new JobRow(rs.getString("job"), rs.getInt("level"), rs.getInt("xp"),
                                    rs.getInt("mastered") != 0));
                        }
                    }
                }
                return rows;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "보조직업 불러오기 실패: " + playerId, ex);
            return List.of();
        }
    }

    public void saveJob(UUID playerId, String job, int level, int xp, boolean mastered) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_jobs(player_uuid, job, level, xp, mastered, updated_at) "
                                + "VALUES(?, ?, ?, ?, ?, ?) "
                                + "ON CONFLICT(player_uuid, job) DO UPDATE SET "
                                + "level = excluded.level, xp = excluded.xp, mastered = excluded.mastered, "
                                + "updated_at = excluded.updated_at")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, job);
                    ps.setInt(3, level);
                    ps.setInt(4, xp);
                    ps.setInt(5, mastered ? 1 : 0);
                    ps.setLong(6, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "보조직업 저장 실패: " + playerId + " / " + job, ex);
        }
    }

    public PlayerJobRow loadPlayerJob(UUID playerId) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT active_job, last_switch_at FROM royrpg_player_job WHERE player_uuid = ?")) {
                    ps.setString(1, playerId.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return new PlayerJobRow(rs.getString("active_job"), rs.getLong("last_switch_at"));
                        }
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "활성 직업 불러오기 실패: " + playerId, ex);
            return null;
        }
    }

    public void savePlayerJob(UUID playerId, String activeJob, long lastSwitchAt) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_player_job(player_uuid, active_job, last_switch_at, updated_at) "
                                + "VALUES(?, ?, ?, ?) "
                                + "ON CONFLICT(player_uuid) DO UPDATE SET active_job = excluded.active_job, "
                                + "last_switch_at = excluded.last_switch_at, updated_at = excluded.updated_at")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, activeJob);
                    ps.setLong(3, lastSwitchAt);
                    ps.setLong(4, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "활성 직업 저장 실패: " + playerId, ex);
        }
    }

    // ------------------------------------------------------------------
    // Daily job coins (Asia/Seoul date key)
    // ------------------------------------------------------------------

    public int getDailyCoins(UUID playerId, String day) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT coins FROM royrpg_daily_coins WHERE player_uuid = ? AND day = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, day);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getInt("coins") : 0;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 코인 조회 실패: " + playerId, ex);
            return 0;
        }
    }

    public void setDailyCoins(UUID playerId, String day, int coins) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_daily_coins(player_uuid, day, coins) VALUES(?, ?, ?) "
                                + "ON CONFLICT(player_uuid, day) DO UPDATE SET coins = excluded.coins")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, day);
                    ps.setInt(3, coins);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 코인 저장 실패: " + playerId, ex);
        }
    }

    // ------------------------------------------------------------------
    // 0.4.0 개인별 UI 토글 (사이드바·XP 보스바)
    // ------------------------------------------------------------------

    public PlayerSettingsRow loadSettings(UUID playerId) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT sidebar, xp_bar, sb_job, sb_skill, sb_coins, sb_quests, sb_party, skill_mode "
                                + "FROM royrpg_player_settings WHERE player_uuid = ?")) {
                    ps.setString(1, playerId.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return new PlayerSettingsRow(
                                    rs.getInt("sidebar") != 0,
                                    rs.getInt("xp_bar") != 0,
                                    rs.getInt("sb_job") != 0,
                                    rs.getInt("sb_skill") != 0,
                                    rs.getInt("sb_coins") != 0,
                                    rs.getInt("sb_quests") != 0,
                                    rs.getInt("sb_party") != 0,
                                    rs.getInt("skill_mode") != 0);
                        }
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "UI 토글 불러오기 실패: " + playerId, ex);
            return null;
        }
    }

    public void saveSettings(UUID playerId, boolean sidebar, boolean xpBar,
                             boolean sbJob, boolean sbSkill, boolean sbCoins, boolean sbQuests,
                             boolean sbParty, boolean skillMode) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_player_settings(player_uuid, sidebar, xp_bar, sb_job, sb_skill, sb_coins, sb_quests, sb_party, skill_mode, updated_at) "
                                + "VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                                + "ON CONFLICT(player_uuid) DO UPDATE SET sidebar = excluded.sidebar, "
                                + "xp_bar = excluded.xp_bar, sb_job = excluded.sb_job, sb_skill = excluded.sb_skill, "
                                + "sb_coins = excluded.sb_coins, sb_quests = excluded.sb_quests, sb_party = excluded.sb_party, "
                                + "skill_mode = excluded.skill_mode, updated_at = excluded.updated_at")) {
                    ps.setString(1, playerId.toString());
                    ps.setInt(2, sidebar ? 1 : 0);
                    ps.setInt(3, xpBar ? 1 : 0);
                    ps.setInt(4, sbJob ? 1 : 0);
                    ps.setInt(5, sbSkill ? 1 : 0);
                    ps.setInt(6, sbCoins ? 1 : 0);
                    ps.setInt(7, sbQuests ? 1 : 0);
                    ps.setInt(8, sbParty ? 1 : 0);
                    ps.setInt(9, skillMode ? 1 : 0);
                    ps.setLong(10, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "UI 토글 저장 실패: " + playerId, ex);
        }
    }

    // ------------------------------------------------------------------
    // 0.6.0 파티 (royrpg_parties · royrpg_party_members)
    // ------------------------------------------------------------------

    public List<PartyRow> loadParties() {
        try {
            return db().query(conn -> {
                List<PartyRow> rows = new ArrayList<>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT party_id, leader_uuid, created_at FROM royrpg_parties");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        UUID leader = parseUuid(rs.getString("leader_uuid"));
                        rows.add(new PartyRow(rs.getString("party_id"), leader, rs.getLong("created_at")));
                    }
                }
                return rows;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "파티 불러오기 실패", ex);
            return List.of();
        }
    }

    public List<PartyMemberRow> loadPartyMembers() {
        try {
            return db().query(conn -> {
                List<PartyMemberRow> rows = new ArrayList<>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT party_id, uuid, joined_at FROM royrpg_party_members ORDER BY joined_at");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        UUID uuid = parseUuid(rs.getString("uuid"));
                        if (uuid != null) {
                            rows.add(new PartyMemberRow(rs.getString("party_id"), uuid, rs.getLong("joined_at")));
                        }
                    }
                }
                return rows;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "파티원 불러오기 실패", ex);
            return List.of();
        }
    }

    private static UUID parseUuid(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public void saveParty(String partyId, UUID leader, long createdAt) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_parties(party_id, leader_uuid, created_at) VALUES(?, ?, ?) "
                                + "ON CONFLICT(party_id) DO UPDATE SET leader_uuid = excluded.leader_uuid")) {
                    ps.setString(1, partyId);
                    ps.setString(2, leader == null ? null : leader.toString());
                    ps.setLong(3, createdAt);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "파티 저장 실패: " + partyId, ex);
        }
    }

    public void updatePartyLeader(String partyId, UUID leader) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE royrpg_parties SET leader_uuid = ? WHERE party_id = ?")) {
                    ps.setString(1, leader == null ? null : leader.toString());
                    ps.setString(2, partyId);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "파티 리더 저장 실패: " + partyId, ex);
        }
    }

    /** 파티 행과 그 파티원 행을 모두 삭제합니다. */
    public void deletePartyRow(String partyId) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM royrpg_party_members WHERE party_id = ?")) {
                    ps.setString(1, partyId);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM royrpg_parties WHERE party_id = ?")) {
                    ps.setString(1, partyId);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "파티 삭제 실패: " + partyId, ex);
        }
    }

    /** 파티원 추가(이미 다른 파티에 있으면 그 행을 옮깁니다 — uuid PK). */
    public void addPartyMember(String partyId, UUID uuid, long joinedAt) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_party_members(party_id, uuid, joined_at) VALUES(?, ?, ?) "
                                + "ON CONFLICT(uuid) DO UPDATE SET party_id = excluded.party_id, joined_at = excluded.joined_at")) {
                    ps.setString(1, partyId);
                    ps.setString(2, uuid.toString());
                    ps.setLong(3, joinedAt);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "파티원 저장 실패: " + uuid, ex);
        }
    }

    public void removePartyMember(UUID uuid) {
        deleteByPlayer("DELETE FROM royrpg_party_members WHERE uuid = ?", uuid);
    }

    /** party.persist=false일 때 남은 파티 기록을 모두 정리합니다. */
    public void clearParties() {
        try {
            db().execute(conn -> {
                try (Statement statement = conn.createStatement()) {
                    statement.executeUpdate("DELETE FROM royrpg_party_members");
                    statement.executeUpdate("DELETE FROM royrpg_parties");
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "파티 기록 정리 실패", ex);
        }
    }

    // ------------------------------------------------------------------
    // 0.4.0 관리자 초기화 (처음 접속한 캐릭터 상태로 — 인벤토리 아이템은 건드리지 않음)
    // ------------------------------------------------------------------

    public void deleteWeaponRows(UUID playerId) {
        deleteByPlayer("DELETE FROM royrpg_weapon_proficiency WHERE player_uuid = ?", playerId);
    }

    public void deleteJobRows(UUID playerId) {
        deleteByPlayer("DELETE FROM royrpg_jobs WHERE player_uuid = ?", playerId);
    }

    public void deletePlayerJob(UUID playerId) {
        deleteByPlayer("DELETE FROM royrpg_player_job WHERE player_uuid = ?", playerId);
    }

    public void deleteDailyCoins(UUID playerId) {
        deleteByPlayer("DELETE FROM royrpg_daily_coins WHERE player_uuid = ?", playerId);
    }

    // ------------------------------------------------------------------
    // 0.5.0 일일 퀘스트 (royrpg_daily_quests)
    // ------------------------------------------------------------------

    public List<DailyQuestRow> loadDailyQuests(UUID playerId, String questDay) {
        try {
            return db().query(conn -> {
                List<DailyQuestRow> rows = new ArrayList<>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT slot, quest_type, target_id, target_name, goal, progress, reward, claimed, horn_granted "
                                + "FROM royrpg_daily_quests WHERE uuid = ? AND quest_day = ? ORDER BY slot")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, questDay);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            rows.add(new DailyQuestRow(
                                    rs.getInt("slot"),
                                    rs.getString("quest_type"),
                                    rs.getString("target_id"),
                                    rs.getString("target_name"),
                                    rs.getInt("goal"),
                                    rs.getInt("progress"),
                                    rs.getInt("reward"),
                                    rs.getInt("claimed") != 0,
                                    rs.getInt("horn_granted") != 0));
                        }
                    }
                }
                return rows;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 퀘스트 불러오기 실패: " + playerId + " / " + questDay, ex);
            return List.of();
        }
    }

    public void saveDailyQuest(UUID playerId, String questDay, DailyQuestRow row) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_daily_quests(uuid, quest_day, slot, quest_type, target_id, target_name, goal, progress, reward, claimed, horn_granted) "
                                + "VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                                + "ON CONFLICT(uuid, quest_day, slot) DO UPDATE SET quest_type = excluded.quest_type, "
                                + "target_id = excluded.target_id, target_name = excluded.target_name, goal = excluded.goal, "
                                + "progress = excluded.progress, reward = excluded.reward, claimed = excluded.claimed, "
                                + "horn_granted = excluded.horn_granted")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, questDay);
                    ps.setInt(3, row.slot());
                    ps.setString(4, row.questType());
                    ps.setString(5, row.targetId());
                    ps.setString(6, row.targetName());
                    ps.setInt(7, row.goal());
                    ps.setInt(8, row.progress());
                    ps.setInt(9, row.reward());
                    ps.setInt(10, row.claimed() ? 1 : 0);
                    ps.setInt(11, row.hornGranted() ? 1 : 0);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 퀘스트 저장 실패: " + playerId + " / " + questDay, ex);
        }
    }

    public void updateDailyQuestProgress(UUID playerId, String questDay, int slot, int progress) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE royrpg_daily_quests SET progress = ? WHERE uuid = ? AND quest_day = ? AND slot = ?")) {
                    ps.setInt(1, progress);
                    ps.setString(2, playerId.toString());
                    ps.setString(3, questDay);
                    ps.setInt(4, slot);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 퀘스트 진행 저장 실패: " + playerId, ex);
        }
    }

    /** claimed = 1로 표시합니다. 이미 수령한 행이면 false를 돌려줘 중복 수령을 막습니다. */
    public boolean markDailyQuestClaimed(UUID playerId, String questDay, int slot) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE royrpg_daily_quests SET claimed = 1 WHERE uuid = ? AND quest_day = ? AND slot = ? AND claimed = 0")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, questDay);
                    ps.setInt(3, slot);
                    return ps.executeUpdate() > 0;
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 퀘스트 수령 저장 실패: " + playerId, ex);
            return false;
        }
    }

    /**
     * 0.8.0 WAVE_CLEAR 퀘스트 뿔피리 지급 플래그를 0 → 1로 원자적 갱신합니다.
     * 이미 1이면 false — 같은 날 같은 퀘스트에 뿔피리를 중복 지급하지 않습니다.
     */
    public boolean markDailyQuestHornGranted(UUID playerId, String questDay, int slot) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE royrpg_daily_quests SET horn_granted = 1 WHERE uuid = ? AND quest_day = ? AND slot = ? AND horn_granted = 0")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, questDay);
                    ps.setInt(3, slot);
                    return ps.executeUpdate() > 0;
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 퀘스트 뿔피리 지급 플래그 저장 실패: " + playerId, ex);
            return false;
        }
    }

    /** 뿔피리 지급 중 실패했을 때 horn_granted를 0으로 되돌립니다. */
    public void unmarkDailyQuestHornGranted(UUID playerId, String questDay, int slot) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE royrpg_daily_quests SET horn_granted = 0 WHERE uuid = ? AND quest_day = ? AND slot = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, questDay);
                    ps.setInt(3, slot);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 퀘스트 뿔피리 지급 플래그 되돌리기 실패: " + playerId, ex);
        }
    }

    // ------------------------------------------------------------------
    // 0.8.0 웨이브 클리어 코인 캡 (royrpg_wave_coins)
    // ------------------------------------------------------------------

    public int getWaveCoins(UUID playerId, String day) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT coins FROM royrpg_wave_coins WHERE player_uuid = ? AND day = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, day);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getInt("coins") : 0;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "웨이브 코인 조회 실패: " + playerId, ex);
            return 0;
        }
    }

    public void setWaveCoins(UUID playerId, String day, int coins) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_wave_coins(player_uuid, day, coins) VALUES(?, ?, ?) "
                                + "ON CONFLICT(player_uuid, day) DO UPDATE SET coins = excluded.coins")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, day);
                    ps.setInt(3, coins);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "웨이브 코인 저장 실패: " + playerId, ex);
        }
    }

    public void deleteWaveCoins(UUID playerId) {
        deleteByPlayer("DELETE FROM royrpg_wave_coins WHERE player_uuid = ?", playerId);
    }

    // ------------------------------------------------------------------
    // 0.7.0 현상수배 (royrpg_bounties) · 정예 코인 캡 (royrpg_special_coins)
    // ------------------------------------------------------------------

    public List<BountyRow> loadBounties() {
        try {
            return db().query(conn -> {
                List<BountyRow> rows = new ArrayList<>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT uuid, quest_day, mob_uuid, world, x, y, z, label, active FROM royrpg_bounties");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        UUID uuid = parseUuid(rs.getString("uuid"));
                        if (uuid == null) {
                            continue;
                        }
                        rows.add(new BountyRow(
                                uuid,
                                rs.getString("quest_day"),
                                parseUuid(rs.getString("mob_uuid")),
                                rs.getString("world"),
                                rs.getDouble("x"),
                                rs.getDouble("y"),
                                rs.getDouble("z"),
                                rs.getString("label"),
                                rs.getInt("active") != 0));
                    }
                }
                return rows;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "현상수배 불러오기 실패", ex);
            return List.of();
        }
    }

    public void saveBounty(BountyRow row) {
        if (row == null || row.uuid() == null) {
            return;
        }
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_bounties(uuid, quest_day, mob_uuid, world, x, y, z, label, active) "
                                + "VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?) "
                                + "ON CONFLICT(uuid) DO UPDATE SET quest_day = excluded.quest_day, "
                                + "mob_uuid = excluded.mob_uuid, world = excluded.world, x = excluded.x, "
                                + "y = excluded.y, z = excluded.z, label = excluded.label, active = excluded.active")) {
                    ps.setString(1, row.uuid().toString());
                    ps.setString(2, row.questDay());
                    ps.setString(3, row.mobUuid() == null ? null : row.mobUuid().toString());
                    ps.setString(4, row.world());
                    ps.setDouble(5, row.x());
                    ps.setDouble(6, row.y());
                    ps.setDouble(7, row.z());
                    ps.setString(8, row.label());
                    ps.setInt(9, row.active() ? 1 : 0);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "현상수배 저장 실패: " + row.uuid(), ex);
        }
    }

    public void deleteBounty(UUID playerId) {
        deleteByPlayer("DELETE FROM royrpg_bounties WHERE uuid = ?", playerId);
    }

    public void deleteSpecialCoins(UUID playerId) {
        deleteByPlayer("DELETE FROM royrpg_special_coins WHERE player_uuid = ?", playerId);
    }

    public int getSpecialCoins(UUID playerId, String day) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT coins FROM royrpg_special_coins WHERE player_uuid = ? AND day = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, day);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getInt("coins") : 0;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "정예 코인 조회 실패: " + playerId, ex);
            return 0;
        }
    }

    public void setSpecialCoins(UUID playerId, String day, int coins) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_special_coins(player_uuid, day, coins) VALUES(?, ?, ?) "
                                + "ON CONFLICT(player_uuid, day) DO UPDATE SET coins = excluded.coins")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, day);
                    ps.setInt(3, coins);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "정예 코인 저장 실패: " + playerId, ex);
        }
    }

    /** 출석 코인 지급 실패 시 claimed를 되돌립니다. */
    public void unmarkDailyQuestClaimed(UUID playerId, String questDay, int slot) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE royrpg_daily_quests SET claimed = 0 WHERE uuid = ? AND quest_day = ? AND slot = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, questDay);
                    ps.setInt(3, slot);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 퀘스트 수령 되돌리기 실패: " + playerId, ex);
        }
    }

    public void deleteDailyQuests(UUID playerId) {
        deleteByPlayer("DELETE FROM royrpg_daily_quests WHERE uuid = ?", playerId);
    }

    // ------------------------------------------------------------------
    // 0.12.1 일일 퀘스트 리롤 메타 (royrpg_daily_quest_meta)
    // ------------------------------------------------------------------

    /** 오늘의 리롤 사용 여부·횟수를 불러옵니다. 행이 없으면 (사용 안 함, 0회)입니다. */
    public DailyQuestMetaRow loadDailyQuestMeta(UUID playerId, String questDay) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT reroll_used, reroll_count FROM royrpg_daily_quest_meta WHERE uuid = ? AND quest_day = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, questDay);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return new DailyQuestMetaRow(rs.getInt("reroll_used") != 0, rs.getInt("reroll_count"));
                        }
                    }
                }
                return new DailyQuestMetaRow(false, 0);
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 퀘스트 리롤 메타 불러오기 실패: " + playerId + " / " + questDay, ex);
            return new DailyQuestMetaRow(false, 0);
        }
    }

    /**
     * 0.12.1: 리롤 1회를 DB에서 원자적으로 소모합니다 — reroll_count가 limit 미만일 때만
     * INSERT(1회) 또는 reroll_count + 1 갱신(성공 시 true). 재접속·서버 재시작 후에도 중복 리롤을 막습니다.
     */
    public boolean consumeDailyQuestReroll(UUID playerId, String questDay, int limit) {
        if (limit <= 0) {
            return false;
        }
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_daily_quest_meta(uuid, quest_day, reroll_used, reroll_count) VALUES(?, ?, 1, 1) "
                                + "ON CONFLICT(uuid, quest_day) DO UPDATE SET reroll_used = 1, "
                                + "reroll_count = royrpg_daily_quest_meta.reroll_count + 1 "
                                + "WHERE royrpg_daily_quest_meta.reroll_count < ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, questDay);
                    ps.setInt(3, limit);
                    return ps.executeUpdate() > 0;
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 퀘스트 리롤 사용 기록 실패: " + playerId + " / " + questDay, ex);
            return false;
        }
    }

    /** 리롤 결과 생성이 실패했을 때 소모한 1회를 되돌립니다 (횟수가 0이 되면 행 삭제). */
    public void refundDailyQuestReroll(UUID playerId, String questDay) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE royrpg_daily_quest_meta SET reroll_count = reroll_count - 1, "
                                + "reroll_used = CASE WHEN reroll_count - 1 > 0 THEN 1 ELSE 0 END "
                                + "WHERE uuid = ? AND quest_day = ? AND reroll_count > 0")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, questDay);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM royrpg_daily_quest_meta WHERE uuid = ? AND quest_day = ? AND reroll_count <= 0")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, questDay);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "일일 퀘스트 리롤 사용 되돌리기 실패: " + playerId + " / " + questDay, ex);
        }
    }

    public void deleteDailyQuestMeta(UUID playerId) {
        deleteByPlayer("DELETE FROM royrpg_daily_quest_meta WHERE uuid = ?", playerId);
    }

    // ------------------------------------------------------------------
    // 0.9.0 무한의 탑 (royrpg_tower_daily · royrpg_tower_progress · royrpg_tower_coins · royrpg_tower_first_clear)
    // ------------------------------------------------------------------

    public int getTowerDaily(UUID playerId, String day) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT entries FROM royrpg_tower_daily WHERE player_uuid = ? AND day = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, day);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getInt("entries") : 0;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 일일 도전 횟수 조회 실패: " + playerId, ex);
            return 0;
        }
    }

    public void setTowerDaily(UUID playerId, String day, int entries) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_tower_daily(player_uuid, day, entries) VALUES(?, ?, ?) "
                                + "ON CONFLICT(player_uuid, day) DO UPDATE SET entries = excluded.entries")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, day);
                    ps.setInt(3, entries);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 일일 도전 횟수 저장 실패: " + playerId, ex);
        }
    }

    /** 0.9.0 탑 진행 행 (royrpg_tower_progress) — 솔로/파티 분리. */
    public record TowerProgressRow(String scope, String scopeId, int checkpointFloor, int bestFloor) {
    }

    public TowerProgressRow getTowerProgress(UUID playerId, String scope, String scopeId) {
        String sid = scopeId == null ? "" : scopeId;
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT checkpoint_floor, best_floor FROM royrpg_tower_progress "
                                + "WHERE player_uuid = ? AND scope = ? AND scope_id = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, scope);
                    ps.setString(3, sid);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return new TowerProgressRow(scope, sid, rs.getInt("checkpoint_floor"), rs.getInt("best_floor"));
                        }
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 진행도 조회 실패: " + playerId, ex);
            return null;
        }
    }

    /** 체크포인트를 저장합니다 (더 높은 층일 때만 올라감 · best_floor도 함께 갱신). */
    public void saveTowerCheckpoint(UUID playerId, String scope, String scopeId, int floor) {
        String sid = scopeId == null ? "" : scopeId;
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_tower_progress(player_uuid, scope, scope_id, checkpoint_floor, best_floor, updated_at) "
                                + "VALUES(?, ?, ?, ?, ?, ?) "
                                + "ON CONFLICT(player_uuid, scope, scope_id) DO UPDATE SET "
                                + "checkpoint_floor = MAX(checkpoint_floor, excluded.checkpoint_floor), "
                                + "best_floor = MAX(best_floor, excluded.best_floor), updated_at = excluded.updated_at")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, scope);
                    ps.setString(3, sid);
                    ps.setInt(4, Math.max(0, floor));
                    ps.setInt(5, Math.max(0, floor));
                    ps.setLong(6, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 체크포인트 저장 실패: " + playerId, ex);
        }
    }

    /** 최고 층수(best_floor)만 갱신합니다 (체크포인트는 유지). */
    public void updateTowerBest(UUID playerId, String scope, String scopeId, int floor) {
        String sid = scopeId == null ? "" : scopeId;
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_tower_progress(player_uuid, scope, scope_id, checkpoint_floor, best_floor, updated_at) "
                                + "VALUES(?, ?, ?, 0, ?, ?) "
                                + "ON CONFLICT(player_uuid, scope, scope_id) DO UPDATE SET "
                                + "best_floor = MAX(best_floor, excluded.best_floor), updated_at = excluded.updated_at")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, scope);
                    ps.setString(3, sid);
                    ps.setInt(4, Math.max(0, floor));
                    ps.setLong(5, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 최고 층수 저장 실패: " + playerId, ex);
        }
    }

    /** 플레이어의 모든 범위(솔로+파티) 최고 층수. */
    public int getTowerBest(UUID playerId) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COALESCE(MAX(best_floor), 0) AS best FROM royrpg_tower_progress WHERE player_uuid = ?")) {
                    ps.setString(1, playerId.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getInt("best") : 0;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 최고 층수 조회 실패: " + playerId, ex);
            return 0;
        }
    }

    public int getTowerCoins(UUID playerId, String day) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT coins FROM royrpg_tower_coins WHERE player_uuid = ? AND day = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, day);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getInt("coins") : 0;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 코인 조회 실패: " + playerId, ex);
            return 0;
        }
    }

    public void setTowerCoins(UUID playerId, String day, int coins) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_tower_coins(player_uuid, day, coins) VALUES(?, ?, ?) "
                                + "ON CONFLICT(player_uuid, day) DO UPDATE SET coins = excluded.coins")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, day);
                    ps.setInt(3, coins);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 코인 저장 실패: " + playerId, ex);
        }
    }

    /** 층 최초 돌파 보너스를 이미 받았는지. */
    public boolean hasTowerFirstClear(UUID playerId, int floor) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT 1 FROM royrpg_tower_first_clear WHERE player_uuid = ? AND floor = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setInt(2, floor);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next();
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 최초 돌파 조회 실패: " + playerId + " / " + floor, ex);
            return true;
        }
    }

    /** 층 최초 돌파 보너스를 원자적으로 1회만 기록합니다. 이미 받았으면 false. */
    public boolean markTowerFirstClear(UUID playerId, int floor) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT OR IGNORE INTO royrpg_tower_first_clear(player_uuid, floor, cleared_at) VALUES(?, ?, ?)")) {
                    ps.setString(1, playerId.toString());
                    ps.setInt(2, floor);
                    ps.setLong(3, System.currentTimeMillis());
                    return ps.executeUpdate() > 0;
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 최초 돌파 기록 실패: " + playerId + " / " + floor, ex);
            return false;
        }
    }

    /** ─ /royrpg reset <플레이어> tower: 플레이어의 탑 기록(일일 도전·체크포인트·최고 층수·코인 캡·최초 돌파·마일스톤)을 모두 삭제합니다. */
    public void deleteTowerPlayer(UUID playerId) {
        deleteByPlayer("DELETE FROM royrpg_tower_daily WHERE player_uuid = ?", playerId);
        deleteByPlayer("DELETE FROM royrpg_tower_progress WHERE player_uuid = ?", playerId);
        deleteByPlayer("DELETE FROM royrpg_tower_coins WHERE player_uuid = ?", playerId);
        deleteByPlayer("DELETE FROM royrpg_tower_first_clear WHERE player_uuid = ?", playerId);
        deleteByPlayer("DELETE FROM royrpg_tower_milestones WHERE player_uuid = ?", playerId);
    }

    // ------------------------------------------------------------------
    // 0.14.0 무한의 탑 마일스톤 (royrpg_tower_milestones — 플레이어별 1회 영구)
    // ------------------------------------------------------------------

    /** 해당 플레이어가 이 마일스톤을 이미 수령했는지. 조회 실패 시 true(중복 지급 방지 우선). */
    public boolean hasTowerMilestone(UUID playerId, String milestone) {
        if (playerId == null || milestone == null) {
            return true;
        }
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT 1 FROM royrpg_tower_milestones WHERE player_uuid = ? AND milestone = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, milestone);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next();
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 마일스톤 조회 실패: " + playerId + " / " + milestone, ex);
            return true;
        }
    }

    /**
     * 마일스톤 수령을 원자적으로 기록합니다. 처음이면 행을 넣고 true, 이미 있으면 false.
     * (INSERT OR IGNORE + executeUpdate > 0 — 동시 클리어에도 1회만 지급)
     */
    public boolean claimTowerMilestone(UUID playerId, String milestone) {
        if (playerId == null || milestone == null) {
            return false;
        }
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT OR IGNORE INTO royrpg_tower_milestones(player_uuid, milestone, claimed_at) VALUES(?, ?, ?)")) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, milestone);
                    ps.setLong(3, System.currentTimeMillis());
                    return ps.executeUpdate() > 0;
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 마일스톤 기록 실패: " + playerId + " / " + milestone, ex);
            return false;
        }
    }

    public void deleteTowerCoins(UUID playerId) {
        deleteByPlayer("DELETE FROM royrpg_tower_coins WHERE player_uuid = ?", playerId);
    }

    // ------------------------------------------------------------------
    // 0.10.0 화염 에고 무기 (royrpg_ego_objects · royrpg_ego_pending)
    // ------------------------------------------------------------------

    /** 에고 오브젝트(NPC/강화 모루) 좌표를 저장합니다. */
    public void saveEgoObject(String id, String world, double x, double y, double z, float yaw) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_ego_objects(id, world, x, y, z, yaw, updated_at) VALUES(?, ?, ?, ?, ?, ?, ?) "
                                + "ON CONFLICT(id) DO UPDATE SET world = excluded.world, x = excluded.x, y = excluded.y, "
                                + "z = excluded.z, yaw = excluded.yaw, updated_at = excluded.updated_at")) {
                    ps.setString(1, id);
                    ps.setString(2, world);
                    ps.setDouble(3, x);
                    ps.setDouble(4, y);
                    ps.setDouble(5, z);
                    ps.setDouble(6, yaw);
                    ps.setLong(7, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "에고 오브젝트 저장 실패: " + id, ex);
        }
    }

    /** 에고 오브젝트 좌표를 읽습니다 (없으면 null). */
    public EgoObjectRow loadEgoObject(String id) {
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT world, x, y, z, yaw FROM royrpg_ego_objects WHERE id = ?")) {
                    ps.setString(1, id);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return new EgoObjectRow(rs.getString("world"), rs.getDouble("x"), rs.getDouble("y"),
                                    rs.getDouble("z"), rs.getFloat("yaw"));
                        }
                        return null;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "에고 오브젝트 조회 실패: " + id, ex);
            return null;
        }
    }

    public void deleteEgoObject(String id) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM royrpg_ego_objects WHERE id = ?")) {
                    ps.setString(1, id);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "에고 오브젝트 삭제 실패: " + id, ex);
        }
    }

    /** 사망으로 분리한 에고 무기 아이템 목록(직렬화 바이트)을 저장합니다. */
    public void saveEgoPending(UUID playerId, byte[] items) {
        if (playerId == null || items == null) {
            return;
        }
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_ego_pending(player_uuid, items, updated_at) VALUES(?, ?, ?) "
                                + "ON CONFLICT(player_uuid) DO UPDATE SET items = excluded.items, updated_at = excluded.updated_at")) {
                    ps.setString(1, playerId.toString());
                    ps.setBytes(2, items);
                    ps.setLong(3, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "에고 무기 사망 보관 저장 실패: " + playerId, ex);
        }
    }

    /** 사망으로 분리한 에고 무기 보관분을 읽습니다 (없으면 null). */
    public byte[] loadEgoPending(UUID playerId) {
        if (playerId == null) {
            return null;
        }
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT items FROM royrpg_ego_pending WHERE player_uuid = ?")) {
                    ps.setString(1, playerId.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getBytes("items") : null;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "에고 무기 사망 보관 조회 실패: " + playerId, ex);
            return null;
        }
    }

    public void deleteEgoPending(UUID playerId) {
        if (playerId == null) {
            return;
        }
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM royrpg_ego_pending WHERE player_uuid = ?")) {
                    ps.setString(1, playerId.toString());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "에고 무기 사망 보관 삭제 실패: " + playerId, ex);
        }
    }

    // ------------------------------------------------------------------
    // 0.12.2 에고 설정 값 (royrpg_ego_settings — 대장장이 NPC 이름 등)
    // ------------------------------------------------------------------

    /** 에고 설정 값을 저장합니다 (없으면 삽입, 있으면 덩어쓰기). */
    public void saveEgoSetting(String key, String value) {
        if (key == null || key.isBlank() || value == null) {
            return;
        }
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_ego_settings(k, v, updated_at) VALUES(?, ?, ?) "
                                + "ON CONFLICT(k) DO UPDATE SET v = excluded.v, updated_at = excluded.updated_at")) {
                    ps.setString(1, key);
                    ps.setString(2, value);
                    ps.setLong(3, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "에고 설정 저장 실패: " + key, ex);
        }
    }

    /** 에고 설정 값을 읽습니다 (없으면 null). */
    public String loadEgoSetting(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        try {
            return db().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT v FROM royrpg_ego_settings WHERE k = ?")) {
                    ps.setString(1, key);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getString("v") : null;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "에고 설정 조회 실패: " + key, ex);
            return null;
        }
    }

    /** 에고 설정 값을 삭제합니다. */
    public void deleteEgoSetting(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM royrpg_ego_settings WHERE k = ?")) {
                    ps.setString(1, key);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "에고 설정 삭제 실패: " + key, ex);
        }
    }

    private void deleteByPlayer(String sql, UUID playerId) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setString(1, playerId.toString());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "초기화 행 삭제 실패: " + playerId, ex);
        }
    }
}
