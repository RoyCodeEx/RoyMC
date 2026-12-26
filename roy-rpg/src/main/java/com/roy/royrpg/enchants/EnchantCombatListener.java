package com.roy.royrpg.enchants;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.combat.CombatState;
import com.roy.royrpg.combat.CombatState.SkillSource;
import com.roy.royrpg.combat.ProjectileTagger;
import com.roy.royrpg.protection.ProtectionGuard;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Flying;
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

/** 무기 인챈트 6종(흡혈·번개 일격·승천·표식·냉기 화살·견인), 속박 적중, 무기 숙련 XP 훅. */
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
        }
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
                    attacker.getWorld().spawnParticle(Particle.HEART, attacker.getLocation().add(0, 2.0, 0), 2, 0.25, 0.2, 0.25, 0);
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
                victim.getWorld().strikeLightningEffect(victim.getLocation());
            }
        }

        // 승천 (철퇴 전용)
        if (enchants.contains(SpecialEnchant.ASCEND) && weapon.getType() == org.bukkit.Material.MACE
                && !isAscendExcluded(victim)) {
            long cooldown = plugin.rpgConfig().enchantLong("ascend", "internal-cooldown-ms-per-target", 3000L);
            if (plugin.combatState().tryGate("ascend:" + victim.getUniqueId(), cooldown)) {
                int ceiling = plugin.rpgConfig().enchantInt("ascend", "ceiling-check-height", 4);
                boolean blockedAbove = ceiling > 0 && !victim.getLocation().add(0, ceiling, 0).getBlock().isPassable();
                if (!blockedAbove) {
                    double velocity = plugin.rpgConfig().enchantDouble("ascend", "velocity", 0.9);
                    victim.setVelocity(new Vector(0, velocity, 0));
                    victim.setFallDistance(0F);
                    ascendedBy.put(victim.getUniqueId(), new Credit(attacker, System.currentTimeMillis() + 15_000L));
                    victim.getWorld().spawnParticle(Particle.CLOUD, victim.getLocation(), 10, 0.3, 0.1, 0.3, 0.05);
                    victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 0.9f, 0.8f);
                }
            }
        }

        // 견인 (창 전용, 삼지창 제외)
        if (enchants.contains(SpecialEnchant.PULL) && WeaponCategory.isSpear(weapon.getType())
                && !isPullExcluded(victim)) {
            applyPull(attacker, victim);
        }

        // 속박 찌르기 적중 처리 (창·삼지창)
        if (WeaponCategory.isSpear(weapon.getType()) || WeaponCategory.isTrident(weapon.getType())) {
            plugin.skills().applyBindOnHit(attacker, victim);
        }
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
        if (victim instanceof Boss || victim instanceof Warden || victim instanceof Flying) {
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
        if (plugin.rootService().isRooted(victim)) {
            plugin.rootService().release(victim);
        }
        Location eye = attacker.getEyeLocation();
        Vector to = victim.getLocation().toVector().subtract(eye.toVector()).setY(0);
        double dist = to.length();
        if (dist < 0.05) {
            return;
        }
        Vector dir = to.clone().normalize();
        double min = plugin.rpgConfig().enchantDouble("pull", "min-distance", 2.5);
        double max = plugin.rpgConfig().enchantDouble("pull", "max-distance", 3.0);
        double desired = Math.max(min, Math.min(max, dist - 0.2));
        if (victim instanceof Player) {
            desired *= plugin.rpgConfig().enchantDouble("pull", "pvp-distance-ratio", 0.5);
        }
        RayTraceResult wall = attacker.getWorld().rayTraceBlocks(eye, dir, desired, FluidCollisionMode.NEVER, true);
        if (wall != null && wall.getHitBlock() != null) {
            double wallDist = wall.getHitPosition().toLocation(attacker.getWorld()).distance(eye);
            desired = Math.max(1.5, Math.min(desired, wallDist - 0.5));
        }
        Location stop = eye.clone().add(dir.clone().multiply(desired));
        stop.setY(victim.getLocation().getY());
        Vector move = stop.toVector().subtract(victim.getLocation().toVector());
        if (move.lengthSquared() < 0.01) {
            return;
        }
        double speed = plugin.rpgConfig().enchantDouble("pull", "speed", 0.9);
        victim.setVelocity(move.normalize().multiply(speed));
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
        WeaponCategory category = WeaponCategory.of(killer.getInventory().getItemInMainHand().getType());
        if (category != null) {
            plugin.weaponProficiency().addKillXp(killer, category, entity.getType());
        }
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
    }
}
