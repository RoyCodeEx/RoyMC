package com.roy.royrpg.skill;

import com.roy.royrpg.RoyRPGPlugin;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;

/**
 * 스킬 쿨타임·디바운스 저장소.
 * 0.2.0부터 ActionBar 표시는 SkillHudService가 통합 담당합니다(쿨타임 + 선택 스킬 HUD).
 */
public final class SkillCooldownService {
    private final RoyRPGPlugin plugin;
    private final Map<UUID, Map<String, Long>> cooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastDebounceNanos = new ConcurrentHashMap<>();

    public SkillCooldownService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public void stop() {
        cooldowns.clear();
        lastDebounceNanos.clear();
    }

    public boolean isCooling(Player player, String skillId) {
        Map<String, Long> map = cooldowns.get(player.getUniqueId());
        if (map == null) {
            return false;
        }
        Long until = map.get(skillId);
        if (until == null) {
            return false;
        }
        if (until <= System.currentTimeMillis()) {
            map.remove(skillId, until);
            return false;
        }
        return true;
    }

    public double remainingSeconds(Player player, String skillId) {
        Map<String, Long> map = cooldowns.get(player.getUniqueId());
        if (map == null) {
            return 0.0;
        }
        Long until = map.get(skillId);
        if (until == null) {
            return 0.0;
        }
        return Math.max(0.0, (until - System.currentTimeMillis()) / 1000.0);
    }

    public void start(Player player, String skillId, double seconds) {
        if (seconds <= 0) {
            return;
        }
        cooldowns.computeIfAbsent(player.getUniqueId(), id -> new ConcurrentHashMap<>())
                .put(skillId, System.currentTimeMillis() + (long) (seconds * 1000.0));
    }

    public boolean isDebounced(Player player) {
        Long last = lastDebounceNanos.get(player.getUniqueId());
        if (last == null) {
            return false;
        }
        long debounceNanos = plugin.rpgConfig().skillDebounceMillis() * 1_000_000L;
        return System.nanoTime() - last < debounceNanos;
    }

    public void markDebounce(Player player) {
        lastDebounceNanos.put(player.getUniqueId(), System.nanoTime());
    }

    public void clearPlayer(UUID playerId) {
        cooldowns.remove(playerId);
        lastDebounceNanos.remove(playerId);
    }
}
