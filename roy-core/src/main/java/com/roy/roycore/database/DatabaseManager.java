package com.roy.roycore.database;

import com.roy.roycore.RoyCorePlugin;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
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
            """
            CREATE TABLE IF NOT EXISTS roycore_shop_npc (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                world TEXT NOT NULL,
                x REAL NOT NULL,
                y REAL NOT NULL,
                z REAL NOT NULL,
                yaw REAL NOT NULL,
                registered_by TEXT,
                registered_at INTEGER NOT NULL DEFAULT 0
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
            """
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
        });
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
