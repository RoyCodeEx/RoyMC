package com.roy.royrpg.ego;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * 0.11.0 진천({@code jincheon}) — <b>보조손 봉인</b>.
 *
 * <p>주손에 진천을 들고 있으면 보조손(방패·토템 등)의 사용/방어 효과를 차단하고
 * 액션바 힌트(1.5초 쿨다운)를 보여 줍니다.</p>
 * <ul>
 *   <li>{@link PlayerInteractEvent}(OFF_HAND) — 보조손 아이템 사용 차단</li>
 *   <li>{@link EntityResurrectEvent} — 불사의 토템 등 부활 효과 차단</li>
 *   <li>{@link EntityDamageEvent} — 방패 막기(BLOCKING) 감소분 0으로 차단</li>
 *   <li>손 전환 시 이미 들고 있던 방패 막기 상태를 해제({@code clearActiveItem})</li>
 * </ul>
 */
@SuppressWarnings({"deprecation", "removal"})
public final class EgoJincheonService implements Listener {
    /** 액션바 힌트 쿨다운 (1.5초). */
    public static final long HINT_COOLDOWN_MS = 1500L;

    private final RoyRPGPlugin plugin;
    private final EgoService ego;

    public EgoJincheonService(RoyRPGPlugin plugin, EgoService ego) {
        this.plugin = plugin;
        this.ego = ego;
    }

    /** 주손에 진천을 들고 있고 기능이 켜져 있는지. */
    public boolean isSealedInMainHand(Player player) {
        if (player == null || player.getInventory() == null) {
            return false;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!ego.items().isEgoWeapon(hand, EgoWeapon.JINCHEON.id())) {
            return false;
        }
        return plugin.rpgConfig().egoWeaponEnabled(EgoWeapon.JINCHEON.id());
    }

    private void sendHint(Player player) {
        if (player == null) {
            return;
        }
        if (!plugin.combatState().tryGate("egoJincheonSeal:" + player.getUniqueId(), HINT_COOLDOWN_MS)) {
            return;
        }
        try {
            Msg.actionBar(player, plugin, "ego-jincheon-offhand-sealed", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.7f);
        } catch (RuntimeException ignored) {
            // 안내 실패는 차단에 영향 없음
        }
    }

    /** 보조손 사용 차단 — 이벤트 취소 + 액션바 힌트. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.OFF_HAND) {
            return;
        }
        Player player = event.getPlayer();
        if (!isSealedInMainHand(player)) {
            return;
        }
        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        sendHint(player);
    }

    /** 불사의 토템 등 부활 효과 차단. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!isSealedInMainHand(player)) {
            return;
        }
        event.setCancelled(true);
        sendHint(player);
    }

    /** 방패 막기(BLOCKING) 감소분 차단. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!isSealedInMainHand(player)) {
            return;
        }
        boolean blocked = false;
        try {
            if (event.isApplicable(EntityDamageEvent.DamageModifier.BLOCKING)
                    && event.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) < 0.0) {
                event.setDamage(EntityDamageEvent.DamageModifier.BLOCKING, 0.0);
                blocked = true;
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        if (blocked) {
            sendHint(player);
        }
    }

    /** 진천을 새로 들었을 때, 이미 방패를 들고 막기 중이었다면 해제합니다. */
    @EventHandler
    public void onHeld(PlayerItemHeldEvent event) {
        releaseBlockedLater(event.getPlayer());
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        releaseBlockedLater(event.getPlayer());
    }

    private void releaseBlockedLater(Player player) {
        if (player == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && isSealedInMainHand(player)) {
                try {
                    player.clearActiveItem();
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        });
    }
}
