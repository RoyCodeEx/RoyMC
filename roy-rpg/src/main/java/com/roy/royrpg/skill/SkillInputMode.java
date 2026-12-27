package com.roy.royrpg.skill;

import java.util.Locale;

/**
 * 스킬 입력 방식 (0.2.1).
 * <ul>
 *   <li>{@link #F_CHAIN} — 기본값. EliteMobs식 F 커맨드 체인:
 *       {@code Shift+F} 두 번으로 스킬 모드 ON/OFF, 스킬 모드 ON에서 {@code F} 한 번 → 2초 대기 →
 *       {@code F}(1번 스킬) / 좌클릭(2번 스킬) / 우클릭(3번 예약 슬롯).</li>
 *   <li>{@link #DIRECT} — 0.2.0 B안 그대로: 근접 우클릭 발동·원거리 좌클릭 발동·Shift+우클릭 전환·HUD.</li>
 * </ul>
 */
public enum SkillInputMode {
    F_CHAIN("f_chain"),
    DIRECT("direct");

    private final String id;

    SkillInputMode(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    /** 설정 문자열 → 입력 모드. 알 수 없는 값이면 fallback. */
    public static SkillInputMode parse(String raw, SkillInputMode fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (norm) {
            case "f_chain", "fchain", "chain", "f" -> F_CHAIN;
            case "direct", "b", "b안", "b_plan" -> DIRECT;
            default -> fallback;
        };
    }
}
