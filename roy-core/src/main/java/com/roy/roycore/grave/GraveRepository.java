package com.roy.roycore.grave;

import com.roy.roycore.database.DatabaseManager;
import com.roy.roycore.util.ItemUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.inventory.ItemStack;

/**
 * 1.8.2 roycore_graves / roycore_grave_audit SQL 저장소.
 * 모든 호출은 메인 스레드(단일 SQLite 연결 · synchronized)에서 동기 실행합니다.
 */
public final class GraveRepository {
    private static final String COLS = "id, owner_uuid, owner_name, world, death_x, death_y, death_z, "
            + "x, y, z, chunk_x, chunk_z, blob_bytes, item_count, xp, state, claim_phase, fallback, cause, note, "
            + "created_at, expires_at, claimed_at, claimed_by, updated_at";

    private final DatabaseManager db;

    public GraveRepository(DatabaseManager db) {
        this.db = db;
    }

    private static GraveRecord map(ResultSet rs) throws SQLException {
        UUID owner;
        try {
            owner = UUID.fromString(rs.getString("owner_uuid"));
        } catch (RuntimeException ex) {
            owner = new UUID(0L, 0L);
        }
        return new GraveRecord(
                rs.getLong("id"), owner, rs.getString("owner_name"), rs.getString("world"),
                rs.getDouble("death_x"), rs.getDouble("death_y"), rs.getDouble("death_z"),
                rs.getInt("x"), rs.getInt("y"), rs.getInt("z"), rs.getInt("chunk_x"), rs.getInt("chunk_z"),
                rs.getInt("blob_bytes"), rs.getInt("item_count"), rs.getInt("xp"),
                GraveState.parse(rs.getString("state")), ClaimPhase.parse(rs.getString("claim_phase")),
                rs.getInt("fallback") != 0, rs.getString("cause"), rs.getString("note"),
                rs.getLong("created_at"), rs.getLong("expires_at"),
                rs.getLong("claimed_at"), rs.getString("claimed_by"), rs.getLong("updated_at"));
    }

    private static List<GraveRecord> queryList(Connection conn, String sql, Object... params) throws SQLException {
        List<GraveRecord> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        }
        return list;
    }

    private static void bind(PreparedStatement ps, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            if (p == null) {
                ps.setObject(i + 1, null);
            } else if (p instanceof String s) {
                ps.setString(i + 1, s);
            } else if (p instanceof Long l) {
                ps.setLong(i + 1, l);
            } else if (p instanceof Integer n) {
                ps.setInt(i + 1, n);
            } else if (p instanceof Double d) {
                ps.setDouble(i + 1, d);
            } else if (p instanceof byte[] bytes) {
                ps.setBytes(i + 1, bytes);
            } else {
                ps.setObject(i + 1, p);
            }
        }
    }

    private static int update(Connection conn, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------
    // 조회
    // ------------------------------------------------------------------

    /** 소유자 OPEN 묘비 최신순(목록 GUI·추적 자동 등록). */
    public List<GraveRecord> listOpenMetaByOwner(UUID owner) throws SQLException {
        return db.query(conn -> queryList(conn,
                "SELECT " + COLS + " FROM roycore_graves WHERE owner_uuid = ? AND state = 'OPEN' "
                        + "ORDER BY created_at DESC, id DESC", owner.toString()));
    }

    public List<GraveRecord> listOpenMetaAll() throws SQLException {
        return db.query(conn -> queryList(conn, "SELECT " + COLS + " FROM roycore_graves WHERE state = 'OPEN' ORDER BY id"));
    }

    public List<GraveRecord> listOpenMetaByChunk(String world, int cx, int cz) throws SQLException {
        return db.query(conn -> queryList(conn,
                "SELECT " + COLS + " FROM roycore_graves WHERE world = ? AND chunk_x = ? AND chunk_z = ? AND state = 'OPEN' ORDER BY id",
                world, cx, cz));
    }

    public GraveRecord findMeta(long id) throws SQLException {
        return db.query(conn -> {
            List<GraveRecord> list = queryList(conn, "SELECT " + COLS + " FROM roycore_graves WHERE id = ?", id);
            return list.isEmpty() ? null : list.get(0);
        });
    }

    public byte[] loadBlob(long id) throws SQLException {
        return db.query(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT items_blob FROM roycore_graves WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getBytes("items_blob") : null;
                }
            }
        });
    }

    public List<GraveRecord> listExpiredOpen(long now, int limit) throws SQLException {
        return db.query(conn -> queryList(conn,
                "SELECT " + COLS + " FROM roycore_graves WHERE state = 'OPEN' AND expires_at <= ? ORDER BY expires_at LIMIT ?",
                now, Math.max(1, limit)));
    }

    public List<GraveRecord> listByState(GraveState state) throws SQLException {
        return db.query(conn -> queryList(conn,
                "SELECT " + COLS + " FROM roycore_graves WHERE state = ? ORDER BY id", state.name()));
    }

    public int countOpenAll() throws SQLException {
        return db.query(conn -> count(conn, "SELECT COUNT(*) AS c FROM roycore_graves WHERE state = 'OPEN'"));
    }

    public int countOpen(UUID owner) throws SQLException {
        return db.query(conn -> count(conn,
                "SELECT COUNT(*) AS c FROM roycore_graves WHERE owner_uuid = ? AND state = 'OPEN'", owner.toString()));
    }

    public int countByState(GraveState state) throws SQLException {
        return db.query(conn -> count(conn, "SELECT COUNT(*) AS c FROM roycore_graves WHERE state = ?", state.name()));
    }

    /** 대기 보관함 전체 행 수 요약(status 표시용). */
    public int countAllPendingRows() throws SQLException {
        return db.query(conn -> count(conn, "SELECT COUNT(*) AS c FROM roycore_pending_rewards"));
    }

    public int countOpen(Connection conn, UUID owner) throws SQLException {
        return count(conn, "SELECT COUNT(*) AS c FROM roycore_graves WHERE owner_uuid = ? AND state = 'OPEN'", owner.toString());
    }

    public int countPendingRows(Connection conn, UUID playerId) throws SQLException {
        return count(conn, "SELECT COUNT(*) AS c FROM roycore_pending_rewards WHERE player_uuid = ?", playerId.toString());
    }

    private static int count(Connection conn, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public GraveRecord oldestOpen(Connection conn, UUID owner) throws SQLException {
        List<GraveRecord> list = queryList(conn,
                "SELECT " + COLS + " FROM roycore_graves WHERE owner_uuid = ? AND state = 'OPEN' ORDER BY created_at ASC, id ASC LIMIT 1",
                owner.toString());
        return list.isEmpty() ? null : list.get(0);
    }

    // ------------------------------------------------------------------
    // 쓰기 — 대기 보관함(기존 roycore_pending_rewards 재사용)
    // ------------------------------------------------------------------

    /** AttendanceService.insertPending과 같은 규칙: 스택 1개 = 행 1개. */
    public static void insertPendingRow(Connection conn, UUID playerId, ItemStack item, String source, long now) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO roycore_pending_rewards (player_uuid, item_data, source, created_at) VALUES (?, ?, ?, ?)")) {
            ps.setString(1, playerId.toString());
            ps.setBytes(2, item.serializeAsBytes());
            ps.setString(3, source);
            ps.setLong(4, now);
            ps.executeUpdate();
        }
    }

    /** 아이템 목록을 스택 단위로 쪼개 대기 보관함 행으로 넣고, 넣은 행 수를 반환합니다. */
    public static int insertPendingStacks(Connection conn, UUID playerId, List<ItemStack> items, String source, long now) throws SQLException {
        int rows = 0;
        if (items == null) {
            return 0;
        }
        for (ItemStack item : items) {
            if (item == null || item.getType().isAir() || item.getAmount() <= 0) {
                continue;
            }
            for (ItemStack part : ItemUtil.splitStack(item.clone())) {
                insertPendingRow(conn, playerId, part, source, now);
                rows++;
            }
        }
        return rows;
    }

    /** 아이템 목록이 차지할 대기 보관함 행 수(스택 수). */
    public static int pendingRowsFor(List<ItemStack> items) {
        int rows = 0;
        if (items == null) {
            return 0;
        }
        for (ItemStack item : items) {
            if (item == null || item.getType().isAir() || item.getAmount() <= 0) {
                continue;
            }
            rows += ItemUtil.splitStack(item.clone()).size();
        }
        return rows;
    }

    // ------------------------------------------------------------------
    // 사망 저장(트랜잭션 안)
    // ------------------------------------------------------------------

    public long insertOpen(Connection conn, UUID owner, String ownerName, String world,
                           double deathX, double deathY, double deathZ, int x, int y, int z,
                           byte[] blob, int blobBytes, int itemCount, int xp, boolean fallback,
                           String cause, String note, long now, long expiresAt) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO roycore_graves (owner_uuid, owner_name, world, death_x, death_y, death_z, x, y, z, "
                        + "chunk_x, chunk_z, items_blob, blob_bytes, item_count, xp, state, claim_phase, fallback, cause, note, "
                        + "created_at, expires_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'OPEN',NULL,?,?,?,?,?,?)",
                PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, owner.toString());
            ps.setString(2, ownerName);
            ps.setString(3, world);
            ps.setDouble(4, deathX);
            ps.setDouble(5, deathY);
            ps.setDouble(6, deathZ);
            ps.setInt(7, x);
            ps.setInt(8, y);
            ps.setInt(9, z);
            ps.setInt(10, x >> 4);
            ps.setInt(11, z >> 4);
            ps.setBytes(12, blob);
            ps.setInt(13, blobBytes);
            ps.setInt(14, itemCount);
            ps.setInt(15, xp);
            ps.setInt(16, fallback ? 1 : 0);
            ps.setString(17, cause);
            ps.setString(18, note);
            ps.setLong(19, now);
            ps.setLong(20, expiresAt);
            ps.setLong(21, now);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getLong(1) : -1L;
            }
        }
    }

    /** 초과 정책 — 가장 오래된 OPEN 묘비를 MIGRATED로. rows==1일 때만 true. */
    public boolean markMigrated(Connection conn, long id, long now) throws SQLException {
        return update(conn, "UPDATE roycore_graves SET state = 'MIGRATED', note = 'overflow-migrated', updated_at = ? "
                + "WHERE id = ? AND state = 'OPEN'", now, id) == 1;
    }

    public boolean markExpiredBlobCleared(Connection conn, long id, long now) throws SQLException {
        return update(conn, "UPDATE roycore_graves SET state = 'EXPIRED', items_blob = X'', blob_bytes = 0, "
                + "note = 'expired-deleted', updated_at = ? WHERE id = ? AND state = 'OPEN'", now, id) == 1;
    }

    // ------------------------------------------------------------------
    // 회수 상태 기계
    // ------------------------------------------------------------------

    /** 원자 잠금 — 유일한 중복 방지 관문. rows==1일 때만 진행. */
    public boolean claimLock(long id, UUID player, long now) throws SQLException {
        return db.query(conn -> update(conn,
                "UPDATE roycore_graves SET state = 'CLAIMING', claim_phase = 'LOCKED', claimed_at = ?, claimed_by = ?, updated_at = ? "
                        + "WHERE id = ? AND state = 'OPEN' AND expires_at > ?",
                now, player.toString(), now, id, now) == 1);
    }

    public boolean revertLock(long id, long now) throws SQLException {
        return db.query(conn -> update(conn,
                "UPDATE roycore_graves SET state = 'OPEN', claim_phase = NULL, claimed_at = NULL, claimed_by = NULL, updated_at = ? "
                        + "WHERE id = ? AND state = 'CLAIMING' AND claim_phase = 'LOCKED'", now, id) == 1);
    }

    public boolean quarantine(long id, String note, long now) throws SQLException {
        return db.query(conn -> update(conn,
                "UPDATE roycore_graves SET state = 'QUARANTINE', claim_phase = NULL, note = ?, updated_at = ? "
                        + "WHERE id = ? AND state IN ('OPEN','CLAIMING')", note, now, id) == 1);
    }

    public boolean setNote(long id, String note, long now) throws SQLException {
        return db.query(conn -> update(conn, "UPDATE roycore_graves SET note = ?, updated_at = ? WHERE id = ?", note, now, id) == 1);
    }

    /** 한 트랜잭션: 잔여 pending INSERT + claim_phase = PENDING_COMMITTED. */
    public boolean markPendingCommitted(Connection conn, long id, UUID pendingOwner, List<ItemStack> pendingItems,
                                        String pendingSource, long now) throws SQLException {
        if (pendingItems != null && !pendingItems.isEmpty()) {
            insertPendingStacks(conn, pendingOwner, pendingItems, pendingSource, now);
        }
        return update(conn, "UPDATE roycore_graves SET claim_phase = 'PENDING_COMMITTED', updated_at = ? "
                + "WHERE id = ? AND state = 'CLAIMING' AND claim_phase = 'LOCKED'", now, id) == 1;
    }

    public boolean markClaimed(long id, long now) throws SQLException {
        return db.query(conn -> markClaimed(conn, id, now));
    }

    public boolean markClaimed(Connection conn, long id, long now) throws SQLException {
        return update(conn, "UPDATE roycore_graves SET state = 'CLAIMED', claim_phase = 'DONE', updated_at = ? "
                + "WHERE id = ? AND state = 'CLAIMING' AND claim_phase = 'PENDING_COMMITTED'", now, id) == 1;
    }

    public boolean deferExpiry(long id, long newExpiresAt, long now) throws SQLException {
        return db.query(conn -> update(conn,
                "UPDATE roycore_graves SET expires_at = ?, note = 'expiry-deferred', updated_at = ? WHERE id = ? AND state = 'OPEN'",
                newExpiresAt, now, id) == 1);
    }

    /** 만료 이관: 소유자 대기 보관함으로 INSERT + state='EXPIRED'. rows==1 확인. */
    public boolean migrateExpired(Connection conn, long id, UUID owner, List<ItemStack> items, long now) throws SQLException {
        insertPendingStacks(conn, owner, items, "grave:expired:" + id, now);
        return update(conn, "UPDATE roycore_graves SET state = 'EXPIRED', items_blob = X'', blob_bytes = 0, "
                + "note = 'expired-pending', updated_at = ? WHERE id = ? AND state = 'OPEN'", now, id) == 1;
    }

    // ------------------------------------------------------------------
    // 기동 복구 · 스윕 · 정리
    // ------------------------------------------------------------------

    public int autoClosePendingCommitted(long now) throws SQLException {
        return db.query(conn -> update(conn,
                "UPDATE roycore_graves SET state = 'CLAIMED', claim_phase = 'DONE', note = 'auto-closed-crash', updated_at = ? "
                        + "WHERE state = 'CLAIMING' AND claim_phase = 'PENDING_COMMITTED'", now));
    }

    public int quarantineStaleLocked(long now, int timeoutSeconds) throws SQLException {
        long cutoff = now - Math.max(1, timeoutSeconds) * 1000L;
        return db.query(conn -> update(conn,
                "UPDATE roycore_graves SET state = 'QUARANTINE', claim_phase = NULL, note = 'stale-claiming-locked', updated_at = ? "
                        + "WHERE state = 'CLAIMING' AND (claim_phase = 'LOCKED' OR claim_phase IS NULL) AND updated_at <= ?",
                now, cutoff));
    }

    /** 기동 복구: 서버가 막 떴을 때 남아 있는 LOCKED(시간 무관)는 모두 격리합니다. */
    public int quarantineLockedAtBoot(long now) throws SQLException {
        return db.query(conn -> update(conn,
                "UPDATE roycore_graves SET state = 'QUARANTINE', claim_phase = NULL, note = 'stale-claiming-locked', updated_at = ? "
                        + "WHERE state = 'CLAIMING' AND (claim_phase = 'LOCKED' OR claim_phase IS NULL)", now));
    }

    /** 관리자 복구(pending): 소유자 대기 보관함 INSERT와 같은 트랜잭션에서 CLAIMED로 전환. */
    public boolean markAdminRecovered(Connection conn, long id, String note, long now) throws SQLException {
        return update(conn, "UPDATE roycore_graves SET state = 'CLAIMED', claim_phase = 'DONE', note = ?, updated_at = ? "
                + "WHERE id = ? AND state = 'QUARANTINE'", note, now, id) == 1;
    }

    public boolean markAdminDiscarded(long id, String note, long now) throws SQLException {
        return db.query(conn -> update(conn,
                "UPDATE roycore_graves SET state = 'CLAIMED', claim_phase = 'DONE', note = ?, updated_at = ? "
                        + "WHERE id = ? AND state = 'QUARANTINE'", note, now, id) == 1);
    }

    public boolean setExpiresAt(long id, long expiresAt, long now) throws SQLException {
        return db.query(conn -> update(conn,
                "UPDATE roycore_graves SET expires_at = ?, updated_at = ? WHERE id = ? AND state = 'OPEN'", expiresAt, now, id) == 1);
    }

    public byte[] loadBlob(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT items_blob FROM roycore_graves WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getBytes("items_blob") : null;
            }
        }
    }

    public int purgeClosed(long cutoff) throws SQLException {
        return db.query(conn -> update(conn,
                "DELETE FROM roycore_graves WHERE state IN ('CLAIMED','MIGRATED','EXPIRED','QUARANTINE') AND updated_at < ?", cutoff));
    }

    public int purgeAudit(long cutoff) throws SQLException {
        return db.query(conn -> update(conn, "DELETE FROM roycore_grave_audit WHERE at < ?", cutoff));
    }

    public boolean deleteRow(long id) throws SQLException {
        return db.query(conn -> update(conn, "DELETE FROM roycore_graves WHERE id = ?", id) == 1);
    }

    // ------------------------------------------------------------------
    // 감사 로그
    // ------------------------------------------------------------------

    public void audit(Long graveId, String action, UUID actorUuid, String actorName, String detail) {
        try {
            db.execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_grave_audit (grave_id, action, actor_uuid, actor_name, at, detail) VALUES (?,?,?,?,?,?)")) {
                    if (graveId == null) {
                        ps.setObject(1, null);
                    } else {
                        ps.setLong(1, graveId);
                    }
                    ps.setString(2, action);
                    ps.setString(3, actorUuid == null ? null : actorUuid.toString());
                    ps.setString(4, actorName);
                    ps.setLong(5, System.currentTimeMillis());
                    ps.setString(6, detail);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            // 감사 로그 실패는 본 처리에 영향을 주지 않는다
        }
    }
}
