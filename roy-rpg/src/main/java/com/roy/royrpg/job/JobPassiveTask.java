package com.roy.royrpg.job;

import com.roy.royrpg.RoyRPGPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/** 광부 Lv.3(활성) · 발굴가 Lv.3(편의 패시브) 채굴 속도 증가를 Haste로 적용합니다. */
public final class JobPassiveTask {
    private final RoyRPGPlugin plugin;
    private BukkitTask task;

    public JobPassiveTask(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void tick() {
        JobService jobs = plugin.jobService();
        int minerLevel = plugin.rpgConfig().jobInt("miner", "speed-bonus-active-level", 3);
        int excavatorLevel = plugin.rpgConfig().jobInt("excavator", "speed-bonus-active-level", 3);
        for (Player player : Bukkit.getOnlinePlayers()) {
            ItemStack main = player.getInventory().getItemInMainHand();
            boolean haste = false;
            if (JobSupport.isPickaxe(main.getType()) && jobs.activeAt(player, JobType.MINER, minerLevel)) {
                haste = true;
            }
            if (JobSupport.isShovel(main.getType()) && jobs.passiveUnlocked(player, JobType.EXCAVATOR, excavatorLevel)) {
                haste = true;
            }
            if (haste) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 45, 0, true, false, false));
            }
        }
    }
}
