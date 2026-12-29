package com.roy.royrpg.skill;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.combat.CombatImpulse;
import com.roy.royrpg.combat.CombatState;
import com.roy.royrpg.combat.SkillDamage;
import com.roy.royrpg.combat.CombatState.SkillSource;
import com.roy.royrpg.combat.FlightTargets;
import com.roy.royrpg.combat.RootService;
import com.roy.royrpg.enchants.SpecialEnchant;
import com.roy.royrpg.protection.ProtectionGuard;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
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
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Entity;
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

/** 007 MVP 기본 스킬 8종 (4계열 × 2). 0.2.0: 선택 슬롯 발동 + 이펙트 강화. */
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

    private static final Color DUST_BIND = Color.fromRGB(170, 60, 255);
    private static final Color DUST_FROST = Color.fromRGB(140, 220, 255);
    private static final Color DUST_MARK = Color.fromRGB(255, 205, 70);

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
        if (player == null || player.getInventory() == null) {
            return null;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        return hand == null ? null : WeaponCategory.of(hand.getType());
    }

    /** 0.2.0: 플레이어가 현재 선택한 슬롯(무기군별)로 발동합니다. */
    public CastResult tryCastSelected(Player player) {
        WeaponCategory category = mainWeaponCategory(player);
        if (category == null) {
            return CastResult.PASS;
        }
        SkillSlot slot = plugin.skillSelection().effectiveSlot(player, category);
        return tryCast(player, slot);
    }

    public CastResult tryCast(Player player, SkillSlot slot) {
        WeaponCategory category = mainWeaponCategory(player);
        if (category == null) {
            return CastResult.PASS;
        }
        // 0.5.0: 분리 월드(Arcade·Atelier 등 worlds.disabled)에서는 스킬을 사용할 수 없습니다.
        if (com.roy.royrpg.protection.WorldGuard.isDisabled(plugin, player)) {
            Msg.actionBar(player, plugin, "world-disabled-blocked", Map.of());
            return CastResult.BLOCKED;
        }
        String id = skillId(category, slot);
        int unlock = plugin.rpgConfig().skillUnlockLevel(slot.index() + 1);
        int current = plugin.weaponProficiency().level(player.getUniqueId(), category);
        // 0.10.2: OP(player.isOp)는 숙련도 레벨이 낮아도(Lv.1) 모든 무기 스킬을 사용할 수 있습니다.
        if (!player.isOp() && current < unlock) {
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

    /**
     * 0.2.1 F 커맨드 체인: 체인 슬롯(FIRST=F / SECOND=좌클릭 / THIRD=우클릭 예약)으로 스킬을 발동합니다.
     * THIRD처럼 아직 스킬이 없는 예약 슬롯은 PASS를 돌려주며, 향후 스킬 추가 시 이 연결만 넓히면 됩니다.
     */
    public CastResult tryCastSlot(Player player, ChainSlot slot) {
        if (player == null || slot == null) {
            return CastResult.PASS;
        }
        if (!hasChainSkill(mainWeaponCategory(player), slot)) {
            return CastResult.PASS;
        }
        return tryCast(player, slot.skillSlot());
    }

    /** 해당 무기군에서 이 체인 슬롯에 발동할 스킬이 있는지. */
    public boolean hasChainSkill(WeaponCategory category, ChainSlot slot) {
        return category != null && slot != null && slot.hasSkill();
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
            SkillDamage.deal(target, amount, player);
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
        double baseRange = plugin.rpgConfig().skillDouble("sword-slash", "range", 4.0);
        double baseRatio = plugin.rpgConfig().skillDouble("sword-slash", "damage-ratio", 0.8);
        double baseArcDeg = plugin.rpgConfig().skillDouble("sword-slash", "arc-degrees", 110.0);
        // 0.3.0 검기 증폭(slash_amp): 검기 사거리·피해·폭 증폭 + 참격 파티클 강화 (PvE 전용 기본)
        ItemStack hand = player.getInventory().getItemInMainHand();
        boolean amplified = plugin.enchantBooks().hasEnchant(hand, SpecialEnchant.SLASH_AMP);
        double maxRange = baseRange;
        double maxRatio = baseRatio;
        double maxArcDeg = baseArcDeg;
        if (amplified) {
            maxRange = baseRange * Math.max(1.0, plugin.rpgConfig().enchantDouble("slash-amp", "range-multiplier", 1.35));
            maxRatio = baseRatio * Math.max(1.0, plugin.rpgConfig().enchantDouble("slash-amp", "damage-multiplier", 1.25));
            maxArcDeg = baseArcDeg * Math.max(1.0, plugin.rpgConfig().enchantDouble("slash-amp", "arc-multiplier", 1.25));
        }
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        double baseAttack = attackDamage(player);
        double search = maxRange + 0.5;
        int hits = 0;
        for (Entity entity : player.getWorld().getNearbyEntities(eye, search, search, search)) {
            if (!(entity instanceof LivingEntity target) || !isValidTarget(player, target)) {
                continue;
            }
            // 증폭은 PvE 전용 기본: 플레이어 대상에는 증폭 전(기본) 수치를 씁니다.
            boolean useAmp = amplified && (!(target instanceof Player) || plugin.rpgConfig().enchantAllowPvp("slash-amp"));
            double range = useAmp ? maxRange : baseRange;
            double arc = Math.toRadians(useAmp ? maxArcDeg : baseArcDeg);
            double damage = baseAttack * (useAmp ? maxRatio : baseRatio);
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
            Location hitAt = target.getLocation().add(0, target.getHeight() * 0.5, 0);
            player.getWorld().spawnParticle(Particle.SWEEP_ATTACK, hitAt, 2, 0.25, 0.25, 0.25, 0);
            SkillEffects.safe(player.getWorld(), Particle.CRIT, hitAt, 8, 0.25, 0.3, 0.25, 0.05);
            SkillEffects.safe(player.getWorld(), Particle.ELECTRIC_SPARK, hitAt, 6, 0.2, 0.3, 0.2, 0.05);
            if (useAmp) {
                SkillEffects.safe(player.getWorld(), Particle.ENCHANTED_HIT, hitAt, 10, 0.3, 0.35, 0.3, 0.08);
                SkillEffects.dustBurst(player.getWorld(), hitAt, Color.fromRGB(120, 220, 255), 0.9f, 12, 0.3);
            }
            hits++;
        }
        if (amplified) {
            // 증폭 이펙트: 더 길고 넓은 이중 호 + 청백 DUST 링 + 돌풍
            SkillEffects.arcSweep(player.getWorld(), eye, dir, maxRange * 0.95, maxArcDeg, -0.45, 19);
            SkillEffects.arcSweep(player.getWorld(), eye, dir, maxRange * 0.65, maxArcDeg, -0.30, 15);
            SkillEffects.dustRing(player.getWorld(), player.getLocation(), Math.min(2.4, maxRange * 0.5), 18, 0.9,
                    Color.fromRGB(120, 220, 255), 0.9f);
            SkillEffects.safe(player.getWorld(), Particle.GUST, eye.clone().add(dir.clone().multiply(maxRange * 0.5)),
                    2, 0.3, 0.2, 0.3, 0.05);
        } else {
            // 0.2.0 이펙트: 부채꼴 호 궤적(SWEEP_ATTACK + CRIT + ELECTRIC_SPARK)
            SkillEffects.arcSweep(player.getWorld(), eye, dir, baseRange * 0.9, baseArcDeg, -0.45, 13);
        }
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.15f);
        if (amplified) {
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.7f, 1.5f);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8f, 0.9f);
        }
        if (hits > 0) {
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.6f, 1.35f);
        }
        return true;
    }

    private boolean swordDash(Player player) {
        double distance = plugin.rpgConfig().skillDouble("sword-dash", "distance", 5.0);
        double ratio = plugin.rpgConfig().skillDouble("sword-dash", "damage-ratio", 0.9);
        double arcDeg = plugin.rpgConfig().skillDouble("sword-dash", "arc-degrees", 130.0);
        double arc = Math.toRadians(arcDeg);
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
            Location hitAt = target.getLocation().add(0, target.getHeight() * 0.5, 0);
            player.getWorld().spawnParticle(Particle.SWEEP_ATTACK, hitAt, 2, 0.25, 0.25, 0.25, 0);
            SkillEffects.safe(player.getWorld(), Particle.CRIT, hitAt, 8, 0.25, 0.3, 0.25, 0.05);
        }
        // 0.2.0 이펙트: 돌진 경로 END_ROD + CRIT + ELECTRIC_SPARK 잔상
        Location dashEnd = origin.clone().add(dir.clone().multiply(Math.max(1.0, distance)));
        SkillEffects.line(player.getWorld(), origin, dashEnd, 9, Particle.END_ROD, 0.04);
        SkillEffects.line(player.getWorld(), origin, dashEnd, 12, Particle.CRIT, 0.06);
        SkillEffects.line(player.getWorld(), origin, dashEnd, 6, Particle.ELECTRIC_SPARK, 0.05);
        // 도착 직후 호 궤적 베기(짧은 지연)
        final double finalDistance = distance;
        final double finalArcDeg = arcDeg;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || player.isDead()) {
                return;
            }
            Location at = player.getEyeLocation();
            Vector look = at.getDirection().normalize();
            SkillEffects.arcSweep(player.getWorld(), at, look, Math.max(2.0, Math.min(4.0, finalDistance)), finalArcDeg, -0.5, 11);
            SkillEffects.safe(player.getWorld(), Particle.SWEEP_ATTACK, at.clone().add(look.clone().multiply(1.5)).add(0, -0.4, 0),
                    2, 0.3, 0.2, 0.3, 0);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 1.45f);
        }, 2L);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.4f);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.5f, 1.5f);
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
        Location ground = best.getLocation();
        // 0.2.0 이펙트: 충격 링 + 메테오형 파편 + GUST + CRIT/ENCHANTED_HIT
        SkillEffects.safe(player.getWorld(), Particle.GUST, at, 2, 0.3, 0.2, 0.3, 0.05);
        SkillEffects.ring(player.getWorld(), ground, 1.3, 14, 0.2, Particle.CLOUD, 1);
        SkillEffects.debris(player.getWorld(), ground, 1.6, 10, 2);
        SkillEffects.safe(player.getWorld(), Particle.CRIT, at, 16, 0.35, 0.4, 0.35, 0.2);
        SkillEffects.safe(player.getWorld(), Particle.ENCHANTED_HIT, at, 10, 0.3, 0.35, 0.3, 0.2);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 0.7f);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.7f, 1.2f);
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
            SkillEffects.safe(player.getWorld(), Particle.CLOUD, target.getLocation().add(0, 0.3, 0), 4, 0.2, 0.1, 0.2, 0.02);
        }
        // 0.2.0 이펙트: 3중 동심원 CLOUD + GUST/GUST_EMITTER_SMALL + 바닥 재질 파편
        SkillEffects.ring(player.getWorld(), center, radius * 0.4, 12, 0.2, Particle.CLOUD, 1);
        SkillEffects.ring(player.getWorld(), center, radius * 0.7, 18, 0.2, Particle.CLOUD, 1);
        SkillEffects.ring(player.getWorld(), center, radius, 24, 0.2, Particle.CLOUD, 1);
        SkillEffects.safe(player.getWorld(), Particle.GUST, center.clone().add(0, 0.3, 0), 3, 0.4, 0.1, 0.4, 0.1);
        SkillEffects.safe(player.getWorld(), Particle.GUST_EMITTER_SMALL, center.clone().add(0, 0.4, 0), 1, 0.1, 0.0, 0.1, 0.0);
        SkillEffects.debris(player.getWorld(), center, radius * 0.8, 16, 2);
        player.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.6f);
        player.getWorld().playSound(center, Sound.BLOCK_ANVIL_LAND, 0.8f, 0.8f);
        return true;
    }

    // ------------------------------------------------------------------
    // 활·석궁: 꿰뚫는 일격 / 후방 사격
    // ------------------------------------------------------------------

    private boolean bowPierce(Player player) {
        double seconds = plugin.rpgConfig().skillDouble("bow-pierce", "arm-seconds", 5.0);
        plugin.combatState().armPierce(player.getUniqueId(), (long) (seconds * 1000.0));
        Msg.actionBar(player, plugin, "skill-ready", Map.of("skill", "꿰뚫는 일격"));
        Location base = player.getLocation().add(0, 1.0, 0);
        SkillEffects.ring(player.getWorld(), base, 0.9, 16, 0.0, Particle.END_ROD, 1);
        SkillEffects.dustRing(player.getWorld(), base, 0.7, 12, 0.05, Color.fromRGB(80, 220, 255), 0.8f);
        SkillEffects.safe(player.getWorld(), Particle.ELECTRIC_SPARK, base, 10, 0.4, 0.5, 0.4, 0.03);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.6f);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.8f);
        return true;
    }

    private boolean bowBackshot(Player player) {
        ItemStack weapon = player.getInventory().getItemInMainHand();
        boolean crossbow = weapon.getType() == Material.CROSSBOW;
        if (!crossbow && weapon.getType() != Material.BOW) {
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
            // 0.2.0: deprecated setShotFromCrossbow 대신 실제 무기 아이템(석궁/활)을 그대로 기록합니다.
            a.setWeapon(weaponCopy);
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
        // 0.2.0 이펙트: 화살 궤적 FLAME/END_ROD + 회피 연기 CLOUD + CAMPFIRE_COSY_SMOKE
        Location muzzle = eye.clone().add(dir.clone().multiply(0.7));
        Location arrowEnd = eye.clone().add(dir.clone().multiply(3.5));
        SkillEffects.line(player.getWorld(), muzzle, arrowEnd, 8, Particle.FLAME, 0.04);
        SkillEffects.line(player.getWorld(), muzzle, arrowEnd, 6, Particle.END_ROD, 0.03);
        SkillEffects.safe(player.getWorld(), Particle.CRIT, muzzle, 6, 0.15, 0.15, 0.15, 0.05);
        Location smokeAt = player.getLocation().add(0, 0.3, 0);
        SkillEffects.safe(player.getWorld(), Particle.CLOUD, smokeAt, 12, 0.3, 0.15, 0.3, 0.02);
        SkillEffects.safe(player.getWorld(), Particle.CAMPFIRE_COSY_SMOKE, smokeAt, 4, 0.25, 0.2, 0.25, 0.01);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1.0f, 1.2f);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.5f, 1.4f);
        return true;
    }

    private boolean consumeArrow(Player player) {
        org.bukkit.inventory.PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack == null) {
                continue;
            }
            Material type = stack.getType();
            if (type == Material.ARROW || type == Material.SPECTRAL_ARROW || type == Material.TIPPED_ARROW) {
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
        Location base = player.getLocation().add(0, 1.0, 0);
        SkillEffects.dustRing(player.getWorld(), base, 0.85, 16, 0.0, DUST_BIND, 0.9f);
        SkillEffects.ring(player.getWorld(), base, 0.85, 12, 0.1, Particle.WITCH, 1);
        SkillEffects.safe(player.getWorld(), Particle.ENCHANT, base, 10, 0.4, 0.5, 0.4, 0.02);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.2f);
        player.playSound(player.getLocation(), Sound.ITEM_TRIDENT_RETURN, 0.5f, 1.6f);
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
        if (FlightTargets.isFlying(target) || !target.isOnGround()) {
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

    public void playBindEffect(LivingEntity target) {
        Location at = target.getLocation().add(0, target.getHeight() * 0.5, 0);
        Location ground = target.getLocation();
        target.getWorld().spawnParticle(Particle.SNOWFLAKE, at, 18, 0.35, 0.5, 0.35, 0.02);
        // 0.2.0 이펙트: 보라/붉은 DUST 링 + WITCH + 사슬음
        SkillEffects.dustRing(target.getWorld(), ground, 0.85, 16, 0.3, DUST_BIND, 1.0f);
        SkillEffects.dustRing(target.getWorld(), ground, 0.7, 14, 0.6, Color.fromRGB(255, 70, 90), 0.8f);
        SkillEffects.ring(target.getWorld(), ground, 0.8, 12, 0.4, Particle.WITCH, 1);
        SkillEffects.safe(target.getWorld(), Particle.ENCHANT, at, 10, 0.35, 0.5, 0.35, 0.05);
        target.getWorld().playSound(at, Sound.BLOCK_GLASS_BREAK, 0.7f, 1.4f);
        target.getWorld().playSound(at, Sound.BLOCK_CHAIN_PLACE, 0.6f, 1.5f);
    }

    private boolean spearWhirl(Player player) {
        double radius = plugin.rpgConfig().skillDouble("spear-whirl", "radius", 4.0);
        double knockback = plugin.rpgConfig().skillDouble("spear-whirl", "knockback", 1.3);
        double damageRatio = plugin.rpgConfig().skillDouble("spear-whirl", "damage-ratio", 0.4);
        double damage = attackDamage(player) * damageRatio;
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
            // 0.3.0: 소량 피해(공격력 × damage-ratio 0.4) + 넉백 1.3.
            // 바닐라 공격/피해 넉백에 덮어쓰이지 않도록 속도는 1틱 뒤에 적용합니다.
            if (damage > 0) {
                dealSkillDamage(player, target, damage, SkillSource.SPEAR_WHIRL, false);
            }
            Vector away = target.getLocation().toVector().subtract(center.toVector()).setY(0);
            if (away.lengthSquared() < 1E-4) {
                away = new Vector(1, 0, 0);
            }
            away.normalize().multiply(knockback).setY(0.35);
            CombatImpulse.scheduleOneTickLater(plugin, target, away, null);
            player.getWorld().spawnParticle(Particle.SWEEP_ATTACK, target.getLocation().add(0, target.getHeight() * 0.5, 0),
                    1, 0, 0, 0, 0);
            SkillEffects.safe(player.getWorld(), Particle.CLOUD, target.getLocation().add(0, 0.4, 0), 4, 0.2, 0.1, 0.2, 0.02);
        }
        // 0.2.0 이펙트: CLOUD 소용돌이 + 다중 회전 SWEEP_ATTACK + GUST
        Location base = center.clone().add(0, 0.2, 0);
        SkillEffects.vortex(player.getWorld(), base, radius * 0.25, radius * 0.85, 1.3, 22, 2, Particle.CLOUD, 1);
        SkillEffects.vortex(player.getWorld(), base, radius * 0.35, radius * 0.8, 0.9, 18, 2, Particle.WHITE_ASH, 1);
        for (double a = 0; a < Math.PI * 2; a += Math.PI / 4) {
            Location sweep = center.clone().add(Math.cos(a) * Math.min(2.2, radius * 0.6), 0.7, Math.sin(a) * Math.min(2.2, radius * 0.6));
            player.getWorld().spawnParticle(Particle.SWEEP_ATTACK, sweep, 1, 0.1, 0.1, 0.1, 0);
        }
        SkillEffects.safe(player.getWorld(), Particle.GUST, center.clone().add(0, 0.4, 0), 2, 0.3, 0.1, 0.3, 0.05);
        player.getWorld().playSound(center, Sound.ENTITY_BREEZE_WHIRL, 1.0f, 1.0f);
        player.getWorld().playSound(center, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 1.2f);
        return true;
    }
}
