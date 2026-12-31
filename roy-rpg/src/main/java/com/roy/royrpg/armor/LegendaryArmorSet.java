package com.roy.royrpg.armor;

import com.roy.royrpg.ego.EgoWeapon;
import java.util.Locale;

/**
 * 0.15.0 전설 방어구 4세트 정의 — 세트마다 보스 1종 · 전용 재료 1종 · 짝꿍 에고 무기 1종과 짝을 이룹니다.
 *
 * <ul>
 *   <li>{@code flame} — <b>염화의 갑옷</b> · 보스 ignis · 재료 {@code ember_core}(염화의 핵) · 짝꿍 {@code [에고] 적염도}</li>
 *   <li>{@code earth} — <b>거신의 갑옷</b> · 보스 gigantos · 재료 {@code colossus_heart}(거신의 심장) · 짝꿍 {@code [에고] 진천}</li>
 *   <li>{@code storm} — <b>뇌신의 갑옷</b> · 보스 ragnar · 재료 {@code storm_essence}(뇌신의 정수) · 짝꿍 {@code [에고] 천뢰부}</li>
 *   <li>{@code frost} — <b>설원의 갑옷</b> · 보스 nivea · 재료 {@code frost_crystal}(빙결의 결정) · 짝꿍 {@code [에고] 빙월궁}</li>
 * </ul>
 *
 * <p>세트 효과(0.15.0): 2셋 / 3셋 / 4셋 모두 아래 문구 그대로 구현됩니다 —
 * flame 2셋 화염 저항 · 3셋 최대 체력 +2 · 4셋 적염도 화염 스킬 피해 +15%,
 * earth 2셋 넉백 저항 +0.4 · 3셋 최대 체력 +4 · 4셋 진천 충격파 범위·피해 +20%,
 * storm 2셋 낙뢰 면역 + 이동속도 +5% · 3셋 최대 체력 +2 · 4셋 천뢰부 연쇄 번개 +1타,
 * frost 2셋 동상·둔화 면역 · 3셋 최대 체력 +2 · 4셋 빙월궁 결빙·서리 지속 +50%.</p>
 */
public enum LegendaryArmorSet {
    FLAME("flame", "염화의 갑옷",
            "<gradient:#fb923c:#dc2626><bold>염화의 갑옷</bold></gradient>",
            "ignis", "ember_core", "염화의 핵", EgoWeapon.FLAME_SWORD,
            "화염 저항", "최대 체력 +2", "적염도 화염 스킬 피해 +15%",
            "#FF4500", "\uD83D\uDD25"),
    EARTH("earth", "거신의 갑옷",
            "<gradient:#fde68a:#a16207><bold>거신의 갑옷</bold></gradient>",
            "gigantos", "colossus_heart", "거신의 심장", EgoWeapon.JINCHEON,
            "넉백 저항 +0.4", "최대 체력 +4", "진천 충격파 범위·피해 +20%",
            "#D6B25E", "\uD83E\uDEA8"),
    STORM("storm", "뇌신의 갑옷",
            "<gradient:#7ce8ff:#2563eb><bold>뇌신의 갑옷</bold></gradient>",
            "ragnar", "storm_essence", "뇌신의 정수", EgoWeapon.THUNDER_AXE,
            "낙뢰 면역 + 이동속도 +5%", "최대 체력 +2", "천뢰부 연쇄 번개 +1타",
            "#7CE8FF", "\u26A1"),
    FROST("frost", "설원의 갑옷",
            "<gradient:#e0f2fe:#38bdf8><bold>설원의 갑옷</bold></gradient>",
            "nivea", "frost_crystal", "빙결의 결정", EgoWeapon.FROST_BOW,
            "동상·둔화 면역", "최대 체력 +2", "빙월궁 결빙·서리 지속 +50%",
            "#7DD3FC", "\u2744");

    private final String id;
    private final String displayName;
    private final String displayNameMini;
    private final String bossId;
    private final String materialId;
    private final String materialName;
    private final EgoWeapon linkedEgo;
    private final String twoSetBonus;
    private final String threeSetBonus;
    private final String fourSetBonus;
    private final String auraHex;
    private final String emoji;

    LegendaryArmorSet(String id, String displayName, String displayNameMini, String bossId,
                      String materialId, String materialName, EgoWeapon linkedEgo,
                      String twoSetBonus, String threeSetBonus, String fourSetBonus,
                      String auraHex, String emoji) {
        this.id = id;
        this.displayName = displayName;
        this.displayNameMini = displayNameMini;
        this.bossId = bossId;
        this.materialId = materialId;
        this.materialName = materialName;
        this.linkedEgo = linkedEgo;
        this.twoSetBonus = twoSetBonus;
        this.threeSetBonus = threeSetBonus;
        this.fourSetBonus = fourSetBonus;
        this.auraHex = auraHex;
        this.emoji = emoji;
    }

    /** 세트 ID (flame | earth | storm | frost) — PDC · item_model · equipment asset_id 값. */
    public String id() {
        return id;
    }

    /** 색 없는 표시 이름 (염화의 갑옷). */
    public String displayName() {
        return displayName;
    }

    /** 색 입힌 표시 이름 (MiniMessage). */
    public String displayNameMini() {
        return displayNameMini;
    }

    /** 짝 보스 ID (ignis | gigantos | ragnar | nivea). */
    public String bossId() {
        return bossId;
    }

    /** 해당 보스 전용 재료 ID (ember_core | colossus_heart | storm_essence | frost_crystal). */
    public String materialId() {
        return materialId;
    }

    /** 재료 평문 이름 (염화의 핵 …). */
    public String materialName() {
        return materialName;
    }

    /** 짝꿍 에고 무기. */
    public EgoWeapon linkedEgo() {
        return linkedEgo;
    }

    public String linkedEgoId() {
        return linkedEgo.id();
    }

    /** 4세트 풀셋 전용 오라 파티클 주 색상 (#RRGGBB). */
    public String auraHex() {
        return auraHex;
    }

    public String emoji() {
        return emoji;
    }

    public String twoSetBonus() {
        return twoSetBonus;
    }

    public String threeSetBonus() {
        return threeSetBonus;
    }

    public String fourSetBonus() {
        return fourSetBonus;
    }

    /** 3세트 최대 체력 보너스 수치(하트 단위 = HP) — flame 2 · earth 4 · storm 2 · frost 2. */
    public double threeSetMaxHealthBonus() {
        return this == EARTH ? 4.0 : 2.0;
    }

    public static LegendaryArmorSet byIdOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        for (LegendaryArmorSet set : values()) {
            if (set.id.equals(lower)) {
                return set;
            }
        }
        return null;
    }

    public static LegendaryArmorSet byId(String raw) {
        LegendaryArmorSet set = byIdOrNull(raw);
        return set == null ? FLAME : set;
    }

    /** 보스 ID(ignis·gigantos·ragnar·nivea)로 그 보스 테마의 세트를 찾습니다 (없으면 null). */
    public static LegendaryArmorSet byBossIdOrNull(String bossId) {
        if (bossId == null || bossId.isBlank()) {
            return null;
        }
        String lower = bossId.trim().toLowerCase(Locale.ROOT);
        for (LegendaryArmorSet set : values()) {
            if (set.bossId.equals(lower)) {
                return set;
            }
        }
        return null;
    }

    /** 세트 ID 별칭 (flame/불/염화 · earth/대지/거신 · storm/번개/뇌신 · frost/얼음/설원). */
    public static LegendaryArmorSet resolveAlias(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "flame", "fire", "염화", "불", "적염", "ignis" -> FLAME;
            case "earth", "대지", "거신", "바위", "gigantos" -> EARTH;
            case "storm", "thunder", "번개", "뇌신", "ragnar" -> STORM;
            case "frost", "ice", "얼음", "설원", "nivea" -> FROST;
            default -> null;
        };
    }
}
