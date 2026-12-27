package com.roy.roycore.tower;

import com.roy.roycore.RoyCorePlugin;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * 1.5.0 무한의 탑 게시판(독서대) 등록 서비스.
 *
 * <p>마을 게시판({@link com.roy.roycore.town.TownService} · {@code roycore_town})과 <b>분리된</b>
 * {@code roycore_tower} 테이블(1번 행, id=1)로 관리합니다. 관리자(OP · {@code roycore.admin})가
 * {@code /roycore tower register}로 등록한 독서대 <b>하나만</b> 탑 게시판으로 활성화됩니다.</p>
 *
 * <ul>
 *   <li>다른 플러그인(RoyRPG 0.9.0)은 {@link #isTowerBoard(Block)}로 등록된 탑 게시판인지 확인하고,
 *       {@link TowerBoardInteractEvent}를 받아 무한의 탑 입장 GUI를 엽니다.</li>
 *   <li>게시판 위치는 로비(일반적으로 Haven) 어디든 OP가 설치·등록할 수 있습니다.
 *       Haven 블록 보호는 {@code roycore.admin}이 바이패스하므로 OP만 설치·등록할 수 있습니다.</li>
 *   <li>{@code registered_at == 0}이면 미등록(비활성) 상태입니다.</li>
 * </ul>
 */
public final class TowerService {
    public static final int DEFAULT_TOWER_ID = 1;

    /** 탑 게시판 1곳의 데이터. {@code registeredAt > 0}이면 활성입니다. */
    public record Board(
            int id,
            String world,
            int boardX,
            int boardY,
            int boardZ,
            String registeredBy,
            long registeredAt
    ) {
        public boolean active() {
            return registeredAt > 0L && world != null && !world.isBlank();
        }

        public Location center() {
            World w = Bukkit.getWorld(world);
            if (w == null) {
                return null;
            }
            return new Location(w, boardX + 0.5, boardY + 0.5, boardZ + 0.5);
        }
    }

    /** 탑 게시판 등록 결과. */
    public enum RegisterResult {
        SUCCESS,
        NOT_LECTERN,
        SAVE_FAILED
    }

    private final RoyCorePlugin plugin;
    private volatile Board board;

    public TowerService(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // Load / save (roycore_tower, id = 1)
    // ------------------------------------------------------------------

    /** DB에서 탑 게시판(id=1)을 읽어 캐시에 올립니다. 없으면 미등록 상태입니다. */
    public void load() {
        try {
            Board loaded = plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, world, board_x, board_y, board_z, registered_by, registered_at "
                                + "FROM roycore_tower WHERE id = ?")) {
                    ps.setInt(1, DEFAULT_TOWER_ID);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return new Board(
                                    rs.getInt("id"),
                                    rs.getString("world"),
                                    rs.getInt("board_x"),
                                    rs.getInt("board_y"),
                                    rs.getInt("board_z"),
                                    rs.getString("registered_by"),
                                    rs.getLong("registered_at"));
                        }
                    }
                }
                return null;
            });
            this.board = loaded;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 게시판(roycore_tower) 정보 불러오기 실패", ex);
            this.board = null;
        }
    }

    public Board getBoard() {
        return board;
    }

    public boolean isRegistered() {
        Board current = board;
        return current != null && current.active();
    }

    /**
     * 보고 있는 독서대 블록을 무한의 탑 게시판으로 등록합니다.
     *
     * @param block        탑 게시판으로 쓸 독서대(LECTERN) 블록
     * @param registeredBy 등록한 관리자(이름)
     */
    public RegisterResult register(Block block, String registeredBy) {
        if (block == null || block.getWorld() == null || block.getType() != Material.LECTERN) {
            return RegisterResult.NOT_LECTERN;
        }
        String worldName = block.getWorld().getName();
        long now = System.currentTimeMillis();
        String by = registeredBy == null ? "admin" : registeredBy;
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_tower(id, world, board_x, board_y, board_z, registered_by, registered_at) "
                                + "VALUES(?, ?, ?, ?, ?, ?, ?) "
                                + "ON CONFLICT(id) DO UPDATE SET world = excluded.world, board_x = excluded.board_x, "
                                + "board_y = excluded.board_y, board_z = excluded.board_z, "
                                + "registered_by = excluded.registered_by, registered_at = excluded.registered_at")) {
                    ps.setInt(1, DEFAULT_TOWER_ID);
                    ps.setString(2, worldName);
                    ps.setInt(3, block.getX());
                    ps.setInt(4, block.getY());
                    ps.setInt(5, block.getZ());
                    ps.setString(6, by);
                    ps.setLong(7, now);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 게시판 등록 저장 실패", ex);
            return RegisterResult.SAVE_FAILED;
        }
        this.board = new Board(DEFAULT_TOWER_ID, worldName, block.getX(), block.getY(), block.getZ(), by, now);
        return RegisterResult.SUCCESS;
    }

    /** 탑 게시판 등록을 해제합니다(registered_at = 0 → 미등록/비활성). */
    public boolean unregister() {
        if (board == null) {
            return false;
        }
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE roycore_tower SET registered_at = 0, registered_by = NULL WHERE id = ?")) {
                    ps.setInt(1, DEFAULT_TOWER_ID);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "탑 게시판 등록 해제 저장 실패", ex);
            return false;
        }
        Board current = board;
        this.board = new Board(current.id(), current.world(), current.boardX(), current.boardY(), current.boardZ(),
                null, 0L);
        return true;
    }

    // ------------------------------------------------------------------
    // Lookups (RoyRPG hooks)
    // ------------------------------------------------------------------

    /** 이 블록이 <b>등록된 무한의 탑 게시판 독서대</b>인지 확인합니다. 등록되지 않은 일반 독서대는 항상 false. */
    public boolean isTowerBoard(Block block) {
        Board current = board;
        if (current == null || !current.active() || block == null || block.getWorld() == null) {
            return false;
        }
        if (block.getType() != Material.LECTERN) {
            return false;
        }
        return block.getWorld().getName().equalsIgnoreCase(current.world())
                && block.getX() == current.boardX()
                && block.getY() == current.boardY()
                && block.getZ() == current.boardZ();
    }

    /** 로비 복귀용 기준점(등록된 탑 게시판 바로 앞). 미등록이거나 월드를 불러올 수 없으면 null. */
    public Location boardLocation() {
        Board current = board;
        if (current == null || !current.active()) {
            return null;
        }
        return current.center();
    }

    /**
     * 등록된 탑 게시판 독서대를 플레이어가 우클릭했을 때 호출합니다.
     * 등록된 게시판이면 {@link TowerBoardInteractEvent}를 발행하고 true를 돌려줍니다.
     */
    public boolean handleBoardInteract(Player player, Block block) {
        if (player == null || !isTowerBoard(block)) {
            return false;
        }
        TowerBoardInteractEvent event = new TowerBoardInteractEvent(player, block);
        Bukkit.getPluginManager().callEvent(event);
        return true;
    }
}
