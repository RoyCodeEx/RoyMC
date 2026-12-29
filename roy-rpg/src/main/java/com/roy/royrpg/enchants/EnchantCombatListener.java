package com.roy.royrpg.enchants;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.combat.CombatImpulse;
import com.roy.royrpg.combat.CombatState;
import com.roy.royrpg.combat.CombatState.SkillSource;
import com.roy.royrpg.combat.FlightTargets;
import com.roy.royrpg.combat.ProjectileTagger;
import com.roy.royrpg.combat.PullVector;
import com.roy.royrpg.combat.SkillDamage;
import com.roy.royrpg.protection.ProtectionGuard;
import com.roy.royrpg.skill.SkillEffects;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Warden;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * 무기 인챈트 11종 — 1차(흡혈·번개 일격·승천·표식·냉기 화살·견인) + 2차(빙결·검기 증폭(스킬 쪽)·파쇄·화염폭·급소),
 * 속박 적중, 무기 숙련 XP 훅.
 */
@SuppressWarnings({"removal", "deprecation"})
public final class EnchantCombatListener implements Listener {
    private record Credit(Player player, long until) {
    }

    private final RoyRPGPlugin plugin;
    private final Map<UUID, Credit> ascendedBy = new HashMap<>();

    public EnchantCombatListener(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // Pre-damage: armor ignore (분쇄 일격), 표식 피해 증가, 전투 시각 기록
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageHigh(EntityDamageEvent event) {
        if (CombatState.armorIgnoreActive() && event.isApplicable(EntityDamageEvent.DamageModifier.ARMOR)) {
            try {
                event.setDamage(EntityDamageEvent.DamageModifier.ARMOR, 0.0D);
            } catch (RuntimeException ignored) {
                // 방어도 모디파이어를 직접 못 바꾸는 경우에도 피해는 그대로 들어갑니다.
            }
        }
        Entity victim = event.getEntity();
        if (victim instanceof LivingEntity living && plugin.marks().isMarked(living) && event.getDamage() > 0) {
            event.setDamage(event.getDamage() * (1.0D + plugin.marks().damageBonus()));
        }
        if (victim instanceof Player player) {
            plugin.combatState().markHit(player.getUniqueId());
            plugin.jobService().markCombat(player);
        }
        if (event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Player attacker) {
            plugin.jobService().markCombat(attacker);
            if (victim instanceof LivingEntity livingVictim && !(victim instanceof ArmorStand) && event.getDamage() > 0) {
                applySecondWaveDamage(attacker, livingVictim, event);
            }
        }
    }

    /**
     * 0.3.0 2차 무기 인챈트의 피해 보정(HIGH 단계 — 방어도 적용 전 기본 피해).
     * <ul>
     *   <li>급소: 창으로 3.5블록 이상 떨어진 적을 찌르면 피해 배율 증가(견인과 상호 배타 — 둘 다 있으면 견인 우선)</li>
     *   <li>파쇄: 도끼 타격에 추가 피해(PvE), PvP 허용 시에는 MONITOR에서 방패 쿨다운을 연장</li>
     * </ul>
     */
    private void applySecondWaveDamage(Player attacker, LivingEntity victim, EntityDamageEvent event) {
        ItemStack weapon = attacker.getInventory().getItemInMainHand();
        EnumSet<SpecialEnchant> enchants = plugin.enchantBooks().enchantsOn(weapon);
        if (enchants.isEmpty()) {
            return;
        }
        Material type = weapon.getType();
        if (enchants.contains(SpecialEnchant.VITAL_POINT) && !enchants.contains(SpecialEnchant.PULL)
                && WeaponCategory.isSpear(type) && allowsOnTarget(victim, "vital-point")) {
            double distance = attacker.getEyeLocation().distance(victim.getLocation().add(0, victim.getHeight() * 0.5, 0));
            double threshold = plugin.rpgConfig().enchantDouble("vital-point", "distance-threshold", 3.5);
            if (distance >= threshold) {
                double multiplier = plugin.rpgConfig().enchantDouble("vital-point", "damage-multiplier", 1.35);
                event.setDamage(event.getDamage() * multiplier);
            }
        }
        if (enchants.contains(SpecialEnchant.SHATTER) && shatterWeapon(weapon) && allowsOnTarget(victim, "shatter")) {
            double bonus = plugin.rpgConfig().enchantDouble("shatter", "bonus-damage", 2.0);
            if (bonus > 0) {
                event.setDamage(event.getDamage() + bonus);
            }
        }
    }

    /**
     * 0.11.0 파쇄(SHATTER) 적용 무기 판정 — 도끼(기존) 또는 진천(ego_id=jincheon) 전용.
     * 적염도·천뢰부·빙월궁·바닐라 검은 여전히 파쇄 효과가 적용되지 않습니다.
     */
    public static boolean shatterWeapon(ItemStack weapon) {
        if (weapon == null || weapon.getType().isAir()) {
            return false;
        }
        return WeaponCategory.isAxe(weapon.getType()) || com.roy.royrpg.ego.EgoWeapon.isJincheonItem(weapon);
    }

    /** PvE 전용 기본(allow-pvp: false) 정책 판정. 플레이어 대상에만 옵션을 확인합니다. */
    private boolean allowsOnTarget(LivingEntity victim, String enchantKey) {
        return !(victim instanceof Player) || plugin.rpgConfig().enchantAllowPvp(enchantKey);
    }

    // ------------------------------------------------------------------
    // Post-damage: 무기 숙련 XP + 무기 인챈트 효과
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamageMonitor(EntityDamageByEntityEvent event) {
        if (event.isCancelled()) {
            return;
        }
        Entity damager = event.getDamager();
        Player attacker;
        ItemStack weapon;
        boolean projectile = false;
        if (damager instanceof Player p) {
            attacker = p;
            weapon = p.getInventory().getItemInMainHand();
        } else if (damager instanceof AbstractArrow arrow && arrow.getShooter() instanceof Player p) {
            attacker = p;
            weapon = arrow.getWeapon() != null ? arrow.getWeapon() : p.getInventory().getItemInMainHand();
            projectile = true;
        } else {
            return;
        }
        double finalDamage = event.getFinalDamage();
        if (finalDamage <= 0) {
            return;
        }
        Entity victimEntity = event.getEntity();
        if (!(victimEntity instanceof LivingEntity victim) || victim instanceof ArmorStand) {
            return;
        }
        WeaponCategory category = projectile ? WeaponCategory.BOW_CROSSBOW : WeaponCategory.of(weapon.getType());
        if (category != null) {
            plugin.weaponProficiency().addCombatXp(attacker, category, finalDamage);
        }
        if (projectile) {
            return;
        }
        EnumSet<SpecialEnchant> enchants = plugin.enchantBooks().enchantsOn(weapon);
        if (enchants.isEmpty()) {
            return;
        }
        SkillSource source = CombatState.currentSkill();
        UUID attackerId = attacker.getUniqueId();

        // 흡혈
        if (enchants.contains(SpecialEnchant.LIFESTEAL)) {
            long cooldown = plugin.rpgConfig().enchantLong("lifesteal", "internal-cooldown-ms", 1000L);
            if (plugin.combatState().tryGate("lifesteal:" + attackerId, cooldown)) {
                AttributeInstance maxAttr = attacker.getAttribute(Attribute.MAX_HEALTH);
                double max = maxAttr != null ? maxAttr.getValue() : 20.0D;
                if (attacker.getHealth() < max) {
                    double heal = plugin.rpgConfig().enchantDouble("lifesteal", "heal", 1.0);
                    attacker.setHealth(Math.min(max, attacker.getHealth() + heal));
                    Location at = attacker.getLocation().add(0, 1.2, 0);
                    // 0.2.0 이펙트: 하트 + 초록 토템 잔광 + 청량음
                    SkillEffects.safe(attacker.getWorld(), Particle.HEART, at, 4, 0.35, 0.35, 0.35, 0.02);
                    SkillEffects.safe(attacker.getWorld(), Particle.TOTEM_OF_UNDYING, at, 6, 0.3, 0.35, 0.3, 0.05);
                    attacker.getWorld().playSound(attacker.getLocation(), Sound.ITEM_HONEY_BOTTLE_DRINK, 0.5f, 1.5f);
                }
            }
        }

        // 번개 일격
        if (enchants.contains(SpecialEnchant.LIGHTNING)) {
            double chance = plugin.rpgConfig().enchantDouble("lightning", "chance", 0.2);
            if (source != null) {
                chance *= plugin.rpgConfig().enchantDouble("lightning", "skill-chance-multiplier", 0.5);
            }
            long cooldown = plugin.rpgConfig().enchantLong("lightning", "internal-cooldown-ms", 3000L);
            if (Math.random() < chance && plugin.combatState().tryGate("lightning:" + attackerId, cooldown)) {
                Location at = victim.getLocation();
                victim.getWorld().strikeLightningEffect(at);
                // 0.2.0 이펙트: 전기 스파크 + 섬광 + 천둥/타격음
                SkillEffects.safe(victim.getWorld(), Particle.ELECTRIC_SPARK, at.clone().add(0, 1.0, 0), 28, 0.6, 0.9, 0.6, 0.15);
                SkillEffects.safe(victim.getWorld(), Particle.FLASH, at.clone().add(0, 1.2, 0), 1, 0.0, 0.0, 0.0, 0.0);
                SkillEffects.dustBurst(victim.getWorld(), at.clone().add(0, 1.0, 0), Color.fromRGB(140, 220, 255), 1.0f, 14, 0.5);
                victim.getWorld().playSound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.9f, 1.2f);
            }
        }

        // 승천 (철퇴 전용) — 0.2.0: 1틱 지연 적용으로 바닐라 넉백 덮어쓰기 방지
        if (enchants.contains(SpecialEnchant.ASCEND) && weapon.getType() == Material.MACE
                && !isAscendExcluded(victim)) {
            long cooldown = plugin.rpgConfig().enchantLong("ascend", "internal-cooldown-ms-per-target", 3000L);
            if (plugin.combatState().tryGate("ascend:" + victim.getUniqueId(), cooldown)) {
                int ceiling = plugin.rpgConfig().enchantInt("ascend", "ceiling-check-height", 4);
                boolean blockedAbove = ceiling > 0 && !victim.getLocation().add(0, ceiling, 0).getBlock().isPassable();
                if (!blockedAbove) {
                    double velocity = plugin.rpgConfig().enchantDouble("ascend", "velocity", 1.2);
                    ascendedBy.put(victim.getUniqueId(), new Credit(attacker, System.currentTimeMillis() + 15_000L));
                    CombatImpulse.scheduleOneTickLater(plugin, victim, new Vector(0, velocity, 0), () -> {
                        victim.setFallDistance(0F);
                        playAscendEffect(victim);
                    });
                }
            }
        }

        // 견인 (창 전용, 삼지창 제외) — 0.2.0: 1틱 지연 + 앞쪽 목표점 벡터 + 가까우면 밀림 방지
        // 0.2.1 A안: 기본 target-distance 2.6 (config enchants.pull.target-distance)
        if (enchants.contains(SpecialEnchant.PULL) && WeaponCategory.isSpear(weapon.getType())
                && !isPullExcluded(victim)) {
            applyPull(attacker, victim);
        }

        // 속박 찌르기 적중 처리 (창·삼지창)
        if (WeaponCategory.isSpear(weapon.getType()) || WeaponCategory.isTrident(weapon.getType())) {
            plugin.skills().applyBindOnHit(attacker, victim);
        }

        applySecondWaveEffects(attacker, victim, weapon, enchants);
    }

    /** 0.3.0 2차 무기 인챈트 효과(빙결·파쇄·급소). */
    private void applySecondWaveEffects(Player attacker, LivingEntity victim, ItemStack weapon, EnumSet<SpecialEnchant> enchants) {
        Material type = weapon.getType();
        // 빙결 (검·도끼): 둔화 + 냉기 파편, 대상별 재적용 쿨타임
        if (enchants.contains(SpecialEnchant.FROST) && (WeaponCategory.isSword(type) || WeaponCategory.isAxe(type))
                && allowsOnTarget(victim, "frost")) {
            long cooldown = plugin.rpgConfig().enchantLong("frost", "internal-cooldown-ms", 5000L);
            if (plugin.combatState().tryGate("frost:" + victim.getUniqueId(), cooldown)) {
                boolean pvpTarget = victim instanceof Player;
                double seconds = plugin.rpgConfig().enchantDouble("frost",
                        pvpTarget ? "pvp-slow-seconds" : "slow-seconds", 1.0);
                int amplifier = plugin.rpgConfig().enchantInt("frost", "slow-amplifier", 0);
                victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,
                        Math.max(1, (int) Math.round(seconds * 20.0)), Math.max(0, amplifier), true, true, true));
                playFrostEffect(victim);
            }
        }
        // 파쇄 (도끼): 파편 이펙트, PvP 허용 시 방패 쿨다운 연장
        if (enchants.contains(SpecialEnchant.SHATTER) && shatterWeapon(weapon)) {
            if (victim instanceof Player playerVictim) {
                if (plugin.rpgConfig().enchantAllowPvp("shatter")) {
                    extendShieldCooldown(playerVictim);
                }
            } else {
                playShatterEffect(victim);
            }
        }
        // 급소 (창): 3.5블록 이상 적중 시 CRIT 파티클
        if (enchants.contains(SpecialEnchant.VITAL_POINT) && !enchants.contains(SpecialEnchant.PULL)
                && WeaponCategory.isSpear(type) && allowsOnTarget(victim, "vital-point")) {
            double distance = attacker.getEyeLocation().distance(victim.getLocation().add(0, victim.getHeight() * 0.5, 0));
            double threshold = plugin.rpgConfig().enchantDouble("vital-point", "distance-threshold", 3.5);
            if (distance >= threshold) {
                playVitalPointEffect(victim);
            }
        }
    }

    /** 빙결 이펙트: SNOWFLAKE + 청백 DUST + 서리 소리. 테스트에서 직접 호출 가능. */
    public static void playFrostEffect(LivingEntity victim) {
        if (victim == null || !victim.isValid()) {
            return;
        }
        Location at = victim.getLocation().add(0, victim.getHeight() * 0.55, 0);
        SkillEffects.safe(victim.getWorld(), Particle.SNOWFLAKE, at, 18, 0.35, 0.45, 0.35, 0.03);
        SkillEffects.safe(victim.getWorld(), Particle.WHITE_ASH, at, 8, 0.3, 0.35, 0.3, 0.02);
        SkillEffects.dustBurst(victim.getWorld(), at, Color.fromRGB(150, 220, 255), 1.0f, 14, 0.35);
        victim.getWorld().playSound(victim.getLocation(), Sound.BLOCK_POWDER_SNOW_PLACE, 0.9f, 1.35f);
        victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_PLAYER_HURT_FREEZE, 0.6f, 1.4f);
    }

    /** 파쇄 이펙트: 방어구 파편(BLOCK/CRIT) + 묵직한 타격음. 테스트에서 직접 호출 가능. */
    public static void playShatterEffect(LivingEntity victim) {
        if (victim == null || !victim.isValid()) {
            return;
        }
        Location at = victim.getLocation().add(0, victim.getHeight() * 0.55, 0);
        Location ground = victim.getLocation();
        SkillEffects.debris(victim.getWorld(), ground, 1.2, 12, 2);
        SkillEffects.safe(victim.getWorld(), Particle.CRIT, at, 14, 0.35, 0.4, 0.35, 0.15);
        SkillEffects.safe(victim.getWorld(), Particle.ENCHANTED_HIT, at, 10, 0.3, 0.35, 0.3, 0.12);
        SkillEffects.safe(victim.getWorld(), Particle.SWEEP_ATTACK, at, 2, 0.2, 0.2, 0.2, 0);
        victim.getWorld().playSound(ground, Sound.ITEM_SHIELD_BREAK, 0.9f, 1.1f);
        victim.getWorld().playSound(ground, Sound.BLOCK_ANVIL_LAND, 0.7f, 1.25f);
        victim.getWorld().playSound(ground, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 0.8f);
    }

    /** 급소 이펙트: CRIT + 붉은 DUST + 묵직한 찌르기 소리. 테스트에서 직접 호출 가능. */
    public static void playVitalPointEffect(LivingEntity victim) {
        if (victim == null || !victim.isValid()) {
            return;
        }
        Location at = victim.getLocation().add(0, victim.getHeight() * 0.6, 0);
        SkillEffects.safe(victim.getWorld(), Particle.CRIT, at, 16, 0.3, 0.35, 0.3, 0.25);
        SkillEffects.dustBurst(victim.getWorld(), at, Color.fromRGB(255, 80, 80), 0.9f, 12, 0.3);
        SkillEffects.safe(victim.getWorld(), Particle.SWEEP_ATTACK, at, 1, 0.1, 0.1, 0.1, 0);
        victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 1.3f);
    }

    /**
     * PvP 허용 시 파쇄의 방패 쿨다운 연장: 막지 않아도 쿨다운을 주고, 막아 바닐라가 100틱을 준 경우에도
     * 그 위에 추가로 {@code shield-extend-ticks}만큼 더합니다(바닐라가 덮어쓰지 않도록 1틱 뒤 적용).
     */
    private void extendShieldCooldown(Player victim) {
        int extend = plugin.rpgConfig().enchantInt("shatter", "shield-extend-ticks", 60);
        if (extend <= 0) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!victim.isOnline() || victim.isDead()) {
                return;
            }
            int current = victim.getCooldown(Material.SHIELD);
            victim.setCooldown(Material.SHIELD, Math.max(0, current) + extend);
            playShatterEffect(victim);
        }, 1L);
    }

    private boolean isAscendExcluded(LivingEntity victim) {
        if (victim instanceof Player || victim instanceof Boss || victim instanceof Warden) {
            return true;
        }
        if (victim instanceof Tameable tameable && tameable.isTamed()) {
            return true;
        }
        if (victim instanceof Villager || victim instanceof AbstractVillager) {
            return true;
        }
        return victim.customName() != null || victim instanceof ArmorStand;
    }

    private boolean isPullExcluded(LivingEntity victim) {
        if (victim instanceof Boss || victim instanceof Warden || FlightTargets.isFlying(victim)) {
            return true;
        }
        if (victim instanceof Player) {
            return !plugin.rpgConfig().getBoolean("enchants.pull.allow-pvp", false);
        }
        AttributeInstance kb = victim.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        double maxResistance = plugin.rpgConfig().enchantDouble("pull", "max-knockback-resistance", 0.8);
        return kb != null && kb.getValue() >= maxResistance;
    }

    private void applyPull(Player attacker, LivingEntity victim) {
        Location attackerLoc = attacker.getLocation();
        Location victimLoc = victim.getLocation();
        double target = plugin.rpgConfig().pullTargetDistance();
        if (victim instanceof Player) {
            target *= plugin.rpgConfig().enchantDouble("pull", "pvp-distance-ratio", 0.5);
        }
        double guard = plugin.rpgConfig().pullGuardMargin();
        Vector horizontal = victimLoc.toVector().subtract(attackerLoc.toVector()).setY(0);
        double dist = horizontal.length();
        if (dist < 0.05) {
            return;
        }
        // 벽이 있으면 목표 거리를 벽 앞으로 줄입니다.
        Location chest = attackerLoc.clone().add(0, 0.9, 0);
        RayTraceResult wall = attacker.getWorld().rayTraceBlocks(chest, horizontal.clone().normalize(), dist - 0.05,
                FluidCollisionMode.NEVER, true);
        if (wall != null && wall.getHitBlock() != null) {
            double wallDist = wall.getHitPosition().toLocation(attacker.getWorld()).distance(chest);
            target = Math.max(0.8, Math.min(target, wallDist - 0.5));
        }
        double speed = plugin.rpgConfig().enchantDouble("pull", "speed", 0.9);
        double yLift = plugin.rpgConfig().pullYLift();
        Vector velocity = PullVector.compute(attackerLoc, attackerLoc.getDirection(), victimLoc,
                victim.isOnGround(), target, guard, speed, yLift);
        if (velocity == null) {
            // 이미 앞쪽 목표 거리 이내 → 밀어내지 않고 그대로 둡니다.
            return;
        }
        if (plugin.rootService().isRooted(victim)) {
            plugin.rootService().release(victim);
        }
        Location effectFrom = victim.getLocation().add(0, victim.getHeight() * 0.55, 0);
        CombatImpulse.scheduleOneTickLater(plugin, victim, velocity, () -> playPullEffect(victim, effectFrom));
    }

    /** 승천 상승 이펙트: 나선형 CLOUD + GUST + 바람 효과음. 테스트에서 직접 호출 가능. */
    public static void playAscendEffect(LivingEntity victim) {
        if (victim == null || !victim.isValid()) {
            return;
        }
        Location base = victim.getLocation();
        for (int i = 0; i < 12; i++) {
            double t = i / 11.0;
            double angle = t * Math.PI * 4.0;
            double r = 0.55 * (1.0 - t * 0.55);
            Location at = base.clone().add(Math.cos(angle) * r, 0.25 + t * 2.2, Math.sin(angle) * r);
            SkillEffects.safe(victim.getWorld(), Particle.CLOUD, at, 1, 0.03, 0.03, 0.03, 0.01);
            if (i % 3 == 0) {
                SkillEffects.safe(victim.getWorld(), Particle.GUST, at, 1, 0.05, 0.05, 0.05, 0.02);
            }
        }
        SkillEffects.safe(victim.getWorld(), Particle.GUST_EMITTER_SMALL, base.clone().add(0, 0.2, 0), 1, 0.1, 0.05, 0.1, 0.0);
        victim.getWorld().playSound(base, Sound.ENTITY_BREEZE_WIND_BURST, 0.9f, 1.0f);
        victim.getWorld().playSound(base, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 0.9f, 0.8f);
    }

    /** 견인 궤적 이펙트: 적→플레이어 SOUL_FIRE_FLAME/CRIT + 사슬·삼지창 소리. 테스트에서 직접 호출 가능. */
    public static void playPullEffect(LivingEntity victim, Location effectFrom) {
        if (victim == null || !victim.isValid()) {
            return;
        }
        Location from = effectFrom == null ? victim.getLocation().add(0, victim.getHeight() * 0.55, 0) : effectFrom;
        Location to = victim.getLocation().add(victim.getVelocity().clone().multiply(2.5)).add(0, victim.getHeight() * 0.55, 0);
        SkillEffects.line(victim.getWorld(), from, to, 10, Particle.SOUL_FIRE_FLAME, 0.04);
        SkillEffects.line(victim.getWorld(), from, to, 7, Particle.CRIT, 0.05);
        SkillEffects.safe(victim.getWorld(), Particle.SOUL, from, 4, 0.2, 0.2, 0.2, 0.02);
        victim.getWorld().playSound(from, Sound.ITEM_TRIDENT_RETURN, 0.9f, 1.2f);
        victim.getWorld().playSound(from, Sound.BLOCK_CHAIN_PLACE, 0.8f, 1.4f);
    }

    // ------------------------------------------------------------------
    // Death: 처치 XP + 승천 낙하 귀속
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        Credit credit = ascendedBy.remove(entity.getUniqueId());
        if (entity.getKiller() == null && credit != null && credit.until() >= System.currentTimeMillis()
                && credit.player() != null && credit.player().isOnline()) {
            entity.setKiller(credit.player());
        }
        plugin.marks().clear(entity.getUniqueId());
        Player killer = entity.getKiller();
        if (killer == null) {
            return;
        }
        // 0.6.0: 처치 보상 한 곳 처리 — 1타 인정 파티 공유 XP(파티 배율 × 동적 난이도 XP 보너스) ·
        // HUNT 퀘스트 집계(파티 합산 share-hunt-quest 포함). 내부에서 Frontier·분리 월드·몹 종류를 검증합니다.
        plugin.partyService().handleMobKill(killer, entity);
    }

    // ------------------------------------------------------------------
    // Arrows: 발사 시 PDC 태깅 + 꿰뚫는 일격, 착탄 시 표식·냉기 화살
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShootBow(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!(event.getProjectile() instanceof AbstractArrow arrow)) {
            return;
        }
        ItemStack weapon = event.getBow() != null ? event.getBow() : event.getConsumable();
        EnumSet<SpecialEnchant> enchants = plugin.enchantBooks().enchantsOn(weapon);
        boolean pierce = plugin.combatState().consumePierce(player.getUniqueId());
        if (pierce) {
            int pierceLevel = plugin.rpgConfig().skillInt("bow-pierce", "pierce-level", 4);
            arrow.setPierceLevel((byte) Math.max(arrow.getPierceLevel(), pierceLevel));
            double multiplier = plugin.rpgConfig().skillDouble("bow-pierce", "multiplier", 1.5);
            arrow.setDamage(arrow.getDamage() * multiplier);
            // 0.2.0 이펙트: 관통 사격 화살 궤적 END_ROD/FLAME + 전기 스파크
            Location eye = player.getEyeLocation();
            Vector dir = eye.getDirection().normalize();
            Location start = eye.clone().add(dir.clone().multiply(0.6));
            Location end = eye.clone().add(dir.clone().multiply(4.5));
            SkillEffects.line(player.getWorld(), start, end, 10, Particle.END_ROD, 0.03);
            SkillEffects.line(player.getWorld(), start, end, 8, Particle.FLAME, 0.03);
            SkillEffects.safe(player.getWorld(), Particle.ELECTRIC_SPARK, eye.clone().add(dir.clone().multiply(1.4)),
                    10, 0.15, 0.15, 0.15, 0.04);
            SkillEffects.safe(player.getWorld(), Particle.SWEEP_ATTACK, eye.clone().add(dir.clone().multiply(1.6)),
                    2, 0.1, 0.1, 0.1, 0);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1.0f, 1.6f);
        }
        plugin.projectileTagger().tag(arrow, pierce ? "SKILL_PIERCE" : ProjectileTagger.KIND_NORMAL, enchants, pierce);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)) {
            return;
        }
        EnumSet<SpecialEnchant> enchants = plugin.projectileTagger().enchants(arrow);
        if (enchants.isEmpty()) {
            return;
        }
        Location impact;
        if (event.getHitEntity() != null) {
            impact = event.getHitEntity().getLocation();
        } else if (event.getHitBlock() != null) {
            org.bukkit.block.BlockFace face = event.getHitBlockFace() != null
                    ? event.getHitBlockFace() : org.bukkit.block.BlockFace.UP;
            impact = event.getHitBlock().getRelative(face).getLocation().add(0.5, 0.5, 0.5);
        } else {
            impact = arrow.getLocation();
        }
        if (event.getHitEntity() instanceof LivingEntity hit && enchants.contains(SpecialEnchant.MARK)) {
            plugin.marks().apply(hit);
        }
        if (enchants.contains(SpecialEnchant.FROST_ARROW) && !ProtectionGuard.isProtected(plugin, impact)) {
            spawnFrostCloud(impact, arrow);
        }
        if (enchants.contains(SpecialEnchant.FLAME_BLAST)) {
            tryFlameBlast(arrow, impact, event);
        }
    }

    /**
     * 0.3.0 화염폭(석궁): 착탄 지점 반경 폭발 피해. world.createExplosion은 절대 사용하지 않습니다(지형 파괴·불 없음).
     * 다중 사격은 시선과 가장 가까운 가운데 1발만 폭발(center-arrow-only), 보호 구역·아군(플레이어)·길들인 동물·주민 제외.
     */
    public void tryFlameBlast(AbstractArrow arrow, Location impact, ProjectileHitEvent event) {
        if (arrow == null || impact == null || !(arrow.getShooter() instanceof Player shooter)) {
            return;
        }
        boolean centerOnly = plugin.rpgConfig().enchantBoolean("flame-blast", "center-arrow-only", true);
        if (centerOnly && !plugin.projectileTagger().isCenter(arrow)) {
            return;
        }
        boolean allowPvp = plugin.rpgConfig().enchantAllowPvp("flame-blast");
        if (event != null && event.getHitEntity() instanceof Player && !allowPvp) {
            return;
        }
        if (ProtectionGuard.isProtected(plugin, impact)) {
            return;
        }
        double radius = Math.max(0.5, plugin.rpgConfig().enchantDouble("flame-blast", "radius", 2.8));
        double damage = plugin.rpgConfig().enchantDouble("flame-blast", "damage", 6.0);
        double radiusSq = radius * radius;
        for (Entity entity : impact.getWorld().getNearbyEntities(impact, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity target) || EnchantTargets.isExcluded(target, shooter, allowPvp)) {
                continue;
            }
            Location center = target.getLocation().add(0, target.getHeight() * 0.5, 0);
            if (center.distanceSquared(impact) > radiusSq) {
                continue;
            }
            CombatState.enterSkill(SkillSource.FLAME_BLAST, false);
            try {
                SkillDamage.deal(target, damage, shooter);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("화염폭 피해 처리 실패: " + ex.getMessage());
            } finally {
                CombatState.exitSkill();
            }
        }
        playFlameBlastEffect(impact, radius);
    }

    /** 화염폭 폭발 이펙트(지형 파괴 없음). 테스트에서 직접 호출 가능. */
    public static void playFlameBlastEffect(Location impact, double radius) {
        if (impact == null || impact.getWorld() == null) {
            return;
        }
        Location burst = impact.clone().add(0, 0.3, 0);
        double r = Math.max(0.5, radius);
        SkillEffects.safe(impact.getWorld(), Particle.EXPLOSION_EMITTER, burst, 1, 0.0, 0.0, 0.0, 0.0);
        SkillEffects.safe(impact.getWorld(), Particle.FLAME, burst, 36, r * 0.35, r * 0.25, r * 0.35, 0.08);
        SkillEffects.safe(impact.getWorld(), Particle.LARGE_SMOKE, burst, 14, r * 0.3, r * 0.2, r * 0.3, 0.03);
        SkillEffects.safe(impact.getWorld(), Particle.GUST, burst, 3, 0.4, 0.2, 0.4, 0.05);
        SkillEffects.dustBurst(impact.getWorld(), burst, Color.fromRGB(255, 120, 30), 1.2f, 20, r * 0.35);
        SkillEffects.ring(impact.getWorld(), impact, r * 0.7, 16, 0.25, Particle.FLAME, 1);
        impact.getWorld().playSound(impact, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.15f);
        impact.getWorld().playSound(impact, Sound.ENTITY_BLAZE_SHOOT, 0.7f, 1.3f);
    }

    private void spawnFrostCloud(Location location, Projectile arrow) {
        float radius = (float) plugin.rpgConfig().enchantDouble("frost-arrow", "radius", 2.5);
        int duration = plugin.rpgConfig().enchantInt("frost-arrow", "duration-ticks", 100);
        int wait = plugin.rpgConfig().enchantInt("frost-arrow", "wait-ticks", 5);
        int slowTicks = plugin.rpgConfig().enchantInt("frost-arrow", "slow-ticks", 40);
        int amplifier = plugin.rpgConfig().enchantInt("frost-arrow", "slow-amplifier", 0);
        location.getWorld().spawn(location, AreaEffectCloud.class, cloud -> {
            cloud.setRadius(radius);
            cloud.setRadiusPerTick(-0.01f);
            cloud.setDuration(duration);
            cloud.setWaitTime(wait);
            cloud.setParticle(Particle.SNOWFLAKE);
            cloud.addCustomEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowTicks, amplifier), true);
            cloud.setDurationOnUse(0);
            cloud.setRadiusOnUse(0);
            if (arrow.getShooter() != null) {
                cloud.setSource(arrow.getShooter());
            }
        });
        // 0.2.0 이펙트: 착탄 지점 냉기 폭발(SNOWFLAKE + ITEM_SNOWBALL + 청백 DUST) + 얼음 소리
        Location burst = location.clone().add(0, 0.4, 0);
        SkillEffects.safe(location.getWorld(), Particle.SNOWFLAKE, burst, 26, radius * 0.35, 0.3, radius * 0.35, 0.05);
        SkillEffects.safe(location.getWorld(), Particle.ITEM_SNOWBALL, burst, 8, 0.4, 0.2, 0.4, 0.05);
        SkillEffects.safe(location.getWorld(), Particle.WHITE_ASH, burst, 10, 0.4, 0.2, 0.4, 0.02);
        SkillEffects.dustRing(location.getWorld(), location, radius * 0.8, 20, 0.15, Color.fromRGB(150, 220, 255), 1.0f);
        location.getWorld().playSound(location, Sound.BLOCK_POWDER_SNOW_PLACE, 1.0f, 1.2f);
        location.getWorld().playSound(location, Sound.ENTITY_PLAYER_HURT_FREEZE, 0.6f, 1.4f);
    }
}
