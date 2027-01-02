package com.roy.roycore.command;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.cozy.CozyService;
import com.roy.roycore.fish.FishService;
import com.roy.roycore.fish.FishSpecies;
import com.roy.roycore.grave.GraveConfig;
import com.roy.roycore.grave.GraveListGui;
import com.roy.roycore.grave.GraveRecord;
import com.roy.roycore.grave.GraveService;
import com.roy.roycore.portal.PortalService;
import com.roy.roycore.portal.TownPortalService;
import com.roy.roycore.shop.ShopBlockService;
import com.roy.roycore.shop.ShopNpcService;
import com.roy.roycore.title.TitleDefinition;
import com.roy.roycore.title.TitleService;
import com.roy.roycore.tower.TowerService;
import com.roy.roycore.town.TownService;
import com.roy.roycore.vault.VaultService;
import com.roy.roycore.zone.Zone;
import com.roy.roycore.zone.ZoneGuestbookService;
import com.roy.roycore.zone.ZoneService;
import com.roy.roycore.util.Text;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * /roycore admin command.
 *
 * <pre>
 * /roycore portal setdest                       포탈 목적지 저장 (구 /roycore setspawn)
 * /roycore portal settownspot                   마을 포탈 슬롯 중심 저장
 * /roycore portal setreturn pos1|pos2|clear|status   로비 고정 복귀 영역 관리
 * /roycore portal list | closeall               활성 마을 포탈 확인 / 모두 닫기
 * /roycore give scroll &lt;player&gt; [amount]        귀환 주문서 지급
 * /roycore give townportal &lt;player&gt; [--force]   마을 포탈 지급 (1인 1개 제한)
 * /roycore reset &lt;player&gt; [attendance|coins|all] 플레이어 출석·코인 초기화 (1.3.0, 기본 all)
 * /roycore town register [radius]                보고 있는 독서대를 마을 게시판으로 등록 (1.4.0)
 * /roycore town unregister                      마을 등록 해제
 * /roycore town info                            마을 등록 상태
 * /roycore tower register | unregister | info              탑 게시판 등록 해제 / 상태
 * /roycore shop setnpc | setnpcname &lt;이름&gt; | removenpc | setblock | removeblock | blockinfo | info  출석 상점 장식 NPC·오픈 블록 (1.5.1/1.7.2 · OP)
 * /roycore quest setnpc | setnpcname &lt;이름&gt; | removenpc | info    마을 퀘스트 장식 NPC (1.7.2 · OP)
 * /roycore vault register | unregister | move [번호] | info | cleardisplays  공용 개인 금고 (1.6.0/1.7.2 · OP)
 * /roycore zone [create|wand|pos1|pos2|preview|show|move|expand|setentrance|ticket [player]|delete confirm|members|visitors|info|guestbook [page]|sign <message>]  개인 구역 (1.7.0 · roycore.zone.use · 1.7.3 show · 1.7.4 guestbook/sign)
 * /roycore zone admin                          OP 구역 관리자 설정 GUI
 * /roycore setspawn                             (호환 별칭) portal setdest + 안내 문구
 * /roycore portal give &lt;player&gt; [amount]        (호환 별칭) 귀환 주문서 지급
 * /roycore reload | info
 * </pre>
 */
public final class RoyCoreCommand implements TabExecutor {
    private final RoyCorePlugin plugin;

    public RoyCoreCommand(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // 1.7.0: /roycore zone 은 일반 플레이어도 사용 (roycore.zone.use · admin 서브커맨드만 roycore.admin)
        if (args.length > 0 && args[0].equalsIgnoreCase("zone")) {
            handleZone(sender, args);
            return true;
        }
        // 1.8.0: /roycore cozy — 일반 플레이어(GUI·anchor·scan) + 관리자(info·set-tier)
        if (args.length > 0 && args[0].equalsIgnoreCase("cozy")) {
            handleCozy(sender, args);
            return true;
        }
        // 1.8.1: /roycore fish — 낚시 도감 GUI·TOP 5 (roycore.fish.use)
        if (args.length > 0 && args[0].equalsIgnoreCase("fish")) {
            handleFish(sender, args);
            return true;
        }
        // 1.8.1: /roycore title — 업적 칭호 GUI(roycore.title.use) + OP grant/revoke(roycore.admin)
        if (args.length > 0 && args[0].equalsIgnoreCase("title")) {
            handleTitle(sender, args);
            return true;
        }
        // 1.8.2: /roycore grave — 내 묘비 목록·회수·추적·정보(roycore.grave.use) + 관리자(status/admin/reload)
        if (args.length > 0 && args[0].equalsIgnoreCase("grave")) {
            handleGrave(sender, args);
            return true;
        }
        if (!sender.hasPermission("roycore.admin")) {
            if (args.length == 0 && sender.hasPermission("roycore.zone.use")) {
                sendZoneHelp(sender);
            } else {
                plugin.configManager().send(sender, "no-permission", Map.of());
            }
            return true;
        }
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "setspawn" -> handleSetDest(sender, true);
            case "portal" -> handlePortal(sender, args);
            case "give" -> handleGive(sender, args);
            case "reset" -> handleReset(sender, args);
            case "town" -> handleTown(sender, args);
            case "tower" -> handleTower(sender, args);
            case "shop" -> handleShop(sender, args);
            case "quest" -> handleQuest(sender, args);
            case "vault" -> handleVault(sender, args);
            case "reload" -> handleReload(sender);
            case "info" -> handleInfo(sender);
            default -> sendHelp(sender);
        }
        return true;
    }

    // ------------------------------------------------------------------
    // cozy (1.8.0 아늑함 등급 — roycore.cozy.use · admin 서브커맨드만 roycore.admin)
    // ------------------------------------------------------------------

    private void handleCozy(CommandSender sender, String[] args) {
        CozyService cozy = plugin.getCozyService();
        if (cozy == null) {
            plugin.configManager().send(sender, "cozy-db-error", Map.of());
            return;
        }
        if (args.length < 2) {
            if (!(sender instanceof Player player)) {
                plugin.configManager().send(sender, "cozy-usage", Map.of());
                return;
            }
            if (!player.hasPermission("roycore.cozy.use")) {
                plugin.configManager().send(player, "no-permission", Map.of());
                return;
            }
            plugin.getCozyGui().open(player);
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "help" -> plugin.configManager().send(sender, "roycore-help-14", Map.of());
            case "anchor" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (!player.hasPermission("roycore.cozy.use")) {
                    plugin.configManager().send(player, "no-permission", Map.of());
                    return;
                }
                cozy.registerAnchor(player);
            }
            case "scan" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (!player.hasPermission("roycore.cozy.use")) {
                    plugin.configManager().send(player, "no-permission", Map.of());
                    return;
                }
                cozy.manualScan(player);
            }
            case "info" -> {
                if (!sender.hasPermission("roycore.admin")) {
                    plugin.configManager().send(sender, "no-permission", Map.of());
                    return;
                }
                if (args.length < 3) {
                    plugin.configManager().send(sender, "cozy-usage", Map.of());
                    return;
                }
                OfflinePlayer target = resolveCozyTarget(args[2]);
                if (target == null) {
                    plugin.configManager().send(sender, "player-not-found", Map.of("player", args[2]));
                    return;
                }
                cozy.sendInfo(sender, target.getUniqueId(), target.getName() == null ? args[2] : target.getName());
            }
            case "set-tier", "settier", "set_tier" -> {
                if (!sender.hasPermission("roycore.admin")) {
                    plugin.configManager().send(sender, "no-permission", Map.of());
                    return;
                }
                if (args.length < 4) {
                    plugin.configManager().send(sender, "cozy-set-tier-usage", Map.of());
                    return;
                }
                int tier;
                try {
                    tier = Integer.parseInt(args[3].trim());
                } catch (NumberFormatException ex) {
                    tier = -1;
                }
                if (tier < 0 || tier > 5) {
                    plugin.configManager().send(sender, "cozy-set-tier-usage", Map.of());
                    return;
                }
                OfflinePlayer target = resolveCozyTarget(args[2]);
                if (target == null) {
                    plugin.configManager().send(sender, "player-not-found", Map.of("player", args[2]));
                    return;
                }
                String targetName = target.getName() == null ? args[2] : target.getName();
                if (!cozy.setTierByAdmin(target.getUniqueId(), tier)) {
                    plugin.configManager().send(sender, "cozy-anchor-no-zone", Map.of("world", "Homestead"));
                    return;
                }
                Map<String, String> ph = new LinkedHashMap<>();
                ph.put("player", targetName);
                ph.put("tier", String.valueOf(tier));
                ph.put("tier_label", cozy.tierText(tier));
                plugin.configManager().send(sender, "cozy-set-tier-success", ph);
            }
            default -> plugin.configManager().send(sender, "cozy-usage", Map.of());
        }
    }

    // ------------------------------------------------------------------
    // fish (1.8.1 낚시 대어(cm) 기록 & 깜짝 낚임 — roycore.fish.use)
    // ------------------------------------------------------------------

    private void handleFish(CommandSender sender, String[] args) {
        if (!sender.hasPermission("roycore.fish.use")) {
            plugin.configManager().send(sender, "no-permission", Map.of());
            return;
        }
        FishService fish = plugin.getFishService();
        if (fish == null) {
            plugin.configManager().send(sender, "fish-db-error", Map.of());
            return;
        }
        if (!fish.enabled()) {
            plugin.configManager().send(sender, "fish-disabled", Map.of());
            return;
        }
        if (args.length >= 2) {
            String action = args[1].toLowerCase(Locale.ROOT);
            if (action.equals("top")) {
                if (args.length >= 3) {
                    FishSpecies species = FishSpecies.fromId(args[2]);
                    if (species == null) {
                        plugin.configManager().send(sender, "fish-top-usage", Map.of());
                        return;
                    }
                    sendFishTop(sender, fish, species);
                } else {
                    for (FishSpecies species : FishSpecies.values()) {
                        sendFishTop(sender, fish, species);
                    }
                }
                return;
            }
            if (!action.equals("gui") && !action.equals("open")) {
                plugin.configManager().send(sender, "fish-usage", Map.of());
                return;
            }
        }
        if (!(sender instanceof Player player)) {
            plugin.configManager().send(sender, "no-player", Map.of());
            return;
        }
        if (plugin.getFishGui() != null) {
            plugin.getFishGui().open(player);
        }
    }

    private void sendFishTop(CommandSender sender, FishService fish, FishSpecies species) {
        plugin.configManager().send(sender, "fish-top-header", Map.of("species", species.displayName()));
        List<FishService.TopEntry> entries = fish.top(species, 5);
        if (entries.isEmpty()) {
            plugin.configManager().send(sender, "fish-top-empty", Map.of("species", species.displayName()));
            return;
        }
        for (FishService.TopEntry entry : entries) {
            Map<String, String> ph = new LinkedHashMap<>();
            ph.put("rank", String.valueOf(entry.rank()));
            ph.put("player", entry.playerName());
            ph.put("cm", FishService.formatCm(entry.bestCm()));
            ph.put("rarity", fish.rarityTag(entry.rarity()));
            ph.put("species", species.displayName());
            plugin.configManager().send(sender, "fish-top-entry", ph);
        }
    }

    // ------------------------------------------------------------------
    // title (1.8.1 업적 칭호 GUI — roycore.title.use · grant/revoke는 roycore.admin)
    // ------------------------------------------------------------------

    private void handleTitle(CommandSender sender, String[] args) {
        if (!sender.hasPermission("roycore.title.use") && !sender.hasPermission("roycore.admin")) {
            plugin.configManager().send(sender, "no-permission", Map.of());
            return;
        }
        TitleService titles = plugin.getTitleService();
        if (titles == null) {
            plugin.configManager().send(sender, "title-db-error", Map.of());
            return;
        }
        if (args.length >= 2) {
            String action = args[1].toLowerCase(Locale.ROOT);
            if (action.equals("grant") || action.equals("revoke")) {
                if (!sender.hasPermission("roycore.admin")) {
                    plugin.configManager().send(sender, "no-permission", Map.of());
                    return;
                }
                if (!titles.enabled()) {
                    plugin.configManager().send(sender, "title-disabled", Map.of());
                    return;
                }
                if (args.length < 4) {
                    plugin.configManager().send(sender, "title-grant-usage", Map.of());
                    return;
                }
                handleTitleGrantRevoke(sender, titles, action, args[2], args[3]);
                return;
            }
            if (!action.equals("gui") && !action.equals("open") && !action.equals("help")) {
                plugin.configManager().send(sender, "title-usage", Map.of());
                return;
            }
            if (action.equals("help")) {
                plugin.configManager().send(sender, "title-usage", Map.of());
                return;
            }
        }
        if (!titles.enabled()) {
            plugin.configManager().send(sender, "title-disabled", Map.of());
            return;
        }
        if (!(sender instanceof Player player)) {
            plugin.configManager().send(sender, "no-player", Map.of());
            return;
        }
        if (plugin.getTitleGui() != null) {
            plugin.getTitleGui().open(player);
        }
    }

    @SuppressWarnings("deprecation")
    private void handleTitleGrantRevoke(CommandSender sender, TitleService titles, String action, String targetName, String rawTitleId) {
        TitleDefinition def = titles.definition(rawTitleId);
        if (def == null) {
            plugin.configManager().send(sender, "title-unknown", Map.of("ids", String.join(", ", titles.titleIds())));
            return;
        }
        Player online = titles.findOnlineByName(targetName);
        UUID targetUuid;
        String resolvedName;
        if (online != null) {
            targetUuid = online.getUniqueId();
            resolvedName = online.getName() == null ? targetName : online.getName();
        } else {
            OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(targetName);
            OfflinePlayer offline = cached != null ? cached : Bukkit.getOfflinePlayer(targetName);
            if (offline == null || (!offline.hasPlayedBefore() && !offline.isOnline())) {
                plugin.configManager().send(sender, "player-not-found", Map.of("player", targetName));
                return;
            }
            targetUuid = offline.getUniqueId();
            resolvedName = offline.getName() == null ? targetName : offline.getName();
        }
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("player", resolvedName);
        ph.put("title", def.display());
        ph.put("title_id", def.id());
        int result;
        if (action.equals("grant")) {
            result = titles.grant(targetUuid, def.id());
            if (result == 1) {
                plugin.configManager().send(sender, "title-grant-success", ph);
            } else if (result == 0) {
                plugin.configManager().send(sender, "title-already-unlocked", ph);
            } else {
                plugin.configManager().send(sender, "title-db-error", Map.of());
            }
        } else {
            result = titles.revoke(targetUuid, def.id());
            if (result == 1) {
                plugin.configManager().send(sender, "title-revoke-success", ph);
            } else if (result == 0) {
                plugin.configManager().send(sender, "title-revoke-not-owned", ph);
            } else {
                plugin.configManager().send(sender, "title-db-error", Map.of());
            }
        }
    }

    private OfflinePlayer resolveCozyTarget(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }
        if (plugin.getZoneService() != null) {
            for (Zone zone : plugin.getZoneService().allZones()) {
                if (zone.ownerName() != null && zone.ownerName().equalsIgnoreCase(name)) {
                    return Bukkit.getOfflinePlayer(zone.ownerUuid());
                }
            }
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayer(name);
        return offline == null ? null : offline;
    }

    // ------------------------------------------------------------------
    // zone (1.7.0 개인 구역 보호 — roycore.zone.use · admin 서브커맨드만 roycore.admin)
    // ------------------------------------------------------------------

    private void handleZone(CommandSender sender, String[] args) {
        ZoneService zones = plugin.getZoneService();
        if (zones == null) {
            plugin.configManager().send(sender, "zone-db-error", Map.of());
            return;
        }
        if (args.length < 2) {
            if (!(sender instanceof Player player)) {
                plugin.configManager().send(sender, "zone-usage", Map.of());
                return;
            }
            if (!player.hasPermission("roycore.zone.use")) {
                plugin.configManager().send(player, "no-permission", Map.of());
                return;
            }
            plugin.getZoneGui().openMain(player);
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("admin")) {
            if (!sender.hasPermission("roycore.admin")) {
                plugin.configManager().send(sender, "no-permission", Map.of());
                return;
            }
            if (!(sender instanceof Player player)) {
                plugin.configManager().send(sender, "no-player", Map.of());
                return;
            }
            plugin.getZoneGui().openAdmin(player);
            return;
        }
        if (!sender.hasPermission("roycore.zone.use")) {
            plugin.configManager().send(sender, "no-permission", Map.of());
            return;
        }
        if (action.equals("help")) {
            sendZoneHelp(sender);
            return;
        }
        if (!(sender instanceof Player player)) {
            plugin.configManager().send(sender, "no-player", Map.of());
            return;
        }
        switch (action) {
            case "wand" -> zones.giveWand(player);
            case "pos1", "pos2" -> {
                Block target = player.getTargetBlockExact(6);
                if (target == null) {
                    target = player.getLocation().getBlock();
                }
                zones.selectPos(player, target, action.equals("pos1") ? 1 : 2);
            }
            case "preview" -> zones.preview(player);
            case "show" -> zones.showBoundary(player);
            case "clear" -> zones.clearSelection(player);
            case "create" -> zones.create(player);
            case "expand" -> zones.expand(player);
            case "setentrance" -> zones.setEntrance(player);
            case "move" -> zones.move(player);
            case "delete" -> {
                if (args.length >= 3 && args[2].equalsIgnoreCase("confirm")) {
                    zones.deleteOwned(player);
                } else {
                    plugin.configManager().send(player, "zone-delete-confirm-cli", Map.of());
                }
            }
            case "ticket" -> {
                Zone zone = zones.zoneOwnedInWorld(player, player.getWorld());
                if (zone == null) {
                    zones.sendResult(player, ZoneService.Result.of(ZoneService.Code.NOT_FOUND));
                    return;
                }
                Player target = null;
                if (args.length >= 3) {
                    target = Bukkit.getPlayerExact(args[2]);
                    if (target == null) {
                        plugin.configManager().send(player, "player-not-found", Map.of("player", args[2]));
                        return;
                    }
                }
                zones.issueTicket(player, zone, target);
            }
            case "members" -> {
                Zone zone = zones.zoneOwnedInWorld(player, player.getWorld());
                if (zone == null) {
                    zones.sendResult(player, ZoneService.Result.of(ZoneService.Code.NOT_FOUND));
                    return;
                }
                plugin.getZoneGui().openMembers(player, zone.id());
            }
            case "visitors" -> {
                Zone zone = zones.zoneOwnedInWorld(player, player.getWorld());
                if (zone == null) {
                    zones.sendResult(player, ZoneService.Result.of(ZoneService.Code.NOT_FOUND));
                    return;
                }
                plugin.getZoneGui().openVisitors(player, zone.id());
            }
            case "info" -> {
                Zone zone = zones.zoneOwnedInWorld(player, player.getWorld());
                if (zone == null) {
                    zones.sendResult(player, ZoneService.Result.of(ZoneService.Code.NOT_FOUND));
                    return;
                }
                plugin.configManager().send(player, "zone-info", zones.infoPlaceholders(zone));
            }
            // 1.7.4: 간단 방명록 — 본인 구역 최근 10건 조회 / 방문 중인 타인 구역에 한 줄 남기기
            case "guestbook", "방명록" -> handleZoneGuestbook(player, zones, args);
            case "sign", "서명" -> handleZoneSign(player, zones, args);
            default -> plugin.configManager().send(sender, "zone-usage", Map.of());
        }
    }

    private static final DateTimeFormatter GUESTBOOK_TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm")
            .withZone(ZoneId.of("Asia/Seoul"));

    /** 1.7.4: /roycore zone guestbook [페이지] — 본인 구역 방명록 최근 10건(페이지당) 조회. */
    private void handleZoneGuestbook(Player player, ZoneService zones, String[] args) {
        Zone zone = zones.zoneOwnedInWorld(player, player.getWorld());
        if (zone == null) {
            zones.sendResult(player, ZoneService.Result.of(ZoneService.Code.NOT_FOUND));
            return;
        }
        ZoneGuestbookService guestbook = plugin.getZoneGuestbook();
        if (guestbook == null) {
            plugin.configManager().send(player, "zone-db-error", Map.of());
            return;
        }
        int page = 1;
        if (args.length >= 3) {
            try {
                page = Math.max(1, Integer.parseInt(args[2].trim()));
            } catch (NumberFormatException ignored) {
                page = 1;
            }
        }
        int total = guestbook.countEntries(zone.id());
        int pages = Math.max(1, (total + ZoneGuestbookService.PAGE_SIZE - 1) / ZoneGuestbookService.PAGE_SIZE);
        if (page > pages) {
            page = pages;
        }
        String owner = zone.ownerName() == null ? player.getName() : zone.ownerName();
        if (total == 0) {
            plugin.configManager().send(player, "zone-guestbook-empty", Map.of("owner", owner));
            return;
        }
        plugin.configManager().send(player, "zone-guestbook-header", Map.of(
                "owner", owner,
                "total", String.valueOf(total),
                "page", String.valueOf(page),
                "pages", String.valueOf(pages)));
        List<ZoneGuestbookService.Entry> entries = guestbook.listEntries(zone.id(), ZoneGuestbookService.PAGE_SIZE,
                (page - 1) * ZoneGuestbookService.PAGE_SIZE);
        int index = 0;
        for (ZoneGuestbookService.Entry entry : entries) {
            index++;
            plugin.configManager().send(player, "zone-guestbook-entry", Map.of(
                    "index", String.valueOf(index),
                    "writer", entry.writerName() == null ? "?" : entry.writerName(),
                    "date", GUESTBOOK_TIME.format(Instant.ofEpochMilli(entry.createdAt())),
                    "message", Text.escapeTags(entry.message())));
        }
        if (pages > 1) {
            plugin.configManager().send(player, "zone-guestbook-page-hint", Map.of(
                    "page", String.valueOf(page),
                    "pages", String.valueOf(pages),
                    "next", String.valueOf(Math.min(pages, page + 1))));
        }
    }

    /** 1.7.4: /roycore zone sign <한 줄 메시지> — 방문 중인 타인 구역에 방명록 남기기. */
    private void handleZoneSign(Player player, ZoneService zones, String[] args) {
        if (args.length < 3) {
            plugin.configManager().send(player, "zone-sign-usage", Map.of());
            return;
        }
        String message = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        ZoneGuestbookService guestbook = plugin.getZoneGuestbook();
        if (guestbook == null) {
            plugin.configManager().send(player, "zone-db-error", Map.of());
            return;
        }
        guestbook.sign(player, message);
    }

    private void sendZoneHelp(CommandSender sender) {
        plugin.configManager().send(sender, "zone-usage", Map.of());
        for (int i = 1; i <= 10; i++) {
            plugin.configManager().send(sender, "zone-help-" + i, Map.of());
        }
        plugin.configManager().send(sender, "zone-help-11", Map.of());
        if (sender.hasPermission("roycore.admin")) {
            plugin.configManager().send(sender, "roycore-help-12", Map.of());
        }
    }

    // ------------------------------------------------------------------
    // portal subcommands
    // ------------------------------------------------------------------

    private void handlePortal(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sendHelp(sender);
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "setdest" -> handleSetDest(sender, false);
            case "settownspot" -> handleSetTownSpot(sender);
            case "setreturn" -> handleSetReturn(sender, args);
            case "list" -> handlePortalList(sender);
            case "closeall" -> handlePortalCloseAll(sender);
            case "give" -> {
                // 1.0.0 호환: /roycore portal give <player> [amount] → 귀환 주문서 지급
                if (args.length < 3) {
                    sendHelp(sender);
                    return;
                }
                String amountArg = args.length >= 4 ? args[3] : "1";
                giveScroll(sender, args[2], amountArg);
            }
            default -> sendHelp(sender);
        }
    }

    private void handleSetDest(CommandSender sender, boolean legacyAlias) {
        if (!(sender instanceof Player player)) {
            plugin.configManager().send(sender, "no-player", Map.of());
            return;
        }
        Location location = player.getLocation();
        if (!plugin.getPortalService().setDestination(location)) {
            plugin.configManager().send(sender, "setdest-failed", Map.of());
            return;
        }
        plugin.configManager().send(player, "setdest-success", locationPlaceholders(location));
        if (legacyAlias) {
            plugin.configManager().send(player, "setspawn-deprecated", Map.of());
        }
    }

    private void handleSetTownSpot(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.configManager().send(sender, "no-player", Map.of());
            return;
        }
        Location location = player.getLocation();
        if (!plugin.getPortalService().setTownSpot(location)) {
            plugin.configManager().send(sender, "townspot-failed", Map.of());
            return;
        }
        plugin.configManager().send(player, "townspot-success", locationPlaceholders(location));
    }

    private void handleSetReturn(CommandSender sender, String[] args) {
        if (args.length < 3) {
            plugin.configManager().send(sender, "return-region-usage", Map.of());
            return;
        }
        String option = args[2].toLowerCase(Locale.ROOT);
        PortalService portalService = plugin.getPortalService();
        switch (option) {
            case "pos1" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                Location loc = player.getLocation();
                String worldName = loc.getWorld().getName();
                if (!portalService.setReturnCorner(1, worldName, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ())) {
                    plugin.configManager().send(sender, "return-region-save-failed", Map.of());
                    return;
                }
                plugin.configManager().send(player, "return-region-pos1-saved", locationPlaceholders(loc));
                PortalService.Corner other = portalService.returnCorner(2);
                if (other != null && !other.worldName().equals(worldName)) {
                    portalService.clearReturnCorner(2);
                    plugin.configManager().send(player, "return-region-other-corner-cleared", Map.of());
                }
            }
            case "pos2" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                PortalService.Corner first = portalService.returnCorner(1);
                if (first == null) {
                    plugin.configManager().send(player, "return-region-need-pos1", Map.of());
                    return;
                }
                Location loc = player.getLocation();
                String worldName = loc.getWorld().getName();
                if (!first.worldName().equals(worldName)) {
                    plugin.configManager().send(player, "return-region-world-mismatch", Map.of("world", first.worldName()));
                    return;
                }
                if (!portalService.setReturnCorner(2, worldName, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ())) {
                    plugin.configManager().send(player, "return-region-save-failed", Map.of());
                    return;
                }
                plugin.configManager().send(player, "return-region-pos2-saved", locationPlaceholders(loc));
            }
            case "clear" -> {
                boolean had = portalService.clearReturnRegion();
                plugin.configManager().send(sender, had ? "return-region-cleared" : "return-region-empty", Map.of());
            }
            case "status" -> sendReturnStatus(sender);
            default -> plugin.configManager().send(sender, "return-region-usage", Map.of());
        }
    }

    private void sendReturnStatus(CommandSender sender) {
        PortalService portalService = plugin.getPortalService();
        PortalService.Corner c1 = portalService.returnCorner(1);
        PortalService.Corner c2 = portalService.returnCorner(2);
        if (c1 == null && c2 == null) {
            plugin.configManager().send(sender, "return-region-empty", Map.of());
            return;
        }
        plugin.configManager().send(sender, "return-region-status-pos1", Map.of("pos1", formatCorner(c1)));
        plugin.configManager().send(sender, "return-region-status-pos2", Map.of("pos2", formatCorner(c2)));
        PortalService.ReturnRegion region = portalService.getReturnRegion();
        if (region == null) {
            plugin.configManager().send(sender, "return-region-status-incomplete", Map.of());
            return;
        }
        String corners = "(" + region.minX() + ", " + region.minY() + ", " + region.minZ() + ") ~ ("
                + region.maxX() + ", " + region.maxY() + ", " + region.maxZ() + ")";
        plugin.configManager().send(sender, "return-region-status-complete", Map.of(
                "world", region.worldName(),
                "corners", corners,
                "size", String.valueOf(region.volume())
        ));
    }

    private void handlePortalList(CommandSender sender) {
        TownPortalService townPortals = plugin.getPortalService().getTownPortalService();
        List<TownPortalService.Pair> pairs = new ArrayList<>(townPortals.activePairs());
        if (pairs.isEmpty()) {
            plugin.configManager().send(sender, "townportal-list-empty", Map.of());
            return;
        }
        plugin.configManager().send(sender, "townportal-list-header", Map.of("count", String.valueOf(pairs.size())));
        for (TownPortalService.Pair pair : pairs) {
            long seconds = (pair.remainingMillis() + 999L) / 1000L;
            plugin.configManager().send(sender, "townportal-list-entry", Map.of(
                    "owner", pair.ownerName(),
                    "field", formatBlockLocation(pair.fieldAnchor()),
                    "town", formatBlockLocation(pair.townAnchor()),
                    "seconds", String.valueOf(seconds)
            ));
        }
    }

    private void handlePortalCloseAll(CommandSender sender) {
        int closed = plugin.getPortalService().getTownPortalService().closeAll("closeall");
        plugin.configManager().send(sender, "townportal-closeall", Map.of("count", String.valueOf(closed)));
    }

    // ------------------------------------------------------------------
    // give
    // ------------------------------------------------------------------

    private void handleGive(CommandSender sender, String[] args) {
        if (args.length < 3) {
            plugin.configManager().send(sender, "give-usage", Map.of());
            return;
        }
        String kind = args[1].toLowerCase(Locale.ROOT);
        switch (kind) {
            case "scroll" -> {
                String amountArg = args.length >= 4 ? args[3] : "1";
                giveScroll(sender, args[2], amountArg);
            }
            case "townportal", "town_portal" -> {
                boolean force = false;
                for (int i = 3; i < args.length; i++) {
                    if ("--force".equalsIgnoreCase(args[i])) {
                        force = true;
                    }
                }
                giveTownPortal(sender, args[2], force);
            }
            default -> plugin.configManager().send(sender, "give-usage", Map.of());
        }
    }

    private void giveScroll(CommandSender sender, String targetName, String amountArg) {
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            plugin.configManager().send(sender, "player-not-found", Map.of("player", targetName));
            return;
        }
        int amount;
        try {
            amount = Integer.parseInt(amountArg);
        } catch (NumberFormatException ex) {
            amount = -1;
        }
        if (amount < 1 || amount > 64) {
            plugin.configManager().send(sender, "portal-give-invalid", Map.of("max", "64"));
            return;
        }
        List<ItemStack> stacks = plugin.getPortalItemFactory().createScrolls(amount);
        for (ItemStack stack : stacks) {
            Map<Integer, ItemStack> leftover = target.getInventory().addItem(stack);
            for (ItemStack remaining : leftover.values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), remaining);
            }
        }
        plugin.configManager().send(sender, "portal-give-success", Map.of(
                "player", target.getName(),
                "amount", String.valueOf(amount)
        ));
        if (!(sender instanceof Player player && player.getUniqueId().equals(target.getUniqueId()))) {
            plugin.configManager().send(target, "portal-give-received", Map.of("amount", String.valueOf(amount)));
        }
    }

    private void giveTownPortal(CommandSender sender, String targetName, boolean force) {
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            plugin.configManager().send(sender, "player-not-found", Map.of("player", targetName));
            return;
        }
        var itemFactory = plugin.getPortalItemFactory();
        boolean owned = itemFactory.hasTownPortal(target)
                || plugin.getAttendanceService().countPendingItems(target.getUniqueId(), itemFactory::isTownPortal) > 0;
        if (owned && !force) {
            plugin.configManager().send(sender, "townportal-limit-target", Map.of("player", target.getName()));
            return;
        }
        ItemStack portal = itemFactory.createTownPortal();
        plugin.getAttendanceService().grantItemsSafely(target, List.of(portal), "command-give-townportal");
        plugin.configManager().send(sender, "townportal-give-success", Map.of("player", target.getName()));
        if (owned) {
            plugin.getLogger().warning(sender.getName() + "님이 --force로 " + target.getName() + "에게 마을 포탈을 강제 지급했습니다. (1인 1개 한도 초과)");
            plugin.configManager().send(sender, "townportal-give-forced", Map.of());
        }
        if (!(sender instanceof Player player && player.getUniqueId().equals(target.getUniqueId()))) {
            plugin.configManager().send(target, "townportal-give-received", Map.of());
        }
    }

    // ------------------------------------------------------------------
    // reset (1.3.0 — 관리자 플레이어 초기화: 출석·코인만, 인벤토리는 건드리지 않음)
    // ------------------------------------------------------------------

    private void handleReset(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.configManager().send(sender, "reset-usage", Map.of());
            return;
        }
        UUID targetId = resolveTargetUuid(args[1]);
        if (targetId == null) {
            plugin.configManager().send(sender, "player-not-found", Map.of("player", args[1]));
            return;
        }
        String mode = args.length >= 3 ? args[2].toLowerCase(Locale.ROOT) : "all";
        boolean ok;
        switch (mode) {
            case "attendance", "출석" -> ok = plugin.getAttendanceService().resetAttendance(targetId);
            case "coins", "coin", "코인" -> ok = plugin.getAttendanceService().resetCoins(targetId);
            case "all", "전체" -> ok = plugin.getAttendanceService().resetAll(targetId);
            default -> {
                plugin.configManager().send(sender, "reset-usage", Map.of());
                return;
            }
        }
        plugin.configManager().send(sender, ok ? "reset-success" : "reset-failed", Map.of(
                "player", displayName(args[1]),
                "type", mode));
    }

    /** 온라인 플레이어 → 오프라인 캐시 플레이어 순서로 UUID를 찾습니다. */
    private static UUID resolveTargetUuid(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online.getUniqueId();
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        return cached == null ? null : cached.getUniqueId();
    }

    private static String displayName(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online.getName();
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        return cached != null && cached.getName() != null ? cached.getName() : name;
    }

    // ------------------------------------------------------------------
    // town (1.4.0 — 마을 등록: 보고 있는 독서대만 마을 게시판으로 활성화)
    // ------------------------------------------------------------------

    private void handleTown(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.configManager().send(sender, "town-usage", Map.of());
            return;
        }
        TownService towns = plugin.getTownService();
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "register" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                int radius = 0;
                if (args.length >= 3) {
                    try {
                        radius = Integer.parseInt(args[2]);
                    } catch (NumberFormatException ex) {
                        plugin.configManager().send(sender, "town-invalid-radius", Map.of("max", String.valueOf(towns.maxRadius())));
                        return;
                    }
                }
                Block target = player.getTargetBlockExact(6);
                boolean hadTown = towns.isRegistered();
                TownService.RegisterResult result = towns.register(target, player.getName(), radius);
                switch (result) {
                    case SUCCESS -> {
                        TownService.Town town = towns.getTown();
                        Map<String, String> placeholders = new LinkedHashMap<>();
                        placeholders.put("world", town.world());
                        placeholders.put("x", String.valueOf(town.boardX()));
                        placeholders.put("y", String.valueOf(town.boardY()));
                        placeholders.put("z", String.valueOf(town.boardZ()));
                        placeholders.put("radius", String.valueOf(town.radius()));
                        plugin.configManager().send(player, "town-register-success", placeholders);
                        if (hadTown) {
                            plugin.configManager().send(player, "town-register-replaced", Map.of());
                        }
                    }
                    case NOT_LECTERN -> plugin.configManager().send(player, "town-not-lectern", Map.of());
                    case INVALID_RADIUS -> plugin.configManager().send(player, "town-invalid-radius",
                            Map.of("max", String.valueOf(towns.maxRadius())));
                    default -> plugin.configManager().send(player, "town-register-failed", Map.of());
                }
            }
            case "unregister" -> {
                if (!towns.isRegistered()) {
                    plugin.configManager().send(sender, "town-unregister-empty", Map.of());
                    return;
                }
                boolean ok = towns.unregister();
                plugin.configManager().send(sender, ok ? "town-unregister-success" : "town-register-failed", Map.of());
            }
            case "info" -> {
                if (!towns.isRegistered()) {
                    plugin.configManager().send(sender, "town-info-none", Map.of());
                    return;
                }
                TownService.Town town = towns.getTown();
                plugin.configManager().send(sender, "town-info-registered", Map.of(
                        "board", town.world() + " " + town.boardX() + ", " + town.boardY() + ", " + town.boardZ(),
                        "radius", String.valueOf(town.radius()),
                        "by", town.registeredBy() == null ? "?" : town.registeredBy()
                ));
            }
            default -> plugin.configManager().send(sender, "town-usage", Map.of());
        }
    }

    // ------------------------------------------------------------------
    // tower (1.5.0 — 무한의 탑 게시판: 보고 있는 독서대만 탑 게시판으로 활성화, OP 전용)
    // ------------------------------------------------------------------

    private void handleTower(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.configManager().send(sender, "tower-usage", Map.of());
            return;
        }
        TowerService towers = plugin.getTowerService();
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "register" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (!player.hasPermission("roycore.admin")) {
                    plugin.configManager().send(player, "no-permission", Map.of());
                    return;
                }
                Block target = player.getTargetBlockExact(6);
                boolean hadBoard = towers.isRegistered();
                TowerService.RegisterResult result = towers.register(target, player.getName());
                switch (result) {
                    case SUCCESS -> {
                        TowerService.Board board = towers.getBoard();
                        Map<String, String> placeholders = new LinkedHashMap<>();
                        placeholders.put("world", board.world());
                        placeholders.put("x", String.valueOf(board.boardX()));
                        placeholders.put("y", String.valueOf(board.boardY()));
                        placeholders.put("z", String.valueOf(board.boardZ()));
                        plugin.configManager().send(player, "tower-register-success", placeholders);
                        if (hadBoard) {
                            plugin.configManager().send(player, "tower-register-replaced", Map.of());
                        }
                    }
                    case NOT_LECTERN -> plugin.configManager().send(player, "tower-not-lectern", Map.of());
                    default -> plugin.configManager().send(player, "tower-register-failed", Map.of());
                }
            }
            case "unregister" -> {
                if (!towers.isRegistered()) {
                    plugin.configManager().send(sender, "tower-unregister-empty", Map.of());
                    return;
                }
                boolean ok = towers.unregister();
                plugin.configManager().send(sender, ok ? "tower-unregister-success" : "tower-register-failed", Map.of());
            }
            case "info" -> {
                if (!towers.isRegistered()) {
                    plugin.configManager().send(sender, "tower-info-none", Map.of());
                    return;
                }
                TowerService.Board board = towers.getBoard();
                plugin.configManager().send(sender, "tower-info-registered", Map.of(
                        "board", board.world() + " " + board.boardX() + ", " + board.boardY() + ", " + board.boardZ(),
                        "by", board.registeredBy() == null ? "?" : board.registeredBy()
                ));
            }
            default -> plugin.configManager().send(sender, "tower-usage", Map.of());
        }
    }

    // ------------------------------------------------------------------
    // shop (1.5.1/1.7.2 — 출석 상점 장식 NPC(상호작용 OFF) + 오픈 블록, OP 전용)
    // ------------------------------------------------------------------

    private void handleShop(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.configManager().send(sender, "shop-usage", Map.of());
            return;
        }
        ShopNpcService shopNpc = plugin.getShopNpcService();
        if (shopNpc == null) {
            plugin.configManager().send(sender, "shop-npc-save-failed", Map.of());
            return;
        }
        ShopBlockService shopBlocks = plugin.getShopBlockService();
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "setnpc" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (!player.hasPermission("roycore.admin")) {
                    plugin.configManager().send(player, "no-permission", Map.of());
                    return;
                }
                Location loc = shopNpc.setNpc(ShopNpcService.NpcKind.SHOP, player);
                if (loc == null) {
                    plugin.configManager().send(player, "shop-npc-save-failed", Map.of());
                    return;
                }
                plugin.configManager().send(player, "shop-npc-set", locationPlaceholders(loc));
            }
            case "setnpcname" -> {
                if (args.length < 3) {
                    plugin.configManager().send(sender, "shop-setnpcname-usage", Map.of());
                    return;
                }
                String raw = joinArgs(args, 2).trim();
                ShopNpcService.NameResult result = shopNpc.setNpcName(ShopNpcService.NpcKind.SHOP, raw);
                sendNpcNameResult(sender, "shop", result, raw);
            }
            case "removenpc" -> {
                boolean had = shopNpc.removeNpc(ShopNpcService.NpcKind.SHOP);
                plugin.configManager().send(sender, had ? "shop-npc-removed" : "shop-npc-not-set", Map.of());
            }
            case "setblock" -> {
                if (shopBlocks == null) {
                    plugin.configManager().send(sender, "shop-block-save-failed", Map.of());
                    return;
                }
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                Block target = targetBlock(player);
                if (target == null) {
                    plugin.configManager().send(player, "shop-block-no-block", Map.of());
                    return;
                }
                ShopBlockService.RegisterResult result = shopBlocks.register(target, player.getName());
                Map<String, String> placeholders = targetPlaceholders(target);
                switch (result) {
                    case SUCCESS -> plugin.configManager().send(player, "shop-block-set", placeholders);
                    case ALREADY -> plugin.configManager().send(player, "shop-block-already", placeholders);
                    default -> plugin.configManager().send(player, "shop-block-save-failed", Map.of());
                }
            }
            case "removeblock" -> {
                if (shopBlocks == null) {
                    plugin.configManager().send(sender, "shop-block-remove-failed", Map.of());
                    return;
                }
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                Block target = targetBlock(player);
                if (target == null) {
                    plugin.configManager().send(player, "shop-block-no-block", Map.of());
                    return;
                }
                ShopBlockService.UnregisterResult result = shopBlocks.unregister(target);
                switch (result) {
                    case SUCCESS -> plugin.configManager().send(player, "shop-block-removed", targetPlaceholders(target));
                    case NOT_REGISTERED -> plugin.configManager().send(player, "shop-block-not-registered", Map.of());
                    default -> plugin.configManager().send(player, "shop-block-remove-failed", Map.of());
                }
            }
            case "blockinfo" -> {
                if (shopBlocks == null) {
                    plugin.configManager().send(sender, "shop-block-info-none", Map.of());
                    return;
                }
                if (sender instanceof Player player) {
                    Block target = targetBlock(player);
                    if (target != null) {
                        plugin.configManager().send(player,
                                shopBlocks.isShopBlock(target)
                                        ? "shop-block-info-target-registered"
                                        : "shop-block-info-target-unregistered",
                                targetPlaceholders(target));
                    }
                }
                List<ShopBlockService.ShopBlock> list = sortedShopBlocks(shopBlocks);
                if (list.isEmpty()) {
                    plugin.configManager().send(sender, "shop-block-info-none", Map.of());
                    return;
                }
                plugin.configManager().send(sender, "shop-block-info-header", Map.of("count", String.valueOf(list.size())));
                for (ShopBlockService.ShopBlock sb : list) {
                    Map<String, String> placeholders = new LinkedHashMap<>();
                    placeholders.put("world", sb.world());
                    placeholders.put("x", String.valueOf(sb.x()));
                    placeholders.put("y", String.valueOf(sb.y()));
                    placeholders.put("z", String.valueOf(sb.z()));
                    placeholders.put("by", sb.registeredBy() == null ? "?" : sb.registeredBy());
                    placeholders.put("material", blockMaterialName(sb));
                    plugin.configManager().send(sender, "shop-block-info-entry", placeholders);
                }
            }
            case "info" -> {
                if (!shopNpc.hasNpc(ShopNpcService.NpcKind.SHOP)) {
                    plugin.configManager().send(sender, "shop-npc-info-none", Map.of());
                } else {
                    plugin.configManager().send(sender, "shop-npc-info-registered", Map.of(
                            "npc", formatBlockLocation(shopNpc.npcLocation(ShopNpcService.NpcKind.SHOP)),
                            "by", shopNpc.registeredBy(ShopNpcService.NpcKind.SHOP) == null
                                    ? "?" : shopNpc.registeredBy(ShopNpcService.NpcKind.SHOP)
                    ));
                    String customName = shopNpc.customName(ShopNpcService.NpcKind.SHOP);
                    if (customName != null) {
                        plugin.configManager().send(sender, "shop-npc-name-current", Map.of("name", customName));
                    }
                }
                if (shopBlocks != null) {
                    plugin.configManager().send(sender, "shop-block-count",
                            Map.of("count", String.valueOf(shopBlocks.count())));
                }
            }
            default -> plugin.configManager().send(sender, "shop-usage", Map.of());
        }
    }

    // ------------------------------------------------------------------
    // quest (1.7.2 — 마을 퀘스트 게시판 장식 NPC: /roycore quest setnpc|setnpcname|removenpc|info, OP 전용)
    //   상호작용 OFF: 그냥 서 있고 이름만 설정. 독서대 우클릭(퀘스트 보드) 기능은 그대로 유지됩니다.
    // ------------------------------------------------------------------

    private void handleQuest(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.configManager().send(sender, "quest-usage", Map.of());
            return;
        }
        ShopNpcService shopNpc = plugin.getShopNpcService();
        if (shopNpc == null) {
            plugin.configManager().send(sender, "quest-npc-save-failed", Map.of());
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "setnpc" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (!player.hasPermission("roycore.admin")) {
                    plugin.configManager().send(player, "no-permission", Map.of());
                    return;
                }
                Location loc = shopNpc.setNpc(ShopNpcService.NpcKind.QUEST, player);
                if (loc == null) {
                    plugin.configManager().send(player, "quest-npc-save-failed", Map.of());
                    return;
                }
                plugin.configManager().send(player, "quest-npc-set", locationPlaceholders(loc));
            }
            case "setnpcname" -> {
                if (args.length < 3) {
                    plugin.configManager().send(sender, "quest-setnpcname-usage", Map.of());
                    return;
                }
                String raw = joinArgs(args, 2).trim();
                ShopNpcService.NameResult result = shopNpc.setNpcName(ShopNpcService.NpcKind.QUEST, raw);
                sendNpcNameResult(sender, "quest", result, raw);
            }
            case "removenpc" -> {
                boolean had = shopNpc.removeNpc(ShopNpcService.NpcKind.QUEST);
                plugin.configManager().send(sender, had ? "quest-npc-removed" : "quest-npc-not-set", Map.of());
            }
            case "info", "npcinfo" -> {
                if (!shopNpc.hasNpc(ShopNpcService.NpcKind.QUEST)) {
                    plugin.configManager().send(sender, "quest-npc-info-none", Map.of());
                    return;
                }
                plugin.configManager().send(sender, "quest-npc-info-registered", Map.of(
                        "npc", formatBlockLocation(shopNpc.npcLocation(ShopNpcService.NpcKind.QUEST)),
                        "by", shopNpc.registeredBy(ShopNpcService.NpcKind.QUEST) == null
                                ? "?" : shopNpc.registeredBy(ShopNpcService.NpcKind.QUEST)
                ));
                String customName = shopNpc.customName(ShopNpcService.NpcKind.QUEST);
                if (customName != null) {
                    plugin.configManager().send(sender, "quest-npc-name-current", Map.of("name", customName));
                }
            }
            default -> plugin.configManager().send(sender, "quest-usage", Map.of());
        }
    }

    /** setnpcname 결과 메시지 전송. prefix = "shop" 또는 "quest". */
    private void sendNpcNameResult(CommandSender sender, String prefix, ShopNpcService.NameResult result, String raw) {
        switch (result) {
            case SUCCESS -> plugin.configManager().send(sender, prefix + "-npc-name-set", Map.of("name", raw));
            case NOT_SET -> plugin.configManager().send(sender, prefix + "-npc-name-not-set", Map.of());
            case INVALID -> plugin.configManager().send(sender, prefix + "-npc-name-invalid",
                    Map.of("max", String.valueOf(ShopNpcService.MAX_NAME_LENGTH)));
            default -> plugin.configManager().send(sender, prefix + "-npc-name-save-failed", Map.of());
        }
    }

    /** args[from..] 를 공백으로 이어 붙입니다 (이름에 공백 포함 가능). */
    private static String joinArgs(String[] args, int from) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < args.length; i++) {
            if (i > from) {
                sb.append(' ');
            }
            sb.append(args[i]);
        }
        return sb.toString();
    }

    /** 플레이어가 바라보는 블록(6칸 이내 · 공기 제외). 없으면 null. */
    private static Block targetBlock(Player player) {
        Block target = player.getTargetBlockExact(ShopBlockService.TARGET_RANGE);
        if (target == null || target.getWorld() == null || target.getType().isAir()) {
            return null;
        }
        return target;
    }

    private static Map<String, String> targetPlaceholders(Block block) {
        Material material = block.getType();
        Map<String, String> map = new LinkedHashMap<>();
        map.put("world", block.getWorld().getName());
        map.put("x", String.valueOf(block.getX()));
        map.put("y", String.valueOf(block.getY()));
        map.put("z", String.valueOf(block.getZ()));
        map.put("material", material.name());
        map.put("block", block.getWorld().getName() + " " + block.getX() + ", " + block.getY() + ", " + block.getZ()
                + " (" + material.name() + ")");
        return map;
    }

    private static List<ShopBlockService.ShopBlock> sortedShopBlocks(ShopBlockService shopBlocks) {
        List<ShopBlockService.ShopBlock> list = new ArrayList<>(shopBlocks.blocks());
        list.sort(Comparator.comparing(ShopBlockService.ShopBlock::world)
                .thenComparingInt(ShopBlockService.ShopBlock::x)
                .thenComparingInt(ShopBlockService.ShopBlock::y)
                .thenComparingInt(ShopBlockService.ShopBlock::z));
        return list;
    }

    private static String blockMaterialName(ShopBlockService.ShopBlock sb) {
        World world = Bukkit.getWorld(sb.world());
        if (world == null || !world.isChunkLoaded(sb.x() >> 4, sb.z() >> 4)) {
            return "?";
        }
        return world.getBlockAt(sb.x(), sb.y(), sb.z()).getType().name();
    }

    private static List<VaultService.VaultBlock> sortedVaults(VaultService vaults) {
        List<VaultService.VaultBlock> list = new ArrayList<>(vaults.vaults());
        list.sort(Comparator.comparing(VaultService.VaultBlock::world)
                .thenComparingInt(VaultService.VaultBlock::x)
                .thenComparingInt(VaultService.VaultBlock::y)
                .thenComparingInt(VaultService.VaultBlock::z));
        return list;
    }

    /** 1부터 시작하는 번호를 정렬된 목록 인덱스로 바꿉니다. 잘못된 값이면 null. */
    private static Integer parseIndex(String raw, int count) {
        try {
            int value = Integer.parseInt(raw.trim());
            if (value >= 1 && value <= count) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // 숫자가 아니면 null
        }
        return null;
    }

    // ------------------------------------------------------------------
    // vault (1.6.0 — 공용 개인 금고: /roycore vault register|unregister|info|cleardisplays, OP 전용)
    // ------------------------------------------------------------------

    private void handleVault(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.configManager().send(sender, "vault-usage", Map.of());
            return;
        }
        VaultService vaults = plugin.getVaultService();
        if (vaults == null) {
            plugin.configManager().send(sender, "vault-register-failed", Map.of());
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "register" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (!player.hasPermission("roycore.admin")) {
                    plugin.configManager().send(player, "no-permission", Map.of());
                    return;
                }
                Block target = player.getTargetBlockExact(VaultService.TARGET_RANGE);
                if (target == null || target.getWorld() == null) {
                    plugin.configManager().send(player, "vault-register-no-block", Map.of());
                    return;
                }
                VaultService.RegisterResult result = vaults.register(target, player.getName());
                if (result == VaultService.RegisterResult.SUCCESS) {
                    plugin.configManager().send(player, "vault-register-success", locationPlaceholders(target.getLocation()));
                } else if (result == VaultService.RegisterResult.ALREADY) {
                    plugin.configManager().send(player, "vault-register-already", locationPlaceholders(target.getLocation()));
                } else {
                    plugin.configManager().send(player, "vault-register-failed", Map.of());
                }
            }
            case "unregister" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (!player.hasPermission("roycore.admin")) {
                    plugin.configManager().send(player, "no-permission", Map.of());
                    return;
                }
                Block target = player.getTargetBlockExact(VaultService.TARGET_RANGE);
                if (target == null || target.getWorld() == null) {
                    plugin.configManager().send(player, "vault-register-no-block", Map.of());
                    return;
                }
                VaultService.UnregisterResult result = vaults.unregister(target);
                switch (result) {
                    case SUCCESS -> plugin.configManager().send(player, "vault-unregister-success",
                            locationPlaceholders(target.getLocation()));
                    case NOT_REGISTERED -> plugin.configManager().send(player, "vault-unregister-not-registered", Map.of());
                    default -> plugin.configManager().send(player, "vault-unregister-failed", Map.of());
                }
            }
            case "move" -> {
                // 1.7.2: 등록된 개인 금고를 바라보는 새 REINFORCED_DEEPSLATE 블록으로 이동 (보관 데이터 보존)
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (!player.hasPermission("roycore.admin")) {
                    plugin.configManager().send(player, "no-permission", Map.of());
                    return;
                }
                List<VaultService.VaultBlock> sorted = sortedVaults(vaults);
                if (sorted.isEmpty()) {
                    plugin.configManager().send(player, "vault-move-none", Map.of());
                    return;
                }
                VaultService.VaultBlock source;
                if (args.length >= 3) {
                    Integer index = parseIndex(args[2], sorted.size());
                    if (index == null) {
                        plugin.configManager().send(player, "vault-move-invalid-index",
                                Map.of("count", String.valueOf(sorted.size())));
                        return;
                    }
                    source = sorted.get(index - 1);
                } else if (sorted.size() == 1) {
                    source = sorted.get(0);
                } else {
                    plugin.configManager().send(player, "vault-move-need-index",
                            Map.of("count", String.valueOf(sorted.size())));
                    return;
                }
                Block target = player.getTargetBlockExact(VaultService.TARGET_RANGE);
                if (target == null || target.getWorld() == null || target.getType().isAir()) {
                    plugin.configManager().send(player, "vault-move-no-block", Map.of());
                    return;
                }
                VaultService.MoveOutcome outcome = vaults.moveVault(source, target);
                Map<String, String> placeholders = new LinkedHashMap<>();
                placeholders.put("from", source.coords());
                placeholders.put("to", target.getWorld().getName() + " " + target.getX() + ", " + target.getY() + ", " + target.getZ());
                placeholders.put("world", target.getWorld().getName());
                placeholders.put("x", String.valueOf(target.getX()));
                placeholders.put("y", String.valueOf(target.getY()));
                placeholders.put("z", String.valueOf(target.getZ()));
                switch (outcome.result()) {
                    case SUCCESS -> plugin.configManager().send(player, "vault-move-success", placeholders);
                    case DEST_NOT_VAULT_MATERIAL -> plugin.configManager().send(player, "vault-move-not-material", Map.of());
                    case ALREADY_VAULT -> plugin.configManager().send(player, "vault-move-already-vault", placeholders);
                    case SAME_BLOCK -> plugin.configManager().send(player, "vault-move-same-block", Map.of());
                    case SOURCE_NOT_FOUND -> plugin.configManager().send(player, "vault-move-source-not-found", Map.of());
                    default -> plugin.configManager().send(player, "vault-move-failed", Map.of());
                }
            }
            case "info" -> {
                List<VaultService.VaultBlock> list = sortedVaults(vaults);
                if (list.isEmpty()) {
                    plugin.configManager().send(sender, "vault-info-none", Map.of());
                    return;
                }
                plugin.configManager().send(sender, "vault-info-header", Map.of("count", String.valueOf(list.size())));
                int index = 1;
                for (VaultService.VaultBlock vb : list) {
                    plugin.configManager().send(sender, "vault-info-entry", Map.of(
                            "index", String.valueOf(index++),
                            "world", vb.world(),
                            "x", String.valueOf(vb.x()),
                            "y", String.valueOf(vb.y()),
                            "z", String.valueOf(vb.z()),
                            "by", vb.registeredBy() == null ? "?" : vb.registeredBy()));
                }
            }
            case "cleardisplays" -> {
                VaultService.ClearResult result = vaults.clearDisplays();
                plugin.configManager().send(sender, result.removed() > 0 ? "vault-cleardisplays-result" : "vault-cleardisplays-none", Map.of(
                        "ghost", String.valueOf(result.ghost()),
                        "duplicate", String.valueOf(result.duplicate()),
                        "kept", String.valueOf(result.kept()),
                        "removed", String.valueOf(result.removed())));
            }
            default -> plugin.configManager().send(sender, "vault-usage", Map.of());
        }
    }

    // ------------------------------------------------------------------
    // reload / info / help
    // ------------------------------------------------------------------

    private void handleReload(CommandSender sender) {
        try {
            plugin.reloadAll();
            plugin.configManager().send(sender, "reload-success", Map.of());
        } catch (RuntimeException ex) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "설정 리로드 실패", ex);
            plugin.configManager().send(sender, "reload-failed", Map.of());
        }
    }

    private void handleInfo(CommandSender sender) {
        PortalService portalService = plugin.getPortalService();
        Location dest = portalService.getDestination();
        String destinationText = dest == null || dest.getWorld() == null ? "미설정" : formatBlockLocation(dest);
        Location townSpot = portalService.getTownSpot();
        String townSpotText = townSpot == null || townSpot.getWorld() == null
                ? "미설정 (setdest 위치 사용)"
                : formatBlockLocation(townSpot);

        PortalService.ReturnRegion region = portalService.getReturnRegion();
        String regionText;
        if (region != null) {
            regionText = region.worldName() + " (" + region.minX() + ", " + region.minY() + ", " + region.minZ() + ")~("
                    + region.maxX() + ", " + region.maxY() + ", " + region.maxZ() + ")";
        } else if (portalService.returnCorner(1) != null || portalService.returnCorner(2) != null) {
            regionText = "모서리 한쪽만 지정됨 (미완성)";
        } else {
            regionText = "미설정";
        }

        var db = plugin.getDatabaseManager();
        String databaseText = db.getDatabaseFile().getFileName()
                + (db.isUsingMemoryFallback() ? " (메모리 임시 모드)" : " (SQLite)");
        plugin.configManager().send(sender, "info-header", Map.of("version", plugin.getPluginMeta().getVersion()));
        plugin.configManager().send(sender, "info-destination", Map.of("destination", destinationText));
        plugin.configManager().send(sender, "info-townspot", Map.of("townspot", townSpotText));
        plugin.configManager().send(sender, "info-portals", Map.of(
                "portals", String.valueOf(portalService.getTownPortalService().activeCount())
        ));
        plugin.configManager().send(sender, "info-return-region", Map.of("region", regionText));
        plugin.configManager().send(sender, "info-town", Map.of("town", townInfoText()));
        plugin.configManager().send(sender, "info-tower-board", Map.of("tower", towerBoardInfoText()));
        plugin.configManager().send(sender, "info-shop-npc", Map.of("shopnpc", shopNpcInfoText()));
        plugin.configManager().send(sender, "info-vault", Map.of("vault", vaultInfoText()));
        plugin.configManager().send(sender, "info-zones", Map.of("zones", zoneInfoText()));
        plugin.configManager().send(sender, "info-database", Map.of("database", databaseText));
    }

    private String zoneInfoText() {
        ZoneService zones = plugin.getZoneService();
        if (zones == null || zones.zoneCount() == 0) {
            return "없음";
        }
        return zones.zoneCount() + "곳";
    }

    private String townInfoText() {
        TownService towns = plugin.getTownService();
        if (towns == null || !towns.isRegistered()) {
            return "미등록";
        }
        TownService.Town town = towns.getTown();
        return town.world() + " " + town.boardX() + ", " + town.boardY() + ", " + town.boardZ()
                + " (반경 " + town.radius() + "블록 · 등록자 " + (town.registeredBy() == null ? "?" : town.registeredBy()) + ")";
    }

    private String towerBoardInfoText() {
        TowerService towers = plugin.getTowerService();
        if (towers == null || !towers.isRegistered()) {
            return "미등록";
        }
        TowerService.Board board = towers.getBoard();
        return board.world() + " " + board.boardX() + ", " + board.boardY() + ", " + board.boardZ()
                + " (등록자 " + (board.registeredBy() == null ? "?" : board.registeredBy()) + ")";
    }

    private String shopNpcInfoText() {
        ShopNpcService shopNpc = plugin.getShopNpcService();
        if (shopNpc == null || !shopNpc.hasNpc()) {
            return "미등록";
        }
        return formatBlockLocation(shopNpc.npcLocation())
                + " (등록자 " + (shopNpc.registeredBy() == null ? "?" : shopNpc.registeredBy()) + ")";
    }

    private String vaultInfoText() {
        VaultService vaults = plugin.getVaultService();
        if (vaults == null || vaults.count() == 0) {
            return "미등록";
        }
        return vaults.count() + "곳";
    }

    // ------------------------------------------------------------------
    // grave (1.8.2 자체 묘비 — roycore.grave.use · 관리자 서브커맨드만 roycore.grave.admin)
    // ------------------------------------------------------------------

    private boolean requireGraveUse(Player player) {
        if (!player.hasPermission("roycore.grave.use")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return false;
        }
        return true;
    }

    private void openGraveList(Player player, GraveService graves) {
        if (!graves.isEnabled()) {
            plugin.configManager().send(player, "grave-disabled", Map.of());
            return;
        }
        graves.gui().open(player, GraveListGui.Mode.INFO);
    }

    private static long parseGraveId(String raw) {
        try {
            return Long.parseLong(raw.trim());
        } catch (RuntimeException ex) {
            return -1L;
        }
    }

    private void handleGrave(CommandSender sender, String[] args) {
        GraveService graves = plugin.getGraveService();
        if (graves == null) {
            plugin.configManager().send(sender, "grave-db-error", Map.of());
            return;
        }
        if (args.length < 2) {
            if (!(sender instanceof Player player)) {
                plugin.configManager().send(sender, "grave-usage", Map.of());
                return;
            }
            if (!requireGraveUse(player)) {
                return;
            }
            openGraveList(player, graves);
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "help" -> plugin.configManager().send(sender, "roycore-help-17", Map.of());
            case "list" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (requireGraveUse(player)) {
                    openGraveList(player, graves);
                }
            }
            case "claim" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (requireGraveUse(player)) {
                    handleGraveClaim(player, graves, args.length >= 3 ? args[2] : null);
                }
            }
            case "track" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (requireGraveUse(player)) {
                    handleGraveTrack(player, graves, args.length >= 3 ? args[2] : "latest");
                }
            }
            case "info" -> {
                if (!(sender instanceof Player player)) {
                    plugin.configManager().send(sender, "no-player", Map.of());
                    return;
                }
                if (!requireGraveUse(player)) {
                    return;
                }
                List<GraveRecord> open = openGravesOf(player.getUniqueId(), graves);
                String remaining = open.isEmpty() ? "-"
                        : GraveConfig.formatRemaining(open.get(open.size() - 1).remainingMillis(System.currentTimeMillis()));
                plugin.configManager().send(player, "grave-info", Map.of(
                        "max", String.valueOf(graves.cfg().maxPerPlayer()),
                        "hours", String.valueOf(graves.cfg().expireHours()),
                        "protect", String.valueOf(graves.cfg().ownerOnlyHours()),
                        "after", graves.cfg().afterHours(),
                        "open", String.valueOf(open.size()),
                        "remaining", remaining));
            }
            case "status" -> {
                if (!sender.hasPermission("roycore.grave.admin")) {
                    plugin.configManager().send(sender, "no-permission", Map.of());
                    return;
                }
                sendGraveStatus(sender, graves);
            }
            case "reload" -> {
                if (!sender.hasPermission("roycore.grave.admin")) {
                    plugin.configManager().send(sender, "no-permission", Map.of());
                    return;
                }
                graves.reloadSettings();
                plugin.configManager().send(sender, "grave-reload-done", Map.of());
            }
            case "admin" -> {
                if (!sender.hasPermission("roycore.grave.admin")) {
                    plugin.configManager().send(sender, "no-permission", Map.of());
                    return;
                }
                handleGraveAdmin(sender, graves, args);
            }
            default -> plugin.configManager().send(sender, "grave-usage", Map.of());
        }
    }

    private List<GraveRecord> openGravesOf(java.util.UUID owner, GraveService graves) {
        try {
            return graves.repository().listOpenMetaByOwner(owner);
        } catch (java.sql.SQLException ex) {
            return List.of();
        }
    }

    private void handleGraveClaim(Player player, GraveService graves, String idArg) {
        if (!graves.isEnabled()) {
            plugin.configManager().send(player, "grave-disabled", Map.of());
            return;
        }
        GraveRecord target = null;
        if (idArg != null) {
            long id = parseGraveId(idArg);
            GraveRecord g = graves.openMeta(id);
            if (g != null && g.ownerUuid().equals(player.getUniqueId()) && graves.withinClaimRadius(player, g)) {
                target = g;
            }
        } else {
            double best = Double.MAX_VALUE;
            Location loc = player.getLocation();
            for (GraveRecord g : openGravesOf(player.getUniqueId(), graves)) {
                if (!graves.withinClaimRadius(player, g)) {
                    continue;
                }
                double d = Math.pow(g.x() + 0.5 - loc.getX(), 2) + Math.pow(g.y() + 0.5 - loc.getY(), 2)
                        + Math.pow(g.z() + 0.5 - loc.getZ(), 2);
                if (d < best) {
                    best = d;
                    target = g;
                }
            }
        }
        if (target == null) {
            plugin.configManager().send(player, "grave-claim-near-none", Map.of(
                    "radius", String.valueOf(graves.cfg().claimRadius())));
            return;
        }
        graves.claimGrave(player, target.id(), "command");
    }

    private void handleGraveTrack(Player player, GraveService graves, String arg) {
        if (!graves.isEnabled()) {
            plugin.configManager().send(player, "grave-disabled", Map.of());
            return;
        }
        String lower = arg.toLowerCase(Locale.ROOT);
        if (lower.equals("off") || lower.equals("해제")) {
            if (graves.tracker().untrack(player.getUniqueId())) {
                plugin.configManager().send(player, "grave-track-off", Map.of());
            } else {
                plugin.configManager().send(player, "grave-track-none", Map.of());
            }
            return;
        }
        if (lower.equals("latest") || lower.equals("최신")) {
            List<GraveRecord> open = openGravesOf(player.getUniqueId(), graves);
            if (open.isEmpty()) {
                plugin.configManager().send(player, "grave-track-none", Map.of());
                return;
            }
            graves.tracker().track(player, open.get(0).id(), true);
            return;
        }
        long id = parseGraveId(lower);
        if (id <= 0) {
            plugin.configManager().send(player, "grave-usage", Map.of());
            return;
        }
        graves.tracker().track(player, id, true);
    }

    private void sendGraveStatus(CommandSender sender, GraveService graves) {
        var cfg = plugin.configManager();
        String self = graves.gravesXActive() ? "DISABLED (coexist)"
                : (graves.cfg().enabled() ? "ENABLED" : "DISABLED (graves.enabled false)");
        String gx = graves.gravesXActive() ? "DETECTED (self disabled)"
                : (graves.cfg().detectGravesX() ? "ABSENT" : "IGNORED");
        cfg.send(sender, "grave-status-header", Map.of("self", self, "gravesx", gx));
        cfg.send(sender, "grave-status-line", Map.of("label", "open", "value", String.valueOf(graves.totalOpen())));
        cfg.send(sender, "grave-status-line", Map.of("label", "quarantine", "value", String.valueOf(graves.quarantineCount())));
        int pendingRows = 0;
        try {
            pendingRows = graves.repository().countAllPendingRows();
        } catch (java.sql.SQLException ignored) {
            // 무시
        }
        cfg.send(sender, "grave-status-line", Map.of("label", "pending rows", "value", String.valueOf(pendingRows)
                + " / " + graves.cfg().pendingMaxRows()));
        cfg.send(sender, "grave-status-line", Map.of("label", "max-per-player", "value", String.valueOf(graves.cfg().maxPerPlayer())));
        cfg.send(sender, "grave-status-line", Map.of("label", "expire-hours", "value", String.valueOf(graves.cfg().expireHours())
                + " (" + graves.cfg().expireAction() + ")"));
        List<GraveRecord> quarantine = graves.quarantineList();
        for (GraveRecord g : quarantine) {
            cfg.send(sender, "grave-status-line", Map.of(
                    "label", "QUARANTINE #" + g.id() + " (" + g.ownerName() + ")",
                    "value", g.locationText() + " · note=" + g.note() + " · phase=" + g.claimPhase()));
        }
        if (!quarantine.isEmpty()) {
            cfg.send(sender, "grave-status-quarantine-warn", Map.of("count", String.valueOf(quarantine.size())));
        }
    }

    private void handleGraveAdmin(CommandSender sender, GraveService graves, String[] args) {
        var cfg = plugin.configManager();
        if (args.length < 3) {
            cfg.send(sender, "grave-admin-usage", Map.of());
            return;
        }
        String sub = args[2].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "recover" -> {
                if (args.length < 5) {
                    cfg.send(sender, "grave-admin-usage", Map.of());
                    return;
                }
                long id = parseGraveId(args[3]);
                String mode = args[4].toLowerCase(Locale.ROOT);
                boolean pending = mode.equals("pending");
                if (id <= 0 || (!pending && !mode.equals("discard"))) {
                    cfg.send(sender, "grave-admin-usage", Map.of());
                    return;
                }
                if (args.length < 6 || !args[5].equalsIgnoreCase("confirm")) {
                    cfg.send(sender, "grave-admin-need-confirm", Map.of(
                            "command", "/roycore grave admin recover " + id + " " + mode + " confirm"));
                    return;
                }
                int stacks = 0;
                try {
                    GraveRecord g = graves.repository().findMeta(id);
                    stacks = g == null ? 0 : g.itemCount();
                } catch (java.sql.SQLException ignored) {
                    // 무시
                }
                if (graves.adminRecover(id, pending)) {
                    cfg.send(sender, pending ? "grave-admin-recovered" : "grave-admin-discarded", Map.of(
                            "id", String.valueOf(id), "stacks", String.valueOf(stacks)));
                } else {
                    cfg.send(sender, "grave-admin-not-found", Map.of("id", String.valueOf(id)));
                }
            }
            case "purge" -> {
                if (args.length < 4) {
                    cfg.send(sender, "grave-admin-usage", Map.of());
                    return;
                }
                long id = parseGraveId(args[3]);
                if (id <= 0) {
                    cfg.send(sender, "grave-admin-usage", Map.of());
                    return;
                }
                if (args.length < 5 || !args[4].equalsIgnoreCase("confirm")) {
                    cfg.send(sender, "grave-admin-need-confirm", Map.of(
                            "command", "/roycore grave admin purge " + id + " confirm"));
                    return;
                }
                if (graves.adminPurge(id)) {
                    cfg.send(sender, "grave-admin-purged", Map.of("id", String.valueOf(id)));
                } else {
                    cfg.send(sender, "grave-admin-not-found", Map.of("id", String.valueOf(id)));
                }
            }
            case "scan" -> {
                int removed = graves.adminScan();
                cfg.send(sender, "grave-status-line", Map.of("label", "scan removed", "value", removed + "개"));
            }
            case "expire-now" -> {
                if (args.length < 4) {
                    cfg.send(sender, "grave-admin-usage", Map.of());
                    return;
                }
                long id = parseGraveId(args[3]);
                boolean ok = id > 0 && graves.adminExpireNow(id);
                cfg.send(sender, "grave-status-line", Map.of("label", "expire-now #" + id, "value", ok ? "OK" : "NOT FOUND"));
            }
            default -> cfg.send(sender, "grave-admin-usage", Map.of());
        }
    }

    private void sendHelp(CommandSender sender) {
        for (int i = 1; i <= 7; i++) {
            plugin.configManager().send(sender, "roycore-help-" + i, Map.of());
        }
        if (sender.hasPermission("roycore.cozy.use")) {
            plugin.configManager().send(sender, "roycore-help-14", Map.of());
        }
        if (sender.hasPermission("roycore.fish.use")) {
            plugin.configManager().send(sender, "roycore-help-15", Map.of());
        }
        if (sender.hasPermission("roycore.title.use") || sender.hasPermission("roycore.admin")) {
            plugin.configManager().send(sender, "roycore-help-16", Map.of());
        }
        if (sender.hasPermission("roycore.admin")) {
            plugin.configManager().send(sender, "roycore-help-8", Map.of());
            plugin.configManager().send(sender, "roycore-help-9", Map.of());
            plugin.configManager().send(sender, "roycore-help-10", Map.of());
            plugin.configManager().send(sender, "roycore-help-11", Map.of());
            plugin.configManager().send(sender, "roycore-help-12", Map.of());
            plugin.configManager().send(sender, "roycore-help-13", Map.of());
        }
    }

    private static Map<String, String> locationPlaceholders(Location location) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("world", location.getWorld() == null ? "?" : location.getWorld().getName());
        map.put("x", String.valueOf(location.getBlockX()));
        map.put("y", String.valueOf(location.getBlockY()));
        map.put("z", String.valueOf(location.getBlockZ()));
        return map;
    }

    private static String formatBlockLocation(Location location) {
        if (location == null || location.getWorld() == null) {
            return "?";
        }
        return location.getWorld().getName() + " " + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ();
    }

    private static String formatCorner(PortalService.Corner corner) {
        if (corner == null) {
            return "미설정";
        }
        return corner.worldName() + " " + corner.x() + ", " + corner.y() + ", " + corner.z();
    }

    // ------------------------------------------------------------------
    // Tab completion
    // ------------------------------------------------------------------

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>();
            if (sender.hasPermission("roycore.zone.use")) {
                options.add("zone");
            }
            if (sender.hasPermission("roycore.cozy.use")) {
                options.add("cozy");
            }
            if (sender.hasPermission("roycore.fish.use")) {
                options.add("fish");
            }
            if (sender.hasPermission("roycore.title.use") || sender.hasPermission("roycore.admin")) {
                options.add("title");
            }
            if (sender.hasPermission("roycore.grave.use") || sender.hasPermission("roycore.admin")) {
                options.add("grave");
            }
            if (sender.hasPermission("roycore.admin")) {
                options.addAll(List.of("portal", "give", "reset", "town", "tower", "shop", "quest", "vault", "setspawn", "reload", "info"));
            }
            return filter(options, args[0]);
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("zone") && sender.hasPermission("roycore.zone.use")) {
            return zoneTabComplete(sender, args);
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("cozy") && sender.hasPermission("roycore.cozy.use")) {
            return cozyTabComplete(sender, args);
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("fish") && sender.hasPermission("roycore.fish.use")) {
            return fishTabComplete(args);
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("title")
                && (sender.hasPermission("roycore.title.use") || sender.hasPermission("roycore.admin"))) {
            return titleTabComplete(sender, args);
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("grave")
                && (sender.hasPermission("roycore.grave.use") || sender.hasPermission("roycore.grave.admin"))) {
            return graveTabComplete(sender, args);
        }
        if (!sender.hasPermission("roycore.admin")) {
            return List.of();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("town") || args[0].equalsIgnoreCase("tower"))) {
            return filter(List.of("register", "unregister", "info"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("shop")) {
            return filter(List.of("setnpc", "setnpcname", "removenpc", "setblock", "removeblock", "blockinfo", "info"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("quest")) {
            return filter(List.of("setnpc", "setnpcname", "removenpc", "info", "npcinfo"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("vault")) {
            return filter(List.of("register", "unregister", "move", "info", "cleardisplays"), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("vault") && args[1].equalsIgnoreCase("move")) {
            VaultService vaults = plugin.getVaultService();
            if (vaults == null) {
                return List.of();
            }
            List<String> indices = new ArrayList<>();
            for (int i = 1; i <= vaults.count(); i++) {
                indices.add(String.valueOf(i));
            }
            return filter(indices, args[2]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("town") && args[1].equalsIgnoreCase("register")) {
            return filter(List.of("32", "48", "64"), args[2]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("reset")) {
            return filter(onlinePlayerNames(), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("reset")) {
            return filter(List.of("attendance", "coins", "all"), args[2]);
        }
        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("portal")) {
                return filter(List.of("setdest", "settownspot", "setreturn", "list", "closeall", "give"), args[1]);
            }
            if (args[0].equalsIgnoreCase("give")) {
                return filter(List.of("scroll", "townportal"), args[1]);
            }
            return List.of();
        }
        if (args[0].equalsIgnoreCase("portal")) {
            String action = args[1].toLowerCase(Locale.ROOT);
            if (action.equals("setreturn") && args.length == 3) {
                return filter(List.of("pos1", "pos2", "clear", "status"), args[2]);
            }
            if (action.equals("give") && args.length == 3) {
                return filter(onlinePlayerNames(), args[2]);
            }
            if (action.equals("give") && args.length == 4) {
                return filter(List.of("1", "5", "10", "16"), args[3]);
            }
        }
        if (args[0].equalsIgnoreCase("give")) {
            String kind = args[1].toLowerCase(Locale.ROOT);
            if (args.length == 3) {
                return filter(onlinePlayerNames(), args[2]);
            }
            if (args.length == 4) {
                if (kind.equals("scroll")) {
                    return filter(List.of("1", "5", "10", "16"), args[3]);
                }
                if (kind.equals("townportal") || kind.equals("town_portal")) {
                    return filter(List.of("--force"), args[3]);
                }
            }
        }
        return List.of();
    }

    private List<String> cozyTabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            List<String> subs = new ArrayList<>(List.of("help", "anchor", "scan"));
            if (sender.hasPermission("roycore.admin")) {
                subs.addAll(List.of("info", "set-tier"));
            }
            return filter(subs, args[1]);
        }
        if (args.length == 3) {
            String action = args[1].toLowerCase(Locale.ROOT);
            if (action.equals("info") || action.equals("set-tier") || action.equals("settier")) {
                if (!sender.hasPermission("roycore.admin")) {
                    return List.of();
                }
                return filter(onlinePlayerNames(), args[2]);
            }
        }
        if (args.length == 4 && sender.hasPermission("roycore.admin")) {
            String action = args[1].toLowerCase(Locale.ROOT);
            if (action.equals("set-tier") || action.equals("settier") || action.equals("set_tier")) {
                return filter(List.of("0", "1", "2", "3", "4", "5"), args[3]);
            }
        }
        return List.of();
    }

    private List<String> fishTabComplete(String[] args) {
        if (args.length == 2) {
            return filter(List.of("top", "help"), args[1]);
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("top")) {
            List<String> species = new ArrayList<>();
            for (FishSpecies s : FishSpecies.values()) {
                species.add(s.id());
            }
            return filter(species, args[2]);
        }
        return List.of();
    }

    private List<String> titleTabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            List<String> subs = new ArrayList<>();
            if (sender.hasPermission("roycore.admin")) {
                subs.addAll(List.of("grant", "revoke"));
            }
            subs.add("help");
            return filter(subs, args[1]);
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if (sender.hasPermission("roycore.admin") && (action.equals("grant") || action.equals("revoke"))) {
            if (args.length == 3) {
                return filter(onlinePlayerNames(), args[2]);
            }
            if (args.length == 4) {
                TitleService titles = plugin.getTitleService();
                return filter(titles == null ? List.of() : titles.titleIds(), args[3]);
            }
        }
        return List.of();
    }

    private List<String> graveTabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            List<String> subs = new ArrayList<>(List.of("list", "claim", "track", "info", "help"));
            if (sender.hasPermission("roycore.grave.admin")) {
                subs.addAll(List.of("status", "admin", "reload"));
            }
            return filter(subs, args[1]);
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("track") && args.length == 3) {
            return filter(List.of("latest", "off"), args[2]);
        }
        if (action.equals("admin") && sender.hasPermission("roycore.grave.admin")) {
            if (args.length == 3) {
                return filter(List.of("recover", "purge", "scan", "expire-now"), args[2]);
            }
            if (args.length == 5 && args[2].equalsIgnoreCase("recover")) {
                return filter(List.of("pending", "discard"), args[4]);
            }
            if ((args.length == 5 && args[2].equalsIgnoreCase("purge")) || args.length == 6) {
                return filter(List.of("confirm"), args[args.length - 1]);
            }
        }
        return List.of();
    }

    private List<String> zoneTabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            List<String> subs = new ArrayList<>(List.of("help", "wand", "pos1", "pos2", "preview", "show", "clear", "create",
                    "expand", "setentrance", "move", "delete", "ticket", "members", "visitors", "info", "guestbook", "sign"));
            if (sender.hasPermission("roycore.admin")) {
                subs.add("admin");
            }
            return filter(subs, args[1]);
        }
        if (args.length == 3) {
            String action = args[1].toLowerCase(Locale.ROOT);
            if (action.equals("ticket")) {
                return filter(onlinePlayerNames(), args[2]);
            }
            if (action.equals("delete")) {
                return filter(List.of("confirm"), args[2]);
            }
            if (action.equals("guestbook") || action.equals("방명록")) {
                return filter(List.of("1", "2", "3"), args[2]);
            }
        }
        return List.of();
    }

    private static List<String> onlinePlayerNames() {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        return names;
    }

    static List<String> filter(List<String> options, String prefix) {
        String lower = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(lower)) {
                result.add(option);
            }
        }
        return result;
    }
}
