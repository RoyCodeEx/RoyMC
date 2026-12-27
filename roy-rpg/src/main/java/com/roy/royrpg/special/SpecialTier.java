package com.roy.royrpg.special;

import java.util.Locale;

/**
 * 0.7.0 특수 몬스터 등급 — PDC {@code roymc:special_tier} 값.
 *
 * <ul>
 *   <li>{@link #ELITE} 정예 — Frontier 자연 스폰 승격(B안) · 현상수배 전용 소환(A안). SCALE 1.15 · HP 1.5x · ATK 1.25x (config)</li>
 *   <li>{@link #BOSS} 보스 — 4·5단계 웨이브·탑 재사용용 공개 API({@link SpecialMobFactory#createBoss}). SCALE 1.40 · HP 3.0x · ATK 1.5x</li>
 * </ul>
 */
public enum SpecialTier {
    ELITE("ELITE", "정예", "elite"),
    BOSS("BOSS", "보스", "boss");

    private final String id;
    private final String displayName;
    private final String configKey;

    SpecialTier(String id, String displayName, String configKey) {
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

    /** config.yml 키(special.elite.* / special.boss.*). */
    public String configKey() {
        return configKey;
    }

    public static SpecialTier fromId(String raw) {
        if (raw == null) {
            return null;
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        for (SpecialTier tier : values()) {
            if (tier.id.equals(upper)) {
                return tier;
            }
        }
        return null;
    }
}
