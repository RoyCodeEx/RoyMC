package com.roy.royrpg.skill;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.skill.SkillSelectionService.SwitchResult;
import com.roy.royrpg.skill.SkillService.CastResult;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.type.Switch;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;

/**
 * 0.2.0 입력 디스패처(B안):
 * - 근접(검·도끼·철퇴) 기본값: 우클릭 = 현재 선택 스킬 발동, Shift+우클릭 = 스킬 1↔2 전환
 * - 원거리·조준(활·석궁·삼지창) 기본값: 좌클릭 = 현재 선택 스킬 발동, Shift+우클릭 = 전환 (우클릭은 절대 가로채지 않음)
 * - 기본값에서는 F(손 바꾸기)·Q(아이템 버리기)를 전혀 가로채지 않음 (EliteMobs 등 타 플러그인 충돌 방지)
 * - 모든 프리셋은 config.yml skills.inputs.<melee|ranged>.<cast|switch>에서 변경 가능
 */
public final class SkillInputDispatcher implements Listener {
    /** BlockData 인터페이스·태그로 판별되지 않는 상호작용 블록(작업대·모루·화로류 외 설치형 UI 블록). */
    private static final Set<Material> INTERACTABLE_MATERIALS = Set.of(
            Material.CRAFTING_TABLE, Material.ENCHANTING_TABLE, Material.GRINDSTONE, Material.STONECUTTER,
            Material.SMITHING_TABLE, Material.LOOM, Material.CARTOGRAPHY_TABLE, Material.FLETCHING_TABLE,
            Material.BEACON, Material.LECTERN, Material.JUKEBOX, Material.NOTE_BLOCK, Material.COMPOSTER,
            Material.RESPAWN_ANCHOR, Material.CHISELED_BOOKSHELF, Material.DECORATED_POT, Material.CAKE,
            Material.DRAGON_EGG, Material.CRAFTER, Material.VAULT, Material.BELL, Material.TRIAL_SPAWNER,
            Material.SUSPICIOUS_SAND, Material.SUSPICIOUS_GRAVEL);

    private final RoyRPGPlugin plugin;
    private final Map<UUID, Boolean> sneakJumpState = new HashMap<>();

    public SkillInputDispatcher(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    private void handleCast(Player player, Cancellable event, boolean cancel) {
        if (plugin.skillCooldowns().isDebounced(player)) {
            return;
        }
        CastResult result = plugin.skills().tryCastSelected(player);
        if (result != CastResult.PASS && cancel) {
            event.setCancelled(true);
        }
        if (result == CastResult.CAST) {
            plugin.skillCooldowns().markDebounce(player);
        }
    }

    private void handleSwitch(Player player, Cancellable event, boolean cancel) {
        SwitchResult result = plugin.skillSelection().toggle(player);
        if (result != SwitchResult.NO_WEAPON && cancel) {
            event.setCancelled(true);
        }
    }

    private void castByPreset(Player player) {
        if (plugin.skillCooldowns().isDebounced(player)) {
            return;
        }
        CastResult result = plugin.skills().tryCastSelected(player);
        if (result == CastResult.CAST) {
            plugin.skillCooldowns().markDebounce(player);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        boolean right;
        if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            right = true;
        } else if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
            right = false;
        } else {
            return;
        }
        Player player = event.getPlayer();
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        WeaponCategory category = plugin.skills().mainWeaponCategory(player);
        if (category == null) {
            return;
        }
        if (right && player.isHandRaised()) {
            return;
        }
        if (right && action == Action.RIGHT_CLICK_BLOCK && plugin.rpgConfig().skillBlockInteractionGuard()
                && isInteractableBlock(event.getClickedBlock())) {
            // 상자·문·작업대 등 상호작용 블록은 바닐라 동작에 맡깁니다.
            return;
        }
        boolean sneaking = player.isSneaking();
        InputPreset cast = plugin.rpgConfig().skillCastPreset(category);
        InputPreset switchPreset = plugin.rpgConfig().skillSwitchPreset(category);
        // 좌클릭은 블록 파괴·스윙을 방해하지 않도록 이벤트를 취소하지 않습니다.
        boolean cancel = right;
        if (cast.matchesClick(sneaking, right)) {
            handleCast(player, event, cancel);
            return;
        }
        if (switchPreset.matchesClick(sneaking, right)) {
            handleSwitch(player, event, cancel);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        WeaponCategory category = plugin.skills().mainWeaponCategory(player);
        if (category == null) {
            return;
        }
        InputPreset cast = plugin.rpgConfig().skillCastPreset(category);
        InputPreset switchPreset = plugin.rpgConfig().skillSwitchPreset(category);
        // 기본값에서는 여기서 종료 → F는 아무것도 가로채지 않음(바닐라 손 바꾸기 그대로).
        if (cast != InputPreset.SHIFT_F && switchPreset != InputPreset.SHIFT_F) {
            return;
        }
        if (!player.isSneaking() || player.isHandRaised()) {
            return;
        }
        if (player.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING) {
            return;
        }
        if (player.getGameMode() == GameMode.SPECTATOR || player.isDead()) {
            return;
        }
        if (cast == InputPreset.SHIFT_F) {
            handleCast(player, event, true);
        } else {
            handleSwitch(player, event, true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        WeaponCategory category = plugin.skills().mainWeaponCategory(player);
        if (category == null) {
            return;
        }
        InputPreset cast = plugin.rpgConfig().skillCastPreset(category);
        InputPreset switchPreset = plugin.rpgConfig().skillSwitchPreset(category);
        // 기본값에서는 여기서 종료 → Q는 아무것도 가로채지 않음(바닐라 아이템 버리기 그대로).
        if (cast != InputPreset.SHIFT_Q && switchPreset != InputPreset.SHIFT_Q) {
            return;
        }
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
        if (cast == InputPreset.SHIFT_Q) {
            handleCast(player, event, true);
        } else {
            handleSwitch(player, event, true);
        }
    }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player player = event.getPlayer();
        Input input = event.getInput();
        boolean sneakJump = input.isSneak() && input.isJump();
        Boolean previous = sneakJumpState.put(player.getUniqueId(), sneakJump);
        if (!sneakJump || Boolean.TRUE.equals(previous)) {
            return;
        }
        WeaponCategory category = plugin.skills().mainWeaponCategory(player);
        if (category == null) {
            return;
        }
        InputPreset cast = plugin.rpgConfig().skillCastPreset(category);
        InputPreset switchPreset = plugin.rpgConfig().skillSwitchPreset(category);
        if (cast == InputPreset.SNEAK_JUMP) {
            castByPreset(player);
        } else if (switchPreset == InputPreset.SNEAK_JUMP) {
            plugin.skillSelection().toggle(player);
        }
    }

    /** 상자·문·작업대·버튼 등 바닐라 상호작용이 있는 블록인지 판정합니다. (deprecated API 미사용) */
    public static boolean isInteractableBlock(Block block) {
        if (block == null) {
            return false;
        }
        try {
            BlockData data = block.getBlockData();
            if (data instanceof Openable || data instanceof Switch) {
                return true;
            }
            Material type = block.getType();
            if (INTERACTABLE_MATERIALS.contains(type)
                    || Tag.ANVIL.isTagged(type) || Tag.BEDS.isTagged(type) || Tag.CANDLES.isTagged(type)
                    || Tag.CANDLE_CAKES.isTagged(type) || Tag.CAULDRONS.isTagged(type) || Tag.BEEHIVES.isTagged(type)
                    || Tag.CAMPFIRES.isTagged(type) || Tag.FLOWER_POTS.isTagged(type) || Tag.ALL_SIGNS.isTagged(type)
                    || Tag.SHULKER_BOXES.isTagged(type) || Tag.BANNERS.isTagged(type) || Tag.DOORS.isTagged(type)
                    || Tag.TRAPDOORS.isTagged(type) || Tag.FENCE_GATES.isTagged(type) || Tag.BUTTONS.isTagged(type)) {
                return true;
            }
            return block.getState() instanceof InventoryHolder;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public void clearPlayer(UUID playerId) {
        sneakJumpState.remove(playerId);
    }
}
