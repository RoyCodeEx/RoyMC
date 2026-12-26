package com.roy.royrpg.combat;

import com.roy.royrpg.RoyRPGPlugin;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.scheduler.BukkitTask;

/** 표식 인챈트: 발광(전원 공유) + 받는 피해 소폭 증가. 만료 시 우리가 켠 발광만 끕니다. */
public final class MarkService {
    private final RoyRPGPlugin plugin;
    private final Map<UUID, Long> markedUntil = new ConcurrentHashMap<>();
    private BukkitTask task;

    public MarkService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::cleanup, 20L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public void apply(LivingEntity target) {
        if (target == null || target.isDead()) {
            return;
        }
        long durationMs = (long) (plugin.rpgConfig().enchantDouble("mark", "duration-seconds", 8.0) * 1000.0);
        markedUntil.put(target.getUniqueId(), System.currentTimeMillis() + durationMs);
        if (plugin.rpgConfig().markGlow()) {
            target.setGlowing(true);
        }
        target.getWorld().spawnParticle(Particle.ENCHANT, target.getLocation().add(0, target.getHeight() * 0.6, 0),
                12, 0.3, 0.4, 0.3, 0.3);
    }

    public boolean isMarked(Entity entity) {
        if (entity == null) {
            return false;
        }
        Long until = markedUntil.get(entity.getUniqueId());
        if (until == null) {
            return false;
        }
        if (until <= System.currentTimeMillis()) {
            markedUntil.remove(entity.getUniqueId(), until);
            return false;
        }
        return true;
    }

    public double damageBonus() {
        return plugin.rpgConfig().enchantDouble("mark", "damage-bonus", 0.10);
    }

    private void cleanup() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Long> entry : markedUntil.entrySet()) {
            if (entry.getValue() > now) {
                continue;
            }
            if (markedUntil.remove(entry.getKey(), entry.getValue())) {
                Entity entity = Bukkit.getEntity(entry.getKey());
                if (entity != null && entity.isValid()) {
                    entity.setGlowing(false);
                }
            }
        }
    }

    public void clearAll() {
        stop();
        for (UUID id : markedUntil.keySet()) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null && entity.isValid()) {
                entity.setGlowing(false);
            }
        }
        markedUntil.clear();
    }

    public void clear(UUID id) {
        if (markedUntil.remove(id) != null) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null && entity.isValid()) {
                entity.setGlowing(false);
            }
        }
    }
}
