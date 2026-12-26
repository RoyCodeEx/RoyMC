package com.roy.roycore.portal;

import com.roy.roycore.RoyCorePlugin;
import java.util.Map;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.persistence.PersistentDataType;

/**
 * Handles scroll / town-portal right-clicks, clicking a town portal end, walking into the
 * lobby return region, combat tracking, the personal 1-per-player town portal limit
 * (craft / pickup) and chunk cleanup.
 */
public final class PortalListener implements Listener {
    private final RoyCorePlugin plugin;
    private final PortalService portalService;
    private final PortalItemFactory itemFactory;
    private final TownPortalService townPortalService;

    public PortalListener(RoyCorePlugin plugin, PortalService portalService, PortalItemFactory itemFactory) {
        this.plugin = plugin;
        this.portalService = portalService;
        this.itemFactory = itemFactory;
        this.townPortalService = portalService.getTownPortalService();
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = false)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack hand = event.getItem();
        if (hand == null) {
            return;
        }
        Player player = event.getPlayer();
        if (itemFactory.isScroll(hand)) {
            // 블록 설치 없음. 블록 상호작용(상자·문 등)을 막고 스크롤 채널링만 시작합니다.
            event.setCancelled(true);
            event.setUseInteractedBlock(Event.Result.DENY);
            event.setUseItemInHand(Event.Result.DENY);
            portalService.startScrollChannel(player);
            return;
        }
        if (itemFactory.isTownPortal(hand)) {
            // 블록 설치 없음. 우클릭 즉시 양방향 포탈을 엽니다.
            event.setCancelled(true);
            event.setUseInteractedBlock(Event.Result.DENY);
            event.setUseItemInHand(Event.Result.DENY);
            townPortalService.open(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();
        if (!entity.getPersistentDataContainer().has(plugin.getKeys().portalDisplay(), PersistentDataType.STRING)) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) {
            townPortalService.handleClick(event.getPlayer(), entity);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        portalService.handleMove(event.getPlayer(), event.getFrom(), event.getTo());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ItemStack result = event.getCurrentItem();
        boolean townPortalResult = itemFactory.isTownPortal(result);
        if (!townPortalResult) {
            Recipe recipe = event.getRecipe();
            if (recipe != null) {
                townPortalResult = itemFactory.isTownPortal(recipe.getResult());
            }
        }
        if (!townPortalResult) {
            return;
        }
        if (itemFactory.hasTownPortal(player)) {
            event.setCancelled(true);
            plugin.configManager().send(player, "townportal-limit", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        ItemStack stack = event.getItem().getItemStack();
        if (!itemFactory.isTownPortal(stack)) {
            return;
        }
        if (itemFactory.hasTownPortal(player)) {
            event.setCancelled(true);
            townPortalService.notifyLimit(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player victim) {
            portalService.onPlayerDamaged(victim);
        }
        if (event instanceof EntityDamageByEntityEvent byEntity) {
            Entity damager = byEntity.getDamager();
            if (damager instanceof Player attacker) {
                portalService.onPlayerDamagedBy(attacker);
            } else if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
                portalService.onPlayerDamagedBy(shooter);
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        portalService.onPlayerQuit(event.getPlayer());
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        portalService.onPlayerDeath(event.getEntity());
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        portalService.handleChunkLoad(event.getChunk());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        portalService.handleChunkUnload(event.getChunk());
    }
}
