package com.roy.royrpg.combat;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * 0.3.0 스킬·2차 인챈트 피해 적용 공통 헬퍼.
 * 무적 프레임(noDamageTicks)을 초기화한 뒤 시전자를 공격자로 {@code target.damage(amount, source)}를 호출합니다.
 * (자동 검증에서는 {@link #setApplierForTesting}로 피해 적용을 기록용 구현으로 바꿔 금액·대상을 확인합니다.)
 */
public final class SkillDamage {
    /** 피해 적용 구현. 기본값은 {@code target.damage(amount, source)}. */
    @FunctionalInterface
    public interface Applier {
        void damage(LivingEntity target, double amount, Player source);
    }

    private static final Applier DEFAULT = (target, amount, source) -> target.damage(amount, source);
    private static volatile Applier applier = DEFAULT;

    private SkillDamage() {
    }

    public static void deal(LivingEntity target, double amount, Player source) {
        if (target == null || source == null || amount <= 0) {
            return;
        }
        target.setNoDamageTicks(0);
        applier.damage(target, amount, source);
    }

    /** 자동 검증용 구현 교체. null이면 기본 동작({@code target.damage(amount, source)})으로 되돌립니다. */
    public static void setApplierForTesting(Applier override) {
        applier = override == null ? DEFAULT : override;
    }

    public static boolean isDefaultApplier() {
        return applier == DEFAULT;
    }
}
