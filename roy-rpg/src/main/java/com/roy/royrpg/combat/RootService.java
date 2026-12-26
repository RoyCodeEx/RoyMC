package com.roy.royrpg.combat;

import com.roy.royrpg.RoyRPGPlugin;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Warden;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 007 §1-3 속박(이동 봉인): MOVEMENT_SPEED transient modifier -1.0 ADD_SCALAR.
 * transient 모디파이어라 저장되지 않으며, 해제 시점을 스케줄러로 관리합니다.
 */
@SuppressWarnings({"removal", "deprecation"})
public final class RootService implements org.bukkit.event.Listener {
    private static final class Session {
        final UUID targetId;
        final NamespacedKey key;
        BukkitTask expireTask;

        Session(UUID targetId, NamespacedKey key) {
            this.targetId = targetId;
            this.key = key;
        }
    }

    private final RoyRPGPlugin plugin;
    private final NamespacedKey modifierKey;
    private final Map<UUID, Session> sessions = new HashMap<>();

    public RootService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
        this.modifierKey = plugin.key("root");
    }

    public boolean isRooted(Entity entity) {
        return entity != null && sessions.containsKey(entity.getUniqueId());
    }

    /**
     * Applies a movement root to a non-boss, non-flying target for {@code ticks}.
     * Returns false if the target is already rooted or lacks MOVEMENT_SPEED.
     */
    public boolean applyRoot(LivingEntity target, int ticks) {
        if (target == null || target.isDead() || ticks <= 0) {
            return false;
        }
        UUID id = target.getUniqueId();
        if (sessions.containsKey(id)) {
            return false;
        }
        AttributeInstance speed = target.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed == null) {
            return false;
        }
        Session session = new Session(id, modifierKey);
        sessions.put(id, session);
        try {
            speed.removeModifier(modifierKey);
            speed.addTransientModifier(new AttributeModifier(modifierKey, -1.0D, AttributeModifier.Operation.ADD_SCALAR));
            session.expireTask = Bukkit.getScheduler().runTaskLater(plugin, () -> release(target), Math.max(1L, ticks));
        } catch (RuntimeException ex) {
            sessions.remove(id);
            plugin.getLogger().warning("속박 적용 실패: " + ex.getMessage());
            return false;
        }
        return true;
    }

    public void release(Entity entity) {
        if (entity == null) {
            return;
        }
        release(entity.getUniqueId(), entity instanceof LivingEntity living ? living : null);
    }

    private void release(UUID id, LivingEntity entity) {
        Session session = sessions.remove(id);
        if (session == null) {
            return;
        }
        if (session.expireTask != null) {
            session.expireTask.cancel();
        }
        if (entity != null && entity.isValid()) {
            AttributeInstance speed = entity.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speed != null) {
                speed.removeModifier(session.key);
            }
        }
    }

    public void releaseAll() {
        for (UUID id : new java.util.ArrayList<>(sessions.keySet())) {
            Entity entity = Bukkit.getEntity(id);
            release(id, entity instanceof LivingEntity living ? living : null);
        }
        sessions.clear();
    }

    @org.bukkit.event.EventHandler
    public void onDeath(org.bukkit.event.entity.EntityDeathEvent event) {
        if (isRooted(event.getEntity())) {
            release(event.getEntity());
        }
    }

    @org.bukkit.event.EventHandler
    public void onRemove(org.bukkit.event.entity.EntityRemoveEvent event) {
        if (isRooted(event.getEntity())) {
            release(event.getEntity());
        }
    }

    @org.bukkit.event.EventHandler
    public void onTeleport(org.bukkit.event.player.PlayerTeleportEvent event) {
        if (isRooted(event.getPlayer())) {
            release(event.getPlayer());
        }
    }

    /** Boss / Warden / flying targets fall back to slowness instead of a full root. */
    public static boolean isRootImmune(LivingEntity target) {
        if (target instanceof Player) {
            return true;
        }
        if (target instanceof Boss || target instanceof Warden) {
            return true;
        }
        return target instanceof org.bukkit.entity.Flying || !target.isOnGround() && target.getVehicle() != null;
    }

    public static void applySlowness(LivingEntity target, int ticks, int amplifier) {
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, Math.max(1, ticks), Math.max(0, amplifier), true, true, true));
    }
}
