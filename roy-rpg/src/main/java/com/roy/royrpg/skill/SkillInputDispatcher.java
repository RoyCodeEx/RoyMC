package com.roy.royrpg.skill;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.skill.SkillService.CastResult;
import com.roy.royrpg.skill.SkillService.SkillSlot;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.Cancellable;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;

/**
 * 007 §1-1 입력 디스패처: SHIFT_F(스왑) / SHIFT_Q(드롭) 기본 + config 프리셋
 * (SNEAK_JUMP, SNEAK_RIGHT_CLICK). 발동 성공·차단 시에만 이벤트를 취소합니다.
 */
public final class SkillInputDispatcher implements Listener {
    private final RoyRPGPlugin plugin;
    private final Map<UUID, Boolean> sneakJumpState = new HashMap<>();

    public SkillInputDispatcher(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean presetIs(int slot, String preset) {
        return preset.equals(plugin.rpgConfig().skillInputPreset(slot));
    }

    private void handle(Player player, SkillSlot slot, Cancellable event) {
        if (plugin.skillCooldowns().isDebounced(player)) {
            return;
        }
        CastResult result = plugin.skills().tryCast(player, slot);
        if (result != CastResult.PASS) {
            event.setCancelled(true);
        }
        if (result == CastResult.CAST) {
            plugin.skillCooldowns().markDebounce(player);
        }
    }

    private void castByPreset(Player player, SkillSlot slot) {
        if (plugin.skillCooldowns().isDebounced(player)) {
            return;
        }
        CastResult result = plugin.skills().tryCast(player, slot);
        if (result == CastResult.CAST) {
            plugin.skillCooldowns().markDebounce(player);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (!player.isSneaking() || player.isHandRaised()) {
            return;
        }
        if (player.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING) {
            return;
        }
        if (player.getGameMode() == GameMode.SPECTATOR || player.isDead()) {
            return;
        }
        if (!presetIs(1, "SHIFT_F")) {
            return;
        }
        handle(player, SkillSlot.FIRST, event);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        if (!player.isSneaking() || player.isHandRaised()) {
            return;
        }
        if (player.getVehicle() != null) {
            return;
        }
        if (player.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING) {
            return;
        }
        if (player.getGameMode() == GameMode.SPECTATOR || player.isDead()) {
            return;
        }
        if (!presetIs(2, "SHIFT_Q")) {
            return;
        }
        handle(player, SkillSlot.SECOND, event);
    }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player player = event.getPlayer();
        Input input = event.getInput();
        boolean sneakJump = input.isSneak() && input.isJump();
        Boolean previous = sneakJumpState.put(player.getUniqueId(), sneakJump);
        if (sneakJump && !Boolean.TRUE.equals(previous)) {
            if (presetIs(1, "SNEAK_JUMP")) {
                castByPreset(player, SkillSlot.FIRST);
            }
            if (presetIs(2, "SNEAK_JUMP")) {
                castByPreset(player, SkillSlot.SECOND);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.isSneaking() || player.isHandRaised()) {
            return;
        }
        if (presetIs(1, "SNEAK_RIGHT_CLICK")) {
            handle(player, SkillSlot.FIRST, event);
        } else if (presetIs(2, "SNEAK_RIGHT_CLICK")) {
            handle(player, SkillSlot.SECOND, event);
        }
    }

    public void clearPlayer(UUID playerId) {
        sneakJumpState.remove(playerId);
    }
}
