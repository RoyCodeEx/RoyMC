package com.roy.royrpg.ego;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.api.event.RoyEgoSkillEvent;
import com.roy.royrpg.combat.CombatState.SkillSource;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.protection.WorldGuard;
import com.roy.royrpg.skill.SkillEffects;
import com.roy.royrpg.util.Msg;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/**
 * 0.10.0 화염 에고 무기 전용 스킬 2종.
 *
 * <ul>
 *   <li><b>화염의 길</b> ({@code flame_path}) — F 체인 대기 중 좌클릭. 전방 {@code length}블록(기본 5)
 *       불길 장판 {@code duration-seconds}초(기본 3초), {@code tick-interval-ticks}마다 틱 피해.
 *       <b>불 블록을 실제로 설치하지 않고</b> 파티클 + 히트박스 판정만 사용합니다(월드 손상 ZERO).</li>
 *   <li><b>화염 휠윈드</b> ({@code flame_whirlwind}) — F 체인 대기 중 우클릭. {@code duration-seconds}초(기본 2.5초)
 *       동안 자동 {@code rotations}바퀴(기본 3) 회전하며 반경 {@code radius}블록(기본 3.5) 지속 피해.
 *       <b>Shift(웅크리기) 입력 시 즉시 취소</b>.</li>
 * </ul>
 *
 * <p>발동할 때마다 {@link RoyEgoSkillEvent}({@code skillKey} = {@code "flame_path"} / {@code "flame_whirlwind"})를
 * 정확히 1회 발행합니다(휠윈드는 시작 시 1회). 쿨타임은 강화 단계에 따라 {@code 1 - 단계×0.05}(5강 -25%)로 줄어듭니다.</p>
 */
public final class EgoSkillService {
    public enum CastOutcome {
        CAST, COOLDOWN, DENIED, BLOCKED, DISABLED
    }

    private final RoyRPGPlugin plugin;
    private final EgoService ego;
    private final Map<UUID, BukkitTask> whirlwinds = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> flamePaths = new ConcurrentHashMap<>();

    public EgoSkillService(RoyRPGPlugin plugin, EgoService ego) {
        this.plugin = plugin;
        this.ego = ego;
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    // ------------------------------------------------------------------
    // 발동 진입점
    // ------------------------------------------------------------------

    /**
     * 에고 스킬 발동. 메인핸드의 에고 검을 기준으로 귀속·숙련도·쿨타임을 검사하고 발동합니다.
     * (SkillInputDispatcher의 f_chain/direct 분기에서 호출)
     */
    public CastOutcome cast(Player player, String skillKey) {
        if (player == null || skillKey == null) {
            return CastOutcome.DISABLED;
        }
        String key = normalizeSkillKey(skillKey);
        if (key == null) {
            return CastOutcome.DISABLED;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!ego.items().isEgoSword(hand)) {
            return CastOutcome.DISABLED;
        }
        String egoId = ego.items().egoId(hand);
        if (egoId == null || !cfg().egoWeaponEnabled(egoId)) {
            return CastOutcome.DISABLED;
        }
        if (WorldGuard.isDisabled(plugin, player)) {
            Msg.actionBar(player, plugin, "ego-world-disabled", Map.of());
            return CastOutcome.BLOCKED;
        }
        if (!ego.allowUse(player, hand)) {
            return CastOutcome.DENIED;
        }
        int level = ego.items().level(hand);
        String display = ego.items().skillDisplayName(key);
        if (plugin.skillCooldowns().isCooling(player, key)) {
            Msg.actionBar(player, plugin, "skill-cooldown", Map.of(
                    "skill", display,
                    "seconds", String.format("%.1f", plugin.skillCooldowns().remainingSeconds(player, key))));
            return CastOutcome.COOLDOWN;
        }
        boolean started = switch (key) {
            case RpgConfig.EGO_SKILL_FLAME_PATH -> startFlamePath(player, egoId, level, hand);
            case RpgConfig.EGO_SKILL_FLAME_WHIRLWIND -> startWhirlwind(player, egoId, level, hand);
            default -> false;
        };
        if (!started) {
            return CastOutcome.BLOCKED;
        }
        double cooldown = cfg().egoSkillCooldownSeconds(egoId, key) * cfg().egoCooldownMultiplier(egoId, level);
        plugin.skillCooldowns().start(player, key, cooldown);
        Location origin = player.getLocation().clone();
        try {
            Bukkit.getPluginManager().callEvent(new RoyEgoSkillEvent(player, egoId, key, level, origin));
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("RoyEgoSkillEvent 처리 중 오류: " + ex.getMessage());
        }
        return CastOutcome.CAST;
    }

    /** 강화 단계를 반영한 실제 쿨타임(초) — 상태 표시·검증용. */
    public double effectiveCooldownSeconds(String egoId, String skillKey, int level) {
        return cfg().egoSkillCooldownSeconds(egoId, normalizeSkillKey(skillKey)) * cfg().egoCooldownMultiplier(egoId, level);
    }

    private static String normalizeSkillKey(String skillKey) {
        return switch (skillKey.trim().toLowerCase(java.util.Locale.ROOT)) {
            case RpgConfig.EGO_SKILL_FLAME_PATH, "flame-path", "화염의 길" -> RpgConfig.EGO_SKILL_FLAME_PATH;
            case RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "flame-whirlwind", "화염 휠윈드" -> RpgConfig.EGO_SKILL_FLAME_WHIRLWIND;
            default -> null;
        };
    }

    public boolean isWhirlwindActive(Player player) {
        return player != null && whirlwinds.containsKey(player.getUniqueId());
    }

    // ------------------------------------------------------------------
    // 화염의 길 (flame_path)
    // ------------------------------------------------------------------

    private boolean startFlamePath(Player player, String egoId, int level, ItemStack hand) {
        double length = Math.max(1.0, Math.min(32.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "length", 5.0)));
        double width = Math.max(0.4, Math.min(8.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "width", 1.6)));
        double durationSeconds = Math.max(0.2, Math.min(30.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "duration-seconds", 3.0)));
        int intervalTicks = Math.max(1, Math.min(100, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "tick-interval-ticks", 10)));
        double damagePerTick = Math.max(0.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "damage-per-tick", 1.5));
        int fireTicks = Math.max(0, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "fire-ticks", 40));
        boolean allowPvp = cfg().getBoolean("skills.pvp-allow-aoe", false);

        Location origin = player.getLocation().clone();
        Vector dir = origin.getDirection().clone().setY(0);
        if (dir.lengthSquared() < 1E-4) {
            dir = new Vector(0, 0, 1);
        }
        dir.normalize();
        final Vector direction = dir;
        final Location base = origin.clone();

        // 혹시 이전 장판 태스크가 남아 있으면 정리
        BukkitTask previous = flamePaths.remove(player.getUniqueId());
        if (previous != null) {
            previous.cancel();
        }
        int totalTicks = Math.max(intervalTicks, (int) Math.round(durationSeconds * 20.0));
        BukkitRunnable runnable = new BukkitRunnable() {
            int elapsed = 0;

            @Override
            public void run() {
                if (elapsed >= totalTicks) {
                    finish();
                    return;
                }
                if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR
                        || !ego.items().isEgoSword(player.getInventory().getItemInMainHand())) {
                    finish();
                    return;
                }
                renderFlamePath(base, direction, length, width, elapsed, totalTicks);
                pulseDamage(player, base, direction, length, width, damagePerTick, fireTicks, allowPvp);
                if (elapsed == 0) {
                    world(base).playSound(base, Sound.ENTITY_BLAZE_SHOOT, 0.9f, 1.15f);
                    world(base).playSound(base, Sound.ITEM_FIRECHARGE_USE, 0.7f, 1.3f);
                } else if (elapsed % (intervalTicks * 2) == 0) {
                    world(base).playSound(base, Sound.BLOCK_FIRE_AMBIENT, 0.5f, 1.2f);
                }
                elapsed += intervalTicks;
            }

            private void finish() {
                cancel();
                flamePaths.remove(player.getUniqueId());
            }
        };
        BukkitTask task = runnable.runTaskTimer(plugin, 0L, intervalTicks);
        flamePaths.put(player.getUniqueId(), task);
        return true;
    }

    private org.bukkit.World world(Location location) {
        return location.getWorld();
    }

    private void renderFlamePath(Location base, Vector dir, double length, double width, int elapsed, int totalTicks) {
        org.bukkit.World world = world(base);
        if (world == null) {
            return;
        }
        Vector side = perpendicular(dir);
        int steps = Math.max(2, (int) Math.ceil(length / 0.5));
        int lanes = Math.max(1, (int) Math.round(width / 0.8));
        double fade = 1.0 - (elapsed / (double) Math.max(1, totalTicks));
        for (int i = 0; i <= steps; i++) {
            double distance = (i / (double) steps) * length;
            for (int lane = 0; lane < lanes; lane++) {
                double offset = lanes == 1 ? 0.0 : ((lane / (double) (lanes - 1)) - 0.5) * width;
                Location at = base.clone().add(dir.clone().multiply(distance)).add(side.clone().multiply(offset));
                at.add(0, 0.12, 0);
                SkillEffects.safe(world, Particle.FLAME, at, 1, 0.05, 0.02, 0.05, 0.005);
                if ((i + lane + elapsed) % 3 == 0) {
                    SkillEffects.safe(world, Particle.SOUL_FIRE_FLAME, at.clone().add(0, 0.1, 0), 1, 0.05, 0.02, 0.05, 0.005);
                }
                if ((i + lane) % 4 == 0) {
                    SkillEffects.safe(world, Particle.LAVA, at, 1, 0.05, 0.0, 0.05, 0.0);
                }
            }
        }
        // 장판 양끝 불길 기둥 (약화 연출)
        Location head = base.clone().add(dir.clone().multiply(length)).add(0, 0.4, 0);
        SkillEffects.safeData(world, Particle.DUST, head, (int) Math.max(4, 10 * fade), width * 0.35, 0.3, width * 0.35, 0.0,
                new Particle.DustOptions(Color.fromRGB(255, 120, 30), 1.1f));
    }

    private void pulseDamage(Player player, Location base, Vector dir, double length, double width,
                             double damagePerTick, int fireTicks, boolean allowPvp) {
        org.bukkit.World world = world(base);
        if (world == null || damagePerTick <= 0.0) {
            return;
        }
        Location center = base.clone().add(dir.clone().multiply(length * 0.5)).add(0, 1.0, 0);
        double searchXZ = length * 0.5 + 2.0;
        for (Entity entity : world.getNearbyEntities(center, searchXZ, 3.0, searchXZ)) {
            if (!(entity instanceof LivingEntity target)) {
                continue;
            }
            if (!plugin.skills().isValidTarget(player, target)) {
                continue;
            }
            if (target instanceof Player && !allowPvp) {
                continue;
            }
            Vector rel = target.getLocation().toVector().subtract(base.toVector());
            double along = rel.getX() * dir.getX() + rel.getZ() * dir.getZ();
            if (along < -0.5 || along > length + 0.5) {
                continue;
            }
            Vector flat = new Vector(rel.getX(), 0, rel.getZ()).subtract(dir.clone().multiply(along));
            double perp = flat.length();
            if (perp > width * 0.5 + target.getWidth() * 0.5 + 0.2) {
                continue;
            }
            if (Math.abs(rel.getY()) > 2.5) {
                continue;
            }
            plugin.skills().dealSkillDamage(player, target, damagePerTick, SkillSource.FLAME_PATH, false);
            if (fireTicks > 0) {
                target.setFireTicks(Math.max(target.getFireTicks(), fireTicks));
            }
        }
    }

    // ------------------------------------------------------------------
    // 화염 휠윈드 (flame_whirlwind)
    // ------------------------------------------------------------------

    private boolean startWhirlwind(Player player, String egoId, int level, ItemStack hand) {
        if (whirlwinds.containsKey(player.getUniqueId())) {
            Msg.actionBar(player, plugin, "ego-whirlwind-active", Map.of());
            return false;
        }
        double radius = Math.max(1.0, Math.min(8.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "radius", 3.5)));
        double durationSeconds = Math.max(0.5, Math.min(20.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "duration-seconds", 2.5)));
        int rotations = Math.max(1, Math.min(12, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "rotations", 3)));
        int intervalTicks = Math.max(1, Math.min(100, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "tick-interval-ticks", 10)));
        double damagePerTick = Math.max(0.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "damage-per-tick", 2.0));
        int fireTicks = Math.max(0, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "fire-ticks", 40));
        boolean allowPvp = cfg().getBoolean("skills.pvp-allow-aoe", false);
        int totalTicks = Math.max(1, (int) Math.round(durationSeconds * 20.0));
        if (!ego.items().isEgoSword(hand)) {
            return false;
        }

        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BREEZE_WHIRL, 1.0f, 1.1f);
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.9f, 1.0f);

        BukkitRunnable runnable = new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (tick >= totalTicks) {
                    finish(false);
                    return;
                }
                if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR
                        || !ego.items().isEgoSword(player.getInventory().getItemInMainHand())) {
                    finish(false);
                    return;
                }
                if (player.isSneaking()) {
                    finish(true);
                    return;
                }
                Location center = player.getLocation();
                double angle = (tick / (double) totalTicks) * rotations * Math.PI * 2.0;
                renderWhirlwind(center, radius, angle, tick);
                if (tick % intervalTicks == 0) {
                    pulseWhirlwind(player, center, radius, damagePerTick, fireTicks, allowPvp);
                    if (tick > 0) {
                        player.getWorld().playSound(center, Sound.ENTITY_BLAZE_SHOOT, 0.55f, 1.35f);
                    }
                }
                tick++;
            }

            private void finish(boolean cancelledBySneak) {
                cancel();
                whirlwinds.remove(player.getUniqueId());
                if (cancelledBySneak) {
                    Msg.actionBar(player, plugin, "ego-whirlwind-cancelled", Map.of());
                    try {
                        player.playSound(player.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.8f, 1.1f);
                    } catch (RuntimeException ignored) {
                        // 무시
                    }
                }
            }
        };
        BukkitTask task = runnable.runTaskTimer(plugin, 0L, 1L);
        whirlwinds.put(player.getUniqueId(), task);
        return true;
    }

    private void renderWhirlwind(Location center, double radius, double angle, int tick) {
        org.bukkit.World world = center.getWorld();
        if (world == null) {
            return;
        }
        Location base = center.clone().add(0, 0.15, 0);
        int points = 14;
        for (int i = 0; i < points; i++) {
            double a = angle + (i / (double) points) * Math.PI * 2.0;
            double r = radius * 0.92;
            Location at = base.clone().add(Math.cos(a) * r, 0.55, Math.sin(a) * r);
            SkillEffects.safe(world, Particle.FLAME, at, 1, 0.03, 0.05, 0.03, 0.01);
            if (i % 2 == 0) {
                SkillEffects.safe(world, Particle.SOUL_FIRE_FLAME, at.clone().add(0, 0.25, 0), 1, 0.03, 0.05, 0.03, 0.01);
            }
            if (i % 5 == 0) {
                world.spawnParticle(Particle.SWEEP_ATTACK, at.clone().add(0, 0.2, 0), 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        // 안쪽 불길 소용돌이
        for (int i = 0; i < 6; i++) {
            double a = -angle * 1.4 + (i / 6.0) * Math.PI * 2.0;
            double r = radius * 0.45;
            Location at = base.clone().add(Math.cos(a) * r, 0.3 + ((tick % 20) / 20.0) * 1.1, Math.sin(a) * r);
            SkillEffects.safe(world, Particle.FLAME, at, 1, 0.02, 0.02, 0.02, 0.01);
        }
        if (tick % 4 == 0) {
            SkillEffects.safeData(world, Particle.DUST, base.clone().add(0, 0.8, 0), 6, radius * 0.35, 0.2, radius * 0.35, 0.0,
                    new Particle.DustOptions(Color.fromRGB(255, 110, 25), 1.0f));
        }
    }

    private void pulseWhirlwind(Player player, Location center, double radius, double damagePerTick,
                                int fireTicks, boolean allowPvp) {
        org.bukkit.World world = center.getWorld();
        if (world == null || damagePerTick <= 0.0) {
            return;
        }
        Location search = center.clone().add(0, 1.0, 0);
        double radiusSq = radius * radius;
        for (Entity entity : world.getNearbyEntities(search, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity target)) {
                continue;
            }
            if (!plugin.skills().isValidTarget(player, target)) {
                continue;
            }
            if (target instanceof Player && !allowPvp) {
                continue;
            }
            if (target.getLocation().distanceSquared(center) > radiusSq) {
                continue;
            }
            if (Math.abs(target.getLocation().getY() - center.getY()) > 3.0) {
                continue;
            }
            plugin.skills().dealSkillDamage(player, target, damagePerTick, SkillSource.FLAME_WHIRLWIND, false);
            if (fireTicks > 0) {
                target.setFireTicks(Math.max(target.getFireTicks(), fireTicks));
            }
        }
    }

    // ------------------------------------------------------------------
    // 취소 · 정리
    // ------------------------------------------------------------------

    /** Shift(웅크리기) 입력 시 진행 중인 휠윈드를 즉시 취소합니다. */
    public boolean cancelBySneak(Player player) {
        if (player == null || !player.isSneaking()) {
            return false;
        }
        return forceCancelWhirlwind(player);
    }

    /** 진행 중인 휠윈드가 있으면 즉시 취소합니다 (PlayerInputEvent의 sneak 입력에서도 호출). */
    public boolean forceCancelWhirlwind(Player player) {
        if (player == null || !whirlwinds.containsKey(player.getUniqueId())) {
            return false;
        }
        cancelWhirlwind(player, true);
        return true;
    }

    public boolean isFlamePathActive(Player player) {
        return player != null && flamePaths.containsKey(player.getUniqueId());
    }

    private void cancelWhirlwind(Player player, boolean announce) {
        BukkitTask task = whirlwinds.remove(player.getUniqueId());
        if (task == null) {
            return;
        }
        task.cancel();
        if (announce) {
            Msg.actionBar(player, plugin, "ego-whirlwind-cancelled", Map.of());
            try {
                player.playSound(player.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.8f, 1.1f);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    /** 연결 종료·서버 종료 시 해당 플레이어의 진행 중 스킬을 정리합니다. */
    public void cancelPlayer(UUID playerId) {
        if (playerId == null) {
            return;
        }
        BukkitTask whirl = whirlwinds.remove(playerId);
        if (whirl != null) {
            whirl.cancel();
        }
        BukkitTask path = flamePaths.remove(playerId);
        if (path != null) {
            path.cancel();
        }
    }

    public void cancelAll() {
        for (BukkitTask task : whirlwinds.values()) {
            task.cancel();
        }
        whirlwinds.clear();
        for (BukkitTask task : flamePaths.values()) {
            task.cancel();
        }
        flamePaths.clear();
    }

    public static Vector perpendicular(Vector dir) {
        Vector side = new Vector(-dir.getZ(), 0, dir.getX());
        if (side.lengthSquared() < 1E-4) {
            return new Vector(1, 0, 0);
        }
        return side.normalize();
    }
}
