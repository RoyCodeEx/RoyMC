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
    /**
     * 0.2.2 처치 보상 플래그 — "1"(기본) 이면 처치 시 전용 재료 지급, "0" 이면 지급하지 않음
     * (무한의 탑 보스는 RoyRPG가 파티원에게 개별 지급).
     */
    public static final NamespacedKey PDC_DROP_REWARD = new NamespacedKey("roymc", "drop_reward");
    /** 0.2.2 별칭(호환용): PDC_BOSS 가 없는 경우에만 읽는 보스 ID 키. */
    public static final NamespacedKey PDC_BOSS_ALIAS = new NamespacedKey("roymc", "mob_boss_id");
    /**
     * 0.3.0 보스 등급 — {@code "true"}(진(眞) 보스) 또는 {@code "normal"}(일반 보스).
     * 청크 언로드·재시작·리로드로 active 맵이 비워진 뒤 처치해도 진 보스 확정 보상(에고 무기)을 복원하기 위해 PDC 에 저장합니다.
     */
    public static final NamespacedKey PDC_TIER = new NamespacedKey("roymc", "mob_tier");

    private BossKeys() {
    }
}
