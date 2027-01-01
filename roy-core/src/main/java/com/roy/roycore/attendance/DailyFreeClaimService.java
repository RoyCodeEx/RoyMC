package com.roy.roycore.attendance;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.database.DatabaseManager;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;
import java.util.logging.Level;

/**
 * RoyCore 1.7.5~1.7.6 — 마을 출석 상점 '일일 무료' 품목(귀환주문서 free_return_scroll · 오늘의 식량 free_random_food)의
 * 하루 수령 횟수를 SQLite에 영구 기록합니다.
 *
 * <ul>
 *   <li>테이블 {@code roycore_daily_free_claims (player_uuid, item_key, day_key, count, updated_at)} —
 *       (player_uuid, item_key, day_key) 기본키 · 재접속·서버 재시작 후에도 유지.</li>
 *   <li>날짜 경계({@code day_key})는 기존 일일 초기화와 같은 <b>05:00 KST</b> —
 *       {@code (KST 현재 시각 - 5시간)}의 날짜(YYYY-MM-DD). RoyRPG 일일 퀘스트 경계와 같은 규칙입니다.</li>
 *   <li>{@link #tryClaim} 은 {@code count < limit} 일 때만 원자적으로 +1 (SQLite upsert + WHERE) —
 *       동시 클릭·재접속에도 한도를 넘지 않습니다.</li>
 * </ul>
 */
public final class DailyFreeClaimService {
    /** 일일 초기화 시각(시, KST) — 05:00 KST. */
    public static final int RESET_HOUR = 5;
    /** '귀환주문서 (일일 무료)' 품목의 영구 키 (DB item_key). */
    public static final String ITEM_FREE_RETURN_SCROLL = "free_return_scroll";
    /** 1.7.6: '오늘의 식량 (일일 무료)' 품목의 영구 키 (DB item_key). */
    public static final String ITEM_FREE_RANDOM_FOOD = "free_random_food";

    /** tryClaim 결과 — 성공 여부와 차감 후 사용 횟수. */
    public record ClaimResult(boolean success, int used, int limit) {
        public int remaining() {
            return Math.max(0, limit - used);
        }
    }

    private final RoyCorePlugin plugin;
    private final DatabaseManager database;
    private final Object lock = new Object();

    public DailyFreeClaimService(RoyCorePlugin plugin, DatabaseManager database) {
        this.plugin = plugin;
        this.database = database;
    }

    // ------------------------------------------------------------------
    // 05:00 KST 날짜 경계 (기존 일일 초기화 기준과 동일)
    // ------------------------------------------------------------------

    /** (KST 시각 - resetHour시간)의 날짜 키(YYYY-MM-DD). 예: 04:59 KST → 전날, 05:00 KST → 당일. */
    public static String dayKey(long epochMillis, int resetHour) {
        return Instant.ofEpochMilli(epochMillis).atZone(AttendanceService.KST)
                .minusHours(Math.max(0, resetHour)).toLocalDate().toString();
    }

    /** 05:00 KST 경계 기준 날짜 키. */
    public static String dayKey(long epochMillis) {
        return dayKey(epochMillis, RESET_HOUR);
    }

    /** 현재 시각 기준 오늘의 날짜 키(05:00 KST 경계). */
    public static String currentDayKey() {
        return dayKey(System.currentTimeMillis());
    }

    // ------------------------------------------------------------------
    // 조회 · 소모 · 되돌리기
    // ------------------------------------------------------------------

    /** 오늘 이 품목을 받은 횟수 (행이 없으면 0). */
    public int used(UUID playerId, String itemKey, String dayKey) {
        if (playerId == null || itemKey == null || dayKey == null) {
            return 0;
        }
        synchronized (lock) {
            try {
                return database.query(conn -> selectCount(conn, playerId, itemKey, dayKey));
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "일일 무료 수령 횟수 조회 실패: " + playerId, ex);
                return 0;
            }
        }
    }

    /** 오늘 남은 횟수 (limit - used · 0 미만 없음). */
    public int remaining(UUID playerId, String itemKey, String dayKey, int limit) {
        return Math.max(0, Math.max(0, limit) - used(playerId, itemKey, dayKey));
    }

    /**
     * 오늘 이 품목을 1회 원자적으로 소모합니다. {@code used < limit} 일 때만 성공하며,
     * 실패(한도 소진)하면 {@code success=false} 와 현재 사용 횟수를 돌려줍니다.
     */
    public ClaimResult tryClaim(UUID playerId, String itemKey, String dayKey, int limit) {
        if (playerId == null || itemKey == null || dayKey == null || limit <= 0) {
            return new ClaimResult(false, 0, Math.max(0, limit));
        }
        long now = System.currentTimeMillis();
        synchronized (lock) {
            try {
                return database.transaction(conn -> {
                    int updated;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO roycore_daily_free_claims (player_uuid, item_key, day_key, count, updated_at) "
                                    + "VALUES (?, ?, ?, 1, ?) "
                                    + "ON CONFLICT(player_uuid, item_key, day_key) DO UPDATE SET "
                                    + "count = roycore_daily_free_claims.count + 1, updated_at = excluded.updated_at "
                                    + "WHERE roycore_daily_free_claims.count < ?")) {
                        ps.setString(1, playerId.toString());
                        ps.setString(2, itemKey);
                        ps.setString(3, dayKey);
                        ps.setLong(4, now);
                        ps.setInt(5, limit);
                        updated = ps.executeUpdate();
                    }
                    int used = selectCount(conn, playerId, itemKey, dayKey);
                    return new ClaimResult(updated > 0, used, limit);
                });
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "일일 무료 수령 횟수 기록 실패: " + playerId, ex);
                return new ClaimResult(false, 0, limit);
            }
        }
    }

    /**
     * 지급 실패(예: 대기 보관함 저장 오류) 시 소모한 1회를 되돌립니다. 횟수가 0이 되면 행을 삭제합니다.
     * Returns true when a claim was rolled back.
     */
    public boolean rollback(UUID playerId, String itemKey, String dayKey) {
        if (playerId == null || itemKey == null || dayKey == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        synchronized (lock) {
            try {
                return database.transaction(conn -> {
                    int updated;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE roycore_daily_free_claims SET count = count - 1, updated_at = ? "
                                    + "WHERE player_uuid = ? AND item_key = ? AND day_key = ? AND count > 0")) {
                        ps.setLong(1, now);
                        ps.setString(2, playerId.toString());
                        ps.setString(3, itemKey);
                        ps.setString(4, dayKey);
                        updated = ps.executeUpdate();
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "DELETE FROM roycore_daily_free_claims WHERE player_uuid = ? AND item_key = ? AND day_key = ? AND count <= 0")) {
                        ps.setString(1, playerId.toString());
                        ps.setString(2, itemKey);
                        ps.setString(3, dayKey);
                        ps.executeUpdate();
                    }
                    return updated > 0;
                });
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "일일 무료 수령 횟수 되돌리기 실패: " + playerId, ex);
                return false;
            }
        }
    }

    private int selectCount(Connection conn, UUID playerId, String itemKey, String dayKey) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT count FROM roycore_daily_free_claims WHERE player_uuid = ? AND item_key = ? AND day_key = ?")) {
            ps.setString(1, playerId.toString());
            ps.setString(2, itemKey);
            ps.setString(3, dayKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt("count") : 0;
            }
        }
    }
}
