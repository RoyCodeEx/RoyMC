package com.roy.roycore.zone;

import com.roy.roycore.RoyCorePlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * 1.7.0 개인 구역 보호 이벤트 리스너.
 *
 * <ul>
 *   <li>경계 진입: PlayerMoveEvent(블록 X·Z 변경 시에만) · PlayerTeleportEvent(엔더진주 등) · PlayerJoinEvent · VehicleMoveEvent(탑승물)</li>
 *   <li>외부인 차단: 블록 파괴·설치 · 상호작용(문/상자 화이트리스트) · 액자/갑옷 거치대/상자 카트 · 양동이 · 침대 · 비료</li>
 *   <li>간접 파괴 방어: 폭발 · 피스톤 경계 교차 · 액체 유입 · 불 착화/번짐/연소 · 호퍼 아이템 유출</li>
 * </ul>
 */
public final class ZoneListener implements Listener {
    private final RoyCorePlugin plugin;
    private final ZoneService service;

    public ZoneListener(RoyCorePlugin plugin, ZoneService service) {
        this.plugin = plugin;
        this.service = service;
    }

    // ------------------------------------------------------------------
    // 경계 진입 (이동 · 텔레포트 · 접속 · 탑승물)
    // ------------------------------------------------------------------

    /** 블록 X·Z 좌표가 실제로 바뀔 때만 검사합니다. (성능 최적화) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || to.getWorld() == null) {
            return;
        }
        World fromWorld = from == null ? null : from.getWorld();
        if (fromWorld != null && fromWorld.equals(to.getWorld())
                && from.getBlockX() == to.getBlockX() && from.getBlockZ() == to.getBlockZ()) {
            return;
        }
        Zone zone = service.zoneAt(to.getWorld(), to.getBlockX(), to.getBlockZ());
        if (zone == null) {
            return;
        }
        Player player = event.getPlayer();
        if (service.canEnter(zone, player)) {
            service.handleVisitEntry(player, zone, from); // 1.7.4: 방문권 입장 알림
            return;
        }
        event.setCancelled(true);
        service.handleBoundaryDenied(player, zone, false);
    }

    /** 엔더진주·후렴과일 등 텔레포트로 구역 안에 들어오려는 경우도 차단합니다. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (player == null || service.isTeleportGuarded(player.getUniqueId())) {
            return;
        }
        Location to = event.getTo();
        if (to == null || to.getWorld() == null) {
            return;
        }
        Zone zone = service.zoneAt(to.getWorld(), to.getBlockX(), to.getBlockZ());
        if (zone == null) {
            return;
        }
        if (service.canEnter(zone, player)) {
            service.handleVisitEntry(player, zone, event.getFrom()); // 1.7.4: 방문권 입장 알림
            return;
        }
        event.setCancelled(true);
        Location from = event.getFrom();
        boolean fromSameZone = false;
        if (from != null && from.getWorld() != null) {
            Zone fromZone = service.zoneAt(from.getWorld(), from.getBlockX(), from.getBlockZ());
            fromSameZone = fromZone != null && fromZone.id() == zone.id();
        }
        service.handleBoundaryDenied(player, zone, fromSameZone);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        service.handleJoin(player);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (event.getPlayer() != null) {
            service.handleQuit(event.getPlayer());
        }
    }

    /** 보트·말·마인카트 등 탑승물이 구역 경계로 들어오면 권한 없는 승객을 내리고 입구로 텔포합니다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleMove(VehicleMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || to.getWorld() == null) {
            return;
        }
        if (from != null && from.getWorld() != null && from.getWorld().equals(to.getWorld())
                && from.getBlockX() == to.getBlockX() && from.getBlockZ() == to.getBlockZ()) {
            return;
        }
        Vehicle vehicle = event.getVehicle();
        if (vehicle == null) {
            return;
        }
        Zone zone = service.zoneAt(to.getWorld(), to.getBlockX(), to.getBlockZ());
        if (zone == null) {
            return;
        }
        List<Entity> passengers = new ArrayList<>(vehicle.getPassengers());
        for (Entity passenger : passengers) {
            if (!(passenger instanceof Player player)) {
                continue;
            }
            if (service.canEnter(zone, player)) {
                service.handleVisitEntry(player, zone, from); // 1.7.4: 방문권 입장 알림
                continue;
            }
            try {
                vehicle.removePassenger(player);
            } catch (RuntimeException ignored) {
                // 탑승 해제 실패는 무시하고 텔포를 계속합니다.
            }
            service.handleBoundaryDenied(player, zone, true);
        }
    }

    // ------------------------------------------------------------------
    // 상호작용 (지정 막대 · 방문권 · 문/상자 화이트리스트 · 외부인 차단)
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        ItemStack item = event.getItem();
        Action action = event.getAction();
        // 1) 구역 지정 막대: 좌클릭=1번, 우클릭=2번 꼭짓점
        if (service.isZoneWand(item)) {
            if ((action == Action.LEFT_CLICK_BLOCK || action == Action.RIGHT_CLICK_BLOCK)
                    && event.getClickedBlock() != null) {
                event.setCancelled(true);
                service.selectPos(player, event.getClickedBlock(), action == Action.LEFT_CLICK_BLOCK ? 1 : 2);
            }
            return;
        }
        // 2) 방문권 사용: 주손 우클릭(공기/블록) → 1장 소모 + 1시간 문 열기
        if (event.getHand() == EquipmentSlot.HAND && service.isTicket(item)
                && (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)) {
            event.setCancelled(true);
            service.redeemTicket(player, item);
            return;
        }
        // 3) 블록 상호작용 보호
        Block block = event.getClickedBlock();
        if (block == null || block.getWorld() == null) {
            return;
        }
        if (action == Action.PHYSICAL) {
            handlePhysical(event, player, block);
            return;
        }
        if (action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Zone zone = service.zoneAt(block.getWorld(), block.getX(), block.getZ());
        if (zone == null) {
            return;
        }
        if (service.canInteract(zone, player, block)) {
            return;
        }
        event.setCancelled(true);
        service.sendThrottled(player, "zone-interact-denied", Map.of("owner", zone.ownerName()), System.currentTimeMillis());
    }

    private void handlePhysical(PlayerInteractEvent event, Player player, Block block) {
        Material type = block.getType();
        boolean risky = type == Material.FARMLAND || type == Material.TURTLE_EGG || type == Material.TRIPWIRE
                || Tag.PRESSURE_PLATES.isTagged(type);
        if (!risky) {
            return;
        }
        Zone zone = service.zoneAt(block.getWorld(), block.getX(), block.getZ());
        if (zone == null) {
            return;
        }
        if (service.isZoneAdmin(player) || zone.isOwner(player.getUniqueId())) {
            return;
        }
        // 경작지 밟아 파괴·거북 알·압력판/감지 레일 작동을 외부인에게 차단
        event.setCancelled(true);
        service.sendThrottled(player, "zone-interact-denied", Map.of("owner", zone.ownerName()), System.currentTimeMillis());
    }

    // ------------------------------------------------------------------
    // 블록 파괴 · 설치
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Zone zone = service.zoneAt(block.getWorld(), block.getX(), block.getZ());
        if (zone == null) {
            return;
        }
        Player player = event.getPlayer();
        if (service.isZoneAdmin(player) || zone.isOwner(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        service.sendThrottled(player, "zone-build-denied", Map.of("owner", zone.ownerName()), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlock();
        Zone zone = service.zoneAt(block.getWorld(), block.getX(), block.getZ());
        if (zone == null) {
            return;
        }
        Player player = event.getPlayer();
        if (service.isZoneAdmin(player) || zone.isOwner(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        service.sendThrottled(player, "zone-build-denied", Map.of("owner", zone.ownerName()), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Block target = bucketTargetBlock(event.getBlock(), event.getBlockClicked());
        if (target != null && isBucketBlocked(event.getPlayer(), target, event.getBlockFace())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        Block target = bucketTargetBlock(event.getBlock(), event.getBlockClicked());
        if (target != null && isBucketBlocked(event.getPlayer(), target, null)) {
            event.setCancelled(true);
        }
    }

    private static Block bucketTargetBlock(Block block, Block clicked) {
        return block != null ? block : clicked;
    }

    private boolean isBucketBlocked(Player player, Block block, BlockFace face) {
        if (player == null || block == null || block.getWorld() == null) {
            return false;
        }
        Zone zone = zoneAtWithFace(block, face);
        if (zone == null) {
            return false;
        }
        if (service.isZoneAdmin(player) || zone.isOwner(player.getUniqueId())) {
            return false;
        }
        service.sendThrottled(player, "zone-interact-denied", Map.of("owner", zone.ownerName()), System.currentTimeMillis());
        return true;
    }

    private Zone zoneAtWithFace(Block block, BlockFace face) {
        Zone zone = service.zoneAt(block.getWorld(), block.getX(), block.getZ());
        if (zone != null) {
            return zone;
        }
        if (face != null) {
            Block adjacent = block.getRelative(face);
            return service.zoneAt(adjacent.getWorld(), adjacent.getX(), adjacent.getZ());
        }
        return null;
    }

    // ------------------------------------------------------------------
    // 엔티티 상호작용 · 액자/갑옷 거치대 보호
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();
        if (entity == null || entity.getWorld() == null) {
            return;
        }
        Location loc = entity.getLocation();
        Zone zone = service.zoneAt(entity.getWorld(), loc.getBlockX(), loc.getBlockZ());
        if (zone == null) {
            return;
        }
        Player player = event.getPlayer();
        if (service.canInteractEntity(zone, player, entity)) {
            return;
        }
        event.setCancelled(true);
        service.sendThrottled(player, "zone-interact-denied", Map.of("owner", zone.ownerName()), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        Entity victim = event.getEntity();
        if (!(victim instanceof ItemFrame || victim instanceof Painting || victim instanceof ArmorStand)) {
            return;
        }
        Zone zone = service.zoneAt(victim.getWorld(), victim.getLocation().getBlockX(), victim.getLocation().getBlockZ());
        if (zone == null) {
            return;
        }
        Entity damager = event.getDamager();
        if (damager instanceof Player player) {
            if (service.isZoneAdmin(player) || zone.isOwner(player.getUniqueId())) {
                return;
            }
            event.setCancelled(true);
            service.sendThrottled(player, "zone-interact-denied", Map.of("owner", zone.ownerName()), System.currentTimeMillis());
            return;
        }
        event.setCancelled(true); // 화살 등 비플레이어 공격도 보호
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        Entity hanging = event.getEntity();
        Zone zone = service.zoneAt(hanging.getWorld(), hanging.getLocation().getBlockX(), hanging.getLocation().getBlockZ());
        if (zone == null) {
            return;
        }
        Entity remover = event.getRemover();
        if (remover instanceof Player player) {
            if (service.isZoneAdmin(player) || zone.isOwner(player.getUniqueId())) {
                return;
            }
            service.sendThrottled(player, "zone-interact-denied", Map.of("owner", zone.ownerName()), System.currentTimeMillis());
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent event) {
        Entity hanging = event.getEntity();
        Player player = event.getPlayer();
        Zone zone = null;
        if (hanging != null && hanging.getWorld() != null) {
            zone = service.zoneAt(hanging.getWorld(), hanging.getLocation().getBlockX(), hanging.getLocation().getBlockZ());
        }
        if (zone == null && event.getBlock() != null && event.getBlock().getWorld() != null) {
            Block block = event.getBlock();
            zone = service.zoneAt(block.getWorld(), block.getX(), block.getZ());
        }
        if (zone == null || player == null) {
            return;
        }
        if (service.isZoneAdmin(player) || zone.isOwner(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        service.sendThrottled(player, "zone-interact-denied", Map.of("owner", zone.ownerName()), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBedEnter(PlayerBedEnterEvent event) {
        Block block = event.getBed();
        Zone zone = service.zoneAt(block.getWorld(), block.getX(), block.getZ());
        if (zone == null) {
            return;
        }
        Player player = event.getPlayer();
        if (service.isZoneAdmin(player) || zone.isOwner(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        service.sendThrottled(player, "zone-interact-denied", Map.of("owner", zone.ownerName()), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockFertilize(BlockFertilizeEvent event) {
        Block block = event.getBlock();
        Zone zone = service.zoneAt(block.getWorld(), block.getX(), block.getZ());
        if (zone == null) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null || service.isZoneAdmin(player) || zone.isOwner(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
    }

    // ------------------------------------------------------------------
    // 불 · 폭발 · 피스톤 · 액체 · 호퍼
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockIgnite(BlockIgniteEvent event) {
        Block block = event.getBlock();
        Zone zone = service.zoneAt(block.getWorld(), block.getX(), block.getZ());
        if (zone == null) {
            return;
        }
        Player player = event.getPlayer();
        if (player != null && (service.isZoneAdmin(player) || zone.isOwner(player.getUniqueId()))) {
            return; // 소유자·OP는 자기 구역에서 착화 가능 (번짐·연소는 아래에서 항상 차단)
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockSpread(BlockSpreadEvent event) {
        Block to = event.getBlock();
        if (service.zoneAt(to.getWorld(), to.getX(), to.getZ()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        Block block = event.getBlock();
        if (service.zoneAt(block.getWorld(), block.getX(), block.getZ()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (!service.protectExplosions()) {
            return;
        }
        event.blockList().removeIf(block -> service.zoneAt(block.getWorld(), block.getX(), block.getZ()) != null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (!service.protectExplosions()) {
            return;
        }
        event.blockList().removeIf(block -> service.zoneAt(block.getWorld(), block.getX(), block.getZ()) != null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        Block piston = event.getBlock();
        BlockFace dir = event.getDirection();
        if (crossesZoneBoundary(piston, piston.getRelative(dir))) {
            event.setCancelled(true);
            return;
        }
        for (Block moved : event.getBlocks()) {
            if (crossesZoneBoundary(moved, moved.getRelative(dir))) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        BlockFace moveDir = event.getDirection().getOppositeFace();
        for (Block moved : event.getBlocks()) {
            if (crossesZoneBoundary(moved, moved.getRelative(moveDir))) {
                event.setCancelled(true);
                return;
            }
        }
    }

    /** 이동 전/후 위치가 서로 다른 구역이거나 한쪽만 구역 안이면 경계 교차. */
    private boolean crossesZoneBoundary(Block from, Block to) {
        if (from == null || to == null || from.getWorld() == null || to.getWorld() == null) {
            return false;
        }
        Zone fromZone = service.zoneAt(from.getWorld(), from.getX(), from.getZ());
        Zone toZone = service.zoneAt(to.getWorld(), to.getX(), to.getZ());
        if (fromZone == null && toZone == null) {
            return false;
        }
        if (fromZone == null || toZone == null) {
            return true;
        }
        return fromZone.id() != toZone.id();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockFromTo(BlockFromToEvent event) {
        Block to = event.getToBlock();
        if (to == null || to.getWorld() == null) {
            return;
        }
        Zone toZone = service.zoneAt(to.getWorld(), to.getX(), to.getZ());
        if (toZone == null) {
            return;
        }
        Block from = event.getBlock();
        Zone fromZone = from == null || from.getWorld() == null ? null
                : service.zoneAt(from.getWorld(), from.getX(), from.getZ());
        if (fromZone != null && fromZone.id() == toZone.id()) {
            return; // 같은 구역 안에서의 흐름은 허용
        }
        event.setCancelled(true); // 밖 → 안 액체 유입 차단
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryMoveItem(InventoryMoveItemEvent event) {
        Location srcLoc = inventoryLocation(event.getSource());
        if (srcLoc == null || srcLoc.getWorld() == null) {
            return;
        }
        Zone srcZone = service.zoneAt(srcLoc.getWorld(), srcLoc.getBlockX(), srcLoc.getBlockZ());
        if (srcZone == null) {
            return;
        }
        Location dstLoc = inventoryLocation(event.getDestination());
        boolean sameZone = false;
        if (dstLoc != null && dstLoc.getWorld() != null
                && dstLoc.getWorld().getName().equalsIgnoreCase(srcLoc.getWorld().getName())) {
            Zone dstZone = service.zoneAt(dstLoc.getWorld(), dstLoc.getBlockX(), dstLoc.getBlockZ());
            sameZone = dstZone != null && dstZone.id() == srcZone.id();
        }
        if (!sameZone) {
            event.setCancelled(true); // 구역 안 상자에서 경계 밖 호퍼/호퍼카트로 아이템 유출 차단
        }
    }

    private static Location inventoryLocation(Inventory inventory) {
        if (inventory == null) {
            return null;
        }
        try {
            return inventory.getLocation();
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
