package com.roy.royrpg.enchants;

import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;

/** 0.3.0 2차 인챈트 AoE(화염폭·착지 충격파) 공통 제외 대상 판정. */
public final class EnchantTargets {
    private EnchantTargets() {
    }

    /**
     * 대상이 효과에서 제외되어야 하는지.
     * 시전자 본인·죽은/무효 엔티티·장식 갑옷걸이·길들인 동물·주민(AbstractVillager 포함)·
     * 플레이어(PvP 비허용 시)를 제외합니다.
     */
    public static boolean isExcluded(Entity target, Entity source, boolean allowPvp) {
        if (!(target instanceof LivingEntity living) || target.equals(source)) {
            return true;
        }
        if (living.isDead() || !living.isValid()) {
            return true;
        }
        if (living instanceof ArmorStand) {
            return true;
        }
        if (living instanceof Tameable tameable && tameable.isTamed()) {
            return true;
        }
        if (living instanceof Villager || living instanceof AbstractVillager) {
            return true;
        }
        return living instanceof Player && !allowPvp;
    }
}
