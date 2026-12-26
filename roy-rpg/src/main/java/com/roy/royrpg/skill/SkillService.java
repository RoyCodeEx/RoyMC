package com.roy.royrpg.skill;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.combat.CombatState;
import com.roy.royrpg.combat.CombatState.SkillSource;
import com.roy.royrpg.combat.RootService;
import com.roy.royrpg.enchants.SpecialEnchant;
import com.roy.royrpg.protection.ProtectionGuard;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Flying;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Warden;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** 007 MVP 기본 스킬 8종 (4계열 × 2). */
@SuppressWarnings({"removal", "deprecation"})
public final class SkillService {
    public enum CastResult {
        /** 스킬 발동 성공 */
        CAST,
        /** 입력은 가로채지만 발동하지 않음(쿨타임·대상 없음·차단 등) */
        BLOCKED,
        /** 무기 계열 아님·미해금 → 바닐라 동작 통과 */
        PASS
    }

    public enum SkillSlot {
        FIRST(0), SECOND(1);

        private final int index;

        SkillSlot(int index) {
            this.index = index;
        }

        public int index() {
            return index;
        }
    }

    private final RoyRPGPlugin plugin;

    public SkillService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public static String skillId(WeaponCategory category, SkillSlot slot) {
        return switch (category) {
            case SWORD -> slot == SkillSlot.FIRST ? "sword_slash" : "sword_dash";
            case AXE_MACE -> slot == SkillSlot.FIRST ? "axe_crush" : "axe_quake";
            case BOW_CROSSBOW -> slot == SkillSlot.FIRST ? "bow_pierce" : "bow_backshot";
            case SPEAR_TRIDENT -> slot == SkillSlot.FIRST ? "spear_bind" : "spear_whirl";
        };
    }

    public static String skillDisplayName(String skillId) {
        return switch (skillId) {
            case "sword_slash" -> "검기";
            case "sword_dash" -> "발도";
            case "axe_crush" -> "분쇄 일격";
            case "axe_quake" -> "대지 강타";
            case "bow_pierce" -> "꿰뚫는 일격";
            case "bow_backshot" -> "후방 사격";
            case "spear_bind" -> "속박 찌르기";
            case "spear_whirl" -> "회오리";
            default -> skillId;
        };
    }

    public static String skillSlotSkillId(WeaponCategory category, SkillSlot slot) {
        return skillId(category, slot);
    }

    /** Main-hand weapon category, or null when the item is not a skill weapon. */
    public WeaponCategory mainWeaponCategory(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        return WeaponCategory.of(hand.getType());
    }

    public CastResult tryCast(Player player, SkillSlot slot) {
        WeaponCategory category = mainWeaponCategory(player);
        if (category == null) {
            return CastResult.PASS;
        }
        String id = skillId(category, slot);
        int unlock = plugin.rpgConfig().skillUnlockLevel(slot.index() + 1);
        int current = plugin.weaponProficiency().level(player.getUniqueId(), category);
        if (current < unlock) {
            return CastResult.PASS;
        }
        SkillCooldownService cooldowns = plugin.skillCooldowns();
        if (cooldowns.isCooling(player, id)) {
            Msg.actionBar(player, plugin, "skill-cooldown", Map.of(
                    "skill", skillDisplayName(id),
                    "seconds", String.format("%.1f", cooldowns.remainingSeconds(player, id))));
            return CastResult.BLOCKED;
        }
        boolean cast = execute(player, id, category);
        if (!cast) {
            return CastResult.BLOCKED;
        }
        cooldowns.start(player, id, plugin.rpgConfig().skillCooldownSeconds(id));
        return CastResult.CAST;
    }

    private boolean execute(Player player, String id, WeaponCategory category) {
        return switch (id) {
            case "sword_slash" -> swordSlash(player);
            case "sword_dash" -> swordDash(player);
            case "axe_crush" -> axeCrush(player);
            case "axe_quake" -> axeQuake(player);
            case "bow_pierce" -> bowPierce(player);
            case "bow_backshot" -> bowBackshot(player);
            case "spear_bind" -> spearBind(player);
            case "spear_whirl" -> spearWhirl(player);
            default -> false;
        };
    }

    // ------------------------------------------------------------------
    // Shared helpers
    // ------------------------------------------------------------------

    private double attackDamage(Player player) {
        AttributeInstance attr = player.getAttribute(Attribute.ATTACK_DAMAGE);
        return attr != null && attr.getValue() > 0 ? attr.getValue() : 4.0;
    }

    private static Vector centerVector(LivingEntity entity) {
        return entity.getLocation().add(0, entity.getHeight() * 0.5, 0).toVector();
    }

    public boolean isValidTarget(Player player, LivingEntity target) {
        if (target == null || target.equals(player) || target.isDead() || !target.isValid()) {
            return false;
        }
        if (target instanceof ArmorStand) {
            return false;
        }
        if (target instanceof Tameable tameable && tameable.isTamed()) {
            return false;
        }
        if (target instanceof Villager || target instanceof AbstractVillager) {
            return false;
        }
        return !(target instanceof Player) || plugin.getConfig().getBoolean("skills.pvp-allow-direct", true);
    }

    public static boolean isStructureExcluded(LivingEntity target) {
        if (target instanceof Player) {
            return true;
        }
        if (target instanceof Boss || target instanceof Warden) {
            return true;
        }
        if (target instanceof Tameable tameable && tameable.isTamed()) {
            return true;
        }
        if (target instanceof Villager || target instanceof AbstractVillager) {
            return true;
        }
        if (target instanceof ArmorStand) {
            return true;
        }
        return target.customName() != null;
    }

    /** True when a solid block lies between the eye and the target center. */
    private boolean blocked(Location eye, Vector targetCenter, double distance) {
        Vector dir = targetCenter.clone().subtract(eye.toVector());
        if (dir.lengthSquared() < 1E-6) {
            return false;
        }
        dir.normalize();
        RayTraceResult result = eye.getWorld().rayTraceBlocks(eye, dir, distance, FluidCollisionMode.NEVER, true);
        if (result == null || result.getHitBlock() == null) {
            return false;
        }
        double hitDist = result.getHitPosition().toLocation(eye.getWorld()).distance(eye);
        return hitDist < distance - 0.8;
    }

    public void dealSkillDamage(Player player, LivingEntity target, double amount, SkillSource source, boolean armorIgnore) {
        if (target == null || target.isDead() || amount <= 0) {
            return;
        }
        CombatState.enterSkill(source, armorIgnore);
        try {
            target.setNoDamageTicks(0);
            target.damage(amount, player);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("스킬 피해 처리 실패: " + ex.getMessage());
        } finally {
            CombatState.exitSkill();
        }
    }

    // ------------------------------------------------------------------
    // 검: 검기 / 발도
    // ------------------------------------------------------------------

    private boolean swordSlash(Player player) {
        double range = plugin.rpgConfig().skillDouble("sword-slash", "range", 4.0);
        double ratio = plugin.rpgConfig().skillDouble("sword-slash", "damage-ratio", 0.8);
        double arc = Math.toRadians(plugin.rpgConfig().skillDouble("sword-slash", "arc-degrees", 110.0));
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        double damage = attackDamage(player) * ratio;
        int hits = 0;
        for (Entity entity : player.getWorld().getNearbyEntities(eye, range + 0.5, range + 0.5, range + 0.5)) {
            if (!(entity instanceof LivingEntity target) || !isValidTarget(player, target)) {
                continue;
            }
            Vector center = centerVector(target);
            Vector to = center.clone().subtract(eye.toVector());
            double distance = to.length();
            if (distance < 0.05 || distance > range + target.getWidth() * 0.5) {
                continue;
            }
            if (dir.angle(to) > arc / 2.0) {
                continue;
            }
            if (blocked(eye, center, distance)) {
                continue;
            }
            dealSkillDamage(player, target, damage, SkillSource.SWORD_SLASH, false);
            player.getWorld().spawnParticle(Particle.SWEEP_ATTACK, target.getLocation().add(0, target.getHeight() * 0.5, 0),
                    2, 0.25, 0.25, 0.25, 0);
            hits++;
        }
        Vector flat = dir.clone().setY(0);
        if (flat.lengthSquared() < 1E-4) {
            flat = new Vector(0, 0, 1);
        }
        flat.normalize();
        for (double d = 1.0; d <= range; d += 0.5) {
            Location at = eye.clone().add(flat.clone().multiply(d)).add(0, -0.4, 0);
            player.getWorld().spawnParticle(Particle.SWEEP_ATTACK, at, 1, 0.2, 0.15, 0.2, 0);
        }
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.1f);
        return true;
    }

    private boolean swordDash(Player player) {
        double distance = plugin.rpgConfig().skillDouble("sword-dash", "distance", 5.0);
        double ratio = plugin.rpgConfig().skillDouble("sword-dash", "damage-ratio", 0.9);
        double arc = Math.toRadians(plugin.rpgConfig().skillDouble("sword-dash", "arc-degrees", 130.0));
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().clone().setY(0);
        if (dir.lengthSquared() < 1E-4) {
            dir = new Vector(0, 0, 1);
        }
        dir.normalize();
        boolean protectedZone = ProtectionGuard.isProtected(plugin, player.getLocation());
        if (protectedZone) {
            distance *= plugin.rpgConfig().skillDouble("sword-dash", "protected-distance-ratio", 0.3);
        }
        Location origin = player.getLocation().add(0, 0.6, 0);
        RayTraceResult wall = player.getWorld().rayTraceBlocks(origin, dir, distance + 0.4, FluidCollisionMode.NEVER, true);
        if (wall != null && wall.getHitBlock() != null) {
            double wallDist = wall.getHitPosition().toLocation(player.getWorld()).distance(origin);
            distance = Math.max(0.0, Math.min(distance, wallDist - 0.6));
        }
        if (!player.isFlying() && player.getVehicle() == null) {
            double power = 0.35 + distance * 0.12;
            Vector velocity = dir.clone().multiply(power);
            velocity.setY(Math.max(velocity.getY(), 0.0) + 0.12);
            player.setVelocity(velocity);
        }
        double reach = 3.0 + distance;
        double damage = attackDamage(player) * ratio;
        for (Entity entity : player.getWorld().getNearbyEntities(player.getLocation(), reach + 1, 3.0, reach + 1)) {
            if (!(entity instanceof LivingEntity target) || !isValidTarget(player, target)) {
                continue;
            }
            Vector center = centerVector(target);
            Vector to = center.clone().subtract(eye.toVector());
            Vector flatTo = to.clone().setY(0);
            double dist3 = to.length();
            if (flatTo.lengthSquared() < 1E-4 || dist3 > reach + 1.5 || dist3 > 4.6) {
                continue;
            }
            if (flatTo.clone().normalize().angle(dir) > arc / 2.0) {
                continue;
            }
            if (blocked(eye, center, dist3)) {
                continue;
            }
            dealSkillDamage(player, target, damage, SkillSource.SWORD_DASH, false);
            player.getWorld().spawnParticle(Particle.SWEEP_ATTACK, target.getLocation().add(0, target.getHeight() * 0.5, 0),
                    2, 0.25, 0.25, 0.25, 0);
        }
        for (double d = 0.5; d <= Math.max(1.0, distance); d += 0.6) {
            Location at = origin.clone().add(dir.clone().multiply(d));
            player.getWorld().spawnParticle(Particle.CRIT, at, 4, 0.15, 0.15, 0.15, 0.05);
        }
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.4f);
        return true;
    }

    // ------------------------------------------------------------------
    // 도끼·철퇴: 분쇄 일격 / 대지 강타
    // ------------------------------------------------------------------

    private boolean axeCrush(Player player) {
        double range = plugin.rpgConfig().skillDouble("axe-crush", "range", 4.0);
        double cone = Math.toRadians(plugin.rpgConfig().skillDouble("axe-crush", "cone-degrees", 45.0));
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity entity : player.getWorld().getNearbyEntities(eye, range + 1, range + 1, range + 1)) {
            if (!(entity instanceof LivingEntity target) || !isValidTarget(player, target)) {
                continue;
            }
            Vector center = centerVector(target);
            Vector to = center.clone().subtract(eye.toVector());
            double distance = to.length();
            if (distance > range + target.getWidth() * 0.5) {
                continue;
            }
            if (dir.angle(to) > cone) {
                continue;
            }
            if (blocked(eye, center, distance)) {
                continue;
            }
            if (distance < bestDist) {
                best = target;
                bestDist = distance;
            }
        }
        if (best == null) {
            Msg.actionBar(player, plugin, "skill-no-target", Map.of());
            return false;
        }
        double damage = plugin.rpgConfig().skillDouble("axe-crush", "damage", 10.0);
        dealSkillDamage(player, best, damage, SkillSource.AXE_CRUSH, true);
        Location at = best.getLocation().add(0, best.getHeight() * 0.6, 0);
        player.getWorld().spawnParticle(Particle.CRIT, at, 14, 0.3, 0.35, 0.3, 0.2);
        player.getWorld().spawnParticle(Particle.ENCHANTED_HIT, at, 10, 0.3, 0.35, 0.3, 0.2);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 0.7f);
        return true;
    }

    private boolean axeQuake(Player player) {
        if (ProtectionGuard.isProtected(plugin, player.getLocation())) {
            Msg.actionBar(player, plugin, "skill-protected", Map.of());
            return false;
        }
        double radius = plugin.rpgConfig().skillDouble("axe-quake", "radius", 4.0);
        double knockback = plugin.rpgConfig().skillDouble("axe-quake", "knockback", 0.85);
        double slowSeconds = plugin.rpgConfig().skillDouble("axe-quake", "slow-seconds", 3.0);
        int amplifier = plugin.rpgConfig().skillInt("axe-quake", "slow-amplifier", 1);
        Location center = player.getLocation();
        for (Entity entity : player.getWorld().getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity target) || !isValidTarget(player, target) || target instanceof Player) {
                continue;
            }
            if (target.getLocation().distanceSquared(center) > radius * radius) {
                continue;
            }
            Vector away = target.getLocation().toVector().subtract(center.toVector()).setY(0);
            if (away.lengthSquared() < 1E-4) {
                away = new Vector(1, 0, 0);
            }
            away.normalize().multiply(knockback).setY(0.35);
            target.setVelocity(away);
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, (int) (slowSeconds * 20), amplifier, true, true, true));
        }
        for (double a = 0; a < Math.PI * 2; a += Math.PI / 12) {
            Location ring = center.clone().add(Math.cos(a) * radius * 0.7, 0.2, Math.sin(a) * radius * 0.7);
            player.getWorld().spawnParticle(Particle.CLOUD, ring, 2, 0.1, 0.05, 0.1, 0.02);
        }
        player.getWorld().spawnParticle(Particle.GUST, center.clone().add(0, 0.3, 0), 3, 0.4, 0.1, 0.4, 0.1);
        player.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.6f);
        return true;
    }

    // ------------------------------------------------------------------
    // 활·석궁: 꿰뚫는 일격 / 후방 사격
    // ------------------------------------------------------------------

    private boolean bowPierce(Player player) {
        double seconds = plugin.rpgConfig().skillDouble("bow-pierce", "arm-seconds", 5.0);
        plugin.combatState().armPierce(player.getUniqueId(), (long) (seconds * 1000.0));
        Msg.actionBar(player, plugin, "skill-ready", Map.of("skill", "꿰뚫는 일격"));
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.6f);
        return true;
    }

    private boolean bowBackshot(Player player) {
        ItemStack weapon = player.getInventory().getItemInMainHand();
        boolean crossbow = weapon.getType() == org.bukkit.Material.CROSSBOW;
        if (!crossbow && weapon.getType() != org.bukkit.Material.BOW) {
            return false;
        }
        boolean creative = player.getGameMode() == org.bukkit.GameMode.CREATIVE;
        if (!creative) {
            if (crossbow) {
                ItemMeta meta = weapon.getItemMeta();
                if (!(meta instanceof CrossbowMeta crossbowMeta) || !crossbowMeta.hasChargedProjectiles()) {
                    Msg.actionBar(player, plugin, "skill-no-crossbow-arrow", Map.of());
                    return false;
                }
                List<ItemStack> charged = new ArrayList<>(crossbowMeta.getChargedProjectiles());
                if (charged.isEmpty()) {
                    Msg.actionBar(player, plugin, "skill-no-crossbow-arrow", Map.of());
                    return false;
                }
                charged.remove(charged.size() - 1);
                try {
                    crossbowMeta.setChargedProjectiles(charged);
                    weapon.setItemMeta(crossbowMeta);
                } catch (IllegalArgumentException ex) {
                    crossbowMeta.setChargedProjectiles(null);
                    weapon.setItemMeta(crossbowMeta);
                }
            } else if (!weapon.containsEnchantment(org.bukkit.enchantments.Enchantment.INFINITY)) {
                if (!consumeArrow(player)) {
                    Msg.actionBar(player, plugin, "skill-no-ammo", Map.of());
                    return false;
                }
            }
        }
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        double speed = plugin.rpgConfig().skillDouble("bow-backshot", "arrow-speed", 2.2);
        double damage = plugin.rpgConfig().skillDouble("bow-backshot", "damage", 8.0);
        EnumSet<SpecialEnchant> enchants = plugin.enchantBooks().enchantsOn(weapon);
        boolean isCrossbow = crossbow;
        ItemStack weaponCopy = weapon.clone();
        Arrow arrow = player.launchProjectile(Arrow.class, dir.clone().multiply(speed), a -> {
            a.setShooter(player);
            a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            a.setDamage(damage);
            a.setCritical(true);
            a.setShotFromCrossbow(isCrossbow);
            a.setWeapon(weaponCopy);
            a.setKnockbackStrength(0);
            a.setLifetimeTicks(100);
            plugin.projectileTagger().tag(a, com.roy.royrpg.combat.ProjectileTagger.KIND_SKILL_BACKSHOT, enchants, false);
        });
        if (arrow == null) {
            return false;
        }
        // 뒤로 도약
        if (!player.isFlying() && player.getVehicle() == null) {
            Vector back = eye.getDirection().clone().setY(0);
            if (back.lengthSquared() < 1E-4) {
                back = new Vector(0, 0, 1);
            }
            back.normalize().multiply(-1);
            double jumpBack = plugin.rpgConfig().skillDouble("bow-backshot", "jump-back", 0.55);
            double jumpUp = plugin.rpgConfig().skillDouble("bow-backshot", "jump-up", 0.32);
            if (ProtectionGuard.isProtected(plugin, player.getLocation())) {
                jumpBack *= plugin.rpgConfig().skillDouble("bow-backshot", "protected-jump-ratio", 0.25);
            }
            Location foot = player.getLocation().add(0, 0.5, 0);
            RayTraceResult wall = player.getWorld().rayTraceBlocks(foot, back, 1.5, FluidCollisionMode.NEVER, true);
            if (wall != null && wall.getHitBlock() != null) {
                jumpBack *= 0.4;
            }
            Vector velocity = back.clone().multiply(jumpBack);
            velocity.setY(jumpUp);
            player.setVelocity(velocity);
            scheduleLandingSpeed(player);
        }
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1.0f, 1.2f);
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation().add(0, 0.2, 0), 8, 0.25, 0.1, 0.25, 0.02);
        return true;
    }

    private boolean consumeArrow(Player player) {
        org.bukkit.inventory.PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack == null) {
                continue;
            }
            org.bukkit.Material type = stack.getType();
            if (type == org.bukkit.Material.ARROW || type == org.bukkit.Material.SPECTRAL_ARROW || type == org.bukkit.Material.TIPPED_ARROW) {
                if (stack.getAmount() <= 1) {
                    inventory.setItem(slot, null);
                } else {
                    stack.setAmount(stack.getAmount() - 1);
                    inventory.setItem(slot, stack);
                }
                return true;
            }
        }
        return false;
    }

    private void scheduleLandingSpeed(Player player) {
        double seconds = plugin.rpgConfig().skillDouble("bow-backshot", "landing-speed-seconds", 3.0);
        if (seconds <= 0) {
            return;
        }
        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!player.isOnline() || ticks++ > 80) {
                    cancel();
                    return;
                }
                if (player.isOnGround()) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, (int) (seconds * 20), 0, true, true, true));
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 3L, 3L);
    }

    // ------------------------------------------------------------------
    // 창·삼지창: 속박 찌르기 / 회오리
    // ------------------------------------------------------------------

    private boolean spearBind(Player player) {
        double seconds = plugin.rpgConfig().skillDouble("spear-bind", "arm-seconds", 5.0);
        plugin.combatState().armBind(player.getUniqueId(), (long) (seconds * 1000.0));
        Msg.actionBar(player, plugin, "skill-ready", Map.of("skill", "속박 찌르기"));
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.2f);
        return true;
    }

    /**
     * Called from the melee damage hook when the player hits with a spear/trident while armed.
     * Returns true if the bind was consumed (regardless of whether the target was immune).
     */
    public boolean applyBindOnHit(Player player, LivingEntity target) {
        if (!plugin.combatState().consumeBind(player.getUniqueId())) {
            return false;
        }
        double distance = player.getEyeLocation().distance(target.getLocation().add(0, target.getHeight() * 0.5, 0));
        double seconds = plugin.rpgConfig().skillDouble("spear-bind", "seconds", 2.5);
        double threshold = plugin.rpgConfig().skillDouble("spear-bind", "long-range-threshold", 3.5);
        if (distance >= threshold) {
            seconds += plugin.rpgConfig().skillDouble("spear-bind", "long-range-bonus-seconds", 0.5);
        }
        String name = target.getName();
        if (target instanceof Player) {
            seconds = plugin.rpgConfig().skillDouble("spear-bind", "pvp-seconds", 1.0);
        }
        if (target instanceof Boss || target instanceof Warden) {
            double bossSeconds = plugin.rpgConfig().skillDouble("spear-bind", "boss-slowness-seconds", 2.5);
            RootService.applySlowness(target, (int) (bossSeconds * 20), 1);
            Msg.actionBar(player, plugin, "skill-bind-boss", Map.of("target", name, "seconds", String.format("%.1f", bossSeconds)));
            playBindEffect(target);
            return true;
        }
        if (target instanceof Flying || !target.isOnGround()) {
            RootService.applySlowness(target, (int) (seconds * 20), 1);
            Msg.actionBar(player, plugin, "skill-bind-applied", Map.of("target", name, "seconds", String.format("%.1f", seconds)));
            playBindEffect(target);
            return true;
        }
        long internalCooldown = (long) (plugin.rpgConfig().skillDouble("spear-bind", "internal-cooldown-seconds", 6.0) * 1000.0);
        if (!plugin.combatState().tryGate("bind:" + target.getUniqueId(), internalCooldown)) {
            return true;
        }
        boolean rooted = plugin.rootService().applyRoot(target, (int) Math.round(seconds * 20));
        if (rooted) {
            Msg.actionBar(player, plugin, "skill-bind-applied", Map.of("target", name, "seconds", String.format("%.1f", seconds)));
        }
        playBindEffect(target);
        return true;
    }

    private void playBindEffect(LivingEntity target) {
        Location at = target.getLocation().add(0, target.getHeight() * 0.5, 0);
        target.getWorld().spawnParticle(Particle.SNOWFLAKE, at, 18, 0.35, 0.5, 0.35, 0.02);
        target.getWorld().playSound(at, Sound.BLOCK_GLASS_BREAK, 0.7f, 1.4f);
    }

    private boolean spearWhirl(Player player) {
        double radius = plugin.rpgConfig().skillDouble("spear-whirl", "radius", 4.0);
        double knockback = plugin.rpgConfig().skillDouble("spear-whirl", "knockback", 0.9);
        Location center = player.getLocation();
        boolean pvp = plugin.getConfig().getBoolean("skills.pvp-allow-aoe", false);
        for (Entity entity : player.getWorld().getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity target) || !isValidTarget(player, target)) {
                continue;
            }
            if (target instanceof Player && !pvp) {
                continue;
            }
            if (target.getLocation().distanceSquared(center) > radius * radius) {
                continue;
            }
            if (plugin.rootService().isRooted(target)) {
                plugin.rootService().release(target);
            }
            Vector away = target.getLocation().toVector().subtract(center.toVector()).setY(0);
            if (away.lengthSquared() < 1E-4) {
                away = new Vector(1, 0, 0);
            }
            away.normalize().multiply(knockback).setY(0.35);
            target.setVelocity(away);
            player.getWorld().spawnParticle(Particle.SWEEP_ATTACK, target.getLocation().add(0, target.getHeight() * 0.5, 0),
                    1, 0, 0, 0, 0);
        }
        for (double a = 0; a < Math.PI * 2; a += Math.PI / 10) {
            Location ring = center.clone().add(Math.cos(a) * radius * 0.6, 0.5, Math.sin(a) * radius * 0.6);
            player.getWorld().spawnParticle(Particle.CLOUD, ring, 2, 0.1, 0.05, 0.1, 0.02);
        }
        player.getWorld().playSound(center, Sound.ENTITY_BREEZE_WHIRL, 1.0f, 1.0f);
        return true;
    }
}
