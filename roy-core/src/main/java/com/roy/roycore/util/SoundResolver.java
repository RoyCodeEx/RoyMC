package com.roy.roycore.util;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.Registry;
import org.bukkit.Sound;

/**
 * config.yml의 효과음 이름(예: {@code ENTITY_EXPERIENCE_ORB_PICKUP} 또는
 * {@code entity.experience_orb.pickup})을 Paper 26.3의 {@link Sound}로 바꿔 줍니다.
 *
 * <p>예전 코드의 {@code Sound#key()}는 Paper에서 제거 예정(deprecated for removal)이라
 * {@link Registry#getKey(org.bukkit.Keyed)}로 키를 얻는 방식으로 정리했습니다.</p>
 */
public final class SoundResolver {
    private static volatile Map<String, Sound> soundLookup;

    private SoundResolver() {
    }

    public static Sound resolve(Logger logger, String name, Sound fallback) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        Map<String, Sound> lookup = soundLookup;
        if (lookup == null) {
            Map<String, Sound> built = new HashMap<>();
            for (Sound value : Registry.SOUNDS) {
                org.bukkit.NamespacedKey key = Registry.SOUNDS.getKey(value);
                if (key == null) {
                    continue;
                }
                built.putIfAbsent(key.getKey().toUpperCase(Locale.ROOT).replace('.', '_'), value);
            }
            lookup = built;
            soundLookup = lookup;
        }
        Sound sound = lookup.get(name.trim().toUpperCase(Locale.ROOT).replace('.', '_'));
        if (sound != null) {
            return sound;
        }
        if (logger != null) {
            logger.warning("알 수 없는 효과음 이름 '" + name + "' — 기본값 " + fallback + " 사용.");
        }
        return fallback;
    }
}
