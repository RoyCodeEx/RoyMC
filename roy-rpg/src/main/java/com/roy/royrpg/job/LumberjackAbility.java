package com.roy.royrpg.job;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.cache.PlacedBlockCache;
import com.roy.royrpg.util.Msg;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

/** 벌목꾼(도끼): Lv.3 드롭 보너스 / Lv.5 Chop Tree / Lv.8 자동 묘목 / Lv.10 2×2 거대 나무. */
public final class LumberjackAbility implements Listener {
    private static final ThreadLocal<Boolean> CHOPPING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final EnumSet<Material> SOIL = EnumSet.of(
            Material.DIRT, Material.GRASS_BLOCK, Material.PODZOL, Material.MYCELIUM,
            Material.ROOTED_DIRT, Material.COARSE_DIRT, Material.MOSS_BLOCK, Material.MUD,
            Material.CLAY, Material.FARMLAND, Material.MUDDY_MANGROVE_ROOTS
    );

    private final RoyRPGPlugin plugin;

    public LumberjackAbility(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    /** 자연 원목(가공목·벗긴 원목 제외). */
    public static boolean isNaturalLog(Material material) {
        if (material == null || !Tag.LOGS.isTagged(material)) {
            return false;
        }
        String name = material.name();
        if (name.startsWith("STRIPPED_")) {
            return false;
        }
        return name.endsWith("_LOG") || name.endsWith("_WOOD") || name.endsWith("_STEM") || name.endsWith("_HYPHAE");
    }

    private static boolean hasNaturalLeafAdjacent(Block block) {
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST,
                BlockFace.UP, BlockFace.DOWN}) {
            if (isNaturalLeaf(block.getRelative(face))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNaturalLeaf(Block block) {
        return block.getBlockData() instanceof Leaves leaves && !leaves.isPersistent();
    }

    private static boolean isStructureBlock(Material material) {
        if (material == null || material.isAir()) {
            return false;
        }
        if (Tag.LOGS.isTagged(material) || Tag.LEAVES.isTagged(material)) {
            return false;
        }
        if (PlacedBlockCache.isExcavationMaterial(material)) {
            return false;
        }
        if (material == Material.VINE || material == Material.GLOW_LICHEN || material == Material.MOSS_CARPET
                || material == Material.SNOW || material == Material.POWDER_SNOW || material == Material.SHORT_GRASS
                || material == Material.TALL_GRASS || material == Material.FERN || material == Material.LARGE_FERN) {
            return false;
        }
        if (Tag.FLOWERS.isTagged(material) || Tag.SAPLINGS.isTagged(material) || Tag.CROPS.isTagged(material)) {
            return false;
        }
        return material.isSolid();
    }

    private static Material saplingFor(Material logType) {
        String name = logType.name();
        if (name.startsWith("OAK_")) {
            return Material.OAK_SAPLING;
        }
        if (name.startsWith("SPRUCE_")) {
            return Material.SPRUCE_SAPLING;
        }
        if (name.startsWith("BIRCH_")) {
            return Material.BIRCH_SAPLING;
        }
        if (name.startsWith("JUNGLE_")) {
            return Material.JUNGLE_SAPLING;
        }
        if (name.startsWith("ACACIA_")) {
            return Material.ACACIA_SAPLING;
        }
        if (name.startsWith("DARK_OAK_")) {
            return Material.DARK_OAK_SAPLING;
        }
        if (name.startsWith("CHERRY_")) {
            return Material.CHERRY_SAPLING;
        }
        if (name.startsWith("MANGROVE_")) {
            return Material.MANGROVE_PROPAGULE;
        }
        if (name.startsWith("PALE_OAK_")) {
            return Material.PALE_OAK_SAPLING;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!JobSupport.isAxe(tool.getType())) {
            return;
        }
        Material type = block.getType();
        if (!isNaturalLog(type)) {
            return;
        }
        boolean placed = plugin.placedBlockCache().isPlaced(block);
        JobService jobs = plugin.jobService();

        if (CHOPPING.get()) {
            if (!placed) {
                jobs.addXp(player, JobType.LUMBERJACK, plugin.rpgConfig().jobXp("chop-tree-log", 4));
            }
            return;
        }
        if (!placed) {
            jobs.addXp(player, JobType.LUMBERJACK, plugin.rpgConfig().jobXp("log", 8));
            double bonusChance = plugin.rpgConfig().jobDouble("lumberjack", "drop-bonus-chance", 0.15);
            if (jobs.activeAt(player, JobType.LUMBERJACK, 3) && Math.random() < bonusChance) {
                JobSupport.dropAt(block, new ItemStack(type));
                player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, block.getLocation().add(0.5, 0.5, 0.5),
                        4, 0.2, 0.2, 0.2, 0);
            }
        }
        if (player.isSneaking() && jobs.activeAt(player, JobType.LUMBERJACK, 5)) {
            handleChopTree(event, player, block, tool);
        }
    }

    private void handleChopTree(BlockBreakEvent event, Player player, Block base, ItemStack tool) {
        if (plugin.placedBlockCache().isPlaced(base)) {
            return;
        }
        if (com.roy.royrpg.protection.ProtectionGuard.isProtected(plugin, base)) {
            Msg.actionBar(player, plugin, "job-chop-protected", java.util.Map.of());
            return;
        }
        Material logType = base.getType();
        boolean giantCandidate = plugin.jobService().activeAt(player, JobType.LUMBERJACK, 10)
                && allSameLog(giantBase(base, logType), logType);
        List<Block> seeds = giantCandidate ? giantBase(base, logType) : List.of(base);
        int cap = giantCandidate
                ? plugin.rpgConfig().jobInt("lumberjack", "chop-giant-max-blocks", 128)
                : plugin.rpgConfig().jobInt("lumberjack", "chop-max-blocks", 64);
        int horizontalRadius = plugin.rpgConfig().jobInt("lumberjack",
                giantCandidate ? "giant-horizontal-radius" : "horizontal-radius", giantCandidate ? 3 : 2);

        List<Block> logs = collectTree(seeds, logType, base, cap, horizontalRadius);
        if (logs.size() <= 1) {
            return;
        }
        // 1) 밑둥 토양
        Block below = base.getRelative(BlockFace.DOWN);
        boolean soilOk = SOIL.contains(below.getType());
        if (!soilOk && giantCandidate) {
            for (Block seed : seeds) {
                if (SOIL.contains(seed.getRelative(BlockFace.DOWN).getType())) {
                    soilOk = true;
                    break;
                }
            }
        }
        if (!soilOk) {
            Msg.actionBar(player, plugin, "job-chop-not-natural", java.util.Map.of());
            return;
        }
        // 2) 자연 잎 개수
        int leafCount = countNaturalLeaves(logs, base,
                plugin.rpgConfig().jobInt("lumberjack", "natural-leaves-search-radius", 3));
        int minLeaves = plugin.rpgConfig().jobInt("lumberjack", "natural-leaves-min", 4);
        if (leafCount < minLeaves) {
            Msg.actionBar(player, plugin, "job-chop-not-natural", java.util.Map.of());
            return;
        }
        // 3) 구조물 결합 차단
        int threshold = plugin.rpgConfig().jobInt("lumberjack", "structure-block-threshold", 2);
        Set<Long> structureBlocks = new HashSet<>();
        for (Block log : logs) {
            for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST,
                    BlockFace.UP, BlockFace.DOWN}) {
                Block neighbor = log.getRelative(face);
                if (isStructureBlock(neighbor.getType())) {
                    structureBlocks.add(pack(neighbor));
                    if (structureBlocks.size() >= threshold) {
                        event.setCancelled(true);
                        Msg.actionBar(player, plugin, "job-chop-structure", java.util.Map.of());
                        return;
                    }
                }
            }
        }
        // 4) 실제 파괴 (기준 블록은 바닐라가 파괴, 나머지 추가 파괴)
        List<Block> extras = new ArrayList<>(logs);
        extras.remove(base);
        int brokenExtra = 0;
        boolean toolAlive = true;
        for (Block log : extras) {
            if (log.getType() != logType || plugin.placedBlockCache().isPlaced(log)) {
                continue;
            }
            if (!JobSupport.canConsume(tool, 1)) {
                toolAlive = false;
                break;
            }
            CHOPPING.set(Boolean.TRUE);
            try {
                log.breakNaturally(tool);
            } finally {
                CHOPPING.set(Boolean.FALSE);
            }
            brokenExtra++;
            if (!JobSupport.consumeDurability(player, tool, 1)) {
                toolAlive = false;
                break;
            }
        }
        // 5) Lv.10 사과·막대기 보너스
        if (plugin.jobService().activeAt(player, JobType.LUMBERJACK, 10)) {
            double bonus = plugin.rpgConfig().jobDouble("lumberjack", "apple-stick-bonus-chance", 0.10);
            String name = logType.name();
            if (Math.random() < bonus) {
                boolean oak = name.startsWith("OAK_") || name.startsWith("DARK_OAK_");
                JobSupport.dropAt(base, new ItemStack(oak ? Material.APPLE : Material.STICK));
            }
        }
        // 6) Lv.8 자동 묘목 심기 (편의 패시브)
        if (plugin.jobService().passiveUnlocked(player, JobType.LUMBERJACK, 8)) {
            Material sapling = saplingFor(logType);
            if (sapling != null) {
                scheduleSapling(player, base, sapling);
            }
        }
        if (!toolAlive) {
            player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
        }
    }

    private void scheduleSapling(Player player, Block base, Material sapling) {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!base.getType().isAir()) {
                    return;
                }
                Block below = base.getRelative(BlockFace.DOWN);
                if (!SOIL.contains(below.getType())) {
                    return;
                }
                if (!JobSupport.consumeItemFromInventory(player, sapling, 1)) {
                    return;
                }
                base.setType(sapling);
                base.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, base.getLocation().add(0.5, 0.5, 0.5),
                        6, 0.2, 0.2, 0.2, 0);
            }
        }.runTask(plugin);
    }

    private List<Block> giantBase(Block base, Material logType) {
        int[][] offsets = {{0, 0}, {-1, 0}, {0, -1}, {-1, -1}};
        for (int[] off : offsets) {
            List<Block> corner = new ArrayList<>(4);
            boolean ok = true;
            for (int dx = 0; dx <= 1 && ok; dx++) {
                for (int dz = 0; dz <= 1 && ok; dz++) {
                    Block b = base.getWorld().getBlockAt(base.getX() + off[0] + dx, base.getY(), base.getZ() + off[1] + dz);
                    if (b.getType() != logType) {
                        ok = false;
                    } else {
                        corner.add(b);
                    }
                }
            }
            if (ok) {
                return corner;
            }
        }
        return List.of();
    }

    private static boolean allSameLog(List<Block> blocks, Material logType) {
        if (blocks.size() != 4) {
            return false;
        }
        for (Block block : blocks) {
            if (block.getType() != logType) {
                return false;
            }
        }
        return true;
    }

    private List<Block> collectTree(List<Block> seeds, Material logType, Block base, int cap, int horizontalRadius) {
        List<Block> found = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        ArrayDeque<Block> queue = new ArrayDeque<>(seeds);
        while (!queue.isEmpty() && found.size() < cap) {
            Block cur = queue.poll();
            if (cur.getType() != logType) {
                continue;
            }
            if (plugin.placedBlockCache().isPlaced(cur)) {
                continue;
            }
            long key = pack(cur);
            if (!visited.add(key)) {
                continue;
            }
            found.add(cur);
            // 직상방
            enqueue(queue, cur.getRelative(0, 1, 0), logType);
            // 대각 상향 8방향
            for (int ox = -1; ox <= 1; ox++) {
                for (int oz = -1; oz <= 1; oz++) {
                    if (ox == 0 && oz == 0) {
                        continue;
                    }
                    enqueue(queue, cur.getRelative(ox, 1, oz), logType);
                }
            }
            // 수평: 반경 제한 + 자연 잎 인접 줄기만
            for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
                Block h = cur.getRelative(face);
                if (Math.abs(h.getX() - base.getX()) > horizontalRadius || Math.abs(h.getZ() - base.getZ()) > horizontalRadius) {
                    continue;
                }
                if (h.getType() == logType && hasNaturalLeafAdjacent(h)) {
                    enqueue(queue, h, logType);
                }
            }
        }
        return found;
    }

    private static void enqueue(ArrayDeque<Block> queue, Block candidate, Material logType) {
        if (candidate.getType() == logType) {
            queue.add(candidate);
        }
    }

    private int countNaturalLeaves(List<Block> logs, Block base, int radius) {
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (Block log : logs) {
            minX = Math.min(minX, log.getX());
            minY = Math.min(minY, log.getY());
            minZ = Math.min(minZ, log.getZ());
            maxX = Math.max(maxX, log.getX());
            maxY = Math.max(maxY, log.getY());
            maxZ = Math.max(maxZ, log.getZ());
        }
        int count = 0;
        int horizontal = radius + 1;
        for (int x = minX - horizontal; x <= maxX + horizontal; x++) {
            for (int y = Math.max(base.getWorld().getMinHeight(), minY - 1); y <= maxY + 4; y++) {
                for (int z = minZ - horizontal; z <= maxZ + horizontal; z++) {
                    Block block = base.getWorld().getBlockAt(x, y, z);
                    if (isNaturalLeaf(block)) {
                        count++;
                        if (count >= Math.max(4, plugin.rpgConfig().jobInt("lumberjack", "natural-leaves-min", 4))) {
                            return count;
                        }
                    }
                }
            }
        }
        return count;
    }

    private static long pack(Block block) {
        return (((long) block.getX() & 0x3FFFFFFL) << 38)
                ^ (((long) block.getZ() & 0x3FFFFFFL) << 12)
                ^ ((long) block.getY() & 0xFFFL);
    }
}
