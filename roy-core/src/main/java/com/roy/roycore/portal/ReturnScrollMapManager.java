package com.roy.roycore.portal;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.database.DatabaseManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;

/**
 * 귀환 주문서 전용 {@code FILLED_MAP}의 수명 주기 관리자 (1.2.1).
 *
 * <ul>
 *   <li>고정 map-id를 SQLite({@code roycore_portal_scroll_map})에 저장합니다.</li>
 *   <li>부팅 시 {@link Bukkit#getMap(int)}로 그 맵을 복원하고 {@link ScrollMapRenderer}를 다시 붙입니다.</li>
 *   <li>저장된 ID가 없거나 월드에 해당 맵이 없으면 새 맵을 만들어 DB에 갱신합니다.
 *       (월드가 아직 로드되지 않았으면 첫 사용 시까지 미룹니다.)</li>
 * </ul>
 */
public final class ReturnScrollMapManager {
    private final RoyCorePlugin plugin;
    private final DatabaseManager database;
    private volatile MapView mapView;
    private volatile ScrollMapRenderer renderer;

    public ReturnScrollMapManager(RoyCorePlugin plugin, DatabaseManager database) {
        this.plugin = plugin;
        this.database = database;
    }

    /** 부팅·reload 시 호출: 저장된 맵 복원, 없으면 새로 생성. */
    public synchronized void initialize() {
        if (mapView != null) {
            return;
        }
        Integer saved = loadSavedMapId();
        if (saved != null) {
            MapView restored = Bukkit.getMap(saved);
            if (restored != null) {
                adopt(restored, true);
                return;
            }
            plugin.getLogger().warning("저장된 귀환 주문서 맵(map-id=" + saved
                    + ")을 찾을 수 없어 새 맵을 만듭니다. (월드 데이터 초기화·맵 삭제·맵을 가진 월드 미로드)");
        }
        List<World> worlds = Bukkit.getWorlds();
        if (worlds.isEmpty()) {
            // 월드가 아직 로드되지 않은 시점 — 첫 주문서 생성/사용 때 다시 초기화합니다.
            return;
        }
        MapView created = Bukkit.createMap(worlds.get(0));
        if (created == null) {
            plugin.getLogger().warning("귀환 주문서용 맵을 생성하지 못했습니다. (월드 없음)");
            return;
        }
        adopt(created, false);
        saveMapId(created.getId());
    }

    private void adopt(MapView view, boolean restored) {
        // 기존 렌더러(기본 지형 렌더러 등)를 모두 제거하고 귀환 주문서 렌더러만 부착합니다.
        for (MapRenderer existing : new ArrayList<>(view.getRenderers())) {
            view.removeRenderer(existing);
        }
        ScrollMapRenderer newRenderer = new ScrollMapRenderer();
        view.addRenderer(newRenderer);
        view.setTrackingPosition(false);
        view.setUnlimitedTracking(false);
        view.setLocked(true); // 지도 확대·수정 방지 (고정 그림)
        this.mapView = view;
        this.renderer = newRenderer;
        plugin.getLogger().info("귀환 주문서 커스텀 맵 " + (restored ? "복원" : "생성")
                + " — map-id=" + view.getId()
                + ", world=" + (view.getWorld() == null ? "?" : view.getWorld().getName()));
    }

    /** 현재 귀환 주문서 MapView. 아직 없으면 지연 생성합니다. 월드가 없으면 null. */
    public MapView mapView() {
        MapView current = mapView;
        if (current != null) {
            return current;
        }
        initialize();
        return mapView;
    }

    public ScrollMapRenderer renderer() {
        return renderer;
    }

    public boolean isReady() {
        return mapView != null;
    }

    /** 현재 map-id. 아직 맵이 없으면 -1. */
    public int mapId() {
        MapView view = mapView();
        return view == null ? -1 : view.getId();
    }

    /** /roycore reload 시: 맵이 없으면 다시 초기화합니다. (이미 있으면 그대로 유지) */
    public synchronized void reload() {
        if (mapView == null) {
            initialize();
        }
    }

    /** DB에서 저장된 map-id를 읽습니다. 없으면 null. */
    public Integer loadSavedMapId() {
        try {
            return database.query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT map_id FROM roycore_portal_scroll_map WHERE id = 1");
                     ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt("map_id") : null;
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "귀환 주문서 맵 ID를 불러오지 못했습니다. 새 맵으로 진행합니다.", ex);
            return null;
        }
    }

    private void saveMapId(int id) {
        try {
            database.execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_portal_scroll_map(id, map_id, updated_at) VALUES(1, ?, ?) "
                                + "ON CONFLICT(id) DO UPDATE SET map_id = excluded.map_id, updated_at = excluded.updated_at")) {
                    ps.setInt(1, id);
                    ps.setLong(2, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "귀환 주문서 맵 ID를 저장하지 못했습니다. (재시작 시 새 맵이 만들어질 수 있음)", ex);
        }
    }
}
