package com.roy.roycore.database;

import com.roy.roycore.RoyCorePlugin;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.logging.Level;

/**
 * Shared SQLite manager for RoyCore and sibling plugins (RoyRPG / RoyVisual).
 *
 * <p>Paper 26.3 bundles the SQLite JDBC driver and initializes it with
 * {@code Class.forName("org.sqlite.JDBC")}. If the database file is corrupted,
 * it is quarantined and a fresh file is opened; if even that fails, an in-memory
 * database is used so the server stays up (data will not persist in that mode).</p>
 *
 * <p>All operations share one connection. Use {@link #query}, {@link #execute} or
 * {@link #transaction}; do not close {@link #getConnection()}.</p>
 */
public final class DatabaseManager {
    private static final String[] SCHEMA = {
            """
            CREATE TABLE IF NOT EXISTS roycore_attendance (
                player_uuid TEXT PRIMARY KEY,
                player_name TEXT NOT NULL,
                last_attendance_date TEXT,
                streak INTEGER NOT NULL DEFAULT 0,
                best_streak INTEGER NOT NULL DEFAULT 0,
                total_days INTEGER NOT NULL DEFAULT 0,
                balance INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS roycore_pending_rewards (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                player_uuid TEXT NOT NULL,
                item_data BLOB NOT NULL,
                source TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """,
            "CREATE INDEX IF NOT EXISTS idx_roycore_pending_player ON roycore_pending_rewards(player_uuid)",
            """
            CREATE TABLE IF NOT EXISTS roycore_attendance_calendar_state (
                player_uuid TEXT PRIMARY KEY,
                first_join_date TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS roycore_attendance_calendar (
                player_uuid TEXT NOT NULL,
                cycle_start_date TEXT NOT NULL,
                day_num INTEGER NOT NULL CHECK (day_num BETWEEN 1 AND 30),
                status TEXT NOT NULL CHECK (status IN ('CLAIMED', 'MISSED')),
                claimed_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (player_uuid, cycle_start_date, day_num)
            )
            """,
            "CREATE INDEX IF NOT EXISTS idx_roycore_attendance_calendar_cycle ON roycore_attendance_calendar(player_uuid, cycle_start_date)",
            """
            CREATE TABLE IF NOT EXISTS roycore_portal_returns (
                player_uuid TEXT NOT NULL,
                world TEXT NOT NULL,
                x REAL NOT NULL,
                y REAL NOT NULL,
                z REAL NOT NULL,
                yaw REAL NOT NULL,
                pitch REAL NOT NULL,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY(player_uuid, world)
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS roycore_portal_last_origin (
                player_uuid TEXT PRIMARY KEY,
                world TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS roycore_portal_destination (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                world TEXT NOT NULL,
                x REAL NOT NULL,
                y REAL NOT NULL,
                z REAL NOT NULL,
                yaw REAL NOT NULL,
                pitch REAL NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS roycore_portal_town_spot (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                world TEXT NOT NULL,
                x REAL NOT NULL,
                y REAL NOT NULL,
                z REAL NOT NULL,
                yaw REAL NOT NULL,
                pitch REAL NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS roycore_portal_return_region (
                corner INTEGER PRIMARY KEY,
                world TEXT NOT NULL,
                x INTEGER NOT NULL,
                y INTEGER NOT NULL,
                z INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """,
            // 1.2.1: 귀환 주문서 FILLED_MAP 전용 고정 map-id (한 행만 유지, id=1)
            """
            CREATE TABLE IF NOT EXISTS roycore_portal_scroll_map (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                map_id INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """,
            // 1.4.0: 마을 등록 (게시판 독서대 좌표 = 마을 중심, registered_at 0이면 미등록/비활성). 기본 마을 id=1, 향후 확장 가능.
            """
            CREATE TABLE IF NOT EXISTS roycore_town (
                id INTEGER PRIMARY KEY,
                world TEXT NOT NULL,
                board_x INTEGER NOT NULL,
                board_y INTEGER NOT NULL,
                board_z INTEGER NOT NULL,
                radius INTEGER NOT NULL DEFAULT 32,
                registered_by TEXT,
                registered_at INTEGER NOT NULL DEFAULT 0
            )
            """,
            // 1.5.0: 무한의 탑 게시판 독서대 등록 (마을 게시판 roycore_town과 분리 — id=1 한 행, registered_at 0이면 미등록/비활성)
            """
            CREATE TABLE IF NOT EXISTS roycore_tower (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                world TEXT NOT NULL,
                board_x INTEGER NOT NULL,
                board_y INTEGER NOT NULL,
                board_z INTEGER NOT NULL,
                registered_by TEXT,
                registered_at INTEGER NOT NULL DEFAULT 0
            )
            """,
            // 1.5.1: 출석 상점 고정 NPC (id=1 한 행 · registered_at 0이면 미등록/비활성)
            // 1.7.2: custom_name TEXT — /roycore shop setnpcname 으로 저장하는 MiniMessage 이름 (NULL이면 config 기본 이름)
            """
            CREATE TABLE IF NOT EXISTS roycore_shop_npc (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                world TEXT NOT NULL,
                x REAL NOT NULL,
                y REAL NOT NULL,
                z REAL NOT NULL,
                yaw REAL NOT NULL,
                registered_by TEXT,
                registered_at INTEGER NOT NULL DEFAULT 0,
                custom_name TEXT
            )
            """,
            // 1.7.2: 마을 퀘스트 게시판 장식 NPC (상호작용 OFF · id=1 한 행 · roycore_shop_npc와 같은 구조)
            """
            CREATE TABLE IF NOT EXISTS roycore_quest_npc (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                world TEXT NOT NULL,
                x REAL NOT NULL,
                y REAL NOT NULL,
                z REAL NOT NULL,
                yaw REAL NOT NULL,
                registered_by TEXT,
                registered_at INTEGER NOT NULL DEFAULT 0,
                custom_name TEXT
            )
            """,
            // 1.7.2: 출석 상점 오픈 블록 (블록 종류 제한 없음 · 블록 좌표가 기본키 · 그냥 우클릭하면 상점 GUI)
            """
            CREATE TABLE IF NOT EXISTS roycore_shop_block (
                world TEXT NOT NULL,
                x INTEGER NOT NULL,
                y INTEGER NOT NULL,
                z INTEGER NOT NULL,
                registered_by TEXT,
                registered_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (world, x, y, z)
            )
            """,
            // 1.6.0: 공용 개인 금고 블록 (여러 곳 등록 가능 · 블록 좌표가 기본키)
            """
            CREATE TABLE IF NOT EXISTS roycore_vault_blocks (
                world TEXT NOT NULL,
                x INTEGER NOT NULL,
                y INTEGER NOT NULL,
                z INTEGER NOT NULL,
                registered_by TEXT,
                registered_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (world, x, y, z)
            )
            """,
            // 1.6.0: 개인 금고 54칸 보관함 (플레이어당 1행 · ItemStack[] 바이트 직렬화)
            """
            CREATE TABLE IF NOT EXISTS roycore_vault_data (
                player_uuid TEXT PRIMARY KEY,
                contents_blob BLOB,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """,
            // 1.7.0: 개인 구역 (월드별 1인 1구역 기본 · (owner_uuid, world, slot) 1:N 구조 · Y 무제한 X·Z 사각형)
            """
            CREATE TABLE IF NOT EXISTS roycore_zones (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                owner_uuid TEXT NOT NULL,
                owner_name TEXT NOT NULL,
                world TEXT NOT NULL,
                slot INTEGER NOT NULL DEFAULT 0,
                min_x INTEGER NOT NULL,
                min_z INTEGER NOT NULL,
                max_x INTEGER NOT NULL,
                max_z INTEGER NOT NULL,
                unlocked_size INTEGER NOT NULL DEFAULT 16,
                entrance_world TEXT,
                entrance_x REAL,
                entrance_y REAL,
                entrance_z REAL,
                entrance_yaw REAL,
                entrance_pitch REAL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                UNIQUE(owner_uuid, world, slot)
            )
            """,
            // 1.7.0: 구역 멤버별 영구 권한 (문 열기 / 상자 열기 각각 ON/OFF)
            """
            CREATE TABLE IF NOT EXISTS roycore_zone_members (
                zone_id INTEGER NOT NULL,
                player_uuid TEXT NOT NULL,
                player_name TEXT,
                can_open_doors INTEGER NOT NULL DEFAULT 0,
                can_open_chests INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (zone_id, player_uuid),
                FOREIGN KEY (zone_id) REFERENCES roycore_zones(id) ON DELETE CASCADE
            )
            """,
            // 1.7.0: 1회 소모형 임시 방문권 발행/사용 기록 (일일 발행 한도 집계 · ticket_uid 1회용)
            """
            CREATE TABLE IF NOT EXISTS roycore_zone_tickets (
                ticket_uid TEXT PRIMARY KEY,
                zone_id INTEGER NOT NULL,
                issuer_uuid TEXT NOT NULL,
                issued_at INTEGER NOT NULL,
                issued_to TEXT,
                redeemed_at INTEGER,
                redeemed_by TEXT,
                FOREIGN KEY (zone_id) REFERENCES roycore_zones(id) ON DELETE CASCADE
            )
            """,
            "CREATE INDEX IF NOT EXISTS idx_roycore_zone_tickets_issuer ON roycore_zone_tickets(issuer_uuid, issued_at)",
            // 1.7.0: 방문권으로 열린 임시 '문 열기' 권한 (구역·플레이어별 만료 시각 · DB 저장으로 재시작 안전)
            """
            CREATE TABLE IF NOT EXISTS roycore_zone_visits (
                zone_id INTEGER NOT NULL,
                player_uuid TEXT NOT NULL,
                expires_at INTEGER NOT NULL,
                ticket_uid TEXT,
                PRIMARY KEY (zone_id, player_uuid),
                FOREIGN KEY (zone_id) REFERENCES roycore_zones(id) ON DELETE CASCADE
            )
            """,
            // 1.7.0: OP GUI로 조절하는 개인 구역 설정값 (config.yml 기본값보다 우선)
            """
            CREATE TABLE IF NOT EXISTS roycore_zone_settings (
                setting_key TEXT PRIMARY KEY,
                value INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """,
            // 1.7.4: 개인 구역 간단 방명록 (구역 안 방문객이 남기는 한 줄 글 · 구역당 최근 50건 유지)
            """
            CREATE TABLE IF NOT EXISTS roycore_zone_guestbook (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                zone_id INTEGER NOT NULL,
                writer_uuid TEXT NOT NULL,
                writer_name TEXT NOT NULL,
                message TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                FOREIGN KEY (zone_id) REFERENCES roycore_zones(id) ON DELETE CASCADE
            )
            """,
            "CREATE INDEX IF NOT EXISTS idx_roycore_zone_guestbook_zone ON roycore_zone_guestbook(zone_id, created_at, id)",
            // 1.7.4: 구역 주인이 오프라인일 때 방문권 입장 기록 (다음 접속 시 1회 요약 알림 · notified 0 = 아직 안내 전)
            """
            CREATE TABLE IF NOT EXISTS roycore_zone_visit_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                zone_id INTEGER NOT NULL,
                visitor_uuid TEXT NOT NULL,
                visitor_name TEXT NOT NULL,
                visited_at INTEGER NOT NULL,
                notified INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY (zone_id) REFERENCES roycore_zones(id) ON DELETE CASCADE
            )
            """,
            "CREATE INDEX IF NOT EXISTS idx_roycore_zone_visit_log_zone ON roycore_zone_visit_log(zone_id, notified)",
            // 1.7.5: 마을 출석 상점 '일일 무료' 품목(귀환주문서) 하루 수령 횟수 — 05:00 KST 날짜 키(day_key)별 영구 기록
            """
            CREATE TABLE IF NOT EXISTS roycore_daily_free_claims (
                player_uuid TEXT NOT NULL,
                item_key TEXT NOT NULL,
                day_key TEXT NOT NULL,
                count INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (player_uuid, item_key, day_key)
            )
            """,
            // 1.8.0: 아늑함(Cozy) 등급 — 개인 구역별 침대 앵커·점수·등급·외출 보너스 상태 (구역 삭제 시 FK CASCADE · 구역당 1행)
            """
            CREATE TABLE IF NOT EXISTS roycore_cozy_status (
                zone_id INTEGER PRIMARY KEY,
                owner_uuid TEXT NOT NULL,
                world TEXT NOT NULL,
                anchor_x INTEGER,
                anchor_y INTEGER,
                anchor_z INTEGER,
                score INTEGER NOT NULL DEFAULT 0,
                tier INTEGER NOT NULL DEFAULT 0,
                has_roof INTEGER NOT NULL DEFAULT 0,
                last_scan_at INTEGER NOT NULL DEFAULT 0,
                boon_type TEXT,
                boon_expires_at INTEGER NOT NULL DEFAULT 0,
                boon_day_key TEXT,
                boon_uses_today INTEGER NOT NULL DEFAULT 0,
                boon_ready INTEGER NOT NULL DEFAULT 0,
                detail_json TEXT,
                updated_at INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY (zone_id) REFERENCES roycore_zones(id) ON DELETE CASCADE
            )
            """,
            // 1.8.1: 낚시 대어(cm) 기록 — 플레이어·어종별 개인 최고 기록과 누적 마릿수
            """
            CREATE TABLE IF NOT EXISTS roycore_fish_records (
                uuid TEXT NOT NULL,
                player_name TEXT NOT NULL,
                species TEXT NOT NULL,
                best_cm REAL NOT NULL DEFAULT 0,
                best_at INTEGER NOT NULL DEFAULT 0,
                catch_count INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(uuid, species)
            )
            """,
            // 1.8.1: 낚시 대어(cm) 기록 — 어종별 서버 최고 기록 보유자 1명
            """
            CREATE TABLE IF NOT EXISTS roycore_fish_server_records (
                species TEXT PRIMARY KEY,
                best_cm REAL NOT NULL DEFAULT 0,
                holder_uuid TEXT,
                holder_name TEXT,
                achieved_at INTEGER NOT NULL DEFAULT 0
            )
            """,
            // 1.8.1: 업적 칭호 — 플레이어별 해금 칭호 목록
            """
            CREATE TABLE IF NOT EXISTS roycore_player_titles (
                uuid TEXT NOT NULL,
                title_id TEXT NOT NULL,
                unlocked_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(uuid, title_id)
            )
            """,
            // 1.8.1: 업적 칭호 — 플레이어별 현재 장착 칭호 1개
            """
            CREATE TABLE IF NOT EXISTS roycore_active_title (
                uuid TEXT PRIMARY KEY,
                title_id TEXT NOT NULL
            )
            """,
            // 1.8.2: 자체 묘비 시스템 — 묘비 1기 = 1행(실블록 0 · DB-first). 기존 테이블 변경 없음.
            """
            CREATE TABLE IF NOT EXISTS roycore_graves (
                id            INTEGER PRIMARY KEY AUTOINCREMENT,
                owner_uuid    TEXT    NOT NULL,
                owner_name    TEXT    NOT NULL,
                world         TEXT    NOT NULL,
                death_x       REAL    NOT NULL,
                death_y       REAL    NOT NULL,
                death_z       REAL    NOT NULL,
                x             INTEGER NOT NULL,
                y             INTEGER NOT NULL,
                z             INTEGER NOT NULL,
                chunk_x       INTEGER NOT NULL,
                chunk_z       INTEGER NOT NULL,
                items_blob    BLOB    NOT NULL,
                blob_bytes    INTEGER NOT NULL DEFAULT 0,
                item_count    INTEGER NOT NULL DEFAULT 0,
                xp            INTEGER NOT NULL DEFAULT 0,
                state         TEXT    NOT NULL DEFAULT 'OPEN',
                claim_phase   TEXT,
                fallback      INTEGER NOT NULL DEFAULT 0,
                cause         TEXT,
                note          TEXT,
                created_at    INTEGER NOT NULL,
                expires_at    INTEGER NOT NULL,
                claimed_at    INTEGER,
                claimed_by    TEXT,
                updated_at    INTEGER NOT NULL DEFAULT 0
            )
            """,
            "CREATE INDEX IF NOT EXISTS idx_roycore_graves_owner   ON roycore_graves(owner_uuid, state, created_at)",
            "CREATE INDEX IF NOT EXISTS idx_roycore_graves_exp     ON roycore_graves(state, expires_at)",
            "CREATE INDEX IF NOT EXISTS idx_roycore_graves_chunk   ON roycore_graves(world, chunk_x, chunk_z, state)",
            "CREATE INDEX IF NOT EXISTS idx_roycore_graves_claim   ON roycore_graves(state, claim_phase)",
            // 1.8.2: 묘비 감사 로그(30일 purge)
            """
            CREATE TABLE IF NOT EXISTS roycore_grave_audit (
                id         INTEGER PRIMARY KEY AUTOINCREMENT,
                grave_id   INTEGER,
                action     TEXT NOT NULL,
                actor_uuid TEXT,
                actor_name TEXT,
                at         INTEGER NOT NULL,
                detail     TEXT
            )
            """,
            "CREATE INDEX IF NOT EXISTS idx_roycore_grave_audit_at ON roycore_grave_audit(at)"
    };

    private final RoyCorePlugin plugin;
    private final Object lock = new Object();
    private Connection connection;
    private Path databaseFile;
    private boolean memoryFallback;

    public DatabaseManager(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    @FunctionalInterface
    public interface SqlFunction<T> {
        T apply(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlConsumer {
        void accept(Connection connection) throws SQLException;
    }

    public void connect() throws SQLException, ClassNotFoundException {
        synchronized (lock) {
            if (connection != null) {
                return;
            }
            Class.forName("org.sqlite.JDBC");
            Path folder = plugin.getDataFolder().toPath();
            try {
                Files.createDirectories(folder);
            } catch (IOException ex) {
                throw new SQLException("플러그인 데이터 폴더를 만들 수 없습니다: " + folder, ex);
            }
            String configuredName = plugin.getConfig().getString("database.file-name", "roycore.db");
            String safeName = Path.of(configuredName == null ? "roycore.db" : configuredName).getFileName().toString();
            if (safeName.isBlank()) {
                safeName = "roycore.db";
            }
            databaseFile = folder.resolve(safeName);
            try {
                openFile(databaseFile);
            } catch (SQLException firstFailure) {
                plugin.getLogger().log(Level.SEVERE,
                        "SQLite 데이터베이스를 열지 못했습니다. 손상 파일을 백업하고 새 파일로 재시도합니다: " + databaseFile,
                        firstFailure);
                closeQuietly();
                quarantineDatabaseFiles(databaseFile);
                try {
                    openFile(databaseFile);
                } catch (SQLException secondFailure) {
                    plugin.getLogger().log(Level.SEVERE,
                            "새 SQLite 파일도 열지 못했습니다. 서버 유지를 위해 메모리 DB로 임시 전환합니다. 재시작 시 데이터가 사라집니다.",
                            secondFailure);
                    closeQuietly();
                    openUrl("jdbc:sqlite::memory:", true);
                    memoryFallback = true;
                }
            }
        }
    }

    private void openFile(Path file) throws SQLException {
        String path = file.toAbsolutePath().toString().replace('\\', '/');
        openUrl("jdbc:sqlite:" + path, false);
    }

    private void openUrl(String url, boolean memory) throws SQLException {
        Connection opened = DriverManager.getConnection(url);
        try (Statement statement = opened.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
            if (!memory) {
                statement.execute("PRAGMA journal_mode = WAL");
                statement.execute("PRAGMA synchronous = NORMAL");
            }
        } catch (SQLException ex) {
            try {
                opened.close();
            } catch (SQLException suppressed) {
                ex.addSuppressed(suppressed);
            }
            throw ex;
        }
        this.connection = opened;
    }

    private void quarantineDatabaseFiles(Path dbFile) {
        String suffix = ".corrupt-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".bak";
        for (String extra : new String[]{"", "-wal", "-shm"}) {
            Path source = Path.of(dbFile.toString() + extra);
            if (!Files.exists(source)) {
                continue;
            }
            Path target = Path.of(dbFile.toString() + suffix + extra);
            try {
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
                plugin.getLogger().warning("손상 DB 파일을 백업했습니다: " + target.getFileName());
            } catch (IOException ex) {
                plugin.getLogger().log(Level.WARNING, "손상 DB 파일 백업 실패: " + source, ex);
            }
        }
    }

    private void closeQuietly() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
                // 이미 닫혔거나 닫기 실패한 연결은 무시합니다.
            }
            connection = null;
        }
    }

    public void initializeSchema() throws SQLException {
        execute(conn -> {
            try (Statement statement = conn.createStatement()) {
                for (String sql : SCHEMA) {
                    statement.execute(sql.trim());
                }
            }
            // 1.7.2: 기존 roycore_shop_npc(1.5.1~1.7.1) 테이블에는 custom_name 컬럼이 없으므로 빠진 컬럼만 추가합니다.
            // (기존 행·좌표·데이터는 그대로 유지 · ALTER TABLE ADD COLUMN)
            ensureColumn(conn, "roycore_shop_npc", "custom_name", "TEXT");
            ensureColumn(conn, "roycore_quest_npc", "custom_name", "TEXT");
        });
    }

    /** 지정한 테이블에 컬럼이 없으면 ALTER TABLE ADD COLUMN으로 추가합니다 (기존 데이터 보존). */
    private static void ensureColumn(Connection conn, String table, String column, String definition) throws SQLException {
        boolean exists = false;
        try (Statement statement = conn.createStatement();
             ResultSet rs = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    exists = true;
                    break;
                }
            }
        }
        if (!exists) {
            try (Statement statement = conn.createStatement()) {
                statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            }
        }
    }

    /** Shared connection. Never close it; prefer query/execute/transaction. */
    public Connection getConnection() throws SQLException {
        synchronized (lock) {
            return requireConnection();
        }
    }

    private Connection requireConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            throw new SQLException("SQLite 연결이 열려 있지 않습니다.");
        }
        return connection;
    }

    public <T> T query(SqlFunction<T> function) throws SQLException {
        synchronized (lock) {
            return function.apply(requireConnection());
        }
    }

    public void execute(SqlConsumer action) throws SQLException {
        synchronized (lock) {
            action.accept(requireConnection());
        }
    }

    public <T> T transaction(SqlFunction<T> function) throws SQLException {
        synchronized (lock) {
            Connection conn = requireConnection();
            boolean previousAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                T result = function.apply(conn);
                conn.commit();
                return result;
            } catch (SQLException | RuntimeException ex) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackFailure) {
                    ex.addSuppressed(rollbackFailure);
                }
                throw ex;
            } finally {
                try {
                    conn.setAutoCommit(previousAutoCommit);
                } catch (SQLException ignored) {
                    // autoCommit 복원 실패는 원래 예외를 가리지 않도록 무시합니다.
                }
            }
        }
    }

    public void disconnect() {
        synchronized (lock) {
            closeQuietly();
        }
    }

    public boolean isConnected() {
        synchronized (lock) {
            try {
                return connection != null && !connection.isClosed();
            } catch (SQLException ex) {
                return false;
            }
        }
    }

    public boolean isUsingMemoryFallback() {
        return memoryFallback;
    }

    public Path getDatabaseFile() {
        return Objects.requireNonNullElse(databaseFile, plugin.getDataFolder().toPath().resolve("roycore.db"));
    }
}
