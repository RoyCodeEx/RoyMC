package com.roy.roycore.town;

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
 * 1.4.0: 등록된 마을 게시판 독서대 상호작용.
 *
 * <ul>
 *   <li>등록된 게시판 독서대 우클릭: 바닐라 책 열기를 취소하고 {@link TownBoardInteractEvent}를 발행합니다.</li>
 *   <li>등록되지 않은 일반 독서대: 아무것도 하지 않습니다(바닐라 책 열기 그대로).</li>
 *   <li>등록된 게시판 독서대를 일반 플레이어가 부수지 못하게 보호합니다(관리자 예외).</li>
 * </ul>
 */
public final class TownListener implements Listener {
    private final RoyCorePlugin plugin;

    public TownListener(RoyCorePlugin plugin) {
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
        TownService towns = plugin.getTownService();
        if (towns == null || !towns.isTownBoard(block)) {
            return;
        }
        // 등록된 마을 게시판: 기본 책 열기/블록 사용을 막고 다른 플러그인(RoyRPG)이 GUI를 열 수 있게 이벤트를 발행합니다.
        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        if (event.getHand() == null || event.getHand() == EquipmentSlot.HAND) {
            towns.handleBoardInteract(event.getPlayer(), block);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        TownService towns = plugin.getTownService();
        if (towns == null || !towns.isTownBoard(block)) {
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission("roycore.admin")) {
            return;
        }
        event.setCancelled(true);
        plugin.configManager().send(player, "town-board-protected", Map.of());
    }
}
