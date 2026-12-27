package com.roy.royrpg.job;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.skill.SkillEffects;
import com.roy.royrpg.util.Msg;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/**
 * 0.3.0 확률/패시브 발동 가시성 강화 — 짧은 액션바 + 가벼운 효과음 + 반짝임 파티클.
 * 모두 {@code jobs.feedback.enabled}(기본 true)로 한 번에 끌 수 있습니다.
 */
public final class JobFeedback {
    private JobFeedback() {
    }

    public static boolean enabled(RoyRPGPlugin plugin) {
        return plugin == null || plugin.rpgConfig().jobBoolean("feedback", "enabled", true);
    }

    /** 새 발동 알림(액션바 + 소리 + 파티클)을 모두 {@code jobs.feedback.enabled}로 제어합니다. */
    public static void proc(RoyRPGPlugin plugin, Player player, String messageKey, Map<String, String> placeholders,
                            Sound sound, float pitch, Location at) {
        if (player == null || !player.isOnline() || !enabled(plugin)) {
            return;
        }
        Msg.actionBar(player, plugin, messageKey, placeholders);
        effects(player, sound, pitch, at);
    }

    /**
     * 기존부터 액션바를 보여 주던 알림(낚시꾼 이중 입질·보물): 액션바는 항상,
     * 소리·파티클은 {@code jobs.feedback.enabled}일 때만 추가합니다.
     */
    public static void procRaw(RoyRPGPlugin plugin, Player player, String template, Map<String, String> placeholders,
                               Sound sound, float pitch, Location at) {
        if (player == null || !player.isOnline()) {
            return;
        }
        Msg.actionBarRaw(player, template, placeholders);
        if (enabled(plugin)) {
            effects(player, sound, pitch, at);
        }
    }

    private static void effects(Player player, Sound sound, float pitch, Location at) {
        if (sound != null) {
            player.playSound(player.getLocation(), sound, 0.8f, pitch);
        }
        Location sparkle = at == null ? player.getLocation().add(0, 1.0, 0) : at;
        SkillEffects.safe(player.getWorld(), Particle.HAPPY_VILLAGER, sparkle, 6, 0.25, 0.25, 0.25, 0.02);
        SkillEffects.safe(player.getWorld(), Particle.END_ROD, sparkle, 4, 0.2, 0.25, 0.2, 0.01);
    }

    /** 메시지용 아이템 표시 이름(예: IRON_ORE → iron ore). */
    public static String itemName(Material material) {
        if (material == null) {
            return "";
        }
        return material.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}
