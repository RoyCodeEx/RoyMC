package com.roy.royrpg.job;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** 낚시꾼(낚싯대): Lv.3 입질 단축 / Lv.5 이중 입질 / Lv.8 보물 확률↑ / Lv.10 희귀 어획. */
public final class FisherAbility implements Listener {
    private static final Material[] TREASURE = {
            Material.NAUTILUS_SHELL, Material.LILY_PAD, Material.LEATHER, Material.BOWL,
            Material.AMETHYST_SHARD, Material.QUARTZ, Material.GLOW_INK_SAC
    };

    private final RoyRPGPlugin plugin;

    public FisherAbility(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onFish(PlayerFishEvent event) {
        org.bukkit.entity.Player player = event.getPlayer();
        if (!JobSupport.isFishingRod(player.getInventory().getItemInMainHand().getType())) {
            return;
        }
        JobService jobs = plugin.jobService();

        if (event.getState() == PlayerFishEvent.State.FISHING) {
            if (jobs.passiveUnlocked(player, JobType.FISHER, 3)) {
                applyBiteReduction(event.getHook());
            }
            return;
        }
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH) {
            return;
        }
        ItemStack caught = null;
        if (event.getCaught() instanceof Item item) {
            caught = item.getItemStack().clone();
        }
        jobs.addXp(player, JobType.FISHER, plugin.rpgConfig().jobXp("fish", 10));
        plugin.questService().onFishing(player);
        if (caught == null) {
            return;
        }
        // Lv.5 이중 입질
        if (jobs.activeAt(player, JobType.FISHER, 5)
                && Math.random() < plugin.rpgConfig().jobDouble("fisher", "double-catch-chance", 0.20)) {
            player.getWorld().dropItemNaturally(player.getLocation(), caught.clone());
            // 0.3.0 가시성: 액션바(기존) + 효과음 + 반짝임 파티클
            JobFeedback.procRaw(plugin, player, "<aqua>이중 입질!</aqua> <gray>물고기가 한 마리 더 걸렸습니다.</gray>", Map.of(),
                    Sound.ENTITY_FISHING_BOBBER_SPLASH, 1.4f, player.getLocation().add(0, 1.0, 0));
        }
        // Lv.8 보물 확률↑
        if (jobs.activeAt(player, JobType.FISHER, 8)
                && Math.random() < plugin.rpgConfig().jobDouble("fisher", "treasure-bonus-chance", 0.10)) {
            Material treasure = TREASURE[(int) (Math.random() * TREASURE.length)];
            player.getWorld().dropItemNaturally(player.getLocation(), new ItemStack(treasure));
            JobFeedback.procRaw(plugin, player, "<aqua>보물 발견!</aqua> <gray>" + JobFeedback.itemName(treasure) + "</gray>", Map.of(),
                    Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.3f, player.getLocation().add(0, 1.0, 0));
        }
        // Lv.10 희귀 어획 (비경제 우선 + 코인 드롭 시 일일 캡)
        if (jobs.activeAt(player, JobType.FISHER, 10)
                && Math.random() < plugin.rpgConfig().jobDouble("fisher", "rare-chance", 0.03)) {
            grantRareCatch(player);
        }
    }

    private void applyBiteReduction(FishHook hook) {
        if (hook == null) {
            return;
        }
        double multiplier = plugin.rpgConfig().jobDouble("fisher", "bite-time-multiplier", 0.75);
        try {
            int minWait = hook.getMinWaitTime();
            int maxWait = hook.getMaxWaitTime();
            hook.setWaitTime(Math.max(1, (int) Math.round(minWait * multiplier)),
                    Math.max(2, (int) Math.round(maxWait * multiplier)));
            int minLure = hook.getMinLureTime();
            int maxLure = hook.getMaxLureTime();
            hook.setLureTime(Math.max(1, (int) Math.round(minLure * multiplier)),
                    Math.max(2, (int) Math.round(maxLure * multiplier)));
        } catch (RuntimeException ex) {
            // 일부 서버 구현에서 시간 설정이 지원되지 않으면 조용히 무시합니다.
        }
    }

    private void grantRareCatch(org.bukkit.entity.Player player) {
        double coinChance = plugin.rpgConfig().jobDouble("fisher", "rare-coin-chance", 0.30);
        if (Math.random() < coinChance) {
            int granted = jobsCoins(player);
            if (granted > 0) {
                Msg.send(player, plugin, "job-rare-found", Map.of("item", "출석 코인 주머니 +1"));
                JobFeedback.proc(plugin, player, "job-rare-found", Map.of("item", "출석 코인 주머니 +1"),
                        Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, player.getLocation().add(0, 1.0, 0));
                return;
            }
        }
        if (Math.random() < 0.4) {
            ItemStack token = new ItemStack(Material.PAPER);
            ItemMeta meta = token.getItemMeta();
            if (meta != null) {
                meta.displayName(Msg.parse("<gradient:#38bdf8:#a78bfa><bold>어부 칭호 토큰</bold></gradient>", Map.of()));
                meta.lore(java.util.List.of(Msg.parse("<gray>희귀 어획 보상으로 얻은 장식 토큰</gray>", Map.of())));
                meta.setEnchantmentGlintOverride(Boolean.TRUE);
                meta.getPersistentDataContainer().set(plugin.key("title_token"),
                        org.bukkit.persistence.PersistentDataType.STRING, "angler");
                token.setItemMeta(meta);
            }
            player.getWorld().dropItemNaturally(player.getLocation(), token);
            Msg.send(player, plugin, "job-rare-found", Map.of("item", "어부 칭호 토큰"));
            JobFeedback.proc(plugin, player, "job-rare-found", Map.of("item", "어부 칭호 토큰"),
                    Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, player.getLocation().add(0, 1.0, 0));
            return;
        }
        Material rare = Math.random() < 0.25 ? Material.HEART_OF_THE_SEA : Material.NAUTILUS_SHELL;
        player.getWorld().dropItemNaturally(player.getLocation(), new ItemStack(rare));
        Msg.send(player, plugin, "job-rare-found", Map.of("item", rare.name()));
        JobFeedback.proc(plugin, player, "job-rare-found", Map.of("item", rare.name()),
                Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, player.getLocation().add(0, 1.0, 0));
    }

    private int jobsCoins(org.bukkit.entity.Player player) {
        return plugin.jobService().grantJobCoins(player, 1);
    }
}
