package com.roy.roycore.grave;

import com.roy.roycore.RoyCorePlugin;
import java.util.logging.Level;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * 1.8.2 묘비 이벤트 리스너.
 *
 * <ul>
 *   <li>사망: {@code MONITOR} — RoyRPG 탑({@code HIGHEST})·에고({@code HIGH}) 처리 뒤에 실행됩니다. 예외는 전부 catch.</li>
 *   <li>상호작용: {@code HIGH} — 구역 보호 {@code ZoneListener}({@code HIGHEST})보다 먼저 처리하고 스스로 취소.</li>
 *   <li>무적: {@code HIGH} — 회수 직후 3초 피해 취소, 가해(공격) 시 즉시 해제.</li>
 * </ul>
 */
public final class GraveListener implements Listener {
    private final RoyCorePlugin plugin;
    private final GraveService service;

    public GraveListener(RoyCorePlugin plugin, GraveService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        try {
            Player player = event.getEntity();
            service.clearGrace(player.getUniqueId());
            service.handleDeath(player, event);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "[Grave] 사망 처리 예외 — 드랍은 그대로 둡니다", t);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        try {
            service.handleRespawn(event.getPlayer());
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "[Grave] 리스폰 처리 예외", ex);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        try {
            service.handleJoin(event.getPlayer());
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "[Grave] 접속 처리 예외", ex);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        service.handleQuit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        try {
            service.handleChunkLoad(event.getChunk());
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "[Grave] 청크 로드 처리 예외", ex);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkUnload(ChunkUnloadEvent event) {
        try {
            service.handleChunkUnload(event.getChunk());
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "[Grave] 청크 언로드 처리 예외", ex);
        }
    }

    /**
     * 우클릭 회수 — HIGH 우선순위라 ZoneListener(HIGHEST, 타인 구역 엔티티 상호작용 차단)보다 먼저 처리하고
     * 스스로 취소합니다. {@code EquipmentSlot.HAND}만 처리해 보조손 중복 이벤트를 무시합니다(HAND 가드).
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (!service.isEnabled()) {
            return;
        }
        Entity clicked = event.getRightClicked();
        if (!service.hologram().isGraveDisplay(clicked)) {
            return;
        }
        if (!GraveHologram.PART_HITBOX.equals(service.hologram().displayPartOf(clicked))) {
            return;
        }
        event.setCancelled(true);
        try {
            service.handleInteractEntity(event.getPlayer(), clicked);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "[Grave] 상호작용 처리 예외", ex);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!service.isEnabled()) {
            return;
        }
        if (event.getEntity() instanceof Player player && service.isGraced(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (!service.isEnabled()) {
            return;
        }
        if (event.getDamager() instanceof Player attacker && service.isGraced(attacker.getUniqueId())) {
            service.clearGrace(attacker.getUniqueId());
        }
    }
}
