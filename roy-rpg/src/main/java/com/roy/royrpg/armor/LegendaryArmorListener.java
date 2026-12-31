package com.roy.royrpg.armor;

import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import com.roy.royrpg.RoyRPGPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.potion.PotionEffectType;

/**
 * 0.15.0 전설 방어구 세트 효과 리스너.
 *
 * <ul>
 *   <li>착용 장비 변경({@link PlayerArmorChangeEvent}) → 즉시 세트 효과 재계산</li>
 *   <li>접속 · 리스폰 → 다음 틱에 재계산 / 접속 종료 → 모디파이어 정리</li>
 *   <li>2셋 뇌신의 갑옷 — 낙뢰 피해 면역({@code EntityDamageEvent} cause LIGHTNING 취소)</li>
 *   <li>2셋 설원의 갑옷 — 동상 피해 면역(cause FREEZE 취소) + 둔화 부여 차단({@code EntityPotionEffectEvent} 취소)</li>
 * </ul>
 */
public final class LegendaryArmorListener implements Listener {
    private final RoyRPGPlugin plugin;
    private final LegendaryArmorService service;

    public LegendaryArmorListener(RoyRPGPlugin plugin, LegendaryArmorService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArmorChange(PlayerArmorChangeEvent event) {
        Player player = event.getPlayer();
        if (player == null || !player.isOnline()) {
            return;
        }
        try {
            service.updatePlayer(player);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("전설 방어구 장비 변경 처리 오류: " + ex.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (player != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    service.updatePlayer(player);
                }
            }, 1L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (player != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    service.updatePlayer(player);
                }
            }, 1L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (player != null) {
            service.cleanup(player.getUniqueId());
        }
    }

    /** 2셋 뇌신의 갑옷(낙뢰 면역) · 2셋 설원의 갑옷(동상 면역) — 해당 피해를 취소합니다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause == EntityDamageEvent.DamageCause.LIGHTNING && service.lightningImmune(player)) {
            event.setCancelled(true);
            return;
        }
        if (cause == EntityDamageEvent.DamageCause.FREEZE && service.freezeSlowImmune(player)) {
            event.setCancelled(true);
            try {
                if (player.getFreezeTicks() > 0) {
                    player.setFreezeTicks(0);
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    /** 2셋 설원의 갑옷(둔화 면역) — 외부에서 거는 둔화(SLOWNESS) 부여를 차단합니다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (event.getAction() != EntityPotionEffectEvent.Action.ADDED
                && event.getAction() != EntityPotionEffectEvent.Action.CHANGED) {
            return;
        }
        if (event.getNewEffect() == null) {
            return;
        }
        if (PotionEffectType.SLOWNESS.equals(event.getNewEffect().getType()) && service.freezeSlowImmune(player)) {
            event.setCancelled(true);
        }
    }
}
