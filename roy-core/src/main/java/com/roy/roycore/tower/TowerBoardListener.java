package com.roy.roycore.tower;

import com.roy.roycore.RoyCorePlugin;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * 1.5.0: 등록된 무한의 탑 게시판 독서대 상호작용.
 *
 * <ul>
 *   <li>등록된 탑 게시판 독서대 우클릭: 바닐라 책 열기를 취소하고 {@link TowerBoardInteractEvent}를 발행합니다.</li>
 *   <li>등록되지 않은 일반 독서대(마을 게시판 포함): 아무것도 하지 않습니다.</li>
 *   <li>등록된 탑 게시판 독서대를 일반 플레이어가 부수지 못하게 보호합니다(관리자 예외).</li>
 * </ul>
 */
public final class TowerBoardListener implements Listener {
    private final RoyCorePlugin plugin;

    public TowerBoardListener(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.LECTERN) {
            return;
        }
        TowerService towers = plugin.getTowerService();
        if (towers == null || !towers.isTowerBoard(block)) {
            return;
        }
        // 마을 게시판(town board)과 동일한 독서대가 두 게시판으로 겹치지 않게 마을 게시판이면 건너뜁니다.
        if (plugin.getTownService() != null && plugin.getTownService().isTownBoard(block)) {
            return;
        }
        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        if (event.getHand() == null || event.getHand() == EquipmentSlot.HAND) {
            towers.handleBoardInteract(event.getPlayer(), block);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        TowerService towers = plugin.getTowerService();
        if (towers == null || !towers.isTowerBoard(block)) {
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission("roycore.admin")) {
            return;
        }
        event.setCancelled(true);
        plugin.configManager().send(player, "tower-board-protected", Map.of());
    }
}
