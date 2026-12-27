package com.roy.roycore;

import com.roy.roycore.attendance.AttendanceCalendar;
import com.roy.roycore.attendance.AttendanceCalendarAutoOpen;
import com.roy.roycore.attendance.AttendanceListener;
import com.roy.roycore.attendance.AttendanceService;
import com.roy.roycore.attendance.AttendanceShop;
import com.roy.roycore.command.AttendanceCommand;
import com.roy.roycore.command.PortalCommand;
import com.roy.roycore.command.RoyCoreCommand;
import com.roy.roycore.config.ConfigManager;
import com.roy.roycore.database.DatabaseManager;
import com.roy.roycore.portal.PortalItemFactory;
import com.roy.roycore.portal.PortalListener;
import com.roy.roycore.portal.PortalService;
import com.roy.roycore.portal.ReturnScrollMapManager;
import com.roy.roycore.util.RoyCoreKeys;
import java.sql.SQLException;
import java.util.Objects;
import java.util.logging.Level;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * RoyCore entry point: shared SQLite/PDC API + attendance + portal.
 *
 * <p>Sibling plugins (RoyRPG, RoyVisual) can declare {@code depend: [RoyCore]}
 * and access the public services through {@link #getInstance()}.</p>
 */
public final class RoyCorePlugin extends JavaPlugin {
    private static volatile RoyCorePlugin instance;

    private ConfigManager configManager;
    private RoyCoreKeys keys;
    private DatabaseManager databaseManager;
    private ReturnScrollMapManager returnScrollMapManager;
    private PortalItemFactory portalItemFactory;
    private PortalService portalService;
    private AttendanceService attendanceService;
    private AttendanceShop attendanceShop;
    private AttendanceCalendar attendanceCalendar;
    private AttendanceCalendarAutoOpen attendanceAutoOpen;

    public static RoyCorePlugin getInstance() {
        RoyCorePlugin current = instance;
        if (current == null) {
            throw new IllegalStateException("RoyCorePlugin is not enabled");
        }
        return current;
    }

    public static RoyCorePlugin instanceOrNull() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        configManager = new ConfigManager(this);
        configManager.load();
        keys = new RoyCoreKeys(this);

        databaseManager = new DatabaseManager(this);
        try {
            databaseManager.connect();
            databaseManager.initializeSchema();
        } catch (SQLException | ClassNotFoundException ex) {
            getLogger().log(Level.SEVERE, "SQLite 데이터베이스 초기화 실패. RoyCore를 비활성화합니다.", ex);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // 1.2.1: 귀환 주문서 FILLED_MAP 전용 맵 복원/생성 (DB 준비 후, 주문서 팩토리보다 먼저)
        returnScrollMapManager = new ReturnScrollMapManager(this, databaseManager);
        returnScrollMapManager.initialize();

        portalItemFactory = new PortalItemFactory(this);
        portalItemFactory.reloadSettings();

        attendanceService = new AttendanceService(this, databaseManager);
        attendanceService.load();
        attendanceService.reloadSettings();

        attendanceShop = new AttendanceShop(this, attendanceService, portalItemFactory);
        attendanceShop.reload();

        attendanceCalendar = new AttendanceCalendar(this, attendanceService);
        attendanceCalendar.reload();
        attendanceAutoOpen = new AttendanceCalendarAutoOpen(this, attendanceService);
        attendanceAutoOpen.reload();

        portalService = new PortalService(this, databaseManager, portalItemFactory);
        portalService.start();

        registerCommand("roycore", new RoyCoreCommand(this));
        registerCommand("portal", new PortalCommand(this));
        registerCommand("attendance", new AttendanceCommand(this));

        getServer().getPluginManager().registerEvents(new PortalListener(this, portalService, portalItemFactory), this);
        getServer().getPluginManager().registerEvents(new AttendanceListener(this, attendanceService), this);
        getServer().getPluginManager().registerEvents(attendanceShop, this);
        getServer().getPluginManager().registerEvents(attendanceCalendar, this);
        getServer().getPluginManager().registerEvents(attendanceAutoOpen, this);

        portalItemFactory.registerRecipes();
        getLogger().info("RoyCore 활성화 완료 — 귀환 주문서·마을 포탈 레시피, 활성 마을 포탈 "
                + portalService.getTownPortalService().activeCount() + "개, 상점 상품 " + attendanceShop.getItems().size() + "개, 출석 달력 자동오픈="
                + attendanceAutoOpen.mode() + ", DB="
                + (databaseManager.isUsingMemoryFallback() ? "메모리 임시 모드" : databaseManager.getDatabaseFile().getFileName()));
    }

    @Override
    public void onDisable() {
        getServer().getScheduler().cancelTasks(this);
        if (attendanceAutoOpen != null) {
            attendanceAutoOpen.cancelAll();
        }
        if (attendanceCalendar != null) {
            attendanceCalendar.closeAll();
        }
        if (attendanceShop != null) {
            attendanceShop.closeAll();
        }
        if (portalService != null) {
            portalService.shutdown();
        }
        if (portalItemFactory != null) {
            portalItemFactory.unregisterRecipes();
        }
        if (databaseManager != null) {
            databaseManager.disconnect();
        }
        instance = null;
    }

    /** Reloads config.yml and all config-backed services without touching DB data. */
    public void reloadAll() {
        configManager.load();
        returnScrollMapManager.reload();
        portalItemFactory.reloadSettings();
        attendanceService.reloadSettings();
        attendanceShop.reload();
        attendanceCalendar.reload();
        attendanceAutoOpen.reload();
        portalService.reloadSettings();
        portalItemFactory.registerRecipes();
    }

    private void registerCommand(String name, org.bukkit.command.TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().warning("plugin.yml에 명령어 '" + name + "'이 등록되어 있지 않습니다.");
            return;
        }
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    // ------------------------------------------------------------------
    // Public API for RoyRPG / RoyVisual and other integrations
    // ------------------------------------------------------------------

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public ConfigManager configManager() {
        return configManager;
    }

    public RoyCoreKeys getKeys() {
        return keys;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    /** 1.2.1: 귀환 주문서 FILLED_MAP 전용 맵 관리자. */
    public ReturnScrollMapManager getReturnScrollMapManager() {
        return returnScrollMapManager;
    }

    public PortalItemFactory getPortalItemFactory() {
        return portalItemFactory;
    }

    public PortalService getPortalService() {
        return portalService;
    }

    public com.roy.roycore.portal.TownPortalService getTownPortalService() {
        return portalService == null ? null : portalService.getTownPortalService();
    }

    public AttendanceService getAttendanceService() {
        return attendanceService;
    }

    public AttendanceShop getAttendanceShop() {
        return attendanceShop;
    }

    public AttendanceCalendar getAttendanceCalendar() {
        return attendanceCalendar;
    }

    public AttendanceCalendarAutoOpen getAttendanceAutoOpen() {
        return attendanceAutoOpen;
    }

    // ------------------------------------------------------------------
    // 1.3.0 sibling-plugin GUI helpers (/roy 통합 허브 등에서 바로 호출)
    // ------------------------------------------------------------------

    /** 1.3.0: 다른 플러그인(RoyRPG /roy 허브)이 출석 달력 GUI를 바로 열 수 있는 공개 헬퍼. */
    public boolean openCalendar(Player player) {
        if (player == null || attendanceCalendar == null) {
            return false;
        }
        attendanceCalendar.open(player);
        return true;
    }

    /** 1.3.0: 다른 플러그인(/roy 허브)이 출석 상점 GUI를 바로 열 수 있는 공개 헬퍼. */
    public boolean openShop(Player player) {
        if (player == null || attendanceShop == null) {
            return false;
        }
        attendanceShop.open(player);
        return true;
    }

    /** 1.3.0: 출석 코인 잔액 조회 공개 헬퍼 (사이드바 등에서 사용). */
    public long getBalance(java.util.UUID playerId) {
        if (playerId == null || attendanceService == null) {
            return 0L;
        }
        return attendanceService.getBalance(playerId);
    }
}
