package com.roy.royrpg.ego;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.api.event.RoyEgoSkillEvent;
import com.roy.royrpg.combat.CombatState.SkillSource;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.protection.WorldGuard;
import com.roy.royrpg.skill.SkillEffects;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * 에고 무기 5종 전용 스킬 10종.
 *
 * <ul>
 *   <li><b>적염도</b> — {@code flame_path}(좌) · {@code flame_whirlwind}(우) [0.10.0 그대로]</li>
 *   <li><b>천뢰부</b> — {@code chain_lightning}(좌) : 플레이어 → 적 → 2 → 3 → 4번째 적을 2틱 간격 지그재그 전기 선으로 연결하며 피해+감전
 *       · {@code thunder_strike}(우) : 바라보는 위치에 하늘 벼락(visual lightning + 범위 피해 + 둔화)</li>
 *   <li><b>빙월궁</b> — {@code frost_burst}(좌) : 조준선 레이캐스트 냉기 광선 3연발(화살 엔티티 없음) · {@code frost_field}(Shift+좌) : 명중 위치에 서리 장판</li>
 *   <li><b>진천</b> — {@code shockwave}(좌) : 주변 적 전체 넉백+피해 · {@code cheonbung}(우) : 약 3초 도트뎀 + 중심 끌어당김</li>
 *   <li><b>갓이터</b> — {@code corrosive_slash}(좌) : 전방 5칸 부채꼴 베기 + 시듬(WITHER) · {@code devour}(우) : 쌓은 포식 게이지만큼 체력 회복 후 초기화</li>
 * </ul>
 *
 * <p>발동할 때마다 {@link RoyEgoSkillEvent}({@code skillKey})를 정확히 1회 발행합니다.
 * 쿨타임은 강화 단계에 따라 {@code 1 - 단계×0.05}(5강 -25%)로 줄어듭니다.</p>
 */
public final class EgoSkillService {
    public enum CastOutcome {
        CAST, COOLDOWN, DENIED, BLOCKED, DISABLED
    }

    private static final Color CHAIN_CYAN = Color.fromRGB(0x7CE8FF);
    private static final Color CHAIN_WHITE = Color.fromRGB(0xFFFFFF);
    /** 0.12.2 빙월궁 냉기 파티클 색 (#E0F2FE · #38BDF8 · #FFFFFF). */
    private static final Color FROST_LIGHT = Color.fromRGB(0xE0F2FE);
    private static final Color FROST_SKY = Color.fromRGB(0x38BDF8);
    private static final Color FROST_WHITE = Color.fromRGB(0xFFFFFF);

    private final RoyRPGPlugin plugin;
    private final EgoService ego;
    private final Map<UUID, BukkitTask> whirlwinds = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> flamePaths = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> cheonbungs = new ConcurrentHashMap<>();
    /** 빙월궁 장판·천붕격·연쇄 번개 등 지속 스킬 태스크 (플레이어별 정리용). */
    private final Map<UUID, List<BukkitTask>> activeTasks = new ConcurrentHashMap<>();

    public EgoSkillService(RoyRPGPlugin plugin, EgoService ego) {
        this.plugin = plugin;
        this.ego = ego;
    }

    /**
     * 0.15.0: 전설 방어구 4세트 조회 (미초기화·비활성 시 null → 배율 1.0 · 보너스 0).
     */
    private com.roy.royrpg.armor.LegendaryArmorService armor() {
        return plugin.legendaryArmorService();
    }

    private double flameSkillArmorMultiplier(Player player) {
        com.roy.royrpg.armor.LegendaryArmorService a = armor();
        return a == null ? 1.0 : a.flameSkillDamageMultiplier(player);
    }

    private double frostDurationArmorMultiplier(Player player) {
        com.roy.royrpg.armor.LegendaryArmorService a = armor();
        return a == null ? 1.0 : a.frostDurationMultiplier(player);
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    // ------------------------------------------------------------------
    // 발동 진입점
    // ------------------------------------------------------------------

    /**
     * 에고 스킬 발동. 메인핸드의 에고 무기를 기준으로 무기 소유 스킬인지·귀속·숙련도·쿨타임을 검사하고 발동합니다.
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
        if (!ego.items().isEgoWeapon(hand)) {
            return CastOutcome.DISABLED;
        }
        String egoId = ego.items().egoId(hand);
        if (egoId == null || !cfg().egoWeaponEnabled(egoId)) {
            return CastOutcome.DISABLED;
        }
        EgoWeapon def = EgoWeapon.byId(egoId);
        // 0.11.0: 그 무기의 스킬만 발동합니다 (적염도=flame_path/flame_whirlwind 등).
        if (!def.ownsSkill(key)) {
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
            case RpgConfig.EGO_SKILL_CHAIN_LIGHTNING -> startChainLightning(player, egoId, level);
            case RpgConfig.EGO_SKILL_THUNDER_STRIKE -> startThunderStrike(player, egoId, level);
            case RpgConfig.EGO_SKILL_FROST_BURST -> startFrostBurst(player, egoId, level);
            case RpgConfig.EGO_SKILL_FROST_FIELD -> startFrostFieldShot(player, egoId, level);
            case RpgConfig.EGO_SKILL_SHOCKWAVE -> startShockwave(player, egoId, level);
            case RpgConfig.EGO_SKILL_CHEONBUNG -> startCheonbung(player, egoId, level);
            case RpgConfig.EGO_SKILL_CORROSIVE_SLASH -> startCorrosiveSlash(player, egoId, level);
            case RpgConfig.EGO_SKILL_DEVOUR -> startDevour(player, egoId, level, hand);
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

    /** 0.11.0: 스킬 키 정규화 (스네이크·케밥·한글 이름 모두 허용). */
    public static String normalizeSkillKey(String skillKey) {
        if (skillKey == null) {
            return null;
        }
        return switch (skillKey.trim().toLowerCase(java.util.Locale.ROOT)) {
            case RpgConfig.EGO_SKILL_FLAME_PATH, "flame-path", "화염의 길" -> RpgConfig.EGO_SKILL_FLAME_PATH;
            case RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "flame-whirlwind", "화염 휠윈드" -> RpgConfig.EGO_SKILL_FLAME_WHIRLWIND;
            case RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "chain-lightning", "체인 라이트닝" -> RpgConfig.EGO_SKILL_CHAIN_LIGHTNING;
            case RpgConfig.EGO_SKILL_THUNDER_STRIKE, "thunder-strike", "낙뢰 강타" -> RpgConfig.EGO_SKILL_THUNDER_STRIKE;
            case RpgConfig.EGO_SKILL_FROST_BURST, "frost-burst", "얼음 연발" -> RpgConfig.EGO_SKILL_FROST_BURST;
            case RpgConfig.EGO_SKILL_FROST_FIELD, "frost-field", "얼음 장판" -> RpgConfig.EGO_SKILL_FROST_FIELD;
            case RpgConfig.EGO_SKILL_SHOCKWAVE, "충격파" -> RpgConfig.EGO_SKILL_SHOCKWAVE;
            case RpgConfig.EGO_SKILL_CHEONBUNG, "천붕격" -> RpgConfig.EGO_SKILL_CHEONBUNG;
            case RpgConfig.EGO_SKILL_CORROSIVE_SLASH, "corrosive-slash", "부식의 참격" -> RpgConfig.EGO_SKILL_CORROSIVE_SLASH;
            case RpgConfig.EGO_SKILL_DEVOUR, "포식" -> RpgConfig.EGO_SKILL_DEVOUR;
            default -> null;
        };
    }

    public boolean isWhirlwindActive(Player player) {
        return player != null && whirlwinds.containsKey(player.getUniqueId());
    }

    public boolean isFlamePathActive(Player player) {
        return player != null && flamePaths.containsKey(player.getUniqueId());
    }

    public boolean isCheonbungActive(Player player) {
        return player != null && cheonbungs.containsKey(player.getUniqueId());
    }

    /** 0.11.0: 플레이어에게 묶인 지속 태스크 등록 (연쇄 번개·장판·천붕격 등). */
    private void trackTask(UUID playerId, BukkitTask task) {
        if (playerId == null || task == null) {
            return;
        }
        activeTasks.computeIfAbsent(playerId, id -> java.util.Collections.synchronizedList(new ArrayList<>())).add(task);
    }

    private void untrackTask(UUID playerId, BukkitTask task) {
        if (playerId == null) {
            return;
        }
        List<BukkitTask> list = activeTasks.get(playerId);
        if (list != null) {
            list.remove(task);
            if (list.isEmpty()) {
                activeTasks.remove(playerId);
            }
        }
    }

    /** 테스트·진단용: 플레이어에게 묶인 진행 중 지속 태스크 수. */
    public int activeTaskCount(Player player) {
        if (player == null) {
            return 0;
        }
        List<BukkitTask> list = activeTasks.get(player.getUniqueId());
        return list == null ? 0 : list.size();
    }

    // ------------------------------------------------------------------
    // 공통 판정 헬퍼
    // ------------------------------------------------------------------

    private boolean allowPvp() {
        return cfg().getBoolean("skills.pvp-allow-aoe", false);
    }

    private boolean validAoeTarget(Player player, LivingEntity target, boolean allowPvp) {
        if (target == null || target.equals(player) || target.isDead() || !target.isValid()) {
            return false;
        }
        if (!plugin.skills().isValidTarget(player, target)) {
            return false;
        }
        return !(target instanceof Player) || allowPvp;
    }

    private static Location entityCenter(LivingEntity entity) {
        return entity.getLocation().add(0, entity.getHeight() * 0.5, 0);
    }

    /** center 주변 radius 안에서 가장 가까운 유효 적 (exclude 목록 제외). */
    private LivingEntity findNearestTarget(Player player, Location center, double radius,
                                           boolean allowPvp, List<LivingEntity> exclude) {
        World world = center.getWorld();
        if (world == null || radius <= 0) {
            return null;
        }
        List<LivingEntity> candidates = new ArrayList<>();
        for (Entity entity : world.getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (exclude != null && exclude.contains(living)) {
                continue;
            }
            if (!validAoeTarget(player, living, allowPvp)) {
                continue;
            }
            if (entityCenter(living).distanceSquared(center) > radius * radius) {
                continue;
            }
            candidates.add(living);
        }
        candidates.sort(Comparator.comparingDouble(e -> entityCenter(e).distanceSquared(center)));
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    private void applySlow(LivingEntity target, int ticks, int amplifier) {
        if (ticks <= 0) {
            return;
        }
        try {
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, Math.max(0, amplifier), true, true, true));
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    // ------------------------------------------------------------------
    // [적염도] 화염의 길 (flame_path) — 0.10.0 그대로
    // ------------------------------------------------------------------

    private boolean startFlamePath(Player player, String egoId, int level, ItemStack hand) {
        double length = Math.max(1.0, Math.min(32.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "length", 5.0)));
        double width = Math.max(0.4, Math.min(8.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "width", 1.6)));
        double durationSeconds = Math.max(0.2, Math.min(30.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "duration-seconds", 3.0)));
        int intervalTicks = Math.max(1, Math.min(100, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "tick-interval-ticks", 10)));
        // 0.15.0: 4셋 염화의 갑옷 — 적염도 화염 스킬 피해 +15%
        final double damagePerTick = Math.max(0.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "damage-per-tick", 1.5))
                * flameSkillArmorMultiplier(player);
        int fireTicks = Math.max(0, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "fire-ticks", 40));
        boolean allowPvp = allowPvp();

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
    // [적염도] 화염 휠윈드 (flame_whirlwind) — 0.10.0 그대로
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
        // 0.15.0: 4셋 염화의 갑옷 — 적염도 화염 스킬 피해 +15%
        final double damagePerTick = Math.max(0.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "damage-per-tick", 2.0))
                * flameSkillArmorMultiplier(player);
        int fireTicks = Math.max(0, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "fire-ticks", 40));
        boolean allowPvp = allowPvp();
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
    // [천뢰부] 체인 라이트닝 (chain_lightning) — 좌클릭
    // ------------------------------------------------------------------

    /**
     * 플레이어 → 첫 적 → 2 → 3 → 4번째 적을 {@code step-ticks}(기본 2틱) 간격으로
     * 지그재그 전기 선(DUST #7CE8FF · #FFFFFF + END_ROD)으로 실시간 연결하며 피해 + 감전을 줍니다.
     * 바닐라 하늘 낙뢰(strikeLightning)는 사용하지 않습니다.
     */
    private boolean startChainLightning(Player player, String egoId, int level) {
        double initialRange = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "initial-range", 8.0), 2.0, 24.0);
        double jumpRange = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "jump-range", 5.0), 1.5, 16.0);
        // 0.15.0: 4셋 뇌신의 갑옷 — 천뢰부 연쇄 번개 +1타
        com.roy.royrpg.armor.LegendaryArmorService armorSvc = armor();
        int chainBonus = armorSvc == null ? 0 : armorSvc.thunderChainBonusTargets(player);
        int maxTargets = clampInt(cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "max-targets", 4) + chainBonus, 1, 8);
        int stepTicks = clampInt(cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "step-ticks", 2), 1, 20);
        double damage = Math.max(0.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "damage", 5.0));
        double falloff = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "damage-falloff", 0.85), 0.1, 1.0);
        int slowTicks = Math.max(0, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "slow-ticks", 15));
        int slowAmp = Math.max(0, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "slow-amplifier", 0));
        boolean allowPvp = allowPvp();

        Location start = player.getEyeLocation().clone();
        List<LivingEntity> chain = new ArrayList<>();
        LivingEntity first = findNearestTarget(player, start, initialRange, allowPvp, chain);
        if (first == null) {
            Msg.actionBar(player, plugin, "skill-no-target", Map.of());
            return false;
        }
        chain.add(first);
        LivingEntity fromEntity = first;
        while (chain.size() < maxTargets) {
            LivingEntity next = findNearestTarget(player, entityCenter(fromEntity), jumpRange, allowPvp, chain);
            if (next == null) {
                break;
            }
            chain.add(next);
            fromEntity = next;
        }

        // 세그먼트: [시작점 → chain[0]], [chain[0] → chain[1]], ...
        List<Location> points = new ArrayList<>();
        points.add(start.clone().add(player.getLocation().getDirection().normalize().multiply(0.6)));
        for (LivingEntity target : chain) {
            points.add(entityCenter(target).clone());
        }
        World world = player.getWorld();
        world.playSound(player.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.35f, 1.7f);
        world.playSound(player.getLocation(), Sound.ITEM_TRIDENT_THUNDER, 0.5f, 1.5f);

        UUID playerId = player.getUniqueId();
        final BukkitTask[] taskRef = new BukkitTask[1];
        BukkitRunnable runnable = new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                if (step >= chain.size()) {
                    finish();
                    return;
                }
                if (!player.isOnline()) {
                    finish();
                    return;
                }
                LivingEntity target = chain.get(step);
                Location from = points.get(step);
                Location to = target.isValid() && !target.isDead()
                        ? entityCenter(target) : points.get(step + 1);
                drawLightningBolt(world, from, to);
                world.playSound(to, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.55f, 1.6f);
                if (target.isValid() && !target.isDead()) {
                    double scaled = damage * Math.pow(falloff, step);
                    plugin.skills().dealSkillDamage(player, target, scaled, SkillSource.CHAIN_LIGHTNING, false);
                    applySlow(target, slowTicks, slowAmp);
                    SkillEffects.safe(world, Particle.ELECTRIC_SPARK, entityCenter(target), 12, 0.3, 0.4, 0.3, 0.08);
                }
                step++;
                if (step >= chain.size()) {
                    finish();
                }
            }

            private void finish() {
                cancel();
                untrackTask(playerId, taskRef[0]);
            }
        };
        BukkitTask task = runnable.runTaskTimer(plugin, 0L, stepTicks);
        taskRef[0] = task;
        trackTask(playerId, task);
        return true;
    }

    /** 지그재그 전기 선 — 하늘색(#7CE8FF)·흰색(#FFFFFF) DUST + END_ROD. */
    private void drawLightningBolt(World world, Location from, Location to) {
        if (world == null || from == null || to == null) {
            return;
        }
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length < 1E-4) {
            return;
        }
        Vector dir = delta.clone().normalize();
        Vector side = perpendicular(dir);
        Vector up = dir.clone().crossProduct(side).normalize();
        int points = Math.max(4, (int) Math.ceil(length * 5.0));
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double sign = 1.0;
        for (int i = 0; i <= points; i++) {
            double t = i / (double) points;
            double wave = (i == 0 || i == points) ? 0.0 : 0.22;
            sign = -sign;
            double ox = (random.nextDouble() - 0.5) * wave * 2.0 + sign * wave * 0.6;
            double oy = (random.nextDouble() - 0.5) * wave * 2.0;
            Location at = from.clone().add(delta.clone().multiply(t))
                    .add(side.clone().multiply(ox)).add(up.clone().multiply(oy));
            SkillEffects.safeData(world, Particle.DUST, at, 1, 0.0, 0.0, 0.0, 0.0,
                    new Particle.DustOptions(CHAIN_CYAN, 0.85f));
            SkillEffects.safeData(world, Particle.DUST, at.clone().add(0, 0.05, 0), 1, 0.0, 0.0, 0.0, 0.0,
                    new Particle.DustOptions(CHAIN_WHITE, 0.65f));
            if (i % 2 == 0) {
                SkillEffects.safe(world, Particle.END_ROD, at, 1, 0.01, 0.01, 0.01, 0.0);
            }
        }
    }

    // ------------------------------------------------------------------
    // [천뢰부] 낙뢰 강타 (thunder_strike) — 우클릭
    // ------------------------------------------------------------------

    /** 바라보는 위치(사거리 내 적/블록)에 하늘에서 벼락: visual lightning + 범위 피해 + 짧은 둔화. */
    private boolean startThunderStrike(Player player, String egoId, int level) {
        double range = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_THUNDER_STRIKE, "range", 12.0), 3.0, 40.0);
        double radius = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_THUNDER_STRIKE, "radius", 3.0), 1.0, 8.0);
        double damage = Math.max(0.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_THUNDER_STRIKE, "damage", 8.0));
        int slowTicks = Math.max(0, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_THUNDER_STRIKE, "slow-ticks", 20));
        int slowAmp = Math.max(0, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_THUNDER_STRIKE, "slow-amplifier", 0));
        boolean allowPvp = allowPvp();

        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        RayTraceResult ray = player.getWorld().rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.4,
                entity -> entity instanceof LivingEntity living
                        && validAoeTarget(player, living, allowPvp));
        Location impact = null;
        if (ray != null) {
            if (ray.getHitEntity() instanceof LivingEntity hit) {
                impact = hit.getLocation().clone();
            } else if (ray.getHitBlock() != null) {
                impact = ray.getHitPosition().toLocation(player.getWorld());
            }
        }
        if (impact == null) {
            Msg.actionBar(player, plugin, "skill-no-target", Map.of());
            return false;
        }
        World world = impact.getWorld();
        if (world == null) {
            return false;
        }
        // 하늘에서 떨어지는 시각 연출(바닐라 visual lightning — 피해·불 없음)
        Location strike = impact.clone();
        world.strikeLightningEffect(strike);
        world.playSound(strike, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f, 1.1f);
        // 전격 파티클
        SkillEffects.safe(world, Particle.ELECTRIC_SPARK, strike.clone().add(0, 1.0, 0), 40, 0.6, 1.2, 0.6, 0.15);
        SkillEffects.safe(world, Particle.END_ROD, strike.clone().add(0, 1.4, 0), 16, 0.35, 0.8, 0.35, 0.02);
        SkillEffects.dustRing(world, strike, radius * 0.8, 24, 0.2, CHAIN_CYAN, 1.1f);
        SkillEffects.dustBurst(world, strike.clone().add(0, 0.4, 0), CHAIN_WHITE, 1.0f, 16, radius * 0.45);

        int hitCount = 0;
        for (Entity entity : world.getNearbyEntities(strike, radius, radius + 2.0, radius)) {
            if (!(entity instanceof LivingEntity target)) {
                continue;
            }
            if (!validAoeTarget(player, target, allowPvp)) {
                continue;
            }
            if (entityCenter(target).distanceSquared(strike) > radius * radius) {
                continue;
            }
            plugin.skills().dealSkillDamage(player, target, damage, SkillSource.THUNDER_STRIKE, false);
            applySlow(target, slowTicks, slowAmp);
            SkillEffects.safe(world, Particle.ELECTRIC_SPARK, entityCenter(target), 14, 0.3, 0.4, 0.3, 0.1);
            hitCount++;
        }
        return true;
    }

    // ------------------------------------------------------------------
    // [빙월궁] 얼음 연발 (frost_burst) — 좌클릭
    // ------------------------------------------------------------------

    /**
     * 0.12.2: 얼음 연발 — 실제 화살 엔티티 없이 <b>조준선 레이캐스트 + 냉기 파티클 광선</b>만으로 피해를 줍니다.
     * {@code shots}(기본 3)발을 {@code interval-ticks}(기본 2틱) 간격으로 쏘고, 매 발마다 그 시점의 조준선을 다시 읽습니다.
     * 적중한 대상에게 {@code damage}(6.0)와 소량 둔화({@code slow-ticks} 30틱)를 줍니다.
     */
    private boolean startFrostBurst(Player player, String egoId, int level) {
        int shots = clampInt(cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FROST_BURST, "shots", 3), 1, 8);
        int intervalTicks = clampInt(cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FROST_BURST, "interval-ticks", 2), 1, 20);
        double range = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FROST_BURST, "range", 24.0), 4.0, 64.0);
        double damage = Math.max(0.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FROST_BURST, "damage", 6.0));
        // 0.15.0: 4셋 설원의 갑옷 — 빙월궁 결빙·서리 지속 +50%
        final int slowTicks = (int) Math.round(Math.max(0, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FROST_BURST, "slow-ticks", 30))
                * frostDurationArmorMultiplier(player));
        int slowAmp = Math.max(0, cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FROST_BURST, "slow-amplifier", 0));
        double raySize = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FROST_BURST, "hit-radius", 0.55), 0.05, 2.0);
        boolean allowPvp = allowPvp();
        if (player.getWorld() == null) {
            return false;
        }
        UUID playerId = player.getUniqueId();
        final BukkitTask[] taskRef = new BukkitTask[1];
        BukkitRunnable runnable = new BukkitRunnable() {
            int fired = 0;

            @Override
            public void run() {
                if (fired >= shots) {
                    finish();
                    return;
                }
                if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
                    finish();
                    return;
                }
                frostBurstRay(player, egoId, range, damage, slowTicks, slowAmp, raySize, allowPvp, fired);
                fired++;
                if (fired >= shots) {
                    finish();
                }
            }

            private void finish() {
                cancel();
                untrackTask(playerId, taskRef[0]);
            }
        };
        BukkitTask task = runnable.runTaskTimer(plugin, 0L, intervalTicks);
        taskRef[0] = task;
        trackTask(playerId, task);
        return true;
    }

    /**
     * 0.12.2 얼음 연발 1발 — 눈 위치에서 조준선으로 레이캐스트(엔티티/블록)해 적중 시 피해 + 소량 둔화.
     * 화살 엔티티는 만들지 않고 DUST(#E0F2FE/#38BDF8/#FFFFFF) + SNOWFLAKE 냉기 광선만 그립니다.
     * (공개: 테스트에서 1발을 직접 호출할 수 있습니다)
     *
     * @return 적중한 대상 (없으면 null)
     */
    public LivingEntity frostBurstRay(Player player, String egoId, double range, double damage,
                                      int slowTicks, int slowAmp, double raySize, boolean allowPvp, int shotIndex) {
        World world = player == null ? null : player.getWorld();
        if (world == null) {
            return null;
        }
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().clone();
        if (dir.lengthSquared() < 1E-6) {
            dir = new Vector(0, 0, 1);
        }
        dir.normalize();
        LivingEntity hitTarget = null;
        Location endpoint = eye.clone().add(dir.clone().multiply(range));
        try {
            RayTraceResult ray = world.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, raySize,
                    entity -> entity instanceof LivingEntity living && validAoeTarget(player, living, allowPvp));
            if (ray != null) {
                if (ray.getHitEntity() instanceof LivingEntity living) {
                    hitTarget = living;
                }
                if (ray.getHitPosition() != null) {
                    endpoint = ray.getHitPosition().toLocation(world);
                }
            }
        } catch (RuntimeException ignored) {
            // 레이캐스트 실패 시에도 파티클 광선은 그대로 그립니다.
        }
        // 발사 위치: 눈 앞 + 약간 오른쪽 아래 (활시위 옆 느낌)
        Vector right = perpendicular(dir).multiply(-0.22);
        Location muzzle = eye.clone().add(dir.clone().multiply(0.75)).add(right).add(0, -0.18, 0);
        drawFrostBeam(world, muzzle, endpoint, shotIndex);
        if (hitTarget != null) {
            Location at = entityCenter(hitTarget);
            if (damage > 0.0) {
                plugin.skills().dealSkillDamage(player, hitTarget, damage, SkillSource.FROST_BURST, false);
            }
            applySlow(hitTarget, slowTicks, slowAmp);
            SkillEffects.safe(world, Particle.SNOWFLAKE, at, 14, 0.32, 0.4, 0.32, 0.05);
            SkillEffects.safe(world, Particle.WHITE_ASH, at, 8, 0.28, 0.34, 0.28, 0.02);
            SkillEffects.dustBurst(world, at, FROST_LIGHT, 0.9f, 10, 0.3);
        } else if (endpoint.toVector().distanceSquared(eye.toVector()) < range * range - 0.25) {
            // 블록 착탄
            SkillEffects.safe(world, Particle.SNOWFLAKE, endpoint, 8, 0.2, 0.2, 0.2, 0.03);
            SkillEffects.dustBurst(world, endpoint, FROST_SKY, 0.8f, 8, 0.22);
        }
        world.playSound(player.getLocation(), Sound.ENTITY_BREEZE_SHOOT, 0.65f, 1.6f);
        world.playSound(player.getLocation(), Sound.BLOCK_POWDER_SNOW_STEP, 0.55f, 1.7f);
        return hitTarget;
    }

    /** 0.12.2 얼음 광선 파티클 — #E0F2FE(외곽) · #38BDF8(중간) · #FFFFFF(심) DUST + SNOWFLAKE. 점 개수 상한 48. */
    private void drawFrostBeam(World world, Location from, Location to, int shotIndex) {
        if (world == null || from == null || to == null) {
            return;
        }
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length < 0.05) {
            return;
        }
        Vector dir = delta.clone().normalize();
        Vector side = perpendicular(dir);
        Vector up = dir.clone().crossProduct(side).normalize();
        int points = Math.max(2, Math.min(48, (int) Math.ceil(length / 0.5)));
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double twist = shotIndex * 0.9;
        for (int i = 0; i <= points; i++) {
            double t = i / (double) points;
            if (t < 0.04) {
                continue; // 눈앞 과밀 방지
            }
            double spiral = Math.sin(t * 14.0 + twist) * 0.06 * Math.min(1.0, t * 4.0);
            Location at = from.clone().add(delta.clone().multiply(t))
                    .add(side.clone().multiply(spiral)).add(up.clone().multiply(spiral * 0.7));
            SkillEffects.safeData(world, Particle.DUST, at, 1, 0.0, 0.0, 0.0, 0.0,
                    new Particle.DustOptions(FROST_LIGHT, 1.05f));
            if (i % 2 == 0) {
                SkillEffects.safeData(world, Particle.DUST, at.clone().add(0, 0.04, 0), 1, 0.0, 0.0, 0.0, 0.0,
                        new Particle.DustOptions(FROST_SKY, 0.85f));
            }
            if (i % 3 == 0) {
                SkillEffects.safeData(world, Particle.DUST, at, 1, 0.0, 0.0, 0.0, 0.0,
                        new Particle.DustOptions(FROST_WHITE, 0.65f));
            }
            if (i % 2 == 1 || random.nextInt(3) == 0) {
                SkillEffects.safe(world, Particle.SNOWFLAKE, at.clone().add(
                        (random.nextDouble() - 0.5) * 0.14, (random.nextDouble() - 0.5) * 0.14,
                        (random.nextDouble() - 0.5) * 0.14), 1, 0.02, 0.02, 0.02, 0.01);
            }
        }
        SkillEffects.safe(world, Particle.END_ROD, from.clone().add(delta.clone().multiply(0.06)), 2, 0.05, 0.05, 0.05, 0.0);
        SkillEffects.safe(world, Particle.SNOWFLAKE, to, 6, 0.18, 0.18, 0.18, 0.04);
    }

    /** 빙월궁 계열 화살 1발 (0.12.2: 얼음 장판 전용) — 조준선 방향 직선, 픽업 불가, PDC 표식. */
    private AbstractArrow spawnEgoArrow(Player player, String egoId, double speed, double damage,
                                        boolean gravity, org.bukkit.NamespacedKey markerKey, String markerValue) {
        World world = player.getWorld();
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Location spawn = eye.clone().add(dir.clone().multiply(0.8));
        Arrow arrow = world.spawn(spawn, Arrow.class, a -> {
            a.setShooter(player);
            a.setDamage(Math.max(0.0, damage));
            a.setGravity(gravity);
            a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            a.setVelocity(dir.clone().multiply(speed));
            a.getPersistentDataContainer().set(markerKey, PersistentDataType.STRING, markerValue);
            a.getPersistentDataContainer().set(EgoItemFactory.PDC_EGO_ID, PersistentDataType.STRING, egoId);
        });
        SkillEffects.safe(world, Particle.SNOWFLAKE, spawn, 6, 0.15, 0.15, 0.15, 0.03);
        SkillEffects.safe(world, Particle.WHITE_ASH, spawn, 4, 0.12, 0.12, 0.12, 0.01);
        world.playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 0.9f, 1.35f);
        world.playSound(player.getLocation(), Sound.BLOCK_POWDER_SNOW_STEP, 0.7f, 1.4f);
        return arrow;
    }

    // ------------------------------------------------------------------
    // [빙월궁] 얼음 장판 (frost_field) — Shift+좌클릭
    // ------------------------------------------------------------------

    /** 조준선 일직선으로 장판 화살을 쏘고, 명중(적/블록) 위치에 서리 장판을 만듭니다. */
    private boolean startFrostFieldShot(Player player, String egoId, int level) {
        double speed = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FROST_FIELD, "arrow-speed", 2.2), 0.5, 6.0);
        double damage = Math.max(0.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FROST_FIELD, "impact-damage", 4.0));
        boolean gravity = cfg().egoSkillBoolean(egoId, RpgConfig.EGO_SKILL_FROST_FIELD, "gravity", false);
        int maxFlightTicks = clampInt(cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_FROST_FIELD, "max-flight-ticks", 80), 10, 400);
        AbstractArrow arrow = spawnEgoArrow(player, egoId, speed, damage, gravity,
                EgoItemFactory.PDC_EGO_FROST_FIELD_ARROW, egoId);
        if (arrow == null) {
            return false;
        }
        // 명중하지 않고 날아가 버린 화살은 수명 제한 후 제거(누수 방지)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (arrow.isValid() && !arrow.isDead()) {
                arrow.remove();
            }
        }, maxFlightTicks);
        return true;
    }

    /**
     * 0.12.2: 장판 화살이 적/블록에 명중했을 때 호출 — 명중 위치에 {@code duration-seconds}(기본 3.5초) 동안
     * 대폭 둔화 + 도트뎀 + 화려한 서리 연출(이중 DUST 링 · SNOWFLAKE 소용돌이 · 상승 서리 기둥 · 착탄 폭발 파편)을 유지합니다.
     * (테스트에서 직접 호출 가능 · 파티클 상한: 렌더 1회 ≤ 51개 · 2틱 간격)
     *
     * @return 생성한 장판 태스크, 실패 시 null
     */
    public BukkitTask startFrostField(Player player, String egoId, Location center) {
        if (player == null || center == null || center.getWorld() == null) {
            return null;
        }
        EgoWeapon def = EgoWeapon.byId(egoId);
        String id = def.id();
        double radius = clamp(cfg().egoSkillDouble(id, RpgConfig.EGO_SKILL_FROST_FIELD, "radius", 3.0), 1.0, 8.0);
        double durationSeconds = clamp(cfg().egoSkillDouble(id, RpgConfig.EGO_SKILL_FROST_FIELD, "duration-seconds", 3.5), 0.5, 15.0);
        int intervalTicks = clampInt(cfg().egoSkillInt(id, RpgConfig.EGO_SKILL_FROST_FIELD, "tick-interval-ticks", 10), 1, 60);
        double damagePerTick = Math.max(0.0, cfg().egoSkillDouble(id, RpgConfig.EGO_SKILL_FROST_FIELD, "damage-per-tick", 1.0));
        // 0.15.0: 4셋 설원의 갑옷 — 빙월궁 결빙·서리 지속 +50%
        final int slowTicks = (int) Math.round(Math.max(0, cfg().egoSkillInt(id, RpgConfig.EGO_SKILL_FROST_FIELD, "slow-ticks", 30))
                * frostDurationArmorMultiplier(player));
        int slowAmp = Math.max(0, cfg().egoSkillInt(id, RpgConfig.EGO_SKILL_FROST_FIELD, "slow-amplifier", 2));
        boolean allowPvp = allowPvp();

        Location fieldCenter = center.clone();
        World world = fieldCenter.getWorld();
        int totalTicks = Math.max(intervalTicks, (int) Math.round(durationSeconds * 20.0));
        UUID playerId = player.getUniqueId();
        final BukkitTask[] taskRef = new BukkitTask[1];
        final int renderStep = 2;
        final int damageInterval = intervalTicks;
        // 0.12.2: 착탄 순간 폭발 파편 + 이중 DUST 링
        renderFrostFieldImpact(world, fieldCenter, radius);
        BukkitRunnable runnable = new BukkitRunnable() {
            int elapsed = 0;

            @Override
            public void run() {
                if (elapsed >= totalTicks) {
                    finish();
                    return;
                }
                if (!player.isOnline()) {
                    finish();
                    return;
                }
                renderFrostFieldRing(world, fieldCenter, radius, elapsed, totalTicks);
                if (elapsed % damageInterval == 0) {
                    pulseFrostField(player, world, fieldCenter, radius, damagePerTick, slowTicks, slowAmp, allowPvp);
                    if (elapsed == 0) {
                        world.playSound(fieldCenter, Sound.BLOCK_GLASS_BREAK, 0.9f, 1.5f);
                        world.playSound(fieldCenter, Sound.BLOCK_POWDER_SNOW_PLACE, 1.0f, 1.2f);
                        world.playSound(fieldCenter, Sound.ENTITY_PLAYER_HURT_FREEZE, 0.7f, 1.4f);
                    } else if (elapsed % (damageInterval * 2) == 0) {
                        world.playSound(fieldCenter, Sound.BLOCK_POWDER_SNOW_STEP, 0.55f, 1.5f);
                    }
                }
                elapsed += renderStep;
            }

            private void finish() {
                cancel();
                untrackTask(playerId, taskRef[0]);
            }
        };
        BukkitTask task = runnable.runTaskTimer(plugin, 0L, renderStep);
        taskRef[0] = task;
        trackTask(playerId, task);
        return task;
    }

    /** 0.12.2: 얼음 장판 착탄 순간 폭발 — 이중/삼중 DUST 링(#38BDF8/#E0F2FE/#FFFFFF) + 얼음·눈 결정 파편. */
    private void renderFrostFieldImpact(World world, Location center, double radius) {
        if (world == null) {
            return;
        }
        Location base = center.clone().add(0, 0.15, 0);
        SkillEffects.dustRing(world, base, radius, 28, 0.05, FROST_SKY, 1.25f);
        SkillEffects.dustRing(world, base, radius * 0.66, 20, 0.05, FROST_LIGHT, 1.05f);
        SkillEffects.dustRing(world, base, radius * 0.32, 12, 0.05, FROST_WHITE, 0.85f);
        SkillEffects.safe(world, Particle.SNOWFLAKE, base.clone().add(0, 0.4, 0), 36, radius * 0.55, 0.45, radius * 0.55, 0.12);
        try {
            org.bukkit.block.data.BlockData ice = Material.PACKED_ICE.createBlockData();
            SkillEffects.safeData(world, Particle.BLOCK, base.clone().add(0, 0.5, 0), 22,
                    radius * 0.5, 0.35, radius * 0.5, 0.05, ice);
        } catch (RuntimeException ignored) {
            // 파편 데이터 실패는 연출 영향만
        }
        SkillEffects.safe(world, Particle.ITEM_SNOWBALL, base.clone().add(0, 0.4, 0), 14, radius * 0.45, 0.3, radius * 0.45, 0.05);
        SkillEffects.safe(world, Particle.CLOUD, base.clone().add(0, 0.25, 0), 10, radius * 0.4, 0.15, radius * 0.4, 0.02);
        SkillEffects.safe(world, Particle.END_ROD, base.clone().add(0, 0.8, 0), 8, radius * 0.3, 0.4, radius * 0.3, 0.02);
    }

    /**
     * 0.12.2: 얼음 장판 유지 연출 — 이중 DUST 링(#E0F2FE/#38BDF8/#FFFFFF) + SNOWFLAKE 소용돌이 + 상승 서리 기둥.
     * 1회 호출 파티클 상한 ≤ 60개 (실제 최대 51개 · 2틱 간격 렌더로 렉 방지).
     */
    private void renderFrostFieldRing(World world, Location center, double radius, int elapsed, int totalTicks) {
        if (world == null) {
            return;
        }
        Location base = center.clone().add(0, 0.15, 0);
        double fade = 1.0 - (elapsed / (double) Math.max(1, totalTicks));
        float sizeScale = (float) Math.max(0.55, fade);
        double phase = elapsed * 0.12;
        // 1) 이중 DUST 링 — 바깥 #38BDF8 (14) · 안쪽 #E0F2FE (10) · 심 #FFFFFF (4)
        SkillEffects.dustRing(world, base, radius, 14, 0.05, FROST_SKY, 1.1f * sizeScale);
        SkillEffects.dustRing(world, base, radius * 0.64, 10, 0.05, FROST_LIGHT, 0.95f * sizeScale);
        SkillEffects.dustRing(world, base, radius * 0.30, 4, 0.05, FROST_WHITE, 0.8f * sizeScale);
        // 2) SNOWFLAKE 소용돌이 — 3팔 나선 × 4점 = 12
        for (int arm = 0; arm < 3; arm++) {
            for (int i = 0; i < 4; i++) {
                double t = i / 3.0;
                double r = radius * (0.25 + 0.72 * t);
                double angle = phase + arm * (Math.PI * 2.0 / 3.0) + t * 2.4;
                double y = 0.08 + t * 0.55;
                Location at = base.clone().add(Math.cos(angle) * r, y, Math.sin(angle) * r);
                SkillEffects.safe(world, Particle.SNOWFLAKE, at, 1, 0.02, 0.02, 0.02, 0.01);
            }
        }
        // 3) 상승 서리 기둥 4개 — 링 위 4방위에서 위로 솟는 #E0F2FE DUST + SNOWFLAKE (최대 8)
        for (int p = 0; p < 4; p++) {
            double angle = phase * 0.5 + p * (Math.PI / 2.0);
            double r = radius * 0.85;
            double lift = 0.2 + ((elapsed + p * 3) % 12) / 12.0 * 1.25;
            Location at = base.clone().add(Math.cos(angle) * r, lift, Math.sin(angle) * r);
            SkillEffects.safeData(world, Particle.DUST, at, 1, 0.02, 0.08, 0.02, 0.0,
                    new Particle.DustOptions(FROST_LIGHT, 1.0f));
            if (lift > 0.9) {
                SkillEffects.safe(world, Particle.SNOWFLAKE, at.clone().add(0, 0.15, 0), 1, 0.02, 0.02, 0.02, 0.02);
            }
        }
        if (elapsed % 8 == 0) {
            SkillEffects.safe(world, Particle.ITEM_SNOWBALL, base, 3, radius * 0.4, 0.15, radius * 0.4, 0.02);
        }
    }

    private void pulseFrostField(Player player, World world, Location center, double radius,
                                 double damagePerTick, int slowTicks, int slowAmp, boolean allowPvp) {
        if (world == null) {
            return;
        }
        for (Entity entity : world.getNearbyEntities(center, radius, 3.0, radius)) {
            if (!(entity instanceof LivingEntity target)) {
                continue;
            }
            if (!validAoeTarget(player, target, allowPvp)) {
                continue;
            }
            Location tc = target.getLocation();
            double dx = tc.getX() - center.getX();
            double dz = tc.getZ() - center.getZ();
            if (dx * dx + dz * dz > radius * radius) {
                continue;
            }
            if (Math.abs(tc.getY() - center.getY()) > 2.5) {
                continue;
            }
            if (damagePerTick > 0.0) {
                plugin.skills().dealSkillDamage(player, target, damagePerTick, SkillSource.FROST_FIELD, false);
            }
            applySlow(target, slowTicks, slowAmp);
            SkillEffects.safe(world, Particle.SNOWFLAKE, entityCenter(target), 6, 0.25, 0.3, 0.25, 0.02);
        }
    }

    // ------------------------------------------------------------------
    // [진천] 충격파 (shockwave) — 좌클릭
    // ------------------------------------------------------------------

    /** 주변 적 전체 넉백 + 피해 + 묵직한 사운드/파동. */
    private boolean startShockwave(Player player, String egoId, int level) {
        double radius = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_SHOCKWAVE, "radius", 4.0), 1.0, 10.0);
        double damage = Math.max(0.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_SHOCKWAVE, "damage", 6.0));
        // 0.15.0: 4셋 거신의 갑옷 — 진천 충격파 범위·피해 +20%
        com.roy.royrpg.armor.LegendaryArmorService shockArmor = armor();
        double shockMult = shockArmor == null ? 1.0 : shockArmor.jincheonShockwaveMultiplier(player);
        radius = clamp(radius * shockMult, 1.0, 12.0);
        damage = damage * shockMult;
        double knockback = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_SHOCKWAVE, "knockback", 0.9), 0.0, 3.0);
        double vertical = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_SHOCKWAVE, "vertical", 0.35), 0.0, 1.5);
        boolean armorIgnore = cfg().egoSkillBoolean(egoId, RpgConfig.EGO_SKILL_SHOCKWAVE, "armor-ignore", true);
        boolean allowPvp = allowPvp();

        Location center = player.getLocation().clone();
        World world = center.getWorld();
        if (world == null) {
            return false;
        }
        int hits = 0;
        for (Entity entity : world.getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity target)) {
                continue;
            }
            if (!validAoeTarget(player, target, allowPvp)) {
                continue;
            }
            Location tc = target.getLocation();
            double dx = tc.getX() - center.getX();
            double dy = tc.getY() - center.getY();
            double dz = tc.getZ() - center.getZ();
            if (dx * dx + dy * dy + dz * dz > radius * radius) {
                continue;
            }
            plugin.skills().dealSkillDamage(player, target, damage, SkillSource.SHOCKWAVE, armorIgnore);
            Vector push = new Vector(dx, 0, dz);
            if (push.lengthSquared() < 1E-4) {
                push = player.getLocation().getDirection().clone().setY(0);
            }
            if (push.lengthSquared() < 1E-4) {
                push = new Vector(0, 0, 1);
            }
            push.normalize().multiply(knockback).setY(vertical);
            target.setVelocity(push);
            SkillEffects.safe(world, Particle.SWEEP_ATTACK, entityCenter(target), 1, 0.1, 0.1, 0.1, 0.0);
            hits++;
        }
        // 묵직한 대검 사운드 (0.12.2: 모루·종소리 제거 — 저음 아이언 골렘 피격 + 강타 + 낮은 폭발)
        world.playSound(center, Sound.ENTITY_IRON_GOLEM_HURT, 1.0f, 0.55f);
        world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 0.65f);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 0.6f);
        Location wave = center.clone().add(0, 0.4, 0);
        SkillEffects.ring(world, wave, radius * 0.85, 28, 0.15, Particle.SWEEP_ATTACK, 1);
        SkillEffects.dustRing(world, wave, radius * 0.85, 28, 0.15, Color.fromRGB(212, 175, 55), 1.2f);
        SkillEffects.dustBurst(world, center.clone().add(0, 0.5, 0), Color.fromRGB(229, 228, 226), 1.0f, 18, radius * 0.45);
        SkillEffects.safe(world, Particle.CRIT, center.clone().add(0, 0.8, 0), 16, radius * 0.3, 0.3, radius * 0.3, 0.1);
        return true;
    }

    // ------------------------------------------------------------------
    // [진천] 천붕격 (cheonbung) — 우클릭
    // ------------------------------------------------------------------

    /** 검을 바닥에 꽂는 지진 연출 — 약 3초간 도트뎀 + 중심 끌어당김 + 지면 균열/먼지 파티클. */
    private boolean startCheonbung(Player player, String egoId, int level) {
        if (cheonbungs.containsKey(player.getUniqueId())) {
            return false;
        }
        double radius = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHEONBUNG, "radius", 4.5), 1.0, 10.0);
        double durationSeconds = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHEONBUNG, "duration-seconds", 3.0), 0.5, 15.0);
        int intervalTicks = clampInt(cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_CHEONBUNG, "tick-interval-ticks", 10), 1, 60);
        double damagePerTick = Math.max(0.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHEONBUNG, "damage-per-tick", 1.5));
        double pullStrength = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHEONBUNG, "pull-strength", 0.35), 0.0, 2.0);
        double pullVertical = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHEONBUNG, "pull-vertical", 0.08), 0.0, 0.6);
        boolean allowPvp = allowPvp();

        Location center = player.getLocation().clone();
        World world = center.getWorld();
        if (world == null) {
            return false;
        }
        // 검을 바닥에 꽂는 묵직한 연출 (0.12.2: 모루·종소리 제거 — 저음 대검 조합)
        world.playSound(center, Sound.ENTITY_IRON_GOLEM_HURT, 1.0f, 0.5f);
        world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.95f, 0.6f);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 0.55f);
        world.playSound(center, Sound.BLOCK_DEEPSLATE_BREAK, 0.9f, 0.6f);
        renderGroundCracks(world, center, radius, 0);

        int totalTicks = Math.max(intervalTicks, (int) Math.round(durationSeconds * 20.0));
        UUID playerId = player.getUniqueId();
        final BukkitTask[] taskRef = new BukkitTask[1];
        BukkitRunnable runnable = new BukkitRunnable() {
            int elapsed = 0;

            @Override
            public void run() {
                if (elapsed >= totalTicks) {
                    finish();
                    return;
                }
                if (!player.isOnline()) {
                    finish();
                    return;
                }
                renderGroundCracks(world, center, radius, elapsed);
                pulseCheonbung(player, world, center, radius, damagePerTick, pullStrength, pullVertical, allowPvp);
                if (elapsed > 0 && elapsed % (intervalTicks * 2) == 0) {
                    world.playSound(center, Sound.ENTITY_IRON_GOLEM_STEP, 0.8f, 0.5f);
                    world.playSound(center, Sound.ENTITY_IRON_GOLEM_HURT, 0.4f, 0.55f);
                }
                elapsed += intervalTicks;
            }

            private void finish() {
                cancel();
                cheonbungs.remove(playerId);
                untrackTask(playerId, taskRef[0]);
            }
        };
        BukkitTask task = runnable.runTaskTimer(plugin, 0L, intervalTicks);
        taskRef[0] = task;
        cheonbungs.put(playerId, task);
        trackTask(playerId, task);
        return true;
    }

    /** 지면 균열 — 중심에서 방사형으로 갈라지는 갈색/회색 DUST + 먼지(CLOUD) + 파편. */
    private void renderGroundCracks(World world, Location center, double radius, int elapsed) {
        if (world == null) {
            return;
        }
        Location base = center.clone().add(0, 0.08, 0);
        int cracks = 7;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int c = 0; c < cracks; c++) {
            double angle = (c / (double) cracks) * Math.PI * 2.0 + (elapsed * 0.02);
            double reach = radius * (0.65 + 0.3 * ((c + elapsed / 10) % 2));
            int steps = 6;
            for (int s = 1; s <= steps; s++) {
                double t = s / (double) steps;
                double r = reach * t;
                double jitter = (random.nextDouble() - 0.5) * 0.22;
                Location at = base.clone().add(Math.cos(angle) * r + jitter, 0, Math.sin(angle) * r + jitter);
                SkillEffects.safeData(world, Particle.DUST, at, 1, 0.03, 0.0, 0.03, 0.0,
                        new Particle.DustOptions(Color.fromRGB(0x6B4F3A), 1.0f));
                if (s % 2 == 0) {
                    SkillEffects.safeData(world, Particle.DUST, at.clone().add(0, 0.03, 0), 1, 0.03, 0.0, 0.03, 0.0,
                            new Particle.DustOptions(Color.fromRGB(0x9CA3AF), 0.8f));
                }
            }
        }
        SkillEffects.safe(world, Particle.CLOUD, base.clone().add(0, 0.15, 0), 8, radius * 0.3, 0.12, radius * 0.3, 0.01);
        if (elapsed % 10 == 0) {
            SkillEffects.debris(world, center, radius * 0.6, 8, 2);
        }
        org.bukkit.block.data.BlockData groundData = center.getBlock().getBlockData();
        if (groundData == null || center.getBlock().getType().isAir()) {
            groundData = center.clone().subtract(0, 1, 0).getBlock().getBlockData();
        }
        if (groundData != null && !groundData.getMaterial().isAir()) {
            SkillEffects.safeData(world, Particle.FALLING_DUST, base.clone().add(0, 0.6, 0), 2,
                    radius * 0.25, 0.3, radius * 0.25, 0.0, groundData);
        }
    }

    private void pulseCheonbung(Player player, World world, Location center, double radius,
                                double damagePerTick, double pullStrength, double pullVertical, boolean allowPvp) {
        for (Entity entity : world.getNearbyEntities(center, radius, 3.0, radius)) {
            if (!(entity instanceof LivingEntity target)) {
                continue;
            }
            if (!validAoeTarget(player, target, allowPvp)) {
                continue;
            }
            Location tc = target.getLocation();
            double dx = center.getX() - tc.getX();
            double dz = center.getZ() - tc.getZ();
            double distSq = dx * dx + dz * dz;
            if (distSq > radius * radius) {
                continue;
            }
            if (Math.abs(tc.getY() - center.getY()) > 3.0) {
                continue;
            }
            if (damagePerTick > 0.0) {
                plugin.skills().dealSkillDamage(player, target, damagePerTick, SkillSource.CHEONBUNG, false);
            }
            double dist = Math.sqrt(distSq);
            if (pullStrength > 0.0 && dist > 0.7) {
                Vector pull = new Vector(dx / dist * pullStrength, pullVertical, dz / dist * pullStrength);
                target.setVelocity(pull);
            }
            SkillEffects.safe(world, Particle.CRIT, entityCenter(target), 3, 0.2, 0.25, 0.2, 0.04);
        }
    }

    // ------------------------------------------------------------------
    // [갓이터] 부식의 참격 (corrosive_slash) — 좌클릭
    // ------------------------------------------------------------------

    /**
     * 전방 {@code range}(기본 5)블록 부채꼴({@code arc-degrees} 기본 100도) 베기.
     * 적중한 모든 적에게 소량 피해 + {@code WITHER}(시듬, 기본 90틱 = 4.5초) + 어둠/위더 파티클·사운드.
     * 포식 게이지 누적은 실제 피해 이벤트({@code EgoListener#onAttackFinal})가 처리합니다.
     */
    private boolean startCorrosiveSlash(Player player, String egoId, int level) {
        double range = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CORROSIVE_SLASH, "range", 5.0), 1.0, 12.0);
        double arcDeg = clamp(cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CORROSIVE_SLASH, "arc-degrees", 100.0), 10.0, 360.0);
        double damage = Math.max(0.0, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CORROSIVE_SLASH, "damage", 4.0));
        int witherTicks = clampInt(cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_CORROSIVE_SLASH, "wither-ticks", 90), 0, 1200);
        int witherAmp = clampInt(cfg().egoSkillInt(egoId, RpgConfig.EGO_SKILL_CORROSIVE_SLASH, "wither-amplifier", 0), 0, 10);
        boolean allowPvp = allowPvp();

        Location eye = player.getEyeLocation();
        World world = eye.getWorld();
        if (world == null) {
            return false;
        }
        Vector dir = eye.getDirection().clone();
        if (dir.lengthSquared() < 1E-6) {
            dir = new Vector(0, 0, 1);
        }
        dir.normalize();
        double arc = Math.toRadians(arcDeg);
        double search = range + 1.5;
        int hits = 0;
        for (Entity entity : world.getNearbyEntities(eye, search, search, search)) {
            if (!(entity instanceof LivingEntity target)) {
                continue;
            }
            if (!validAoeTarget(player, target, allowPvp)) {
                continue;
            }
            Vector to = entityCenter(target).toVector().subtract(eye.toVector());
            double distance = to.length();
            if (distance < 0.05 || distance > range + target.getWidth() * 0.5) {
                continue;
            }
            if (Math.toDegrees(dir.angle(to)) > arcDeg / 2.0) {
                continue;
            }
            if (blockedByWall(eye, to, distance)) {
                continue;
            }
            if (damage > 0.0) {
                plugin.skills().dealSkillDamage(player, target, damage, SkillSource.CORROSIVE_SLASH, false);
            }
            applyWither(target, witherTicks, witherAmp);
            Location hitAt = entityCenter(target);
            SkillEffects.safe(world, Particle.WITCH, hitAt, 10, 0.3, 0.35, 0.3, 0.0);
            SkillEffects.safe(world, Particle.SMOKE, hitAt, 12, 0.32, 0.4, 0.32, 0.02);
            SkillEffects.safeData(world, Particle.DUST, hitAt, 8, 0.28, 0.32, 0.28, 0.0,
                    new Particle.DustOptions(Color.fromRGB(0x4C1D95), 1.0f));
            hits++;
        }
        // 부채꼴 궤적 연출 — 어둠/보라 DUST + SWEEP_ATTACK
        Vector flat = SkillEffects.horizontal(dir);
        double half = Math.toRadians(arcDeg) / 2.0;
        int points = 17;
        Location origin = eye.clone().add(0, -0.5, 0);
        for (int i = 0; i < points; i++) {
            double t = (double) i / (points - 1);
            double angle = -half + Math.toRadians(arcDeg) * t;
            Vector offset = SkillEffects.rotateY(flat, angle).multiply(range * 0.92);
            Location at = origin.clone().add(offset);
            SkillEffects.safeData(world, Particle.DUST, at, 2, 0.05, 0.05, 0.05, 0.0,
                    new Particle.DustOptions(i % 2 == 0 ? Color.fromRGB(0x5B21B6) : Color.fromRGB(0x1F2937), 1.1f));
            SkillEffects.safe(world, Particle.SMOKE, at, 1, 0.05, 0.04, 0.05, 0.0);
            if (i % 3 == 1) {
                SkillEffects.safe(world, Particle.SWEEP_ATTACK, at, 1, 0.05, 0.05, 0.05, 0.0);
            }
        }
        world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.75f);
        world.playSound(player.getLocation(), Sound.ENTITY_WITHER_SHOOT, 0.55f, 1.45f);
        world.playSound(player.getLocation(), Sound.ENTITY_WITHER_HURT, 0.35f, 1.2f);
        if (hits == 0) {
            // 허공 베기라도 연출은 나가므로 별도 안내는 하지 않습니다.
            return true;
        }
        return true;
    }

    private static void applyWither(LivingEntity target, int ticks, int amplifier) {
        if (target == null || ticks <= 0) {
            return;
        }
        try {
            target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, ticks, Math.max(0, amplifier), true, true, true));
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    /** 시야(눈) → 대상 중심 사이에 벽이 있으면 true (대상 바로 앞 0.8칸 이내는 통과). */
    private static boolean blockedByWall(Location eye, Vector toTarget, double distance) {
        try {
            if (eye.getWorld() == null) {
                return false;
            }
            Vector dir = toTarget.clone().normalize();
            RayTraceResult result = eye.getWorld().rayTraceBlocks(eye, dir, distance, FluidCollisionMode.NEVER, true);
            if (result == null || result.getHitBlock() == null) {
                return false;
            }
            double hitDist = result.getHitPosition().toLocation(eye.getWorld()).distance(eye);
            return hitDist < distance - 0.8;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // [갓이터] 포식 (devour) — 우클릭
    // ------------------------------------------------------------------

    /**
     * 아이템 PDC에 쌓인 포식 게이지({@code roymc:ego_devour_stored})만큼 즉시 체력 회복.
     * 최대 체력 초과분은 버리고 게이지를 0으로 초기화합니다.
     * 게이지가 0이면 사용 불가 안내만 하고 false (쿨타임 미소모).
     */
    private boolean startDevour(Player player, String egoId, int level, ItemStack hand) {
        double stored = ego.items().devourStored(hand);
        if (stored <= 0.0) {
            Msg.actionBar(player, plugin, "ego-devour-empty", Map.of());
            try {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.7f);
            } catch (RuntimeException ignored) {
                // 무시
            }
            return false;
        }
        double maxStored = Math.max(0.1, cfg().egoSkillDouble(egoId, RpgConfig.EGO_SKILL_DEVOUR, "max-stored-heal", 20.0));
        double pool = Math.min(stored, maxStored);
        double maxHealth = 20.0;
        try {
            var attr = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            if (attr != null && attr.getValue() > 0.0) {
                maxHealth = attr.getValue();
            }
        } catch (RuntimeException ignored) {
            // 기본 20.0
        }
        double before = player.getHealth();
        double after = Math.min(maxHealth, before + pool);
        if (after < 0.0) {
            after = 0.0;
        }
        try {
            player.setHealth(after);
        } catch (RuntimeException ignored) {
            // 무시
        }
        double healed = Math.max(0.0, after - before);
        // 게이지 초기화(최대 체력 초과분 버림) + 메인핸드 반영
        ego.items().setDevourStored(hand, 0.0);
        try {
            if (player.getInventory().getItemInMainHand() != hand) {
                player.getInventory().setItemInMainHand(hand);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        // 흡수 연출 — 어둠/영혼 파티클이 플레이어 몸으로 빨려 들어오는 느낌 + 하트
        try {
            World world = player.getWorld();
            Location center = player.getLocation().add(0, 1.0, 0);
            if (world != null) {
                for (int i = 0; i < 10; i++) {
                    double angle = (Math.PI * 2.0 * i) / 10.0;
                    Location at = center.clone().add(Math.cos(angle) * 1.1, -0.4 + (i % 3) * 0.25, Math.sin(angle) * 1.1);
                    SkillEffects.safe(world, Particle.SCULK_SOUL, at, 1, 0.02, 0.02, 0.02, 0.01);
                    SkillEffects.safeData(world, Particle.DUST, at, 1, 0.02, 0.02, 0.02, 0.0,
                            new Particle.DustOptions(Color.fromRGB(0x7C3AED), 1.0f));
                }
                SkillEffects.safe(world, Particle.SMOKE, center, 14, 0.35, 0.45, 0.35, 0.02);
                SkillEffects.safe(world, Particle.HEART, center.clone().add(0, 0.35, 0), 4, 0.3, 0.3, 0.3, 0.0);
                world.playSound(player.getLocation(), Sound.BLOCK_SCULK_CATALYST_BLOOM, 0.9f, 1.2f);
                world.playSound(player.getLocation(), Sound.ENTITY_GENERIC_DRINK, 0.7f, 0.9f);
                world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.45f, 1.6f);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        Msg.actionBar(player, plugin, "ego-devour-used", Map.of("heal", formatOneDecimal(healed)));
        return true;
    }

    private static String formatOneDecimal(double value) {
        return String.format(java.util.Locale.ROOT, "%.1f", Math.max(0.0, value));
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
        BukkitTask cheon = cheonbungs.remove(playerId);
        if (cheon != null) {
            cheon.cancel();
        }
        List<BukkitTask> tasks = activeTasks.remove(playerId);
        if (tasks != null) {
            for (BukkitTask task : new ArrayList<>(tasks)) {
                task.cancel();
            }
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
        for (BukkitTask task : cheonbungs.values()) {
            task.cancel();
        }
        cheonbungs.clear();
        for (List<BukkitTask> tasks : activeTasks.values()) {
            for (BukkitTask task : new ArrayList<>(tasks)) {
                task.cancel();
            }
        }
        activeTasks.clear();
    }

    public static Vector perpendicular(Vector dir) {
        Vector side = new Vector(-dir.getZ(), 0, dir.getX());
        if (side.lengthSquared() < 1E-4) {
            return new Vector(1, 0, 0);
        }
        return side.normalize();
    }
}
