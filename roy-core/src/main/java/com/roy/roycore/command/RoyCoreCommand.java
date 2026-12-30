package com.roy.roycore.command;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.portal.PortalService;
import com.roy.roycore.portal.TownPortalService;
import com.roy.roycore.shop.ShopNpcService;
import com.roy.roycore.tower.TowerService;
import com.roy.roycore.town.TownService;
import com.roy.roycore.vault.VaultService;
import com.roy.roycore.zone.Zone;
import com.roy.roycore.zone.ZoneService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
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
 * /roycore tower register                       보고 있는 독서대를 무한의 탑 게시판으로 등록 (1.5.0 · OP)
 * /roycore tower unregister | info              탑 게시판 등록 해제 / 상태
 * /roycore shop setnpc | removenpc | info       출석 상점 고정 NPC 등록/해제/상태 (1.5.1 · OP)
 * /roycore vault register | unregister | info | cleardisplays  공용 개인 금고 등록/해제/목록/유령 표시 정리 (1.6.0 · OP)
 * /roycore zone [create|wand|pos1|pos2|preview|move|expand|setentrance|ticket [player]|delete confirm|members|visitors|info]  개인 구역 (1.7.0 · roycore.zone.use)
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
            case "vault" -> handleVault(sender, args);
            case "reload" -> handleReload(sender);
            case "info" -> handleInfo(sender);
            default -> sendHelp(sender);
        }
        return true;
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
            default -> plugin.configManager().send(sender, "zone-usage", Map.of());
        }
    }

    private void sendZoneHelp(CommandSender sender) {
        plugin.configManager().send(sender, "zone-usage", Map.of());
        for (int i = 1; i <= 10; i++) {
            plugin.configManager().send(sender, "zone-help-" + i, Map.of());
        }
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
    // shop (1.5.1 — 출석 상점 고정 NPC: /roycore shop setnpc|removenpc|info, OP 전용)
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
                Location loc = shopNpc.setNpc(player);
                if (loc == null) {
                    plugin.configManager().send(player, "shop-npc-save-failed", Map.of());
                    return;
                }
                plugin.configManager().send(player, "shop-npc-set", locationPlaceholders(loc));
            }
            case "removenpc" -> {
                boolean had = shopNpc.removeNpc();
                plugin.configManager().send(sender, had ? "shop-npc-removed" : "shop-npc-not-set", Map.of());
            }
            case "info" -> {
                if (!shopNpc.hasNpc()) {
                    plugin.configManager().send(sender, "shop-npc-info-none", Map.of());
                    return;
                }
                plugin.configManager().send(sender, "shop-npc-info-registered", Map.of(
                        "npc", formatBlockLocation(shopNpc.npcLocation()),
                        "by", shopNpc.registeredBy() == null ? "?" : shopNpc.registeredBy()
                ));
            }
            default -> plugin.configManager().send(sender, "shop-usage", Map.of());
        }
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
            case "info" -> {
                Collection<VaultService.VaultBlock> list = vaults.vaults();
                if (list.isEmpty()) {
                    plugin.configManager().send(sender, "vault-info-none", Map.of());
                    return;
                }
                plugin.configManager().send(sender, "vault-info-header", Map.of("count", String.valueOf(list.size())));
                for (VaultService.VaultBlock vb : list) {
                    plugin.configManager().send(sender, "vault-info-entry", Map.of(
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

    private void sendHelp(CommandSender sender) {
        for (int i = 1; i <= 7; i++) {
            plugin.configManager().send(sender, "roycore-help-" + i, Map.of());
        }
        if (sender.hasPermission("roycore.admin")) {
            plugin.configManager().send(sender, "roycore-help-8", Map.of());
            plugin.configManager().send(sender, "roycore-help-9", Map.of());
            plugin.configManager().send(sender, "roycore-help-10", Map.of());
            plugin.configManager().send(sender, "roycore-help-11", Map.of());
            plugin.configManager().send(sender, "roycore-help-12", Map.of());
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
            if (sender.hasPermission("roycore.admin")) {
                options.addAll(List.of("portal", "give", "reset", "town", "tower", "shop", "vault", "setspawn", "reload", "info"));
            }
            return filter(options, args[0]);
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("zone") && sender.hasPermission("roycore.zone.use")) {
            return zoneTabComplete(sender, args);
        }
        if (!sender.hasPermission("roycore.admin")) {
            return List.of();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("town") || args[0].equalsIgnoreCase("tower"))) {
            return filter(List.of("register", "unregister", "info"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("shop")) {
            return filter(List.of("setnpc", "removenpc", "info"), args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("vault")) {
            return filter(List.of("register", "unregister", "info", "cleardisplays"), args[1]);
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

    private List<String> zoneTabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            List<String> subs = new ArrayList<>(List.of("help", "wand", "pos1", "pos2", "preview", "clear", "create",
                    "expand", "setentrance", "move", "delete", "ticket", "members", "visitors", "info"));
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
