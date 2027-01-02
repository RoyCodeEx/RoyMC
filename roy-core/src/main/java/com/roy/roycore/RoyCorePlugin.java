package com.roy.roycore;

import com.roy.roycore.attendance.AttendanceCalendar;
import com.roy.roycore.attendance.AttendanceCalendarAutoOpen;
import com.roy.roycore.attendance.AttendanceListener;
import com.roy.roycore.attendance.AttendanceService;
import com.roy.roycore.attendance.AttendanceShop;
import com.roy.roycore.attendance.DailyFreeClaimService;
import com.roy.roycore.command.AttendanceCommand;
import com.roy.roycore.command.PortalCommand;
import com.roy.roycore.command.RoyCoreCommand;
import com.roy.roycore.config.ConfigManager;
import com.roy.roycore.cozy.CozyApi;
import com.roy.roycore.cozy.CozyGui;
import com.roy.roycore.cozy.CozyListener;
import com.roy.roycore.cozy.CozyService;
import com.roy.roycore.database.DatabaseManager;
import com.roy.roycore.fish.FishGui;
import com.roy.roycore.fish.FishListener;
import com.roy.roycore.fish.FishService;
import com.roy.roycore.grave.GraveApi;
import com.roy.roycore.grave.GraveListener;
import com.roy.roycore.grave.GraveReturnScroll;
import com.roy.roycore.grave.GraveService;
import com.roy.roycore.portal.PortalItemFactory;
import com.roy.roycore.portal.PortalListener;
import com.roy.roycore.portal.PortalService;
import com.roy.roycore.portal.ReturnScrollMapManager;
import com.roy.roycore.shop.ShopBlockService;
import com.roy.roycore.shop.ShopNpcService;
import com.roy.roycore.tower.TowerBoardListener;
import com.roy.roycore.tower.TowerService;
import com.roy.roycore.title.TitleGui;
import com.roy.roycore.title.TitleListener;
import com.roy.roycore.title.TitleService;
import com.roy.roycore.town.TownListener;
import com.roy.roycore.town.TownService;
import com.roy.roycore.vault.VaultService;
import com.roy.roycore.util.RoyCoreKeys;
import com.roy.roycore.world.WorldProtectionListener;
import com.roy.roycore.zone.ZoneGui;
import com.roy.roycore.zone.ZoneGuestbookService;
import com.roy.roycore.zone.ZoneListener;
import com.roy.roycore.zone.ZoneService;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Level;
import org.bukkit.World;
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
    private DailyFreeClaimService dailyFreeClaims;
    private AttendanceShop attendanceShop;
    private AttendanceCalendar attendanceCalendar;
    private AttendanceCalendarAutoOpen attendanceAutoOpen;
    private TownService townService;
    private TownListener townListener;
    private TowerService towerService;
    private TowerBoardListener towerBoardListener;
    private ShopNpcService shopNpcService;
    private ShopBlockService shopBlockService;
    private VaultService vaultService;
    private WorldProtectionListener worldProtectionListener;
    private ZoneService zoneService;
    private ZoneGuestbookService zoneGuestbook;
    private ZoneListener zoneListener;
    private ZoneGui zoneGui;
    // 1.8.0: 아늑함(Cozy) 등급 — 침대 앵커 · 25×13×25 분할 스캔 · 모닥불 회복 배율 API · 외출 보너스 4종
    private CozyService cozyService;
    private CozyListener cozyListener;
    private CozyGui cozyGui;
    // 1.8.1: 낚시 대어(cm) 기록·깜짝 낚임 + 업적 칭호 GUI
    private FishService fishService;
    private FishListener fishListener;
    private FishGui fishGui;
    private TitleService titleService;
    private TitleListener titleListener;
    private TitleGui titleGui;
    // 1.8.2: 자체 묘비 시스템(Grave) — roycore_graves · roycore_grave_audit · 추적 · 귀환 주문서
    private GraveService graveService;
    private GraveListener graveListener;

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

        // 1.7.5~1.7.6: 출석 상점 '일일 무료' 하루 수령 횟수 (roycore_daily_free_claims · 05:00 KST 초기화 · free_return_scroll / free_random_food)
        dailyFreeClaims = new DailyFreeClaimService(this, databaseManager);

        attendanceShop = new AttendanceShop(this, attendanceService, portalItemFactory, dailyFreeClaims);
        attendanceShop.reload();

        attendanceCalendar = new AttendanceCalendar(this, attendanceService);
        attendanceCalendar.reload();
        attendanceAutoOpen = new AttendanceCalendarAutoOpen(this, attendanceService);
        attendanceAutoOpen.reload();

        portalService = new PortalService(this, databaseManager, portalItemFactory);
        portalService.start();

        // 1.4.0: 마을 등록(독서대 게시판) 서비스 — DB가 준비된 뒤 불러옵니다.
        townService = new TownService(this);
        townService.load();
        townListener = new TownListener(this);
        // 1.5.0: 무한의 탑 게시판(독서대) 서비스 — 마을 게시판과 분리된 roycore_tower 테이블
        towerService = new TowerService(this);
        towerService.load();
        towerBoardListener = new TowerBoardListener(this);
        // 1.5.1: 출석 상점 고정 NPC (/roycore shop setnpc|removenpc · roycore_shop_npc 테이블)
        // 1.7.2: 상호작용 OFF 장식 NPC + 퀘스트 장식 NPC(/roycore quest setnpc|setnpcname|removenpc|info · roycore_quest_npc)
        shopNpcService = new ShopNpcService(this);
        shopNpcService.load();
        // 1.7.2: 출석 상점 오픈 블록(/roycore shop setblock|removeblock|blockinfo · roycore_shop_block 테이블)
        shopBlockService = new ShopBlockService(this);
        shopBlockService.load();
        // 1.6.0: 공용 개인 금고(54칸 · 엔더상자 방식 DB 창고 · TextDisplay 표시)
        vaultService = new VaultService(this);
        vaultService.load();
        worldProtectionListener = new WorldProtectionListener(this);
        // 1.7.0: 개인 구역 보호 (roycore_zones · roycore_zone_* 테이블 · 2D 청크 인덱스 캐시)
        zoneService = new ZoneService(this);
        zoneService.load();
        // 1.7.4: 개인 구역 간단 방명록 + 방문 알림 (roycore_zone_guestbook · roycore_zone_visit_log)
        zoneGuestbook = new ZoneGuestbookService(this);
        zoneListener = new ZoneListener(this, zoneService);
        zoneGui = new ZoneGui(this, zoneService);
        // 1.8.0: 아늑함(Cozy) 등급 — roycore_cozy_status · 구역 상태 로드 후 서비스 시작
        cozyService = new CozyService(this);
        cozyService.load();
        cozyListener = new CozyListener(this, cozyService);
        cozyGui = new CozyGui(this, cozyService);
        // 1.8.1: 업적 칭호 → 낚시 기록 순서로 준비 (낚시가 칭호 해금을 호출)
        titleService = new TitleService(this);
        titleService.load();
        titleListener = new TitleListener(this, titleService);
        titleGui = new TitleGui(this, titleService);
        fishService = new FishService(this);
        fishService.load();
        fishListener = new FishListener(this, fishService);
        fishGui = new FishGui(this, fishService);
        // 1.8.2: 자체 묘비 시스템 — DB(roycore_graves) 기동 복구·OPEN 인덱스·주기 작업 시작
        graveService = new GraveService(this, databaseManager);
        graveService.start();
        graveListener = new GraveListener(this, graveService);
        // 1.8.2: 출석 상점 「묘비 귀환 주문서」 처리기(action grave_return_scroll) 등록
        attendanceShop.registerHandler(GraveReturnScroll.ACTION, (player, item) -> attendanceService.grantItemsSafely(
                player, graveService.scroll().createStacks(Math.max(1, item.rewardAmount())), "shop:" + item.id()));
        attendanceShop.registerGuard(GraveReturnScroll.ACTION, (player, item) -> {
            if (!graveService.cfg().returnScrollEnabled() || !graveService.isEnabled()) {
                configManager.send(player, "attendance-shop-unavailable", java.util.Map.of());
                return false;
            }
            return true;
        });

        registerCommand("roycore", new RoyCoreCommand(this));
        registerCommand("portal", new PortalCommand(this));
        registerCommand("attendance", new AttendanceCommand(this));

        getServer().getPluginManager().registerEvents(new PortalListener(this, portalService, portalItemFactory), this);
        getServer().getPluginManager().registerEvents(new AttendanceListener(this, attendanceService), this);
        getServer().getPluginManager().registerEvents(attendanceShop, this);
        getServer().getPluginManager().registerEvents(attendanceCalendar, this);
        getServer().getPluginManager().registerEvents(attendanceAutoOpen, this);
        getServer().getPluginManager().registerEvents(townListener, this);
        getServer().getPluginManager().registerEvents(towerBoardListener, this);
        getServer().getPluginManager().registerEvents(shopNpcService, this);
        getServer().getPluginManager().registerEvents(shopBlockService, this);
        getServer().getPluginManager().registerEvents(vaultService, this);
        getServer().getPluginManager().registerEvents(worldProtectionListener, this);
        getServer().getPluginManager().registerEvents(zoneListener, this);
        getServer().getPluginManager().registerEvents(zoneGui, this);
        getServer().getPluginManager().registerEvents(cozyListener, this);
        getServer().getPluginManager().registerEvents(cozyGui, this);
        getServer().getPluginManager().registerEvents(fishListener, this);
        getServer().getPluginManager().registerEvents(fishGui, this);
        getServer().getPluginManager().registerEvents(titleListener, this);
        getServer().getPluginManager().registerEvents(titleGui, this);
        // 1.8.2: 묘비 GUI · 귀환 주문서 · 리스너 (MONITOR 접속 순서상 AttendanceListener 뒤)
        getServer().getPluginManager().registerEvents(graveService.gui(), this);
        getServer().getPluginManager().registerEvents(graveService.scroll(), this);
        getServer().getPluginManager().registerEvents(graveListener, this);

        portalItemFactory.registerRecipes();
        // 1.5.1: 기동 1초 뒤 상점 NPC 확인 + 이후 5초마다 점검
        shopNpcService.start();
        // 1.6.0: 기동 1초 뒤 개인 금고 표시 확인 + 이후 5초마다 유령/중복 정리
        vaultService.start();
        // 1.7.0: 방문권 만료 점검 스케줄러 (기본 5초 주기)
        zoneService.start();
        // 1.8.0: 외출 보너스 만료 정리 스케줄러 (기본 1초 주기 · 블록 스캔은 상시/주기 실행 없음)
        cozyService.start();
        getLogger().info("RoyCore 활성화 완료 — 귀환 주문서·마을 포탈 레시피(조합 가능: 주문서="
                + portalItemFactory.isScrollCraftEnabled() + ", 마을 포탈=" + portalItemFactory.isTownPortalCraftEnabled()
                + "), 활성 마을 포탈 "
                + portalService.getTownPortalService().activeCount() + "개, 상점 상품 " + attendanceShop.getItems().size() + "개, 무료 귀환주문서="
                + (attendanceShop.freeReturnScrollEnabled() ? "ON(하루 " + attendanceShop.freeReturnScrollDailyLimit() + "회)" : "OFF")
                + ", 무료 음식=" + (attendanceShop.freeRandomFoodEnabled()
                ? "ON(하루 " + attendanceShop.freeRandomFoodDailyLimit() + "회 · " + attendanceShop.freeRandomFoodPool().size()
                + "종 랜덤 × " + attendanceShop.freeRandomFoodAmount() + "개)" : "OFF")
                + ", 출석 달력 자동오픈="
                + attendanceAutoOpen.mode() + ", 마을=" + (townService.isRegistered() ? "등록됨" : "미등록")
                + ", 탑 게시판=" + (towerService.isRegistered() ? "등록됨" : "미등록")
                + ", 상점 NPC=" + (shopNpcService.hasNpc() ? "등록됨" : "미등록")
                + ", 퀘스트 NPC=" + (shopNpcService.hasNpc(ShopNpcService.NpcKind.QUEST) ? "등록됨" : "미등록")
                + ", 상점 블록=" + shopBlockService.count() + "곳"
                + ", 개인 금고=" + vaultService.count() + "곳"
                + ", 개인 구역=" + zoneService.zoneCount() + "곳"
                + ", 아늑함=" + (cozyService.enabled() ? "ON(" + cozyService.tierText(0) + "~" + cozyService.tierText(5)
                + " · 모닥불배율 " + cozyService.restMultiplier(1) + "~" + cozyService.restMultiplier(5)
                + " · 외출보너스 하루 " + cozyService.boonDailyUses() + "회)" : "OFF")
                + ", 낚시기록=" + (fishService.enabled() ? "ON(기록 " + fishService.recordCount() + " · 서버기록 "
                + fishService.serverRecordCount() + " · 깜짝 " + Math.round(fishService.bonusChance() * 1000.0) / 10.0 + "%)" : "OFF")
                + ", 칭호=" + (titleService.enabled() ? "ON(" + titleService.definitions().size() + "종 · 탭 "
                + (titleService.showInTablist() ? "ON" : "OFF") + ")" : "OFF")
                + ", 묘비=" + (graveService.isEnabled() ? "ON(OPEN " + graveService.totalOpen() + " · 최대 "
                + graveService.cfg().maxPerPlayer() + "기 · 만료 " + graveService.cfg().expireHours() + "h)"
                : (graveService.gravesXActive() ? "OFF(GravesX 감지)" : "OFF"))
                + ", DB="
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
        if (shopNpcService != null) {
            shopNpcService.stop();
        }
        if (vaultService != null) {
            vaultService.shutdown();
        }
        if (zoneGui != null) {
            zoneGui.closeAll();
        }
        if (cozyGui != null) {
            cozyGui.closeAll();
        }
        if (fishGui != null) {
            fishGui.closeAll();
        }
        if (titleGui != null) {
            titleGui.closeAll();
        }
        if (graveService != null) {
            graveService.shutdown();
        }
        if (cozyService != null) {
            cozyService.shutdown();
        }
        if (zoneService != null) {
            zoneService.shutdown();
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
        if (townService != null) {
            townService.load();
        }
        if (towerService != null) {
            towerService.load();
        }
        if (shopNpcService != null) {
            shopNpcService.load();
        }
        if (shopBlockService != null) {
            shopBlockService.load();
        }
        if (zoneService != null) {
            zoneService.reloadSettings();
        }
        if (zoneGuestbook != null) {
            zoneGuestbook.clearRuntime();
        }
        if (cozyService != null) {
            cozyService.reloadSettings();
        }
        if (fishService != null) {
            fishService.reloadSettings();
        }
        if (titleService != null) {
            titleService.reloadSettings();
            titleService.refreshOnlineDisplays();
        }
        if (graveService != null) {
            graveService.reloadSettings();
        }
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

    /** 1.7.5~1.7.6: 일일 무료 수령 횟수 서비스 (출석 상점 '귀환주문서 (일일 무료)'·'오늘의 식량 (일일 무료)' · roycore_daily_free_claims). */
    public DailyFreeClaimService getDailyFreeClaimService() {
        return dailyFreeClaims;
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
        return openCalendar(player, null);
    }

    /** 1.4.1: onBack이 null이 아니면 달력 하단 왼쪽에 "← 돌아가기" 버튼을 추가하고 클릭 시 onBack을 실행합니다. */
    public boolean openCalendar(Player player, Runnable onBack) {
        if (player == null || attendanceCalendar == null) {
            return false;
        }
        attendanceCalendar.open(player, onBack);
        return true;
    }

    /** 1.3.0: 다른 플러그인(/roy 허브)이 출석 상점 GUI를 바로 열 수 있는 공개 헬퍼. */
    public boolean openShop(Player player) {
        return openShop(player, null);
    }

    /** 1.4.1: onBack이 null이 아니면 상점 하단 왼쪽에 "← 돌아가기" 버튼을 추가하고 클릭 시 onBack을 실행합니다. */
    public boolean openShop(Player player, Runnable onBack) {
        if (player == null || attendanceShop == null) {
            return false;
        }
        attendanceShop.open(player, onBack);
        return true;
    }

    /** 1.4.0: 마을 등록(독서대 게시판) 서비스. */
    public TownService getTownService() {
        return townService;
    }

    /** 1.5.0: 무한의 탑 게시판(등록된 독서대) 서비스. RoyRPG가 TowerBoardInteractEvent를 받아 탑 GUI를 엽니다. */
    public TowerService getTowerService() {
        return towerService;
    }

    /** 1.5.1: 고정 출석 상점 NPC 서비스 (/roycore shop setnpc|removenpc). */
    public ShopNpcService getShopNpcService() {
        return shopNpcService;
    }

    /** 1.7.2: 출석 상점 오픈 블록 서비스 (/roycore shop setblock|removeblock|blockinfo). */
    public ShopBlockService getShopBlockService() {
        return shopBlockService;
    }

    /** 1.6.0: 공용 개인 금고 서비스 (/roycore vault register|unregister|info|cleardisplays). */
    public VaultService getVaultService() {
        return vaultService;
    }

    /** 1.7.0: 개인 구역 보호 서비스 (/roycore zone …). */
    public ZoneService getZoneService() {
        return zoneService;
    }

    /** 1.7.4: 개인 구역 간단 방명록 + 방문 알림 서비스. */
    public ZoneGuestbookService getZoneGuestbook() {
        return zoneGuestbook;
    }

    /** 1.7.0: 개인 구역 GUI (/roycore zone · /roycore zone admin). */
    public ZoneGui getZoneGui() {
        return zoneGui;
    }

    /** 1.8.0: 아늑함(Cozy) 서비스 (/roycore cozy · roycore_cozy_status). */
    public CozyService getCozyService() {
        return cozyService;
    }

    /** 1.8.0: RoyRPG 등 다른 플러그인이 쓰는 아늑함 공개 API. 비활성/미초기화면 null. */
    public CozyApi getCozyApi() {
        return cozyService;
    }

    /** 1.8.0: 아늑함 GUI (/roycore cozy). */
    public CozyGui getCozyGui() {
        return cozyGui;
    }

    /** 1.8.1: 낚시 대어(cm) 기록·깜짝 낚임 서비스. */
    public FishService getFishService() {
        return fishService;
    }

    /** 1.8.1: 낚시 도감 GUI (/roycore fish). */
    public FishGui getFishGui() {
        return fishGui;
    }

    /** 1.8.1: 업적 칭호 서비스. */
    public TitleService getTitleService() {
        return titleService;
    }

    /** 1.8.1: 업적 칭호 GUI (/roycore title). */
    public TitleGui getTitleGui() {
        return titleGui;
    }

    /** 1.8.2: 자체 묘비 서비스 (/roycore grave · roycore_graves). */
    public GraveService getGraveService() {
        return graveService;
    }

    /** 1.8.2: 묘비 공개 API — RoyRPG(탑 제외 훅)·RoyVisual 0.2.2(개인 전용 추적 홀로그램)가 사용. */
    public GraveApi getGraveApi() {
        return graveService;
    }

    // ------------------------------------------------------------------
    // 1.4.0 월드 구성 매핑 (config.yml worlds:)
    //   본 월드 3개: Haven(이동 통로·블록 보호) / Homestead(건축·마을) / Frontier(탐험·사냥·채집)
    //   분리 월드: worlds.disabled (Arcade, Atelier …) — 한 줄 추가하면 바로 제외
    // ------------------------------------------------------------------

    private String worldName(String path, String fallback) {
        String raw = configManager == null ? null : configManager.getString(path, fallback);
        return raw == null || raw.isBlank() ? fallback : raw.trim();
    }

    public String havenWorldName() {
        return worldName("worlds.haven", "Haven");
    }

    public String homesteadWorldName() {
        return worldName("worlds.homestead", "Homestead");
    }

    public String frontierWorldName() {
        return worldName("worlds.frontier", "Frontier");
    }

    /** 분리 월드 목록(worlds.disabled, 기본 ["Arcade", "Atelier"]). */
    public List<String> disabledWorldNames() {
        if (configManager == null) {
            return List.of("Arcade", "Atelier");
        }
        List<String> list = configManager.getStringList("worlds.disabled");
        return list == null ? List.of() : list;
    }

    /** 본 월드 3개("Haven", "Homestead", "Frontier") 목록. worlds.core-gameplay가 있으면 그것도 포함합니다. */
    public List<String> coreGameplayWorldNames() {
        java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
        names.add(havenWorldName());
        names.add(homesteadWorldName());
        names.add(frontierWorldName());
        if (configManager != null) {
            List<String> configured = configManager.getStringList("worlds.core-gameplay");
            if (configured != null) {
                for (String name : configured) {
                    if (name != null && !name.isBlank()) {
                        names.add(name.trim());
                    }
                }
            }
        }
        return List.copyOf(names);
    }

    private static String worldNameOf(World world) {
        return world == null ? null : world.getName();
    }

    private static boolean nameEquals(String a, String b) {
        return a != null && b != null && a.equalsIgnoreCase(b.trim());
    }

    /** 분리 월드(Arcade · Atelier 등) — RoyRPG 스킬·보조직업·퀘스트 XP/집계 비활성. */
    public boolean isDisabledWorld(World world) {
        return isDisabledWorld(worldNameOf(world));
    }

    public boolean isDisabledWorld(String worldName) {
        if (worldName == null) {
            return false;
        }
        for (String disabled : disabledWorldNames()) {
            if (nameEquals(worldName, disabled)) {
                return true;
            }
        }
        return false;
    }

    public boolean isHavenWorld(World world) {
        return isHavenWorld(worldNameOf(world));
    }

    public boolean isHavenWorld(String worldName) {
        return !isDisabledWorld(worldName) && nameEquals(worldName, havenWorldName());
    }

    public boolean isHomesteadWorld(World world) {
        return isHomesteadWorld(worldNameOf(world));
    }

    public boolean isHomesteadWorld(String worldName) {
        return !isDisabledWorld(worldName) && nameEquals(worldName, homesteadWorldName());
    }

    public boolean isFrontierWorld(World world) {
        return isFrontierWorld(worldNameOf(world));
    }

    public boolean isFrontierWorld(String worldName) {
        return !isDisabledWorld(worldName) && nameEquals(worldName, frontierWorldName());
    }

    /**
     * 본 월드 3개(Haven · Homestead · Frontier, + worlds.core-gameplay) 안인지.
     * 분리 월드(worlds.disabled)는 이름이 겹쳐도 false입니다.
     */
    public boolean isCoreGameplayWorld(World world) {
        return isCoreGameplayWorld(worldNameOf(world));
    }

    public boolean isCoreGameplayWorld(String worldName) {
        if (worldName == null || isDisabledWorld(worldName)) {
            return false;
        }
        for (String core : coreGameplayWorldNames()) {
            if (nameEquals(worldName, core)) {
                return true;
            }
        }
        return false;
    }

    /** Haven 블록 보호 옵션(worlds.haven-block-protect, 기본 true). */
    public boolean isHavenBlockProtectEnabled() {
        return configManager != null && configManager.getBoolean("worlds.haven-block-protect", true);
    }

    /** portal.command-return-admin-bypass (기본 true): 관리자는 본 월드 3개에서도 명령어 마을 복귀 허용. */
    public boolean isCommandReturnAdminBypass() {
        return configManager == null || configManager.getBoolean("portal.command-return-admin-bypass", true);
    }

    /**
     * 1.4.0: 명령어로 마을/출발지로 이동하는 명령({/portal back} 등)이 이 플레이어에게 차단되는지.
     * <ul>
     *   <li>본 월드 3개(Haven · Homestead · Frontier) 안 → 차단(귀환 주문서·마을 포탈을 쓰게 함)</li>
     *   <li>분리 월드(Arcade · Atelier 등) 및 그 외 월드 → 허용</li>
     *   <li>roycore.admin + portal.command-return-admin-bypass: true → 허용</li>
     * </ul>
     */
    public boolean isCommandReturnBlocked(Player player) {
        if (player == null) {
            return false;
        }
        if (!isCoreGameplayWorld(player.getWorld())) {
            return false;
        }
        if (isCommandReturnAdminBypass() && player.hasPermission("roycore.admin")) {
            return false;
        }
        return true;
    }

    /** 1.4.0: 출석 코인 잔액 조회 공개 헬퍼 (사이드바 등에서 사용). */
    public long getBalance(java.util.UUID playerId) {
        if (playerId == null || attendanceService == null) {
            return 0L;
        }
        return attendanceService.getBalance(playerId);
    }
}
