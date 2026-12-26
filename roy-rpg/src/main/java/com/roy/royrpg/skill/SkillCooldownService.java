package com.roy.royrpg.skill;

import com.roy.royrpg.RoyRPGPlugin;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** 스킬 쿨타임·디바운스와 ActionBar 표시(쿨타임 중일 때만). */
public final class SkillCooldownService {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final RoyRPGPlugin plugin;
    private final Map<UUID, Map<String, Long>> cooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastDebounceNanos = new ConcurrentHashMap<>();
    private final Set<UUID> showingActionBar = new HashSet<>();
    private BukkitTask task;

    public SkillCooldownService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        long interval = plugin.rpgConfig().skillActionBarIntervalTicks();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        cooldowns.clear();
        lastDebounceNanos.clear();
        showingActionBar.clear();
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
        showingActionBar.remove(playerId);
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            Map<String, Long> map = cooldowns.get(id);
            if (map == null || map.isEmpty()) {
                if (showingActionBar.remove(id)) {
                    player.sendActionBar(Component.empty());
                }
                continue;
            }
            map.entrySet().removeIf(e -> e.getValue() <= now);
            if (map.isEmpty()) {
                if (showingActionBar.remove(id)) {
                    player.sendActionBar(Component.empty());
                }
                continue;
            }
            StringBuilder builder = new StringBuilder();
            Map<String, Long> ordered = new LinkedHashMap<>();
            map.forEach(ordered::put);
            for (Map.Entry<String, Long> entry : ordered.entrySet()) {
                double remain = Math.max(0.0, (entry.getValue() - now) / 1000.0);
                if (remain <= 0) {
                    continue;
                }
                if (!builder.isEmpty()) {
                    builder.append(" <dark_gray>·</dark_gray> ");
                }
                builder.append("<yellow>").append(SkillService.skillDisplayName(entry.getKey())).append("</yellow> ")
                        .append("<gray>").append(String.format("%.1f", remain)).append("초</gray>");
            }
            if (builder.isEmpty()) {
                if (showingActionBar.remove(id)) {
                    player.sendActionBar(Component.empty());
                }
                continue;
            }
            showingActionBar.add(id);
            player.sendActionBar(MM.deserialize(builder.toString()));
        }
    }
}
