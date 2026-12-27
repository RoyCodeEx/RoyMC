package com.roy.royrpg.hud;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.skill.SkillEffects;
import com.roy.royrpg.util.Msg;
import java.time.Duration;
import java.util.Map;
import net.kyori.adventure.title.Title;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/**
 * 0.4.0 레벨업 순간 연출 — 중앙 타이틀 + 축하 사운드 + 파티클.
 * <ul>
 *   <li>제목: {@code 레벨 업!} / 부제: {@code {대상} Lv.{N} 달성! · [검기] 해금}</li>
 *   <li>사운드: 일반 {@code ENTITY_PLAYER_LEVELUP}, 마스터(직업 Lv.10 / 무기 Lv.12 2번째 스킬)는
 *       {@code UI_TOAST_CHALLENGE_COMPLETE}</li>
 *   <li>파티클: {@code TOTEM_OF_UNDYING} + {@code FIREWORK}</li>
 * </ul>
 * 모든 문구·시간은 {@code levelup.*} 설정으로 바꿀 수 있습니다.
 */
public final class LevelUpEffects {
    private LevelUpEffects() {
    }

    public static void weaponLevelUp(RoyRPGPlugin plugin, Player player, String categoryName, int level,
                                     String unlockSkillName, boolean grand) {
        String unlock = unlockSkillName == null || unlockSkillName.isBlank() ? "" : "[" + unlockSkillName + "] 해금";
        show(plugin, player, categoryName, level, unlock, grand);
    }

    public static void jobLevelUp(RoyRPGPlugin plugin, Player player, String jobName, int level,
                                  String unlockDescription, boolean mastered) {
        String unlock = unlockDescription == null || unlockDescription.isBlank() ? "" : "[" + unlockDescription + "] 해금";
        show(plugin, player, jobName, level, unlock, mastered || level >= plugin.rpgConfig().jobMaxLevel());
    }

    public static void show(RoyRPGPlugin plugin, Player player, String targetName, int level, String unlockLabel, boolean grand) {
        if (plugin == null || player == null || !player.isOnline()) {
            return;
        }
        if (!plugin.rpgConfig().levelUpEnabled()) {
            return;
        }
        var cfg = plugin.getConfig();
        String titleRaw = cfg.getString("levelup.title", "<gold><bold>레벨 업!</bold></gold>");
        String subtitleRaw = cfg.getString("levelup.subtitle", "<white>{name} Lv.{level} 달성!</white>{unlock}");
        String unlockRaw = cfg.getString("levelup.unlock-format", " <aqua>· [{unlock}] 해금</aqua>");
        String unlockText = unlockLabel == null || unlockLabel.isBlank()
                ? ""
                : unlockRaw.replace("{unlock}", unlockLabel);
        String subtitle = subtitleRaw
                .replace("{name}", targetName == null ? "" : targetName)
                .replace("{level}", String.valueOf(level))
                .replace("{unlock}", unlockText);
        int fadeIn = Math.max(0, plugin.rpgConfig().levelUpFadeInTicks());
        int stay = Math.max(1, plugin.rpgConfig().levelUpStayTicks());
        int fadeOut = Math.max(0, plugin.rpgConfig().levelUpFadeOutTicks());
        Title title = Title.title(
                Msg.parse(titleRaw, Map.of()),
                Msg.parse(subtitle, Map.of()),
                Title.Times.times(Duration.ofMillis(fadeIn * 50L), Duration.ofMillis(stay * 50L), Duration.ofMillis(fadeOut * 50L)));
        player.showTitle(title);
        player.playSound(player.getLocation(),
                grand ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
        if (player.getWorld() != null) {
            var at = player.getLocation().add(0, 1.0, 0);
            SkillEffects.safe(player.getWorld(), Particle.TOTEM_OF_UNDYING, at, 20, 0.5, 0.6, 0.5, 0.05);
            SkillEffects.safe(player.getWorld(), Particle.FIREWORK, at, 12, 0.4, 0.5, 0.4, 0.05);
        }
    }
}
