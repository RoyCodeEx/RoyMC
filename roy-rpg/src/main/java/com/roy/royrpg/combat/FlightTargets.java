package com.roy.royrpg.combat;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Ghast;
import org.bukkit.entity.Phantom;

/**
 * Paper 26.3에서 deprecated(forRemoval)된 org.bukkit.entity.Flying 대체 비행 대상 판정.
 * 0.1.0의 Flying 구현체와 동일하게 Ghast·Phantom을 비행 대상으로 봅니다.
 */
public final class FlightTargets {
    private FlightTargets() {
    }

    public static boolean isFlying(Entity entity) {
        return entity instanceof Ghast || entity instanceof Phantom;
    }
}
