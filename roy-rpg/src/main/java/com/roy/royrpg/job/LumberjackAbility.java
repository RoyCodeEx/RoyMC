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
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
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
import org.bukkit.scheduler.BukkitTask;

/**
 * 벌목꾼(도끼): Lv.3 드롭 보너스 / Lv.5 Chop Tree / Lv.8 자동 묘목 / Lv.10 2×2 거대 나무.
 * 0.3.0: Chop Tree ON/OFF 토글, 자동 묘목 개선(소모/부족 안내/효과음), 빠른 나뭇잎 제거(FastLeafDecay), 확률 발동 피드백.
 */
public final class LumberjackAbility implements Listener {
    private static final ThreadLocal<Boolean> CHOPPING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final EnumSet<Material> SOIL = EnumSet.of(
            Material.DIRT, Material.GRASS_BLOCK, Material.PODZOL, Material.MYCELIUM,
            Material.ROOTED_DIRT, Material.COARSE_DIRT, Material.MOSS_BLOCK, Material.MUD,
            Material.CLAY, Material.FARMLAND, Material.MUDDY_MANGROVE_ROOTS
    );

    private final RoyRPGPlugin plugin;
    private final List<BukkitTask> leafTasks = new ArrayList<>();

    public LumberjackAbility(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    /** 플러그인 종료 시 진행 중인 빠른 나뭇잎 제거 작업을 모두 취소합니다. */
    public void stop() {
        for (BukkitTask task : leafTasks) {
            if (task != null) {
                task.cancel();
            }
        }
        leafTasks.clear();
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
                plugin.questService().onLumber(player, block);
            }
            return;
        }
        if (!placed) {
            jobs.addXp(player, JobType.LUMBERJACK, plugin.rpgConfig().jobXp("log", 8));
            plugin.questService().onLumber(player, block);
            double bonusChance = plugin.rpgConfig().jobDouble("lumberjack", "drop-bonus-chance", 0.15);
            if (jobs.activeAt(player, JobType.LUMBERJACK, 3) && Math.random() < bonusChance) {
                JobSupport.dropAt(block, new ItemStack(type));
                // 0.3.0 가시성: 액션바 + 가벼운 효과음 + 반짝임 파티클
                JobFeedback.proc(plugin, player, "job-feedback-log-bonus", java.util.Map.of(),
                        Sound.ENTITY_ITEM_PICKUP, 1.4f, block.getLocation().add(0.5, 0.5, 0.5));
            }
        }
        // 0.3.0: jobs.lumberjack.chop-tree.enabled (기본 true) — false면 연쇄 벌목만 끄고 다른 기능은 유지
        if (player.isSneaking() && jobs.activeAt(player, JobType.LUMBERJACK, 5)
                && plugin.rpgConfig().jobBoolean("lumberjack", "chop-tree.enabled", true)) {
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
                // 0.3.0 가시성: 액션바 + 가벼운 효과음 + 반짝임 파티클
                JobFeedback.proc(plugin, player, "job-feedback-apple-bonus",
                        java.util.Map.of("item", oak ? "사과" : "막대기"),
                        Sound.ENTITY_ITEM_PICKUP, 1.2f, base.getLocation().add(0.5, 0.5, 0.5));
            }
        }
        // 6) Lv.8 자동 묘목 심기 (편의 패시브) — 0.4.0: ① 인벤에 묘목이 있으면 즉시 1개 소모해 심기
        //    ② 없으면 FastLeafDecay 잎 드롭의 첫 해당 묘목 1개를 가로채 같은 자리에 심기
        //    ③ 둘 다 못 찾으면 안내 액션바
        SaplingPlan saplingPlan = null;
        if (plugin.jobService().passiveUnlocked(player, JobType.LUMBERJACK, 8)
                && plugin.rpgConfig().jobBoolean("lumberjack", "auto-sapling.enabled", true)) {
            Material sapling = saplingFor(logType);
            if (sapling != null) {
                boolean consume = plugin.rpgConfig().jobBoolean("lumberjack", "auto-sapling.consume-item", true);
                if (!consume || JobSupport.countItem(player, sapling) > 0) {
                    scheduleSapling(player, base, sapling);
                } else {
                    saplingPlan = new SaplingPlan(player, base, sapling);
                }
            }
        }
        // 7) 0.3.0/0.4.0 빠른 나뭇잎 제거(FastLeafDecay) — 이 나무에 인접했던 자연 나뭇잎만
        scheduleFastLeafDecay(player, logs, base, tool, saplingPlan);
        if (!toolAlive) {
            player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
        }
    }

    /**
     * 0.3.0 빠른 나뭇잎 제거(FastLeafDecay): Chop Tree로 베어낸 나무에 인접했던 자연 나뭇잎(persistent == false)만
     * {@code interval-ticks}마다 {@code blocks-per-tick}개씩 breakNaturally로 제거합니다(드롭 정상 지급 → 묘목 보충 시너지).
     * 장식용 잎(persistent == true)과 다른 살아 있는 나무의 원목에 닿은 잎은 건드리지 않습니다.
     */
    private void scheduleFastLeafDecay(Player player, List<Block> logs, Block base, ItemStack tool, SaplingPlan saplingPlan) {
        if (!plugin.rpgConfig().jobBoolean("lumberjack", "fast-leaf-decay.enabled", true)) {
            return;
        }
        if (logs == null || logs.isEmpty() || base == null || base.getWorld() == null) {
            return;
        }
        int interval = Math.max(1, plugin.rpgConfig().jobInt("lumberjack", "fast-leaf-decay.interval-ticks", 2));
        int perTick = Math.max(1, plugin.rpgConfig().jobInt("lumberjack", "fast-leaf-decay.blocks-per-tick", 3));
        int pad = Math.max(1, plugin.rpgConfig().jobInt("lumberjack", "fast-leaf-decay.leaf-search-radius", 3));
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
        final int fMinX = minX;
        final int fMinY = minY;
        final int fMinZ = minZ;
        final int fMaxX = maxX;
        final int fMaxY = maxY;
        final int fMaxZ = maxZ;
        final org.bukkit.World world = base.getWorld();
        final ItemStack toolCopy = tool == null ? null : tool.clone();
        // 기준 블록(바닐라 파괴)과 추가 파괴가 끝난 다음 틱에 잎 후보를 수집합니다.
        Bukkit.getScheduler().runTask(plugin, () -> {
            List<int[]> leaves = new ArrayList<>();
            int lowY = Math.max(world.getMinHeight(), fMinY - pad - 2);
            int highY = Math.min(world.getMaxHeight() - 1, fMaxY + pad + 2);
            for (int x = fMinX - pad; x <= fMaxX + pad; x++) {
                for (int z = fMinZ - pad; z <= fMaxZ + pad; z++) {
                    for (int y = lowY; y <= highY; y++) {
                        Block block = world.getBlockAt(x, y, z);
                        if (isNaturalLeaf(block) && !touchesLivingLog(block)) {
                            leaves.add(new int[]{x, y, z});
                        }
                    }
                }
            }
            if (leaves.isEmpty()) {
                if (saplingPlan != null) {
                    saplingPlan.showMissingHintOnce(plugin);
                }
                return;
            }
            BukkitTask task = new BukkitRunnable() {
                int index = 0;

                @Override
                public void run() {
                    if (index >= leaves.size()) {
                        cancel();
                        if (saplingPlan != null) {
                            saplingPlan.showMissingHintOnce(plugin);
                        }
                        return;
                    }
                    int broken = 0;
                    while (index < leaves.size() && broken < perTick) {
                        int[] pos = leaves.get(index++);
                        Block block = world.getBlockAt(pos[0], pos[1], pos[2]);
                        if (!isNaturalLeaf(block) || touchesLivingLog(block)) {
                            continue; // 장식용 잎으로 바뀌었거나 다른 나무 원목과 닿으면 보호
                        }
                        if (com.roy.royrpg.protection.ProtectionGuard.isProtected(plugin, block)) {
                            continue;
                        }
                        // 0.4.0: 인벤에 묘목이 없을 때 잎 드롭의 첫 해당 묘목 1개를 가로채 밑둥에 자동 심기 (복사 0건)
                        if (saplingPlan != null && saplingPlan.needsCapture()) {
                            List<ItemStack> drops = FarmerAbility.computeDrops(block, toolCopy, player);
                            if (JobSupport.takeOneItem(drops, saplingPlan.sapling) && saplingPlan.capture()) {
                                block.setType(Material.AIR, false);
                                FarmerAbility.dropAll(block, drops);
                                saplingPlan.plant();
                                broken++;
                                continue;
                            }
                        }
                        if (toolCopy == null) {
                            block.breakNaturally();
                        } else {
                            block.breakNaturally(toolCopy);
                        }
                        broken++;
                    }
                }
            }.runTaskTimer(plugin, interval, interval);
            leafTasks.add(task);
            leafTasks.removeIf(BukkitTask::isCancelled);
        });
    }

    /** 살아 있는(남아 있는) 자연 원목에 3×3×3 이웃으로 닿아 있는지 — 다른 나무 보호. */
    private static boolean touchesLivingLog(Block leaf) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    if (isNaturalLog(leaf.getRelative(dx, dy, dz).getType())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * 0.3.0 자동 묘목 심기 개선 (묘목 1개 소모 유지 — 확정).
     * <ul>
     *   <li>{@code jobs.lumberjack.auto-sapling.enabled}(기본 true) / {@code consume-item}(기본 true)</li>
     *   <li>묘목이 없어 못 심으면 짧은 안내 액션바, 심으면 효과음(BLOCK_GRASS_PLACE) + 반짝임 파티클</li>
     * </ul>
     */
    private void scheduleSapling(Player player, Block base, Material sapling) {
        if (!plugin.rpgConfig().jobBoolean("lumberjack", "auto-sapling.enabled", true)) {
            return;
        }
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline() || !base.getType().isAir()) {
                    return;
                }
                Block below = base.getRelative(BlockFace.DOWN);
                if (!SOIL.contains(below.getType())) {
                    return;
                }
                boolean consume = plugin.rpgConfig().jobBoolean("lumberjack", "auto-sapling.consume-item", true);
                if (consume && !JobSupport.consumeItemFromInventory(player, sapling, 1)) {
                    Msg.actionBar(player, plugin, "job-sapling-missing", java.util.Map.of());
                    return;
                }
                base.setType(sapling);
                Location at = base.getLocation().add(0.5, 0.5, 0.5);
                base.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, at, 8, 0.25, 0.25, 0.25, 0);
                base.getWorld().spawnParticle(Particle.END_ROD, at, 6, 0.2, 0.3, 0.2, 0.01);
                player.playSound(player.getLocation(), Sound.BLOCK_GRASS_PLACE, 0.8f, 1.2f);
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

    /**
     * 0.4.0 자동 묘목 계획 — 인벤에 묘목이 없을 때 FastLeafDecay 잎 드롭에서 첫 해당 묘목 1개를 가로채
     * 밑둥 자리에 심습니다. 잎에서도 못 찾았을 때만 안내 액션바를 1회 보여 줍니다.
     */
    static final class SaplingPlan {
        final Player player;
        final Block base;
        final Material sapling;
        private boolean captured;
        private boolean planted;
        private boolean hintShown;

        SaplingPlan(Player player, Block base, Material sapling) {
            this.player = player;
            this.base = base;
            this.sapling = sapling;
        }

        synchronized boolean needsCapture() {
            return !captured && !planted;
        }

        synchronized boolean isCaptured() {
            return captured;
        }

        synchronized boolean capture() {
            if (captured || planted) {
                return false;
            }
            captured = true;
            return true;
        }

        /** 밑둥 자리가 비어 있고 토양이 맞으면 묘목을 심고(효과음·파티클), 막혀 있으면 아이템으로 보전합니다. */
        synchronized void plant() {
            if (planted) {
                return;
            }
            planted = true;
            if (base.getType().isAir() && SOIL.contains(base.getRelative(BlockFace.DOWN).getType())) {
                base.setType(sapling);
                Location at = base.getLocation().add(0.5, 0.5, 0.5);
                base.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, at, 8, 0.25, 0.25, 0.25, 0);
                base.getWorld().spawnParticle(Particle.END_ROD, at, 6, 0.2, 0.3, 0.2, 0.01);
                if (player != null && player.isOnline()) {
                    player.playSound(player.getLocation(), Sound.BLOCK_GRASS_PLACE, 0.8f, 1.2f);
                }
            } else {
                base.getWorld().dropItemNaturally(base.getLocation().add(0.5, 0.5, 0.5), new ItemStack(sapling));
            }
        }

        synchronized void showMissingHintOnce(RoyRPGPlugin plugin) {
            if (captured || planted || hintShown) {
                return;
            }
            hintShown = true;
            if (player != null && player.isOnline()) {
                Msg.actionBar(player, plugin, "job-sapling-missing", java.util.Map.of());
            }
        }
    }
}
