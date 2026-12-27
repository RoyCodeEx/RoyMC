package com.roy.royrpg.enchants;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.combat.CombatImpulse;
import com.roy.royrpg.combat.CombatState;
import com.roy.royrpg.combat.CombatState.SkillSource;
import com.roy.royrpg.combat.SkillDamage;
import com.roy.royrpg.protection.ProtectionGuard;
import com.roy.royrpg.skill.SkillEffects;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/**
 * 0.3.0 2차 방어구 인챈트 중 이벤트 기반 3종.
 * <ul>
 *   <li>{@code 허기 절약(hunger_saver)} — 바지: 달리기·점프·걷기의 허기 소모 × multiplier (기본 0.65)</li>
 *   <li>{@code 2단 점프(double_jump)} — 신발: 공중에서 점프 재입력(PlayerInputEvent 상승 에지) 시 1회 재도약</li>
 *   <li>{@code 착지 충격파(landing_shockwave)} — 신발: 2단 점프 후(또는 일정 높이 낙하) 착지 시 주변 몹 충격파</li>
 * </ul>
 * 보호막·경보는 {@link ArmorEnchantTask}·{@link AlertService}가 담당합니다.
 */
@SuppressWarnings("deprecation")
public final class ArmorEnchantListener implements Listener {
    private static final class AirState {
        boolean onGround = true;
        /** 체공 중 정점 Y. 음수 높이 월드(y < 0)에서도 첫 비교가 성립하도록 -무한대에서 시작합니다. */
        double peakY = Double.NEGATIVE_INFINITY;
        boolean doubleJumped;
    }

    private final RoyRPGPlugin plugin;
    private final Map<UUID, Boolean> jumpDown = new HashMap<>();
    private final Map<UUID, AirState> airStates = new HashMap<>();

    public ArmorEnchantListener(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // 허기 절약 (바지)
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExhaustion(EntityExhaustionEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        EntityExhaustionEvent.ExhaustionReason reason = event.getExhaustionReason();
        if (reason != EntityExhaustionEvent.ExhaustionReason.SPRINT
                && reason != EntityExhaustionEvent.ExhaustionReason.JUMP
                && reason != EntityExhaustionEvent.ExhaustionReason.JUMP_SPRINT
                && reason != EntityExhaustionEvent.ExhaustionReason.WALK) {
            return;
        }
        ItemStack legs = legs(player);
        if (!plugin.enchantBooks().hasEnchant(legs, SpecialEnchant.HUNGER_SAVER)) {
            return;
        }
        float multiplier = (float) plugin.rpgConfig().enchantDouble("hunger-saver", "multiplier", 0.65);
        multiplier = Math.max(0.0f, Math.min(1.0f, multiplier));
        // 취소하지 않고 배율만 낮춥니다.
        event.setExhaustion(event.getExhaustion() * multiplier);
    }

    // ------------------------------------------------------------------
    // 2단 점프 (신발)
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInput(PlayerInputEvent event) {
        Player player = event.getPlayer();
        boolean jump = event.getInput() != null && event.getInput().isJump();
        Boolean previous = jumpDown.put(player.getUniqueId(), jump);
        if (!jump || Boolean.TRUE.equals(previous)) {
            return; // 점프 키 상승 에지(새로 눌린 순간)만 처리
        }
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        if (player.isOnGround() || player.isFlying() || player.isGliding() || player.getVehicle() != null) {
            return;
        }
        if (player.isInWater() || player.isSwimming()) {
            return;
        }
        ItemStack boots = boots(player);
        if (!plugin.enchantBooks().hasEnchant(boots, SpecialEnchant.DOUBLE_JUMP)) {
            return;
        }
        if (speedConflictActive(boots)) {
            return; // 발동 시 이중 검사(신속과 배타 기본값)
        }
        AirState state = state(player);
        if (state.doubleJumped) {
            return; // 착지 전 1회
        }
        long cooldown = Math.max(0L, plugin.rpgConfig().enchantLong("double-jump", "cooldown-ms", 1500L));
        if (cooldown > 0 && !plugin.combatState().tryGate("double_jump:" + player.getUniqueId(), cooldown)) {
            return;
        }
        double velocityY = plugin.rpgConfig().enchantDouble("double-jump", "velocity", 0.55);
        Vector current = player.getVelocity();
        Vector boost = new Vector(current.getX(), velocityY, current.getZ());
        double forward = plugin.rpgConfig().enchantDouble("double-jump", "forward-boost", 0.0);
        if (forward > 0) {
            Vector dir = player.getLocation().getDirection().setY(0);
            if (dir.lengthSquared() > 1E-4) {
                dir.normalize().multiply(forward);
                boost.setX(boost.getX() + dir.getX());
                boost.setZ(boost.getZ() + dir.getZ());
            }
        }
        player.setVelocity(boost);
        state.doubleJumped = true;
        state.onGround = false;
        Location at = player.getLocation();
        if (at.getY() > state.peakY) {
            state.peakY = at.getY();
        }
        playDoubleJumpEffect(player, at);
    }

    /** 2단 점프 이펙트. 테스트에서 직접 호출 가능. */
    public static void playDoubleJumpEffect(Player player, Location at) {
        if (player == null || at == null || at.getWorld() == null) {
            return;
        }
        SkillEffects.safe(at.getWorld(), Particle.CLOUD, at, 12, 0.25, 0.05, 0.25, 0.03);
        SkillEffects.safe(at.getWorld(), Particle.GUST, at, 1, 0.1, 0.0, 0.1, 0.0);
        player.playSound(at, Sound.ENTITY_BREEZE_JUMP, 0.8f, 1.4f);
    }

    // ------------------------------------------------------------------
    // 착지 충격파 (신발)
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Location to = event.getTo();
        if (to == null || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        AirState state = airStates.computeIfAbsent(player.getUniqueId(), key -> new AirState());
        boolean onGround = player.isOnGround();
        if (onGround) {
            if (!state.onGround) {
                // 공중 → 지면 전환: 정점(peakY) 대비 낙하 거리와 2단 점프 여부로 충격파 판정
                double drop = state.peakY - to.getY();
                boolean doubleJumped = state.doubleJumped;
                state.onGround = true;
                state.peakY = to.getY();
                state.doubleJumped = false;
                handleLanding(player, Math.max(0.0, drop), doubleJumped);
            } else {
                state.peakY = to.getY();
                state.doubleJumped = false;
            }
        } else {
            state.onGround = false;
            if (to.getY() > state.peakY) {
                state.peakY = to.getY();
            }
        }
    }

    private void handleLanding(Player player, double drop, boolean doubleJumped) {
        ItemStack boots = boots(player);
        if (!plugin.enchantBooks().hasEnchant(boots, SpecialEnchant.LANDING_SHOCKWAVE)) {
            return;
        }
        if (speedConflictActive(boots)) {
            return;
        }
        double minFall = plugin.rpgConfig().enchantDouble("landing-shockwave", "min-fall-blocks", 3.0);
        if (!doubleJumped && drop < minFall) {
            return;
        }
        Location center = player.getLocation();
        if (ProtectionGuard.isProtected(plugin, center)) {
            return;
        }
        long cooldown = Math.max(0L, plugin.rpgConfig().enchantLong("landing-shockwave", "internal-cooldown-ms", 1000L));
        if (cooldown > 0 && !plugin.combatState().tryGate("landing_shockwave:" + player.getUniqueId(), cooldown)) {
            return;
        }
        double radius = Math.max(1.0, plugin.rpgConfig().enchantDouble("landing-shockwave", "radius", 3.0));
        double damage = plugin.rpgConfig().enchantDouble("landing-shockwave", "damage", 5.0);
        double knockback = plugin.rpgConfig().enchantDouble("landing-shockwave", "knockback", 0.7);
        boolean allowPvp = plugin.rpgConfig().enchantAllowPvp("landing-shockwave");
        double radiusSq = radius * radius;
        for (Entity entity : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity target) || EnchantTargets.isExcluded(target, player, allowPvp)) {
                continue;
            }
            if (target.getLocation().distanceSquared(center) > radiusSq) {
                continue;
            }
            Vector away = target.getLocation().toVector().subtract(center.toVector()).setY(0);
            if (away.lengthSquared() < 1E-4) {
                away = new Vector(1, 0, 0);
            }
            away.normalize().multiply(knockback).setY(0.35);
            if (plugin.rootService().isRooted(target)) {
                plugin.rootService().release(target);
            }
            CombatImpulse.scheduleOneTickLater(plugin, target, away, null);
            if (damage > 0) {
                CombatState.enterSkill(SkillSource.LANDING_SHOCKWAVE, false);
                try {
                    SkillDamage.deal(target, damage, player);
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("착지 충격파 피해 처리 실패: " + ex.getMessage());
                } finally {
                    CombatState.exitSkill();
                }
            }
        }
        playLandingShockwaveEffect(center, radius);
    }

    /** 착지 충격파 이펙트: 동심원 CLOUD + GUST + 바닥 파편 + 묵직한 착지음. 테스트에서 직접 호출 가능. */
    public static void playLandingShockwaveEffect(Location center, double radius) {
        if (center == null || center.getWorld() == null) {
            return;
        }
        double r = Math.max(1.0, radius);
        Location base = center.clone().add(0, 0.15, 0);
        SkillEffects.ring(center.getWorld(), base, r * 0.45, 12, 0.0, Particle.CLOUD, 2);
        SkillEffects.ring(center.getWorld(), base, r * 0.85, 20, 0.0, Particle.CLOUD, 2);
        SkillEffects.safe(center.getWorld(), Particle.GUST, base, 3, 0.4, 0.1, 0.4, 0.08);
        SkillEffects.safe(center.getWorld(), Particle.GUST_EMITTER_SMALL, base, 1, 0.1, 0.0, 0.1, 0.0);
        SkillEffects.debris(center.getWorld(), base, r * 0.8, 16, 2);
        center.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.75f);
        center.getWorld().playSound(center, Sound.BLOCK_ANVIL_LAND, 0.6f, 0.9f);
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private boolean speedConflictActive(ItemStack boots) {
        return !plugin.rpgConfig().allowSpeedWithDoubleJump()
                && plugin.enchantBooks().hasEnchant(boots, SpecialEnchant.SPEED);
    }

    private AirState state(Player player) {
        return airStates.computeIfAbsent(player.getUniqueId(), key -> new AirState());
    }

    private static ItemStack boots(Player player) {
        return player.getInventory() == null ? null : player.getInventory().getBoots();
    }

    private static ItemStack legs(Player player) {
        return player.getInventory() == null ? null : player.getInventory().getLeggings();
    }

    /** 퇴장 시 상태 정리. */
    public void clearPlayer(UUID playerId) {
        jumpDown.remove(playerId);
        airStates.remove(playerId);
    }

    public void clearAll() {
        jumpDown.clear();
        airStates.clear();
    }
}
