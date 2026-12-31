package com.roy.roymob.boss;

import java.util.Locale;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.entity.EntityType;

/**
 * RoyMob 보스 4종 정의 — 모두 <b>동급 기본 스펙</b>(무기별 계급 없음).
 *
 * <ul>
 *   <li>{@code ignis} — 염화의 군주 이그니스 (화염 · WITHER_SKELETON · 빨강 보스바 · 강화재료 염화의 핵 → 적염도)</li>
 *   <li>{@code gigantos} — 대지의 거신 기간토스 (대지 · IRON_GOLEM · 노랑 보스바 · 거신의 심장 → 진천)</li>
 *   <li>{@code ragnar} — 뇌신 라그나르 (번개 · VINDICATOR · 파랑 보스바 · 뇌신의 정수 → 천뢰부)</li>
 *   <li>{@code nivea} — 설원의 여왕 니베아 (얼음 · STRAY · 흰색 보스바 · 빙결의 결정 → 빙월궁)</li>
 * </ul>
 */
public enum BossType {
    IGNIS("ignis", "염화의 군주 이그니스", EntityType.WITHER_SKELETON, BossBar.Color.RED,
            "ember_core", "flame_sword"),
    GIGANTOS("gigantos", "대지의 거신 기간토스", EntityType.IRON_GOLEM, BossBar.Color.YELLOW,
            "colossus_heart", "jincheon"),
    RAGNAR("ragnar", "뇌신 라그나르", EntityType.VINDICATOR, BossBar.Color.BLUE,
            "storm_essence", "thunder_axe"),
    NIVEA("nivea", "설원의 여왕 니베아", EntityType.STRAY, BossBar.Color.WHITE,
            "frost_crystal", "frost_bow");

    private final String id;
    private final String defaultName;
    private final EntityType defaultEntity;
    private final BossBar.Color defaultBarColor;
    private final String defaultMaterialId;
    private final String egoWeaponId;

    BossType(String id, String defaultName, EntityType defaultEntity, BossBar.Color defaultBarColor,
             String defaultMaterialId, String egoWeaponId) {
        this.id = id;
        this.defaultName = defaultName;
        this.defaultEntity = defaultEntity;
        this.defaultBarColor = defaultBarColor;
        this.defaultMaterialId = defaultMaterialId;
        this.egoWeaponId = egoWeaponId;
    }

    public String id() {
        return id;
    }

    public String defaultName() {
        return defaultName;
    }

    public EntityType defaultEntity() {
        return defaultEntity;
    }

    public BossBar.Color defaultBarColor() {
        return defaultBarColor;
    }

    public String defaultMaterialId() {
        return defaultMaterialId;
    }

    /** 이 보스의 전용 강화재료로 강화하는 에고 무기 ID (ignis→flame_sword …). */
    public String egoWeaponId() {
        return egoWeaponId;
    }

    public static BossType byIdOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        for (BossType type : values()) {
            if (type.id.equals(lower)) {
                return type;
            }
        }
        return null;
    }

    /** 재료 ID(예: ember_core)로 보스를 찾습니다 (기본 매핑). */
    public static BossType byDefaultMaterialOrNull(String materialId) {
        if (materialId == null || materialId.isBlank()) {
            return null;
        }
        String lower = materialId.trim().toLowerCase(Locale.ROOT);
        for (BossType type : values()) {
            if (type.defaultMaterialId.equals(lower)) {
                return type;
            }
        }
        return null;
    }

    /** 에고 무기 ID로 그 무기의 전용 강화재료를 주는 보스를 찾습니다 (없으면 null — 갓이터). */
    public static BossType byEgoWeaponOrNull(String egoId) {
        if (egoId == null || egoId.isBlank()) {
            return null;
        }
        String lower = egoId.trim().toLowerCase(Locale.ROOT);
        for (BossType type : values()) {
            if (type.egoWeaponId.equals(lower)) {
                return type;
            }
        }
        return null;
    }
}
