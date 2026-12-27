package com.roy.roycore.town;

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
 * 1.4.0 마을 등록 서비스.
 *
 * <p>마을은 {@code roycore_town} 테이블의 1번 행(기본 마을 id=1)으로 관리합니다.
 * 게시판 블록은 <b>독서대(LECTERN)</b>이며, 관리자가 {@code /roycore town register [반경]}으로
 * 등록한 독서대 <b>하나만</b> 마을 게시판으로 활성화됩니다. 아무 독서대나 게시판이 되는 것은 막습니다.</p>
 *
 * <ul>
 *   <li>게시판 좌표 = 마을 중심, 반경은 보호 구역({@code ProtectionGuard})·퀘스트 기준으로 쓰입니다.</li>
 *   <li>{@code registered_at == 0}이면 미등록(비활성) 상태입니다.</li>
 *   <li>다른 플러그인(RoyRPG)은 {@link #isTownBoard(Block)}로 등록된 게시판인지 확인하고,
 *       {@link TownBoardInteractEvent}를 받아 GUI를 엽니다.</li>
 * </ul>
 */
public final class TownService {
    public static final int DEFAULT_TOWN_ID = 1;

    /** 마을 1곳의 데이터. {@code registeredAt > 0 && radius > 0}이면 활성입니다. */
    public record Town(
            int id,
            String world,
            int boardX,
            int boardY,
            int boardZ,
            int radius,
            String registeredBy,
            long registeredAt
    ) {
        public boolean active() {
            return registeredAt > 0L && radius > 0 && world != null && !world.isBlank();
        }

        public Location center() {
            World w = Bukkit.getWorld(world);
            if (w == null) {
                return null;
            }
            return new Location(w, boardX + 0.5, boardY + 0.5, boardZ + 0.5);
        }

        /** 마을 중심(게시판 블록 중심)까지의 거리 제곱. 다른 월드면 -1. */
        public double distanceSquared(Location location) {
            if (location == null || location.getWorld() == null) {
                return -1.0;
            }
            if (!location.getWorld().getName().equalsIgnoreCase(world)) {
                return -1.0;
            }
            double dx = location.getX() - (boardX + 0.5);
            double dy = location.getY() - (boardY + 0.5);
            double dz = location.getZ() - (boardZ + 0.5);
            return dx * dx + dy * dy + dz * dz;
        }

        public boolean contains(Location location) {
            double dist2 = distanceSquared(location);
            return dist2 >= 0.0 && dist2 <= (double) radius * radius;
        }
    }

    /** 마을 등록 결과. */
    public enum RegisterResult {
        SUCCESS,
        NOT_LECTERN,
        INVALID_RADIUS,
        SAVE_FAILED
    }

    private final RoyCorePlugin plugin;
    private volatile Town town;

    public TownService(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // Load / save (roycore_town, id = 1)
    // ------------------------------------------------------------------

    /** DB에서 기본 마을(id=1)을 읽어 캐시에 올립니다. 없으면 미등록 상태입니다. */
    public void load() {
        try {
            Town loaded = plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, world, board_x, board_y, board_z, radius, registered_by, registered_at "
                                + "FROM roycore_town WHERE id = ?")) {
                    ps.setInt(1, DEFAULT_TOWN_ID);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return new Town(
                                    rs.getInt("id"),
                                    rs.getString("world"),
                                    rs.getInt("board_x"),
                                    rs.getInt("board_y"),
                                    rs.getInt("board_z"),
                                    rs.getInt("radius"),
                                    rs.getString("registered_by"),
                                    rs.getLong("registered_at"));
                        }
                    }
                }
                return null;
            });
            this.town = loaded;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "마을(roycore_town) 정보 불러오기 실패", ex);
            this.town = null;
        }
    }

    /** 기본 마을 정보. 미등록이면 null이거나 {@code active() == false}. */
    public Town getTown() {
        return town;
    }

    public boolean isRegistered() {
        Town current = town;
        return current != null && current.active();
    }

    public int defaultRadius() {
        return Math.max(1, Math.min(1024, plugin.configManager().getInt("town.default-radius", 32)));
    }

    public int maxRadius() {
        return Math.max(1, Math.min(4096, plugin.configManager().getInt("town.max-radius", 256)));
    }

    /**
     * 보고 있는 독서대 블록을 마을 게시판으로 등록합니다.
     *
     * @param block        마을 게시판으로 쓸 독서대(LECTERN) 블록
     * @param registeredBy 등록한 관리자(이름 또는 UUID 문자열)
     * @param radius       마을 반경. 0 이하이면 config {@code town.default-radius} 사용
     */
    public RegisterResult register(Block block, String registeredBy, int radius) {
        if (block == null || block.getWorld() == null || block.getType() != Material.LECTERN) {
            return RegisterResult.NOT_LECTERN;
        }
        int useRadius = radius <= 0 ? defaultRadius() : radius;
        if (useRadius < 1 || useRadius > maxRadius()) {
            return RegisterResult.INVALID_RADIUS;
        }
        String worldName = block.getWorld().getName();
        long now = System.currentTimeMillis();
        String by = registeredBy == null ? "admin" : registeredBy;
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_town(id, world, board_x, board_y, board_z, radius, registered_by, registered_at) "
                                + "VALUES(?, ?, ?, ?, ?, ?, ?, ?) "
                                + "ON CONFLICT(id) DO UPDATE SET world = excluded.world, board_x = excluded.board_x, "
                                + "board_y = excluded.board_y, board_z = excluded.board_z, radius = excluded.radius, "
                                + "registered_by = excluded.registered_by, registered_at = excluded.registered_at")) {
                    ps.setInt(1, DEFAULT_TOWN_ID);
                    ps.setString(2, worldName);
                    ps.setInt(3, block.getX());
                    ps.setInt(4, block.getY());
                    ps.setInt(5, block.getZ());
                    ps.setInt(6, useRadius);
                    ps.setString(7, by);
                    ps.setLong(8, now);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "마을 등록 저장 실패", ex);
            return RegisterResult.SAVE_FAILED;
        }
        Town updated = new Town(DEFAULT_TOWN_ID, worldName, block.getX(), block.getY(), block.getZ(), useRadius, by, now);
        // 이전에 등록된 다른 독서대가 있었다면 그 구 위치는 이제 isTownBoard=false가 됩니다(캐시 교체).
        this.town = updated;
        return RegisterResult.SUCCESS;
    }

    /** 마을 등록을 해제합니다(registered_at = 0 → 미등록/비활성). */
    public boolean unregister() {
        if (town == null) {
            return false;
        }
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE roycore_town SET registered_at = 0, registered_by = NULL WHERE id = ?")) {
                    ps.setInt(1, DEFAULT_TOWN_ID);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "마을 등록 해제 저장 실패", ex);
            return false;
        }
        Town current = town;
        this.town = new Town(current.id(), current.world(), current.boardX(), current.boardY(), current.boardZ(),
                current.radius(), null, 0L);
        return true;
    }

    // ------------------------------------------------------------------
    // Lookups (RoyRPG hooks)
    // ------------------------------------------------------------------

    /**
     * 이 블록이 <b>등록된 마을 게시판 독서대</b>인지 확인합니다.
     * 등록되지 않은 일반 독서대는 항상 false입니다.
     */
    public boolean isTownBoard(Block block) {
        Town current = town;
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

    /** 이 위치가 등록된 마을 반경 안인지 확인합니다(미등록이면 항상 false). */
    public boolean isInTownRadius(Location location) {
        Town current = town;
        if (current == null || !current.active()) {
            return false;
        }
        return current.contains(location);
    }

    /** 마을 중심(등록 좌표) Location. 미등록이거나 월드를 불러올 수 없으면 null. */
    public Location townCenter() {
        Town current = town;
        if (current == null || !current.active()) {
            return null;
        }
        return current.center();
    }

    /**
     * 등록된 마을 게시판 독서대를 플레이어가 우클릭했을 때 호출합니다.
     * 등록된 게시판이면 {@link TownBoardInteractEvent}를 발행하고 true를 돌려줍니다.
     * 일반 독서대는 false를 돌려줘 바닐라(책 읽기)가 그대로 동작하게 둡니다.
     */
    public boolean handleBoardInteract(Player player, Block block) {
        if (player == null || !isTownBoard(block)) {
            return false;
        }
        TownBoardInteractEvent event = new TownBoardInteractEvent(player, block);
        Bukkit.getPluginManager().callEvent(event);
        return true;
    }
}
