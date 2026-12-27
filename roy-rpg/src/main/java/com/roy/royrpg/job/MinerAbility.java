package com.roy.royrpg.job;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.protection.ProtectionGuard;
import com.roy.royrpg.util.Msg;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

/** 광부(곡괭이): Lv.3 속도·추가 XP / Lv.5 광맥 연쇄 / Lv.8 행운 시너지 / Lv.10 탐지 펄스. */
public final class MinerAbility implements Listener {
    private static final ThreadLocal<Boolean> VEINING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final RoyRPGPlugin plugin;

    public MinerAbility(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public static boolean isOre(Material material) {
        return material != null && (material.name().endsWith("_ORE") || material == Material.ANCIENT_DEBRIS);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!JobSupport.isPickaxe(tool.getType())) {
            return;
        }
        Material type = block.getType();
        if (!isOre(type)) {
            return;
        }
        boolean placed = plugin.placedBlockCache().isPlaced(block);
        JobService jobs = plugin.jobService();

        if (VEINING.get()) {
            if (!placed) {
                jobs.addXp(player, JobType.MINER, plugin.rpgConfig().jobXp("vein-ore", 5));
                plugin.questService().onMining(player, block);
            }
            return;
        }
        if (!placed) {
            int baseXp = plugin.rpgConfig().jobXp("ore", 12);
            int extraLevel = plugin.rpgConfig().jobInt("miner", "speed-bonus-active-level", 3);
            if (jobs.activeAt(player, JobType.MINER, extraLevel)
                    && plugin.rpgConfig().materialSet(plugin.rpgConfig().jobStringList("miner", "extra-xp-materials")).contains(type)) {
                double mult = plugin.rpgConfig().jobDouble("miner", "extra-xp-multiplier", 0.5);
                baseXp += (int) Math.round(baseXp * mult);
            }
            jobs.addXp(player, JobType.MINER, baseXp);
            plugin.questService().onMining(player, block);

            // Lv.8 행운 시너지: 행운 인챈트 곡괭이로 캘 때 추가 드롭 최대 1개
            if (jobs.activeAt(player, JobType.MINER, 8) && tool.containsEnchantment(Enchantment.FORTUNE)) {
                int cap = plugin.rpgConfig().jobInt("miner", "fortune-synergy-max-extra", 1);
                if (cap > 0) {
                    JobSupport.dropAt(block, new ItemStack(type, 1));
                    // 0.3.0 가시성: 액션바 + 가벼운 효과음 + 반짝임 파티클
                    JobFeedback.proc(plugin, player, "job-feedback-fortune",
                            Map.of("item", JobFeedback.itemName(type)), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.5f,
                            block.getLocation().add(0.5, 0.5, 0.5));
                }
            }
        }
        // Lv.5 광맥 연쇄 채굴 (Shift + 곡괭이) — 0.3.0: jobs.miner.vein-mine.enabled (기본 true)로 개별 ON/OFF
        if (player.isSneaking() && jobs.activeAt(player, JobType.MINER, 5) && !placed
                && plugin.rpgConfig().jobBoolean("miner", "vein-mine.enabled", true)) {
            veinMine(player, block, type, tool);
        }
    }

    private void veinMine(Player player, Block base, Material oreType, ItemStack tool) {
        if (ProtectionGuard.isProtected(plugin, base)) {
            Msg.actionBar(player, plugin, "job-chop-protected", Map.of());
            return;
        }
        int max = plugin.rpgConfig().jobInt("miner", "vein-max-blocks", 12);
        List<Block> ores = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        ArrayDeque<Block> queue = new ArrayDeque<>();
        queue.add(base);
        while (!queue.isEmpty() && ores.size() < max) {
            Block cur = queue.poll();
            if (cur.getType() != oreType || plugin.placedBlockCache().isPlaced(cur) || ProtectionGuard.isProtected(plugin, cur)) {
                continue;
            }
            if (!visited.add(pack(cur))) {
                continue;
            }
            ores.add(cur);
            for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST,
                    BlockFace.UP, BlockFace.DOWN}) {
                Block n = cur.getRelative(face);
                if (n.getType() == oreType) {
                    queue.add(n);
                }
            }
        }
        if (ores.size() <= 1) {
            return;
        }
        for (Block ore : ores) {
            if (ore.equals(base)) {
                continue;
            }
            if (!JobSupport.canConsume(tool, 1)) {
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
                break;
            }
            VEINING.set(Boolean.TRUE);
            try {
                ore.breakNaturally(tool);
            } finally {
                VEINING.set(Boolean.FALSE);
            }
            if (!JobSupport.consumeDurability(player, tool, 1)) {
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
                break;
            }
        }
    }

    // ------------------------------------------------------------------
    // Lv.10 탐지 펄스: 곡괭이 + Shift + 우클릭
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.isSneaking()) {
            return;
        }
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!JobSupport.isPickaxe(tool.getType())) {
            return;
        }
        if (!plugin.jobService().passiveUnlocked(player, JobType.MINER, 10)) {
            return;
        }
        event.setCancelled(true);
        double cooldownSeconds = plugin.rpgConfig().jobDouble("miner", "detect-cooldown-seconds", 18.0);
        String gate = "detect:" + player.getUniqueId();
        if (!plugin.combatState().tryGate(gate, (long) (cooldownSeconds * 1000.0))) {
            long remainMs = plugin.combatState().gateRemaining(gate, (long) (cooldownSeconds * 1000.0));
            Msg.actionBar(player, plugin, "job-detect-cooldown",
                    Map.of("seconds", String.valueOf(Math.max(1, (remainMs + 999) / 1000))));
            return;
        }
        int radius = plugin.rpgConfig().jobInt("miner", "detect-radius", 8);
        EnumSet<Material> minerals = plugin.rpgConfig().materialSet(
                plugin.rpgConfig().jobStringList("miner", "detect-minerals"));
        Location origin = player.getLocation();
        World scan = origin.getWorld();
        int bx = origin.getBlockX();
        int by = origin.getBlockY();
        int bz = origin.getBlockZ();
        int hits = 0;
        double sumX = 0, sumY = 0, sumZ = 0;
        double nearestDistSq = Double.MAX_VALUE;
        double nearX = 0, nearY = 0, nearZ = 0;
        int r2 = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    int distSq = dx * dx + dy * dy + dz * dz;
                    if (distSq == 0 || distSq > r2) {
                        continue;
                    }
                    Block block = scan.getBlockAt(bx + dx, by + dy, bz + dz);
                    if (!minerals.contains(block.getType())) {
                        continue;
                    }
                    if (plugin.placedBlockCache().isPlaced(block)) {
                        continue;
                    }
                    hits++;
                    sumX += dx;
                    sumY += dy;
                    sumZ += dz;
                    if (distSq < nearestDistSq) {
                        nearestDistSq = distSq;
                        nearX = dx;
                        nearY = dy;
                        nearZ = dz;
                    }
                }
            }
        }
        if (hits == 0) {
            Msg.actionBar(player, plugin, "job-detect-none", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.6f);
            return;
        }
        double vx = hits > 0 ? sumX / hits : nearX;
        double vy = hits > 0 ? sumY / hits : nearY;
        double vz = hits > 0 ? sumZ / hits : nearZ;
        if (Math.abs(vx) < 0.75 && Math.abs(vz) < 0.75) {
            // 수평 성분이 거의 없으면 가장 가까운 신호 방향 사용
            vx = nearX;
            vy = nearY;
            vz = nearZ;
        }
        String horizontal;
        if (Math.abs(vx) >= Math.abs(vz)) {
            horizontal = vx >= 0 ? "동쪽" : "서쪽";
        } else {
            horizontal = vz >= 0 ? "남쪽" : "북쪽";
        }
        String vertical = vy > 1.5 ? "위" : vy < -1.5 ? "아래" : "";
        String direction = vertical.isEmpty() ? horizontal : horizontal + " " + vertical;
        Msg.actionBar(player, plugin, "job-detect-found", Map.of(
                "radius", String.valueOf(radius),
                "direction", direction));
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.6f);
        Vector vector = new Vector(vx, vy, vz);
        if (vector.lengthSquared() < 1E-6) {
            vector = new Vector(0, 1, 0);
        } else {
            vector.normalize();
        }
        Vector dir = vector;
        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!player.isOnline() || ticks > 20) {
                    cancel();
                    return;
                }
                double reach = 0.8 + ticks * 0.05;
                Location at = player.getEyeLocation().add(dir.clone().multiply(reach));
                player.spawnParticle(Particle.GLOW, at, 2, 0.06, 0.06, 0.06, 0.0);
                player.spawnParticle(Particle.END_ROD, at, 1, 0.03, 0.03, 0.03, 0.0);
                ticks += 2;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private static long pack(Block block) {
        return (((long) block.getX() & 0x3FFFFFFL) << 38)
                ^ (((long) block.getZ() & 0x3FFFFFFL) << 12)
                ^ ((long) block.getY() & 0xFFFL);
    }
}
