package com.roy.royrpg.special;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 0.7.0 정예 몹 역할 5종 — PDC {@code roymc:special_role} 값.
 *
 * <ul>
 *   <li>{@link #CHARGER} 돌격병 — 이동속도 +25% · 근접 넉백 증가</li>
 *   <li>{@link #SNIPER} 저격수 — 원거리 몹 우선, 화살 피해 1.25x</li>
 *   <li>{@link #BOMBER} 자폭형 — 체력 25% 이하에서 1회, 블록을 파괴하지 않는 폭발</li>
 *   <li>{@link #SUMMONER} 소환사 — 체력 50% 이하에서 1회, 미니 몹 2마리 소환(무한 분열 방지)</li>
 *   <li>{@link #ARMORED} 철갑형 — 방어력 +6 · 받는 피해 20% 감소(특수 인챈트 '파쇄'로 카운터)</li>
 * </ul>
 */
public enum SpecialRole {
    CHARGER("CHARGER", "돌격병", "charger"),
    SNIPER("SNIPER", "저격수", "sniper"),
    BOMBER("BOMBER", "자폭형", "bomber"),
    SUMMONER("SUMMONER", "소환사", "summoner"),
    ARMORED("ARMORED", "철갑형", "armored");

    private final String id;
    private final String displayName;
    private final String configKey;

    SpecialRole(String id, String displayName, String configKey) {
        this.id = id;
        this.displayName = displayName;
        this.configKey = configKey;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    /** config.yml 키(special.roles.charger.* 등). */
    public String configKey() {
        return configKey;
    }

    public static SpecialRole fromId(String raw) {
        if (raw == null) {
            return null;
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        for (SpecialRole role : values()) {
            if (role.id.equals(upper)) {
                return role;
            }
        }
        return null;
    }

    public static SpecialRole random(ThreadLocalRandom rng) {
        SpecialRole[] values = values();
        return values[rng.nextInt(values.length)];
    }
}
