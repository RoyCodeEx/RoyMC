package com.roy.royrpg.ego;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.combat.CombatState;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.util.Msg;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * 0.10.0 화염 에고 무기 리스너.
 *
 * <ul>
 *   <li><b>일반 공격</b>(HIGH): 에고 검 공격 — 귀속·숙련도 차단(미달 시 이벤트 취소 + {@code RoyEgoEquipDeniedEvent}),
 *       화염 속성(대상 발화 + 추가 피해 = 기본 보너스 + 강화 누적 보너스).</li>
 *   <li><b>사망 미유실</b>(HIGH): {@code PlayerDeathEvent#getDrops()}에서 에고 검을 먼저 분리·보관
 *       (GravesX 같은 MONITOR 무덤 플러그인보다 앞섬) → 리스폰 다음 틱에 복구.</li>
 *   <li><b>거래·보관 보호</b>: 타인 귀속 에고 검은 상자에서 꺼내기(클릭·쉬프트·드래그·호퍼)와
 *       드롭 아이템 줍기가 차단됩니다. 미귀속·본인 귀속 아이템은 자유롭게 보관·이동할 수 있습니다.</li>
 *   <li><b>Shift 취소</b>: 휠윈드 중 웅크리기(Shift) 입력 시 즉시 취소.</li>
 * </ul>
 */
public final class EgoListener implements Listener {
    private final RoyRPGPlugin plugin;
    private final EgoService ego;
    private final EgoSkillService skills;

    public EgoListener(RoyRPGPlugin plugin, EgoService ego, EgoSkillService skills) {
        this.plugin = plugin;
        this.ego = ego;
        this.skills = skills;
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    // ------------------------------------------------------------------
    // 일반 공격 — 화염 속성 + 귀속/숙련도 차단
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) {
            return;
        }
        if (player.isDead()) {
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!ego.items().isEgoSword(hand)) {
            return;
        }
        String egoId = ego.items().egoId(hand);
        if (egoId == null || !cfg().egoWeaponEnabled(egoId)) {
            return;
        }
        // 귀속(미귀속이면 이 공격 시도에서 귀속) + 검 숙련도 Lv.20 차단
        if (!ego.allowUse(player, hand)) {
            event.setCancelled(true);
            return;
        }
        // 스킬 피해(화염의 길·휠윈드 틱)에는 일반 공격 화염 속성을 중복 적용하지 않습니다.
        if (CombatState.currentSkill() != null) {
            return;
        }
        Entity victim = event.getEntity();
        if (!(victim instanceof LivingEntity living) || victim instanceof ArmorStand || victim.equals(player)) {
            return;
        }
        if (living instanceof Player && !cfg().egoAttackAffectPlayers(egoId)) {
            return;
        }
        int level = ego.items().level(hand);
        double bonus = cfg().egoAttackBonusDamage(egoId) + cfg().egoAttackBonusAt(egoId, level);
        if (bonus > 0.0) {
            event.setDamage(event.getDamage() + bonus);
        }
        int fireTicks = cfg().egoAttackFireTicks(egoId);
        if (fireTicks > 0 && living.getFireTicks() < fireTicks) {
            living.setFireTicks(fireTicks);
        }
        try {
            Location at = living.getLocation().add(0, living.getHeight() * 0.5, 0);
            if (at.getWorld() != null) {
                at.getWorld().spawnParticle(Particle.FLAME, at, 10, 0.3, 0.35, 0.3, 0.03);
                at.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, at, 4, 0.25, 0.3, 0.25, 0.01);
                at.getWorld().playSound(at, Sound.ENTITY_BLAZE_SHOOT, 0.45f, 1.5f);
            }
        } catch (RuntimeException ignored) {
            // 파티클/사운드 실패는 피해에 영향 없음
        }
    }

    // ------------------------------------------------------------------
    // 사망 미유실 — PlayerDeathEvent HIGH (GravesX MONITOR보다 먼저 분리)
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        try {
            ego.handleDeath(player, event.getDrops());
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("에고 무기 사망 보관 처리 중 오류: " + ex.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                ego.restorePending(player);
            }
        });
    }

    // ------------------------------------------------------------------
    // Shift(웅크리기) — 휠윈드 즉시 취소
    // ------------------------------------------------------------------

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        if (event.getInput() != null && event.getInput().isSneak()) {
            skills.forceCancelWhirlwind(event.getPlayer());
        }
    }

    // ------------------------------------------------------------------
    // 거래·보관 보호 — 타인 귀속 에고 검 차단
    // ------------------------------------------------------------------

    /** 타인에게 귀속된 에고 검인지. */
    public boolean isForeignBoundEgo(ItemStack stack, Player viewer) {
        if (stack == null || viewer == null || !ego.items().isEgoSword(stack)) {
            return false;
        }
        UUID owner = ego.items().ownerUuid(stack);
        return owner != null && !owner.equals(viewer.getUniqueId());
    }

    private static boolean isCustomEgoGui(Inventory top) {
        if (top == null) {
            return false;
        }
        Object holder = top.getHolder();
        return holder instanceof EgoNpcGui.CraftHolder || holder instanceof EgoAnvilGui.AnvilHolder;
    }

    /**
     * 상자 등 컨테이너 클릭 보호(순수 판정 — 테스트에서 직접 호출 가능).
     *
     * @return true면 클릭을 차단해야 함
     */
    public boolean blockContainerClick(Player player, Inventory top, int rawSlot, ClickType clickType, ItemStack clickedItem) {
        if (player == null || top == null) {
            return false;
        }
        int topSize = top.getSize();
        if (clickType == ClickType.DOUBLE_CLICK) {
            // 더블클릭으로 같은 종류를 모을 때도 타인 귀속 에고 검은 막습니다.
            for (int slot = 0; slot < topSize; slot++) {
                ItemStack inTop = top.getItem(slot);
                if (isForeignBoundEgo(inTop, player)) {
                    notifyBlocked(player, inTop);
                    return true;
                }
            }
            return false;
        }
        if (rawSlot < 0) {
            return false;
        }
        if (rawSlot < topSize) {
            ItemStack inTop = clickedItem != null ? clickedItem : top.getItem(rawSlot);
            if (isForeignBoundEgo(inTop, player)) {
                notifyBlocked(player, inTop);
                return true;
            }
            return false;
        }
        // 플레이어 인벤토리 칸에서 쉬프트 클릭 → 상자로 이동: 타인 귀속 에고 검은 옮기지 못하게 막습니다.
        if ((clickType == ClickType.SHIFT_LEFT || clickType == ClickType.SHIFT_RIGHT)
                && isForeignBoundEgo(clickedItem, player)) {
            notifyBlocked(player, clickedItem);
            return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        if (isCustomEgoGui(top)) {
            return;
        }
        if (top.getHolder() instanceof Player) {
            return; // 플레이어 자신의 인벤토리 화면(제작대 등 상단 없음)은 대상 아님
        }
        ItemStack current = null;
        try {
            current = event.getCurrentItem();
        } catch (RuntimeException ignored) {
            // 무시
        }
        if (blockContainerClick(player, top, event.getRawSlot(), event.getClick(), current)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        if (isCustomEgoGui(top) || top.getHolder() instanceof Player) {
            return;
        }
        for (int raw : event.getRawSlots()) {
            if (raw >= 0 && raw < top.getSize() && isForeignBoundEgo(top.getItem(raw), player)) {
                event.setCancelled(true);
                notifyBlocked(player, top.getItem(raw));
                return;
            }
        }
    }

    /** 호퍼 등 자동 이동 — 귀속된 에고 검은 어떤 방향으로도 이동하지 않습니다 (탈취·유실 방지). */
    public boolean blockAutomatedMove(ItemStack item) {
        return item != null && ego.items().isEgoSword(item) && ego.items().isBound(item);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryMove(InventoryMoveItemEvent event) {
        if (blockAutomatedMove(event.getItem())) {
            event.setCancelled(true);
        }
    }

    /** 0.10.3: 에고 검 내구도 피해 2중 차단 — unbreakable이 꺼져 있던 기존 검도 여기서 보정합니다. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onItemDamage(PlayerItemDamageEvent event) {
        ItemStack item = event.getItem();
        if (item != null && ego.items().isEgoSword(item)) {
            event.setCancelled(true);
            ego.items().ensureSwordState(item);
        }
    }

    /** 드롭 아이템 줍기 — 타인 귀속 에고 검은 주울 수 없습니다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof Player player)) {
            return;
        }
        Item item = event.getItem();
        if (item == null) {
            return;
        }
        ItemStack stack = item.getItemStack();
        if (isForeignBoundEgo(stack, player)) {
            event.setCancelled(true);
            notifyBlocked(player, stack);
        }
    }

    private void notifyBlocked(Player player, ItemStack foreignSword) {
        String gateKey = "egoOwnerBlocked:" + player.getUniqueId();
        if (!plugin.combatState().tryGate(gateKey, Math.max(250L, cfg().egoDeniedCooldownMillis()))) {
            return;
        }
        String owner = EgoItemFactory.ownerDisplayName(ego.items().ownerUuidRaw(foreignSword));
        Msg.actionBar(player, plugin, "ego-owner-blocked", java.util.Map.of("owner", owner));
        try {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.7f);
        } catch (RuntimeException ignored) {
            // 무시
        }
    }
}
