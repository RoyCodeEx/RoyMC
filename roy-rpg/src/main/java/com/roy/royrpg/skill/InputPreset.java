package com.roy.royrpg.skill;

import java.util.Locale;

/**
 * 0.2.0 입력 프리셋(B안).
 * - RIGHT_CLICK / SHIFT_RIGHT_CLICK / LEFT_CLICK / SHIFT_LEFT_CLICK: 마우스 조작
 * - SHIFT_F / SHIFT_Q: 관리자가 명시적으로 지정할 때만 사용(기본값에서는 F·Q를 절대 가로채지 않음 — EliteMobs 충돌 방지)
 * - SNEAK_JUMP / SNEAK_RIGHT_CLICK: 0.1.0 호환 프리셋
 * - COMMAND_ONLY: 입력으로 발동하지 않고 /royrpg swap 명령어로만 전환
 */
public enum InputPreset {
    RIGHT_CLICK("우클릭"),
    SHIFT_RIGHT_CLICK("Shift+우클릭"),
    LEFT_CLICK("좌클릭"),
    SHIFT_LEFT_CLICK("Shift+좌클릭"),
    SHIFT_F("Shift+F"),
    SHIFT_Q("Shift+Q"),
    SNEAK_JUMP("웅크리기+점프"),
    SNEAK_RIGHT_CLICK("Shift+우클릭"),
    COMMAND_ONLY("/royrpg swap");

    private final String displayName;

    InputPreset(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** 설정 문자열 → 프리셋. 알 수 없는 값이면 fallback. */
    public static InputPreset parse(String raw, InputPreset fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        // 0.1.0 별칭 SNEAK_RIGHT_CLICK은 SHIFT_RIGHT_CLICK과 같은 입력입니다.
        if (norm.equals("SNEAK_RIGHT_CLICK")) {
            return SHIFT_RIGHT_CLICK;
        }
        for (InputPreset preset : values()) {
            if (preset.name().equals(norm)) {
                return preset;
            }
        }
        return switch (norm) {
            case "RIGHTCLICK" -> RIGHT_CLICK;
            case "SHIFTRIGHTCLICK", "SNEAKRIGHTCLICK" -> SHIFT_RIGHT_CLICK;
            case "LEFTCLICK" -> LEFT_CLICK;
            case "SHIFTLEFTCLICK" -> SHIFT_LEFT_CLICK;
            case "SHIFTF" -> SHIFT_F;
            case "SHIFTQ" -> SHIFT_Q;
            case "SNEAKJUMP" -> SNEAK_JUMP;
            case "NONE", "DISABLED", "COMMAND", "COMMAND_ONLY" -> COMMAND_ONLY;
            default -> fallback;
        };
    }

    /**
     * 마우스 클릭 입력과 일치하는지 판정합니다.
     * RIGHT_CLICK은 웅크리지 않았을 때만, SHIFT_RIGHT_CLICK은 웅크렸을 때만 일치합니다(Shift+우클릭 전환과 분리).
     * LEFT_CLICK은 웅크림 여부와 무관하게 좌클릭이면 일치하고, SHIFT_LEFT_CLICK은 웅크렸을 때만 일치합니다.
     */
    public boolean matchesClick(boolean sneaking, boolean rightClick) {
        return switch (this) {
            case RIGHT_CLICK -> rightClick && !sneaking;
            case SHIFT_RIGHT_CLICK, SNEAK_RIGHT_CLICK -> rightClick && sneaking;
            case LEFT_CLICK -> !rightClick;
            case SHIFT_LEFT_CLICK -> !rightClick && sneaking;
            default -> false;
        };
    }
}
