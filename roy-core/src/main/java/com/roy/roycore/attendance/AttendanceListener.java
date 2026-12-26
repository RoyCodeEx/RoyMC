package com.roy.roycore.attendance;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.Text;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Daily login attendance (chat + centered title/sound) and right-click attendance coin deposit. */
public final class AttendanceListener implements Listener {
    private static volatile Map<String, Sound> soundLookup;

    private final RoyCorePlugin plugin;
    private final AttendanceService attendanceService;

    public AttendanceListener(RoyCorePlugin plugin, AttendanceService attendanceService) {
        this.plugin = plugin;
        this.attendanceService = attendanceService;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        AttendanceResult result = attendanceService.processDailyLogin(player);
        if (result.awarded()) {
            long totalCoins = result.dailyCoins() + result.milestoneCoins();
            plugin.configManager().send(player, "attendance-login-reward", Map.of(
                    "coins", String.valueOf(totalCoins),
                    "streak", String.valueOf(result.streak())
            ));
            if (result.hasMilestone()) {
                MilestoneReward milestone = result.milestone();
                if (!milestone.message().isBlank()) {
                    Map<String, String> placeholders = new LinkedHashMap<>();
                    placeholders.put("day", String.valueOf(milestone.day()));
                    placeholders.put("coins", String.valueOf(milestone.bonusCoins()));
                    placeholders.put("streak", String.valueOf(result.streak()));
                    player.sendMessage(plugin.configManager().prefix().append(Text.parse(milestone.message(), placeholders)));
                }
            }
            if (result.autoConvertedGifts() > 0) {
                plugin.configManager().send(player, "attendance-auto-converted", Map.of(
                        "gifts", String.valueOf(result.autoConvertedGifts()),
                        "threshold", String.valueOf(plugin.configManager().getLong("attendance.auto-convert.coins-per-gift", 100L))
                ));
            }
            scheduleAttendanceTitle(player, result);
        }
        int claimed = attendanceService.claimPendingRewards(player);
        if (claimed > 0) {
            plugin.configManager().send(player, "attendance-pending-claimed", Map.of("count", String.valueOf(claimed)));
        }
    }

    /**
     * 1초(20틱) 지연 후 화면 중앙에 대형 출석 완료 타이틀과 효과음을 보여 줍니다.
     * (접속 직후 로딩 중에는 화면이 가려질 수 있어 약간 늦춰 재생)
     */
    private void scheduleAttendanceTitle(Player player, AttendanceResult result) {
        var cfg = plugin.configManager();
        if (!cfg.getBoolean("attendance.login-title.enabled", true)) {
            return;
        }
        int delayTicks = Math.max(0, Math.min(200, cfg.getInt("attendance.login-title.delay-ticks", 20)));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            long totalCoins = result.dailyCoins() + result.milestoneCoins();
            Map<String, String> placeholders = new LinkedHashMap<>();
            placeholders.put("coins", String.valueOf(result.dailyCoins()));
            placeholders.put("totalCoins", String.valueOf(totalCoins));
            placeholders.put("streak", String.valueOf(result.streak()));
            placeholders.put("balance", String.valueOf(result.balance()));
            if (result.hasMilestone()) {
                placeholders.put("day", String.valueOf(result.milestone().day()));
                placeholders.put("bonusCoins", String.valueOf(result.milestone().bonusCoins()));
            }

            String titleRaw = cfg.getString("attendance.login-title.title", "<gold><bold>출석 완료!</bold></gold>");
            String subtitleRaw = cfg.getString("attendance.login-title.subtitle",
                    "<yellow>+{totalCoins} 코인 지급</yellow> <gray>· 연속 {streak}일째</gray>");
            if (result.hasMilestone()) {
                String suffix = cfg.getString("attendance.login-title.milestone-suffix",
                        " <gold>· {day}일 연속 보너스 +{bonusCoins} 코인!</gold>");
                subtitleRaw = subtitleRaw + suffix;
            }
            int fadeIn = Math.max(0, cfg.getInt("attendance.login-title.fade-in-ms", 300));
            int stay = Math.max(0, cfg.getInt("attendance.login-title.stay-ms", 3000));
            int fadeOut = Math.max(0, cfg.getInt("attendance.login-title.fade-out-ms", 700));
            Title title = Title.title(
                    Text.parse(titleRaw, placeholders),
                    Text.parse(subtitleRaw, placeholders),
                    Title.Times.times(Duration.ofMillis(fadeIn), Duration.ofMillis(stay), Duration.ofMillis(fadeOut))
            );
            player.showTitle(title);

            String soundName = result.hasMilestone()
                    ? cfg.getString("attendance.login-title.milestone-sound", "ENTITY_PLAYER_LEVELUP")
                    : cfg.getString("attendance.login-title.sound", "ENTITY_EXPERIENCE_ORB_PICKUP");
            Sound fallback = result.hasMilestone() ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
            Sound sound = resolveSound(soundName, fallback);
            float volume = (float) cfg.getDouble("attendance.login-title.volume", 1.0D);
            float pitch = (float) cfg.getDouble("attendance.login-title.pitch", 1.0D);
            player.playSound(player.getLocation(), sound, volume, pitch);
        }, delayTicks);
    }

    private Sound resolveSound(String name, Sound fallback) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        Map<String, Sound> lookup = soundLookup;
        if (lookup == null) {
            lookup = new HashMap<>();
            for (Sound value : Registry.SOUNDS) {
                lookup.putIfAbsent(value.key().value().toUpperCase(Locale.ROOT).replace('.', '_'), value);
            }
            soundLookup = lookup;
        }
        Sound sound = lookup.get(name.trim().toUpperCase(Locale.ROOT).replace('.', '_'));
        if (sound != null) {
            return sound;
        }
        plugin.getLogger().warning("알 수 없는 효과음 이름 '" + name + "' — 기본값 " + fallback + " 사용.");
        return fallback;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack held = event.getItem();
        if (held == null || !attendanceService.isAttendanceCoin(held)) {
            return;
        }
        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        Player player = event.getPlayer();
        int deposited = attendanceService.depositHeldCoin(player, held);
        if (deposited > 0) {
            plugin.configManager().send(player, "attendance-deposited", Map.of("amount", String.valueOf(deposited)));
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8F, 1.3F);
        } else if (deposited < 0) {
            plugin.configManager().send(player, "attendance-deposit-failed", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
        }
    }
}
