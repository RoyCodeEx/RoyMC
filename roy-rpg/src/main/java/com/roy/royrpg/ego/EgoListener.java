package com.roy.royrpg.ego;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.combat.CombatState;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.util.Msg;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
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
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * 0.10.0 → 0.12.0 에고 무기 5종 리스너.
 *
 * <ul>
 *   <li><b>일반 공격</b>(HIGH): 에고 무기 공격 — 귀속·숙련도 차단(미달 시 이벤트 취소 + {@code RoyEgoEquipDeniedEvent}),
 *       무기별 평타 효과(적염도 발화 · 천뢰부 감전 · 진천 휩쓸기 · 갓이터 나약함/둔화 + 나약함 대상 +15%).</li>
 *   <li><b>포식 누적</b>(MONITOR): 갓이터로 실제 입힌 최종 피해의 {@code lifesteal-ratio}(기본 15%)를
 *       아이템 PDC 게이지에 쌓습니다(평타 + 부식의 참격).</li>
 *   <li><b>사망 미유실</b>(HIGH): {@code PlayerDeathEvent#getDrops()}에서 에고 검을 먼저 분리·보관
 *       (GravesX 같은 MONITOR 무덤 플러그인보다 앞섬) → 리스폰 다음 틱에 복구.</li>
 *   <li><b>거래·보관 보호</b>: 타인 귀속 에고 검은 상자에서 꺼내기(클릭·쉬프트·드래그·호퍼)와
 *       드롭 아이템 줍기가 차단됩니다. 미귀속·본인 귀속 아이템은 자유롭게 보관·이동할 수 있습니다.</li>
 *   <li><b>Shift 취소</b>: 휠윈드 중 웅크리기(Shift) 입력 시 즉시 취소.</li>
 * </ul>
 */
@SuppressWarnings({"deprecation", "removal"})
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
        if (!ego.items().isEgoWeapon(hand)) {
            return;
        }
        String egoId = ego.items().egoId(hand);
        if (egoId == null || !cfg().egoWeaponEnabled(egoId)) {
            return;
        }
        // 귀속(미귀속이면 이 공격 시도에서 귀속) + 무기별 숙련도 Lv.20 차단
        if (!ego.allowUse(player, hand)) {
            event.setCancelled(true);
            return;
        }
        // 스킬 피해(화염·전격·빙결·천붕 스킬 틱)에는 일반 공격 부가 효과를 중복 적용하지 않습니다.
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
        EgoWeapon def = EgoWeapon.byId(egoId);
        if (def.isBow()) {
            return; // 빙월궁은 활 — 근접 타격은 바닐라 그대로
        }
        int level = ego.items().level(hand);
        // 0.11.0 진천: 피해 일부 방어무시(방어도 감소분의 일부만 적용) — 보너스 피해를 더하기 전 기본 피해 기준
        if (def.isJincheon()) {
            double ignoreRatio = Math.max(0.0, Math.min(1.0,
                    cfg().egoWeaponDouble(egoId, "attack.armor-ignore-ratio", 0.30)));
            applyPartialArmorIgnore(event, ignoreRatio);
        }
        double bonus = cfg().egoAttackBonusDamage(egoId) + cfg().egoAttackBonusAt(egoId, level);
        if (def.isGodEater()) {
            // 0.12.0 갓이터: 1타는 낮은 기본 피해(보너스 +1) → 나약함을 걸고, 이미 나약함이 걸린 대상(2타부터)은 +15% 추가 피해.
            double damage = event.getDamage() + Math.max(0.0, bonus);
            if (hasWeakness(living)) {
                double multiplier = Math.max(1.0, cfg().egoWeaponDouble(egoId, "attack.weakness-bonus-multiplier", 1.10));
                damage *= multiplier;
            }
            event.setDamage(damage);
            applyGodEaterAttackEffect(living, egoId);
            return;
        }
        if (bonus > 0.0) {
            event.setDamage(event.getDamage() + bonus);
        }
        switch (def) {
            case FLAME_SWORD -> applyFlameAttackEffect(living, egoId);
            case THUNDER_AXE -> applyThunderAttackEffect(living, egoId);
            case JINCHEON -> applyJincheonAttackEffect(player, living, egoId, event.getDamage());
            default -> {
                // 빙월궁은 위에서 반환
            }
        }
    }

    /** 0.12.0: 대상에게 나약함(WEAKNESS) 효과가 현재 걸려 있는지. */
    public static boolean hasWeakness(LivingEntity living) {
        if (living == null) {
            return false;
        }
        try {
            PotionEffect effect = living.getPotionEffect(PotionEffectType.WEAKNESS);
            return effect != null && effect.getDuration() > 0;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 대상 몸통 중앙(파티클·사운드 기준점). */
    private static Location effectCenter(LivingEntity living) {
        return living.getLocation().add(0, living.getHeight() * 0.5, 0);
    }

    /**
     * 0.12.0 갓이터 평타 — 나약함(WEAKNESS) + 둔화(SLOWNESS) 부여 + 어둠 파티클·사운드.
     * (추가 피해 · 나약함 대상 +15% 보너스는 onAttack에서 이미 적용됨)
     */
    private void applyGodEaterAttackEffect(LivingEntity living, String egoId) {
        int weaknessTicks = Math.max(0, cfg().egoWeaponInt(egoId, "attack.weakness-ticks", 50));
        int weaknessAmp = Math.max(0, cfg().egoWeaponInt(egoId, "attack.weakness-amplifier", 0));
        int slownessTicks = Math.max(0, cfg().egoWeaponInt(egoId, "attack.slowness-ticks", 50));
        int slownessAmp = Math.max(0, cfg().egoWeaponInt(egoId, "attack.slowness-amplifier", 0));
        try {
            if (weaknessTicks > 0) {
                living.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, weaknessTicks, weaknessAmp, true, true, true));
            }
            if (slownessTicks > 0) {
                living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slownessTicks, slownessAmp, true, true, true));
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        try {
            Location at = effectCenter(living);
            if (at.getWorld() != null) {
                at.getWorld().spawnParticle(Particle.SMOKE, at, 12, 0.32, 0.4, 0.32, 0.02);
                at.getWorld().spawnParticle(Particle.WITCH, at, 6, 0.3, 0.35, 0.3, 0.0);
                at.getWorld().spawnParticle(Particle.DUST, at, 8, 0.28, 0.32, 0.28, 0.0,
                        new Particle.DustOptions(Color.fromRGB(0x7C3AED), 0.9f));
                at.getWorld().playSound(at, Sound.ENTITY_WITHER_HURT, 0.4f, 1.35f);
            }
        } catch (RuntimeException ignored) {
            // 파티클/사운드 실패는 피해에 영향 없음
        }
    }

    /**
     * 0.12.0 갓이터 — 포식 게이지 누적 (MONITOR 단계 · 최종 피해 기준).
     *
     * <p>평타({@code currentSkill == null})와 좌클릭 {@code corrosive_slash} 스킬 피해를 모두 누적하며,
     * 다른 스킬·다른 무기의 피해·플레이어 대상(affect-players=false)은 제외합니다.
     * 누적량은 메인핸드 아이템의 PDC({@code roymc:ego_devour_stored})에 저장되어
     * 무기 스왑·재접속에도 해당 무기만 따라갑니다.</p>
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAttackFinal(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || player.isDead()) {
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        String egoId = EgoWeapon.GOD_EATER.id();
        if (!ego.items().isEgoWeapon(hand, egoId) || !cfg().egoWeaponEnabled(egoId)) {
            return;
        }
        CombatState.SkillSource skill = CombatState.currentSkill();
        if (skill != null && skill != CombatState.SkillSource.CORROSIVE_SLASH) {
            return; // 다른 스킬 피해는 누적하지 않음
        }
        Entity victim = event.getEntity();
        if (!(victim instanceof LivingEntity living) || victim instanceof ArmorStand || victim.equals(player)) {
            return;
        }
        if (living instanceof Player && !cfg().egoAttackAffectPlayers(egoId)) {
            return;
        }
        double dealt = event.getFinalDamage();
        if (dealt <= 0.0 || Double.isNaN(dealt)) {
            return;
        }
        double ratio = Math.max(0.0, Math.min(1.0,
                cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_DEVOUR, "lifesteal-ratio", 0.15)));
        if (ratio <= 0.0) {
            return;
        }
        ego.items().addDevourStored(hand, dealt * ratio);
        try {
            // 실서버 인벤토리 반영 보강 (같은 참조 미러가 아닐 때 대비)
            if (player.getInventory().getItemInMainHand() != hand) {
                player.getInventory().setItemInMainHand(hand);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    /** 적염도 평타 — 대상 발화 + 화염 파티클/사운드. */
    private void applyFlameAttackEffect(LivingEntity living, String egoId) {
        int fireTicks = cfg().egoAttackFireTicks(egoId);
        if (fireTicks > 0 && living.getFireTicks() < fireTicks) {
            living.setFireTicks(fireTicks);
        }
        try {
            Location at = effectCenter(living);
            if (at.getWorld() != null) {
                at.getWorld().spawnParticle(Particle.FLAME, at, 10, 0.3, 0.35, 0.3, 0.03);
                at.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, at, 4, 0.25, 0.3, 0.25, 0.01);
                at.getWorld().playSound(at, Sound.ENTITY_BLAZE_SHOOT, 0.45f, 1.5f);
            }
        } catch (RuntimeException ignored) {
            // 파티클/사운드 실패는 피해에 영향 없음
        }
    }

    /** 0.11.0 천뢰부 평타 — 짧은 감전 (0.5~1초 SLOWNESS 둔화, config attack.shock-ticks/shock-amplifier). */
    private void applyThunderAttackEffect(LivingEntity living, String egoId) {
        int shockTicks = Math.max(0, cfg().egoWeaponInt(egoId, "attack.shock-ticks", 12));
        int shockAmp = Math.max(0, cfg().egoWeaponInt(egoId, "attack.shock-amplifier", 0));
        if (shockTicks > 0) {
            try {
                living.addPotionEffect(new org.bukkit.potion.PotionEffect(
                        org.bukkit.potion.PotionEffectType.SLOWNESS, shockTicks, shockAmp, true, true, true));
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        try {
            Location at = effectCenter(living);
            if (at.getWorld() != null) {
                at.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, at, 14, 0.3, 0.35, 0.3, 0.08);
                at.getWorld().spawnParticle(Particle.END_ROD, at, 3, 0.2, 0.25, 0.2, 0.01);
                at.getWorld().playSound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.35f, 1.8f);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    /**
     * 0.11.0 진천 평타 — 묵직한 대검 타격음 + 주변 휩쓸기 피해.
     * 0.12.2: 모루(ANVIL_LAND)·종소리 계열을 빼고 저음 대검 타격 조합(아이언 골렘 피격 저음 + 강타 + 낮은 폭발)으로 교체.
     * (공격력 보너스·방어 일부 무시는 onAttack에서 이미 적용됨)
     */
    private void applyJincheonAttackEffect(Player player, LivingEntity victim, String egoId, double hitDamage) {
        try {
            Location at = effectCenter(victim);
            if (at.getWorld() != null) {
                at.getWorld().playSound(at, Sound.ENTITY_IRON_GOLEM_HURT, 0.85f, 0.55f);
                at.getWorld().playSound(at, Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.9f, 0.7f);
                at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.3f, 0.6f);
                at.getWorld().spawnParticle(Particle.SWEEP_ATTACK, at, 1, 0.05, 0.05, 0.05, 0.0);
                at.getWorld().spawnParticle(Particle.CRIT, at, 8, 0.25, 0.3, 0.25, 0.1);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        // 휩쓸기 기본 탑재 — 맞은 대상 주변으로 피해 확산
        double radius = Math.max(0.5, cfg().egoWeaponDouble(egoId, "attack.sweep-radius", 2.5));
        double ratio = Math.max(0.0, Math.min(2.0, cfg().egoWeaponDouble(egoId, "attack.sweep-damage-ratio", 0.35)));
        double minDamage = Math.max(0.0, cfg().egoWeaponDouble(egoId, "attack.sweep-min-damage", 2.0));
        if (ratio <= 0.0) {
            return;
        }
        double sweepDamage = Math.max(minDamage, hitDamage * ratio);
        if (sweepDamage <= 0.0) {
            return;
        }
        boolean allowPvp = cfg().egoAttackAffectPlayers(egoId);
        Location center = victim.getLocation();
        if (center.getWorld() == null) {
            return;
        }
        for (Entity entity : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity target) || target.equals(victim) || target.equals(player)) {
                continue;
            }
            if (target instanceof ArmorStand || target.isDead() || !target.isValid()) {
                continue;
            }
            if (!plugin.skills().isValidTarget(player, target)) {
                continue;
            }
            if (target instanceof Player && !allowPvp) {
                continue;
            }
            if (target.getLocation().distanceSquared(center) > radius * radius) {
                continue;
            }
            plugin.skills().dealSkillDamage(player, target, sweepDamage,
                    com.roy.royrpg.combat.CombatState.SkillSource.JINCHEON_SWEEP, false);
        }
    }

    /**
     * 0.11.0 진천 — 피해 일부 방어무시: 방어도(ARMOR) 감소분 중 {@code ignoreRatio} 비율만큼 무시합니다.
     * (0.3이면 방어도 감소의 30%를 무시 → 방어도 감소의 70%만 적용)
     */
    private static void applyPartialArmorIgnore(EntityDamageByEntityEvent event, double ignoreRatio) {
        if (ignoreRatio <= 0.0) {
            return;
        }
        try {
            if (!event.isApplicable(EntityDamageByEntityEvent.DamageModifier.ARMOR)) {
                return;
            }
            // DamageModifier 값은 "최종 피해에 더해지는 증감분"입니다. 방어도 감소분(음수)의 일부만 남깁니다.
            double armorDelta = event.getDamage(EntityDamageByEntityEvent.DamageModifier.ARMOR);
            if (armorDelta >= 0.0) {
                return; // 방어도로 줄어든 피해가 없으면 무시할 것도 없음
            }
            if (ignoreRatio >= 1.0) {
                event.setDamage(EntityDamageByEntityEvent.DamageModifier.ARMOR, 0.0);
            } else {
                event.setDamage(EntityDamageByEntityEvent.DamageModifier.ARMOR, armorDelta * (1.0 - ignoreRatio));
            }
        } catch (RuntimeException ignored) {
            // 모디파이어를 직접 못 바꾸는 경우에도 피해는 그대로 들어갑니다.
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
