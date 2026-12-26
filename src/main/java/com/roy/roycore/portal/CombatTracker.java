package com.roy.roycore.portal;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks recent combat (dealt or received damage) for portal teleport blocking. */
public final class CombatTracker {
    private final Map<UUID, Long> lastCombatMillis = new ConcurrentHashMap<>();
    private volatile int cooldownSeconds;

    public void setCooldownSeconds(int cooldownSeconds) {
        this.cooldownSeconds = Math.max(0, cooldownSeconds);
    }

    public void mark(UUID playerId) {
        if (playerId != null) {
            lastCombatMillis.put(playerId, System.currentTimeMillis());
        }
    }

    /** Remaining whole seconds (rounded up), 0 when not blocked. */
    public long remainingSeconds(UUID playerId) {
        int cooldown = cooldownSeconds;
        if (cooldown <= 0 || playerId == null) {
            return 0L;
        }
        Long last = lastCombatMillis.get(playerId);
        if (last == null) {
            return 0L;
        }
        long remainingMillis = last + cooldown * 1000L - System.currentTimeMillis();
        if (remainingMillis <= 0L) {
            lastCombatMillis.remove(playerId, last);
            return 0L;
        }
        return (remainingMillis + 999L) / 1000L;
    }

    public void clear(UUID playerId) {
        if (playerId != null) {
            lastCombatMillis.remove(playerId);
        }
    }

    public void clearAll() {
        lastCombatMillis.clear();
    }
}
