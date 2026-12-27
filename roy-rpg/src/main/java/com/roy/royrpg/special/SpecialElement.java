package com.roy.royrpg.special;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Particle;

/**
 * 0.7.0 정예 몹 속성 4종 — PDC {@code roymc:special_element} 값.
 *
 * <ul>
 *   <li>{@link #FIRE} 화염 — 근접 피격/타격 시 2초 연소 + FLAME 파티클</li>
 *   <li>{@link #FROST} 빙결 — 2초 둔화(구속) + SNOWFLAKE 파티클</li>
 *   <li>{@link #POISON} 맹독 — 3초 독 + ITEM_SLIME · ENTITY_EFFECT 파티클</li>
 *   <li>{@link #IRON} 철갑 — 넉백 저항 0.4 · 방어력 +4 + CRIT 파티클</li>
 * </ul>
 */
public enum SpecialElement {
    FIRE("FIRE", "화염", "fire", Particle.FLAME),
    FROST("FROST", "빙결", "frost", Particle.SNOWFLAKE),
    POISON("POISON", "맹독", "poison", Particle.ITEM_SLIME),
    IRON("IRON", "철갑", "iron", Particle.CRIT);

    private final String id;
    private final String displayName;
    private final String configKey;
    private final Particle auraParticle;

    SpecialElement(String id, String displayName, String configKey, Particle auraParticle) {
        this.id = id;
        this.displayName = displayName;
        this.configKey = configKey;
        this.auraParticle = auraParticle;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    /** config.yml 키(special.elements.fire.* 등). */
    public String configKey() {
        return configKey;
    }

    /** 오라 파티클(주기적·경량). */
    public Particle auraParticle() {
        return auraParticle;
    }

    public static SpecialElement fromId(String raw) {
        if (raw == null) {
            return null;
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        for (SpecialElement element : values()) {
            if (element.id.equals(upper)) {
                return element;
            }
        }
        return null;
    }

    public static SpecialElement random(ThreadLocalRandom rng) {
        SpecialElement[] values = values();
        return values[rng.nextInt(values.length)];
    }
}
