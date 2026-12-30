package com.roy.royvisual.ego;

import com.roy.royrpg.api.event.RoyEgoEnhanceEvent;
import com.roy.royrpg.api.event.RoyEgoSkillEvent;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** 에고 스킬·강화 연출. 개인 토글은 플러그인 본체에서 주입받아 존중한다. */
public final class EgoVisualListener implements Listener {
    private final java.util.function.ToIntFunction<Player> toggle;
    public EgoVisualListener(java.util.function.ToIntFunction<Player> toggle) { this.toggle = toggle; }

    @EventHandler
    public void onSkill(RoyEgoSkillEvent event) {
        Player p = event.getPlayer();
        int t = toggle.applyAsInt(p);
        if (t == 0) return;
        Particle particle = switch (event.getEgoId()) {
            case "flame_sword" -> Particle.FLAME;
            case "thunder_axe" -> Particle.ELECTRIC_SPARK;
            case "frost_bow" -> Particle.SNOWFLAKE;
            case "god_eater" -> Particle.SMOKE;
            default -> Particle.CRIT;
        };
        int count = (t == 1 ? 60 : 20) + event.getLevel() * 15;
        p.spawnParticle(particle, event.getOrigin().add(0, 1, 0), count, 1.2, 0.8, 1.2, 0.06);
    }

    @EventHandler
    public void onEnhance(RoyEgoEnhanceEvent event) {
        Player p = event.getPlayer();
        int t = toggle.applyAsInt(p);
        if (t == 0) return;
        Particle particle = event.isSuccess() ? Particle.FIREWORK : Particle.SMOKE;
        int count = t == 1 ? 120 : 40;
        p.spawnParticle(particle, p.getLocation().add(0, 1.5, 0), count, 1.0, 1.0, 1.0, 0.08);
    }
}
