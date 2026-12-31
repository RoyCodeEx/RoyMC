package com.roy.roymob.boss;

import org.bukkit.NamespacedKey;

/** RoyMob PDC 키 모음 (모두 roymc: 네임스페이스). */
public final class BossKeys {
    /** 보스 엔티티 표식 = 보스 ID (ignis | gigantos | ragnar | nivea). */
    public static final NamespacedKey PDC_BOSS = new NamespacedKey("roymc", "mob_boss");
    /** 보스 인스턴스 UUID. */
    public static final NamespacedKey PDC_BOSS_UID = new NamespacedKey("roymc", "mob_boss_uid");
    /** 소환 출처 (command | field | tower). */
    public static final NamespacedKey PDC_SOURCE = new NamespacedKey("roymc", "mob_source");
    /** 임시 연출용 낙하 암석 표식 (착지 시 블록 설치 취소용). */
    public static final NamespacedKey PDC_MOB_FALLING = new NamespacedKey("roymc", "mob_falling_block");
    /** 보스 투사체 표식 (얼음 창 등). */
    public static final NamespacedKey PDC_MOB_PROJECTILE = new NamespacedKey("roymc", "mob_projectile");
    /** 0.2.0 보스 외형 ItemDisplay 표식 — 값 = 보스 ID (기간토스 투구 추적용). */
    public static final NamespacedKey PDC_MOB_EQUIP_DISPLAY = new NamespacedKey("roymc", "mob_equip_display");

    private BossKeys() {
    }
}
