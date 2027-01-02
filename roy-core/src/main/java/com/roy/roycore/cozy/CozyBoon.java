package com.roy.roycore.cozy;

import java.util.Locale;
import org.bukkit.Material;

/**
 * RoyCore 1.8.0 — 아늑함 외출 보너스 4종.
 *
 * <p>현실 시간 05:00 KST 기준 하루 {@code cozy.boon.daily-uses}(기본 2)회, 지속
 * {@code cozy.boon.duration-seconds}(기본 20분=1200초) / Lv.5는 {@code max-tier-duration-seconds}(30분=1800초).
 * Lv.2+ 본인 구역 침대에서 취침 성공으로 충전된 경우에만 선택할 수 있고, {@code XP}는 Lv.5 전용이다.</p>
 */
public enum CozyBoon {
    /** 공격력 +5% (ATTACK_DAMAGE ADD_SCALAR) — 에고·일반 무기 모두 적용. */
    ATTACK("ATTACK", "⚔️ 용기의 발걸음", Material.IRON_SWORD, "공격력 +{value}%"),
    /** 최대 체력 +2.0 HP(1하트) & 받는 피해 -5%. */
    DEFENSE("DEFENSE", "🛡️ 든든한 휴식", Material.SHIELD, "최대 체력 +{hp} HP · 받는 피해 -{value}%"),
    /** 이동속도 +5% & 허기 감소 -20%. */
    MOBILITY("MOBILITY", "💨 가벼운 발걸음", Material.FEATHER, "이동속도 +{value}% · 허기 감소 -{hunger}%"),
    /** 경험치 획득 +10% (Lv.5 전용). */
    XP("XP", "✨ 맑은 정신", Material.EXPERIENCE_BOTTLE, "경험치 획득 +{value}%");

    private final String id;
    private final String displayName;
    private final Material icon;
    private final String summary;

    CozyBoon(String id, String displayName, Material icon, String summary) {
        this.id = id;
        this.displayName = displayName;
        this.icon = icon;
        this.summary = summary;
    }

    /** DB 저장 값(예: ATTACK). */
    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public Material icon() {
        return icon;
    }

    /** 설정 수치를 넣지 않은 요약 문구 템플릿. */
    public String summaryTemplate() {
        return summary;
    }

    public static CozyBoon byId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        for (CozyBoon boon : values()) {
            if (boon.id.equals(upper)) {
                return boon;
            }
        }
        return null;
    }
}
