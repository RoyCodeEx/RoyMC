package com.roy.royrpg.cache;

import com.roy.royrpg.RoyRPGPlugin;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;

/** Keeps {@link PlacedBlockCache} in sync with world changes. */
public final class PlacedBlockListener implements Listener {
    private final PlacedBlockCache cache;

    public PlacedBlockListener(RoyRPGPlugin plugin) {
        this.cache = plugin.placedBlockCache();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        cache.record(event.getBlockPlaced());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        cache.remove(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        for (Block block : event.blockList()) {
            cache.remove(block);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        for (Block block : event.blockList()) {
            cache.remove(block);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        cache.remove(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        shift(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        BlockFace moveDir = event.getDirection().getOppositeFace();
        shift(event.getBlocks(), moveDir);
    }

    private void shift(List<Block> blocks, BlockFace dir) {
        List<Boolean> wasPlaced = new ArrayList<>(blocks.size());
        for (Block block : blocks) {
            wasPlaced.add(cache.isPlaced(block));
        }
        for (int i = 0; i < blocks.size(); i++) {
            if (!wasPlaced.get(i)) {
                continue;
            }
            Block from = blocks.get(i);
            Block to = from.getRelative(dir);
            cache.remove(from);
            cache.record(to);
        }
    }
}
