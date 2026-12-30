package com.roy.royrpg.skill;

import com.roy.roycore.util.SoundResolver;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.ego.EgoSkillService;
import com.roy.royrpg.skill.SkillSelectionService.SwitchResult;
import com.roy.royrpg.skill.SkillService.CastResult;
import com.roy.royrpg.skill.SkillService.SkillSlot;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.type.Switch;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * 스킬 입력 디스패처.
 *
 * <p><b>0.2.1 기본값 — F 커맨드 체인 ({@code skills.input-mode: "f_chain"}):</b> EliteMobs와 같은 방식.</p>
 * <ul>
 *   <li>{@code Shift+F} 두 번({@code toggle-double-tap-ms}, 기본 600ms) → 스킬 모드 ON ↔ OFF (마지막 값은 DB 저장, 최초 접속 기본 OFF)</li>
 *   <li>스킬 모드 OFF: F·Shift+F 모두 바닐라 손 바꾸기 그대로 (무기 미소지 시에도 바닐라 통과)</li>
 *   <li>스킬 모드 ON + 스킬 무기 소지: {@code F} → 스킬 입력 대기({@code window-ms}, 기본 2초)
 *     <ul>
 *       <li>대기 중 <b>{@code 좌클릭} → 1번 스킬(FIRST)</b> (0.7.0 — 기존 F에서 이동)</li>
 *       <li>대기 중 <b>{@code 우클릭} → 2번 스킬(SECOND)</b> (0.7.0 — 기존 좌클릭에서 이동)</li>
 *       <li>대기 중 <b>{@code F} → 보류(THIRD)</b> — 미발동, 대기만 조용히 해제하고 짧게 안내 (스킬 미정)</li>
 *     </ul>
 *   </li>
 *   <li>2초가 지나면 조용히 대기 해제(평상시 액션바로 복귀). 대기 중 상호작용 블록 우클릭은 보호 우선(대기 유지).</li>
 * </ul>
 *
 * <p><b>0.2.0 B안 ({@code skills.input-mode: "direct"}):</b> 그대로 유지.</p>
 * <ul>
 *   <li>근접(검·도끼·철퇴) 기본값: 우클릭 = 현재 선택 스킬 발동, Shift+우클릭 = 스킬 1↔2 전환</li>
 *   <li>원거리·조준(활·석궁·삼지창) 기본값: 좌클릭 = 현재 선택 스킬 발동, Shift+우클릭 = 전환</li>
 *   <li>기본값에서는 F(손 바꾸기)·Q(아이템 버리기)를 가로채지 않음</li>
 *   <li>모든 프리셋은 config.yml {@code skills.inputs.<melee|ranged>.<cast|switch>}에서 변경 가능</li>
 * </ul>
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

    private boolean isDirectMode() {
        return plugin.rpgConfig().skillInputMode() == SkillInputMode.DIRECT;
    }

    // ------------------------------------------------------------------
    // 0.2.0 B안 (direct 모드) helpers
    // ------------------------------------------------------------------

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

    // ------------------------------------------------------------------
    // 0.2.1 F 커맨드 체인 helpers
    // ------------------------------------------------------------------

    private void playChainSound(Player player, String soundName, float pitch) {
        if (soundName == null || soundName.isBlank()) {
            return;
        }
        Sound sound = SoundResolver.resolve(plugin.getLogger(), soundName, null);
        if (sound == null) {
            return;
        }
        player.playSound(player.getLocation(), sound, plugin.rpgConfig().fChainVolume(), pitch);
    }

    /**
     * 대기 중 선택된 체인 슬롯 스킬을 발동합니다.
     * 미해금이면 해금 안내 + 실패음, 쿨타임·대상 없음은 tryCast가 안내합니다.
     */
    private CastResult castChainSlot(Player player, WeaponCategory category, ChainSlot slot) {
        if (plugin.skillCooldowns().isDebounced(player)) {
            return CastResult.BLOCKED;
        }
        SkillSlot mapped = slot.skillSlot();
        if (mapped == null || !plugin.skills().hasChainSkill(category, slot)) {
            return CastResult.PASS;
        }
        int unlock = plugin.rpgConfig().skillUnlockLevel(mapped.index() + 1);
        int level = plugin.weaponProficiency().level(player.getUniqueId(), category);
        // 0.10.2: OP(player.isOp)는 숙련도 레벨이 낮아도 모든 무기 스킬을 사용할 수 있습니다.
        if (!player.isOp() && level < unlock) {
            String skillName = SkillService.skillDisplayName(SkillService.skillId(category, mapped));
            Msg.actionBar(player, plugin, "skill-locked", Map.of(
                    "skill", skillName,
                    "category", category.displayName(),
                    "level", String.valueOf(unlock),
                    "current", String.valueOf(level)));
            playChainSound(player, plugin.rpgConfig().fChainCancelSound(), plugin.rpgConfig().fChainCancelPitch());
            return CastResult.PASS;
        }
        CastResult result = plugin.skills().tryCastSlot(player, slot);
        if (result == CastResult.CAST) {
            plugin.skillCooldowns().markDebounce(player);
        } else if (result == CastResult.PASS) {
            // 발동하지 못했고 별도 안내도 없으면 액션바를 평상시(스킬 모드 ON)로 되돌립니다.
            plugin.skillHud().refreshNow(player);
        }
        return result;
    }

    /** 0.10.0: 화염 에고 검 전용 스킬 발동 (쿨타임 디바운스 공통 처리). */
    private void castEgoSkill(Player player, String skillKey) {
        if (plugin.skillCooldowns().isDebounced(player) || plugin.egoSkills() == null) {
            return;
        }
        EgoSkillService.CastOutcome outcome = plugin.egoSkills().cast(player, skillKey);
        if (outcome == EgoSkillService.CastOutcome.CAST) {
            plugin.skillCooldowns().markDebounce(player);
        } else if (outcome == EgoSkillService.CastOutcome.BLOCKED) {
            plugin.skillHud().refreshNow(player);
        }
    }

    /** 대기 중 좌클릭/우클릭 처리 (f_chain) — 0.7.0: 좌클릭 = 1번 스킬(FIRST), 우클릭 = 2번 스킬(SECOND). */
    private void handleChainInteract(Player player, PlayerInteractEvent event, Action action, boolean right) {
        WeaponCategory category = plugin.skills().mainWeaponCategory(player);
        if (category == null) {
            return;
        }
        SkillChainService chain = plugin.skillChain();
        if (!chain.isEnabled(player)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!chain.isArmed(player.getUniqueId(), now)) {
            // 대기 상태가 아니면 클릭은 전부 바닐라(공격·블록 파괴·상호작용) 그대로 통과합니다.
            return;
        }
        // 상호작용 블록(상자·문·작업대 등)과 등록된 대장장이 블록은 보호 우선 — 대기를 소비하지 않고 바닐라·블록 리스너에 맡깁니다.
        if (right && action == Action.RIGHT_CLICK_BLOCK && plugin.rpgConfig().skillBlockInteractionGuard()
                && isInteractionGuardedBlock(event.getClickedBlock())) {
            return;
        }
        // 0.10.0 → 0.11.0: 에고 무기를 들고 F 체인 대기 중이면 무기별 좌/우 스킬 발동
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (plugin.egoService() != null && plugin.egoService().items().isEgoWeapon(hand)) {
            com.roy.royrpg.ego.EgoWeapon def = com.roy.royrpg.ego.EgoWeapon.byId(plugin.egoService().items().egoId(hand));
            if (def.isBow()) {
                // 빙월궁: 우클릭은 활 당기기(바닐라) — 대기만 해제하고 통과 · 좌클릭=얼음 연발 · Shift+좌클릭=얼음 장판
                chain.disarm(player);
                if (right) {
                    return;
                }
                castEgoSkill(player, player.isSneaking() ? def.skillSecond() : def.skillFirst());
                return;
            }
            chain.disarm(player);
            if (right) {
                // 우클릭의 아이템 사용(방패·음식 등)은 막습니다.
                event.setCancelled(true);
                event.setUseInteractedBlock(Event.Result.DENY);
                event.setUseItemInHand(Event.Result.DENY);
            }
            castEgoSkill(player, right ? def.skillSecond() : def.skillFirst());
            return;
        }
        if (right) {
            // 대기 중 우클릭 = 2번 스킬(SECOND). 우클릭의 아이템 사용(방패·음식·활 당기기)은 막습니다.
            chain.disarm(player);
            event.setCancelled(true);
            event.setUseInteractedBlock(Event.Result.DENY);
            event.setUseItemInHand(Event.Result.DENY);
            castChainSlot(player, category, ChainSlot.SECOND);
            return;
        }
        // 대기 중 좌클릭 = 1번 스킬(FIRST). 좌클릭 자체는 블록 파괴·스윙을 막지 않도록 취소하지 않습니다.
        chain.disarm(player);
        castChainSlot(player, category, ChainSlot.FIRST);
    }

    /** F(손 바꾸기) 이벤트 처리 (f_chain). */
    private void handleChainSwap(Player player, PlayerSwapHandItemsEvent event) {
        WeaponCategory category = plugin.skills().mainWeaponCategory(player);
        if (category == null) {
            // 무기 미소지: F·Shift+F 모두 바닐라 손 바꾸기 그대로 통과 (건축·생활 편의)
            return;
        }
        if (player.getGameMode() == GameMode.SPECTATOR || player.isDead()) {
            return;
        }
        if (player.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING) {
            return;
        }
        long now = System.currentTimeMillis();
        SkillChainService chain = plugin.skillChain();
        if (player.isSneaking()) {
            // Shift+F: 두 번 연속(toggle-double-tap-ms 이내)이면 스킬 모드 ON↔OFF, 한 번이면 안내만. 항상 취소.
            event.setCancelled(true);
            if (chain.registerShiftFTap(player, now)) {
                boolean on = chain.toggle(player);
                playChainSound(player, plugin.rpgConfig().fChainToggleSound(),
                        on ? plugin.rpgConfig().fChainToggleOnPitch() : plugin.rpgConfig().fChainToggleOffPitch());
                if (on) {
                    // 0.12.2: 빙월궁을 들고 있으면 "우클릭(2번 스킬)" 문구를 Shift+좌클릭으로 바로잡습니다.
                    ItemStack toggleHand = player.getInventory().getItemInMainHand();
                    boolean toggleBow = plugin.egoService() != null
                            && plugin.egoService().items().isEgoWeapon(toggleHand, com.roy.royrpg.config.RpgConfig.EGO_FROST_BOW);
                    String onTemplate = plugin.getConfig().getString("messages.skill-chain-on",
                            "<aqua>✦ 스킬 모드 <bold>ON</bold></aqua> <gray>— F → 좌클릭(1번 스킬) · 우클릭(2번 스킬) · F는 보류</gray>");
                    Msg.actionBarRaw(player, SkillHudService.applyBowKeyLabels(onTemplate, toggleBow), Map.of());
                } else {
                    Msg.actionBar(player, plugin, "skill-chain-off", Map.of());
                }
            } else {
                Msg.actionBar(player, plugin, "skill-chain-shift-hint", Map.of(
                        "next", chain.isEnabled(player) ? "OFF" : "ON"));
                playChainSound(player, plugin.rpgConfig().fChainArmSound(), plugin.rpgConfig().fChainCancelPitch());
            }
            return;
        }
        // 비-Shift F
        if (!chain.isEnabled(player)) {
            return; // 스킬 모드 OFF → 바닐라 손 바꾸기 통과
        }
        event.setCancelled(true);
        if (chain.isArmed(player.getUniqueId(), now)) {
            // 0.7.0: 대기 중 F → F 는 보류(아직 스킬 미정) — 미발동, 대기만 조용히 해제하고 짧게 안내합니다.
            chain.disarm(player);
            playChainSound(player, plugin.rpgConfig().fChainCancelSound(), plugin.rpgConfig().fChainCancelPitch());
            ItemStack swapHand = player.getInventory().getItemInMainHand();
            boolean egoSword = plugin.egoService() != null
                    && plugin.egoService().items().isEgoWeapon(swapHand);
            com.roy.royrpg.ego.EgoWeapon swapDef = egoSword
                    ? com.roy.royrpg.ego.EgoWeapon.byId(plugin.egoService().items().egoId(swapHand)) : null;
            boolean swapBow = swapDef != null && swapDef.isBow();
            String deferredTemplate = plugin.getConfig().getString("messages.skill-chain-deferred",
                    "<gray>F→F 스킬은 아직 보류 중입니다.</gray> <gray>→ <white>{key_first} {first}</white> · <white>{key_second} {second}</white></gray>");
            Msg.actionBarRaw(player, SkillHudService.applyBowKeyLabels(deferredTemplate, swapBow), Map.of(
                    "first", swapDef != null ? plugin.egoService().items().skillDisplayName(swapDef.skillFirst())
                            : SkillService.skillDisplayName(SkillService.skillId(category, SkillSlot.FIRST)),
                    "second", swapDef != null ? plugin.egoService().items().skillDisplayName(swapDef.skillSecond())
                            : SkillService.skillDisplayName(SkillService.skillId(category, SkillSlot.SECOND)),
                    "key_first", "[좌]",
                    "key_second", swapBow ? "[Shift+좌]" : "[우]"));
        } else {
            // F 한 번 → 스킬 입력 대기 시작 (window-ms)
            chain.arm(player, now);
            playChainSound(player, plugin.rpgConfig().fChainArmSound(), plugin.rpgConfig().fChainArmPitch());
            if (plugin.rpgConfig().skillHudActionbarEnabled()) {
                plugin.skillHud().refreshNow(player);
            } else {
                // HUD를 끈 서버에서도 대기 안내는 액션바로 보여 줍니다.
                ItemStack hintHand = player.getInventory().getItemInMainHand();
                boolean egoSword = plugin.egoService() != null
                        && plugin.egoService().items().isEgoWeapon(hintHand);
                com.roy.royrpg.ego.EgoWeapon hintDef = egoSword
                        ? com.roy.royrpg.ego.EgoWeapon.byId(plugin.egoService().items().egoId(hintHand)) : null;
                boolean hintBow = hintDef != null && hintDef.isBow();
                String armedTemplate = plugin.getConfig().getString("messages.skill-chain-armed-hint",
                        "<yellow>▶</yellow> <white>{key_first} {first}</white> <dark_gray>·</dark_gray> <white>{key_second} {second}</white> <dark_gray>·</dark_gray> <gray>[F] 보류 ({seconds}초)</gray>");
                Msg.actionBarRaw(player, SkillHudService.applyBowKeyLabels(armedTemplate, hintBow), Map.of(
                        "first", hintDef != null ? plugin.egoService().items().skillDisplayName(hintDef.skillFirst())
                                : SkillService.skillDisplayName(SkillService.skillId(category, SkillSlot.FIRST)),
                        "second", hintDef != null ? plugin.egoService().items().skillDisplayName(hintDef.skillSecond())
                                : SkillService.skillDisplayName(SkillService.skillId(category, SkillSlot.SECOND)),
                        "key_first", "[좌]",
                        "key_second", hintBow ? "[Shift+좌]" : "[우]",
                        "seconds", String.format("%.1f", plugin.rpgConfig().fChainWindowMillis() / 1000.0)));
            }
        }
    }

    /**
     * 0.3.0: F 커맨드 체인 대기 중 <b>몹을 직접 좌클릭</b>했을 때도 체인 스킬이 발동되도록 보완합니다.
     * PlayerInteractEvent는 몹 클릭에는 발화하지 않기 때문입니다. (0.7.0: 좌클릭 = 1번 스킬 FIRST)
     * 대기를 먼저 소비(disarm)한 뒤 발동하므로, 같은 클릭으로 뒤따르는 PlayerInteractEvent가 와도 중복 발동하지 않습니다.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDamageByPlayer(EntityDamageByEntityEvent event) {
        if (isDirectMode()) {
            return;
        }
        if (!(event.getDamager() instanceof Player player)) {
            return;
        }
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        WeaponCategory category = plugin.skills().mainWeaponCategory(player);
        if (category == null) {
            return;
        }
        SkillChainService chain = plugin.skillChain();
        if (!chain.isEnabled(player)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!chain.isArmed(player.getUniqueId(), now)) {
            return;
        }
        // 1회 소비: 대기를 닫고 좌클릭 = 1번 스킬(FIRST)을 발동합니다.
        chain.disarm(player);
        // 0.10.0 → 0.11.0: 에고 무기 — 좌클릭(몹 타격) = 무기별 1번 스킬 (빙월궁 Shift+좌 = 얼음 장판)
        ItemStack egoHand = player.getInventory().getItemInMainHand();
        if (plugin.egoService() != null && plugin.egoService().items().isEgoWeapon(egoHand)) {
            com.roy.royrpg.ego.EgoWeapon def = com.roy.royrpg.ego.EgoWeapon.byId(plugin.egoService().items().egoId(egoHand));
            castEgoSkill(player, def.isBow() && player.isSneaking() ? def.skillSecond() : def.skillFirst());
            return;
        }
        castChainSlot(player, category, ChainSlot.FIRST);
    }

    // ------------------------------------------------------------------
    // Click input
    // ------------------------------------------------------------------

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
        if (!isDirectMode()) {
            handleChainInteract(player, event, action, right);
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
                && isInteractionGuardedBlock(event.getClickedBlock())) {
            // 상자·문·작업대·등록 대장장이 블록 등은 바닐라/블록 리스너에 맡깁니다.
            return;
        }
        boolean sneaking = player.isSneaking();
        InputPreset cast = plugin.rpgConfig().skillCastPreset(category);
        InputPreset switchPreset = plugin.rpgConfig().skillSwitchPreset(category);
        // 좌클릭은 블록 파괴·스윙을 방해하지 않도록 이벤트를 취소하지 않습니다.
        boolean cancel = right;
        // 0.10.0 → 0.11.0: 에고 무기 — direct 모드에서도 무기별 좌(1번)/우(2번) 스킬을 발동합니다.
        ItemStack directHand = player.getInventory().getItemInMainHand();
        boolean egoSword = plugin.egoService() != null
                && plugin.egoService().items().isEgoWeapon(directHand);
        if (egoSword) {
            com.roy.royrpg.ego.EgoWeapon def = com.roy.royrpg.ego.EgoWeapon.byId(plugin.egoService().items().egoId(directHand));
            if (!def.isFlameSword()) {
                if (def.isBow()) {
                    if (right) {
                        return; // 빙월궁 우클릭 = 바닐라 활 당기기
                    }
                    castEgoSkill(player, sneaking ? def.skillSecond() : def.skillFirst());
                    return;
                }
                if (right) {
                    event.setCancelled(true);
                }
                castEgoSkill(player, right ? def.skillSecond() : def.skillFirst());
                return;
            }
        }
        if (cast.matchesClick(sneaking, right)) {
            if (egoSword) {
                if (cancel) {
                    event.setCancelled(true);
                }
                SkillSlot selected = plugin.skillSelection().effectiveSlot(player, category);
                castEgoSkill(player, selected == SkillSlot.FIRST
                        ? com.roy.royrpg.config.RpgConfig.EGO_SKILL_FLAME_PATH
                        : com.roy.royrpg.config.RpgConfig.EGO_SKILL_FLAME_WHIRLWIND);
                return;
            }
            handleCast(player, event, cancel);
            return;
        }
        if (switchPreset.matchesClick(sneaking, right)) {
            handleSwitch(player, event, cancel);
        }
    }

    // ------------------------------------------------------------------
    // F (swap hand items)
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (!isDirectMode()) {
            handleChainSwap(player, event);
            return;
        }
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

    // ------------------------------------------------------------------
    // Q (drop item) — direct 모드의 옵트인 SHIFT_Q 프리셋 전용
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onDrop(PlayerDropItemEvent event) {
        if (!isDirectMode()) {
            return; // f_chain에서는 Q(아이템 버리기)를 전혀 가로채지 않습니다.
        }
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
        if (!isDirectMode()) {
            return; // 웅크리기+점프 프리셋은 direct 모드 전용
        }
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

    /** 0.12.2: 상호작용 보호 블록 — 바닐라 상호작용 블록 + 등록된 대장장이 블록(setblock). */
    private boolean isInteractionGuardedBlock(Block block) {
        if (isInteractableBlock(block)) {
            return true;
        }
        return block != null && plugin.egoNpcService() != null && plugin.egoNpcService().isEgoBlock(block);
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
