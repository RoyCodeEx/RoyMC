package com.roy.royrpg.combat;

import com.roy.royrpg.RoyRPGPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.util.Vector;

/**
 * 승천·견인 인챈트 공용 1틱 지연 속도 적용기.
 * EntityDamageByEntityEvent 처리 중 바로 setVelocity를 부르면 바닐라 공격 넉백이 즉시 덮어쓰므로
 * 1틱 뒤에 적용합니다.
 */
public final class CombatImpulse {
    private CombatImpulse() {
    }

    public static void scheduleOneTickLater(RoyRPGPlugin plugin, Entity target, Vector velocity, Runnable afterApply) {
        if (plugin == null || target == null || velocity == null) {
            return;
        }
        final Vector applied = velocity.clone();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!target.isValid() || target.isDead()) {
                return;
            }
            target.setVelocity(applied);
            if (afterApply != null) {
                afterApply.run();
            }
        }, 1L);
    }
}
