package com.roy.roycore.world;

import com.roy.roycore.RoyCorePlugin;
import java.util.Map;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;

/**
 * 1.4.0: Haven 월드 블록 보호.
 *
 * <p>{@code worlds.haven-block-protect: true}이면 Haven 이동 통로 월드에서 일반 유저의
 * 블록 설치/파괴를 차단합니다. 관리자({@code roycore.admin})는 바이패스합니다.</p>
 */
public final class WorldProtectionListener implements Listener {
    private final RoyCorePlugin plugin;

    public WorldProtectionListener(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (shouldBlock(event.getBlock().getWorld(), event.getPlayer())) {
            event.setCancelled(true);
            plugin.configManager().send(event.getPlayer(), "haven-block-protected", Map.of());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (shouldBlock(event.getBlock().getWorld(), event.getPlayer())) {
            event.setCancelled(true);
            plugin.configManager().send(event.getPlayer(), "haven-block-protected", Map.of());
        }
    }

    /** Haven 월드이고 haven-block-protect가 켜져 있으며 관리자가 아니면 차단. */
    public boolean shouldBlock(World world, Player player) {
        if (player == null || world == null) {
            return false;
        }
        if (!plugin.isHavenWorld(world)) {
            return false;
        }
        if (!plugin.configManager().getBoolean("worlds.haven-block-protect", true)) {
            return false;
        }
        return !player.hasPermission("roycore.admin");
    }
}
