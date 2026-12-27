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
            """
            CREATE TABLE IF NOT EXISTS royrpg_player_settings (
                player_uuid TEXT PRIMARY KEY,
                sidebar INTEGER NOT NULL DEFAULT 1,
                xp_bar INTEGER NOT NULL DEFAULT 1,
                updated_at INTEGER NOT NULL
            )
            """
    };

    public record WeaponRow(String category, int level, int xp) {
    }

    public record JobRow(String job, int level, int xp, boolean mastered) {
    }

    public record PlayerJobRow(String activeJob, long lastSwitchAt) {
    }

    /** 0.4.0 개인별 UI 토글 행. */
    public record PlayerSettingsRow(boolean sidebar, boolean xpBar) {
    }

    private final Plugin plugin;

    public RoyRpgDatabase(Plugin plugin) {
        this.plugin = plugin;
    }

    private DatabaseManager db() {
        return RoyCorePlugin.getInstance().getDatabaseManager();
    }

    public void initializeSchema() throws SQLException {
        db().execute(conn -> {
            try (Statement statement = conn.createStatement()) {
                for (String sql : SCHEMA) {
                    statement.execute(sql.trim());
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
                        "SELECT sidebar, xp_bar FROM royrpg_player_settings WHERE player_uuid = ?")) {
                    ps.setString(1, playerId.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return new PlayerSettingsRow(rs.getInt("sidebar") != 0, rs.getInt("xp_bar") != 0);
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

    public void saveSettings(UUID playerId, boolean sidebar, boolean xpBar) {
        try {
            db().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO royrpg_player_settings(player_uuid, sidebar, xp_bar, updated_at) VALUES(?, ?, ?, ?) "
                                + "ON CONFLICT(player_uuid) DO UPDATE SET sidebar = excluded.sidebar, "
                                + "xp_bar = excluded.xp_bar, updated_at = excluded.updated_at")) {
                    ps.setString(1, playerId.toString());
                    ps.setInt(2, sidebar ? 1 : 0);
                    ps.setInt(3, xpBar ? 1 : 0);
                    ps.setLong(4, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "UI 토글 저장 실패: " + playerId, ex);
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
