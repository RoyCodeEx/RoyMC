package com.roy.royrpg.job;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.cache.PlacedBlockCache;
import com.roy.royrpg.protection.ProtectionGuard;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import net.kyori.adventure.text.Component;

/** 발굴가(삽): Lv.3 속도↑ / Lv.5 보물 / Lv.8 3×3 범위 파기 / Lv.10 희귀 고고학·장식. */
public final class ExcavatorAbility implements Listener {
    private static final ThreadLocal<Boolean> AREA_DIGGING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final Material[] TREASURE = {
            Material.BONE, Material.CLAY_BALL, Material.FLINT, Material.AMETHYST_SHARD, Material.GOLD_NUGGET,
            Material.COAL, Material.RAW_COPPER, Material.QUARTZ
    };

    private static final String[] SHERD_NAMES = {
            "HEART_POTTERY_SHERD", "SKULL_POTTERY_SHERD", "PRIZE_POTTERY_SHERD", "ANGLER_POTTERY_SHERD",
            "ARMS_UP_POTTERY_SHERD", "BLADE_POTTERY_SHERD", "BREWER_POTTERY_SHERD", "BURN_POTTERY_SHERD",
            "DANGER_POTTERY_SHERD", "EXPLORER_POTTERY_SHERD", "FRIEND_POTTERY_SHERD", "HOWL_POTTERY_SHERD",
            "MINER_POTTERY_SHERD", "MOURNER_POTTERY_SHERD", "PLENTY_POTTERY_SHERD", "SHEAF_POTTERY_SHERD"
    };

    private final RoyRPGPlugin plugin;

    public ExcavatorAbility(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!JobSupport.isShovel(tool.getType())) {
            return;
        }
        Material type = block.getType();
        if (!PlacedBlockCache.isExcavationMaterial(type)) {
            return;
        }
        boolean placed = plugin.placedBlockCache().isPlaced(block);
        JobService jobs = plugin.jobService();

        if (AREA_DIGGING.get()) {
            if (!placed) {
                jobs.addXp(player, JobType.EXCAVATOR, plugin.rpgConfig().jobXp("area-excavate", 2));
            }
            return;
        }
        if (!placed) {
            jobs.addXp(player, JobType.EXCAVATOR, plugin.rpgConfig().jobXp("excavate", 5));
            // Lv.5 보물 발굴 (비경제 보상 위주)
            if (jobs.activeAt(player, JobType.EXCAVATOR, 5)
                    && Math.random() < plugin.rpgConfig().jobDouble("excavator", "treasure-chance", 0.15)) {
                Material treasure = TREASURE[(int) (Math.random() * TREASURE.length)];
                JobSupport.dropAt(block, new ItemStack(treasure));
                // 0.3.0 가시성: 액션바 + 가볍게 반짝임 + 효과음
                JobFeedback.proc(plugin, player, "job-feedback-treasure",
                        Map.of("item", JobFeedback.itemName(treasure)), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.3f,
                        block.getLocation().add(0.5, 0.5, 0.5));
            }
            // Lv.10 희귀 고고학·장식 테이블
            if (jobs.activeAt(player, JobType.EXCAVATOR, 10)
                    && Math.random() < plugin.rpgConfig().jobDouble("excavator", "rare-chance", 0.02)) {
                grantRare(player, block);
            }
        }
        // Lv.8 3×3 범위 파기 (Shift + 삽)
        if (player.isSneaking() && jobs.activeAt(player, JobType.EXCAVATOR, 8) && !placed) {
            areaDig(player, block, tool);
        }
    }

    private void areaDig(Player player, Block base, ItemStack tool) {
        if (ProtectionGuard.isProtected(plugin, base)) {
            Msg.actionBar(player, plugin, "job-chop-protected", Map.of());
            return;
        }
        int radius = plugin.rpgConfig().jobInt("excavator", "area-radius", 1);
        List<Block> targets = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                Block block = base.getRelative(dx, 0, dz);
                if (!PlacedBlockCache.isExcavationMaterial(block.getType())) {
                    continue;
                }
                if (plugin.placedBlockCache().isPlaced(block) || ProtectionGuard.isProtected(plugin, block)) {
                    continue;
                }
                targets.add(block);
            }
        }
        for (Block block : targets) {
            if (!JobSupport.canConsume(tool, 1)) {
                player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
                break;
            }
            AREA_DIGGING.set(Boolean.TRUE);
            try {
                block.breakNaturally(tool);
            } finally {
                AREA_DIGGING.set(Boolean.FALSE);
            }
            if (!JobSupport.consumeDurability(player, tool, 1)) {
                player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
                break;
            }
        }
    }

    private void grantRare(Player player, Block block) {
        double coinChance = plugin.rpgConfig().jobDouble("excavator", "rare-coin-chance", 0.25);
        if (Math.random() < coinChance) {
            int granted = plugin.jobService().grantJobCoins(player, 1);
            if (granted > 0) {
                Msg.send(player, plugin, "job-rare-found", Map.of("item", "출석 코인 주머니 +1"));
                JobFeedback.proc(plugin, player, "job-rare-found", Map.of("item", "출석 코인 주머니 +1"),
                        Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, block.getLocation().add(0.5, 0.5, 0.5));
                return;
            }
        }
        if (Math.random() < 0.35) {
            // 칭호 토큰 (비경제 장식 보상)
            ItemStack token = new ItemStack(Material.PAPER);
            ItemMeta meta = token.getItemMeta();
            if (meta != null) {
                meta.displayName(Msg.parse("<gradient:#fbbf24:#f472b6><bold>고고학 칭호 토큰</bold></gradient>", Map.of()));
                meta.lore(List.of(Msg.parse("<gray>희귀 발굴 보상으로 얻은 장식 토큰</gray>", Map.of())));
                meta.setEnchantmentGlintOverride(Boolean.TRUE);
                meta.getPersistentDataContainer().set(plugin.key("title_token"), org.bukkit.persistence.PersistentDataType.STRING, "archaeologist");
                token.setItemMeta(meta);
            }
            JobSupport.dropAt(block, token);
            Msg.send(player, plugin, "job-rare-found", Map.of("item", "고고학 칭호 토큰"));
            JobFeedback.proc(plugin, player, "job-rare-found", Map.of("item", "고고학 칭호 토큰"),
                    Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, block.getLocation().add(0.5, 0.5, 0.5));
            return;
        }
        List<Material> sherds = new ArrayList<>();
        for (String name : SHERD_NAMES) {
            Material sherd = Material.matchMaterial(name);
            if (sherd != null) {
                sherds.add(sherd);
            }
        }
        if (!sherds.isEmpty()) {
            Material sherd = sherds.get((int) (Math.random() * sherds.size()));
            JobSupport.dropAt(block, new ItemStack(sherd));
            Msg.send(player, plugin, "job-rare-found", Map.of("item", "희귀 도자기 파편"));
            JobFeedback.proc(plugin, player, "job-rare-found", Map.of("item", "희귀 도자기 파편"),
                    Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, block.getLocation().add(0.5, 0.5, 0.5));
        }
    }
}
