package com.roy.royrpg.rest;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.compat.CozyHook;
import com.roy.royrpg.skill.SkillInputMode;
import com.roy.royrpg.util.Msg;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.scheduler.BukkitTask;

/**
 * RoyRPG 0.15.2 → 0.15.3 — 비전투 모닥불 휴식 회복 ({@code campfire-rest.*}).
 *
 * <p>전투 태세(스킬 모드 F 체인 ON)가 아니고, 최근 {@code combat-cooldown-seconds}(기본 10초) 동안
 * 공격·피격이 없으며, 반경 {@code radius}(기본 5블록 · 수직 ±2블록) 안에 <b>불이 켜진 모닥불</b>
 * ({@code CAMPFIRE} · {@code SOUL_CAMPFIRE} · {@code Campfire#isLit()})이 있을 때
 * {@code heal-interval-ticks}(0.15.3 기본 80틱 = 4초 · 0.15.2의 40틱에서 절반 속도)마다
 * {@code heal-amount}(기본 1.0 HP = 반 하트)를 회복합니다.
 * 영혼 모닥불({@code SOUL_CAMPFIRE})은 {@code heal * soul-campfire-multiplier}(기본 1.0) 배율을 적용합니다.</p>
 *
 * <p>0.15.4: 최종 회복량에 RoyCore 1.8.0 아늑함 모닥불 회복 배율
 * {@code CozyHook.campfireMultiplier(player)} 를 곱합니다(구역 소유자·멤버 · Lv.1~5 = 1.10/1.15/1.20/1.30/1.40 ·
 * RoyCore 미설치/구버전/구역 밖이면 1.0 폴백). 80틱 주기·heal-amount 1.0 은 그대로입니다.</p>
 *
 * <p>"전투 태세" 는 기존 {@link com.roy.royrpg.skill.SkillChainService}(스킬 모드 F 체인 · 사이드바 "스킬 모드: ON/OFF")
 * 토글에 연결합니다. {@code CombatState} 는 스킬 피해 계산 중에만 쓰는 스레드 로컬 문맥과 타격 시각(인챈트용)이라
 * 지속되는 태세 상태가 아니어서 휴식 판정에는 쓰지 않습니다.
 * {@code skills.input-mode: direct} 에서는 스킬 모드 토글 자체가 없으므로 최근 전투 시각으로만 판정합니다.</p>
 *
 * <ul>
 *   <li>회복 시: 플레이어 위치 위쪽에 {@code Particle.HEART} 1개 + 액션바 {@code messages.campfire-rest-actionbar}.</li>
 *   <li>중단: 전투 태세 ON · 공격/피격(즉시 쿨다운 갱신) · 모닥불 꺼짐/파괴/반경 이탈 · 최대 체력 도달 · {@code enabled: false}.</li>
 *   <li>{@link EntityDamageByEntityEvent} 로 공격자·피격자(투사체 발사자 포함)의 마지막 전투 시각을 기록하고,
 *       {@link PlayerQuitEvent} · 퇴장 정리에서 맵 항목을 지워 메모리 누수를 막습니다.</li>
 * </ul>
 */
public final class CampfireRestService implements Listener {
    /** 수직 판정 범위 — 위아래 ±2블록 (고정 값). */
    public static final int VERTICAL_RADIUS = 2;
    /** 액션바 메시지 키(config.yml messages.*). */
    public static final String MESSAGE_KEY = "campfire-rest-actionbar";
    /** 액션바 기본 문구(config messages 에 키가 없을 때). */
    public static final String DEFAULT_MESSAGE = "🔥 모닥불의 온기로 체력이 회복되고 있습니다.";

    /** 불이 켜진 모닥불 종류. */
    public enum CampfireKind {
        /** 일반 모닥불 ({@code Material.CAMPFIRE}). */
        NORMAL,
        /** 영혼 모닥불 ({@code Material.SOUL_CAMPFIRE}) — soul-campfire-multiplier 배율. */
        SOUL
    }

    /** 반경 안에서 찾은 불 켜진 모닥불 1개. */
    public record CampfireHit(CampfireKind kind, int blockX, int blockY, int blockZ, double distanceSq) {
        /** 영혼 모닥불이면 true. */
        public boolean soul() {
            return kind == CampfireKind.SOUL;
        }
    }

    private final RoyRPGPlugin plugin;
    /** 플레이어 UUID → 마지막 공격/피격 시각(에포크 밀리초). */
    private final Map<UUID, Long> lastCombatAt = new ConcurrentHashMap<>();
    /** 자동 검증용 플레이어 목록(실서버 온라인 플레이어처럼 주기 태스크가 함께 판정). */
    private final List<Player> debugPlayers = new CopyOnWriteArrayList<>();
    private BukkitTask task;
    /** 현재 실행 중인 주기 태스크에 예약된 판정 간격(틱 · 자동 검증용). */
    private int activeIntervalTicks;
    private long healCount;

    public CampfireRestService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    /** 주기 태스크 시작(이미 있으면 취소 후 다시 시작). 설정을 꺼도 태스크는 돌고 판정 안에서만 걸러냅니다. */
    public void start() {
        stop();
        long interval = plugin.rpgConfig().campfireRestHealIntervalTicks();
        activeIntervalTicks = (int) interval;
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, interval, interval);
    }

    /** config reload 후 주기 태스크 간격을 다시 읽습니다. */
    public void restart() {
        start();
    }

    /** 주기 태스크 취소(플러그인 비활성화 시). */
    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** 주기 태스크가 살아있는지(자동 검증용). */
    public boolean isRunning() {
        return task != null && !task.isCancelled();
    }

    /** 현재 주기 태스크에 적용된 회복 판정 간격(틱 · 자동 검증용). */
    public int activeIntervalTicks() {
        return activeIntervalTicks;
    }

    /** 자동 검증용 — 온라인 플레이어처럼 주기 태스크 판정에 포함할 플레이어를 등록합니다. */
    public void debugRegisterPlayer(Player player) {
        if (player != null && !debugPlayers.contains(player)) {
            debugPlayers.add(player);
        }
    }

    /** 자동 검증용 — 등록한 플레이어 제거. */
    public void debugUnregisterPlayer(Player player) {
        if (player != null) {
            debugPlayers.remove(player);
        }
    }

    /** 자동 검증용 — 등록한 플레이어 전체 비우기. */
    public void debugClearPlayers() {
        debugPlayers.clear();
    }

    /** 누적 회복 성공 횟수(자동 검증용). */
    public long healCount() {
        return healCount;
    }

    /** 마지막 전투 시각을 기억 중인 플레이어 수(메모리 정리 검증용). */
    public int trackedPlayers() {
        return lastCombatAt.size();
    }

    private void tickAll() {
        if (!plugin.rpgConfig().campfireRestEnabled()) {
            return;
        }
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            tickPlayerSafe(player);
        }
        for (Player player : debugPlayers) {
            if (!plugin.getServer().getOnlinePlayers().contains(player)) {
                tickPlayerSafe(player);
            }
        }
    }

    private void tickPlayerSafe(Player player) {
        try {
            tickPlayer(player);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "모닥불 휴식 회복 처리 실패: " + (player == null ? "?" : player.getName()), ex);
        }
    }

    /**
     * 플레이어 1명에 대해 모닥불 휴식 회복을 1회 판정합니다(주기 태스크가 온라인 플레이어마다 호출).
     *
     * @return 이번 판정에서 실제로 체력을 회복했으면 true
     */
    public boolean tickPlayer(Player player) {
        if (player == null || !player.isOnline()) {
            return false;
        }
        if (!plugin.rpgConfig().campfireRestEnabled()) {
            return false;
        }
        if (player.isDead()) {
            return false;
        }
        double health = player.getHealth();
        if (health <= 0.0) {
            return false;
        }
        double maxHealth = maxHealth(player);
        if (health >= maxHealth) {
            return false;
        }
        // 비전투 태세: 스킬 모드(F 체인) OFF 여야 합니다.
        if (isCombatStance(player)) {
            return false;
        }
        // 최근 전투 없음: 공격·피격 시각으로부터 combat-cooldown-seconds 경과.
        if (isInCombatCooldown(player.getUniqueId())) {
            return false;
        }
        // 모닥불 근처: 반경 radius(수평) · 수직 ±2 안에 불이 켜진 모닥불.
        CampfireHit hit = findLitCampfire(player.getLocation());
        if (hit == null) {
            return false;
        }
        double heal = plugin.rpgConfig().campfireRestHealAmount();
        if (hit.soul()) {
            heal *= plugin.rpgConfig().campfireRestSoulMultiplier();
        }
        // 0.15.4: RoyCore 1.8.0 아늑함 등급 모닥불 회복 배율 (Lv.1~5 = 1.10~1.40 · 구역 소유자·멤버 · 없으면 1.0)
        heal *= CozyHook.campfireMultiplier(player.getUniqueId());
        if (heal <= 0.0) {
            return false;
        }
        double target = Math.min(maxHealth, health + heal);
        if (target <= health) {
            return false;
        }
        player.setHealth(target);
        healCount++;
        playRestEffects(player);
        return true;
    }

    /** 플레이어의 최대 체력(Attribute.MAX_HEALTH · 속성이 없으면 20.0). */
    public static double maxHealth(Player player) {
        if (player == null) {
            return 20.0;
        }
        AttributeInstance attr = player.getAttribute(Attribute.MAX_HEALTH);
        double value = attr == null ? 0.0 : attr.getValue();
        return value > 0.0 ? value : 20.0;
    }

    /**
     * 전투 태세(스킬 모드 F 체인 ON) 여부.
     * {@code skills.input-mode: direct} 는 스킬 모드 토글이 없으므로 항상 false(최근 전투 시각으로만 판정).
     */
    public boolean isCombatStance(Player player) {
        if (player == null) {
            return false;
        }
        if (plugin.rpgConfig().skillInputMode() == SkillInputMode.DIRECT) {
            return false;
        }
        return plugin.skillChain() != null && plugin.skillChain().isEnabled(player);
    }

    /** 최근 전투 쿨다운(combat-cooldown-seconds)이 아직 남았는지. */
    public boolean isInCombatCooldown(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        Long last = lastCombatAt.get(playerId);
        if (last == null) {
            return false;
        }
        long cooldown = plugin.rpgConfig().campfireRestCombatCooldownMillis();
        return cooldown > 0L && System.currentTimeMillis() - last < cooldown;
    }

    /** 마지막 공격/피격 시각(기록 없으면 0). */
    public long lastCombatAt(UUID playerId) {
        if (playerId == null) {
            return 0L;
        }
        Long last = lastCombatAt.get(playerId);
        return last == null ? 0L : last;
    }

    /** 공격/피격 시각을 지금으로 기록합니다. */
    public void markCombat(UUID playerId) {
        markCombatAt(playerId, System.currentTimeMillis());
    }

    /** 공격/피격 시각을 지정 시각(에포크 밀리초)으로 기록합니다(자동 검증용). */
    public void markCombatAt(UUID playerId, long epochMillis) {
        if (playerId == null) {
            return;
        }
        lastCombatAt.put(playerId, epochMillis);
    }

    /** 자동 검증용 — 마지막 전투 시각을 지정 시각으로 덮어씁니다. */
    public void debugSetLastCombat(UUID playerId, long epochMillis) {
        markCombatAt(playerId, epochMillis);
    }

    /** 플레이어의 전투 기록 정리(퇴장·초기화). */
    public void clearPlayer(UUID playerId) {
        if (playerId == null) {
            return;
        }
        lastCombatAt.remove(playerId);
    }

    /** 전체 전투 기록 정리(플러그인 비활성화). */
    public void clearAll() {
        lastCombatAt.clear();
    }

    /**
     * 플레이어 위치 기준 반경 {@code radius} 안(수직 ±2블록)에서 가장 가까운 <b>불이 켜진</b> 모닥불을 찾습니다.
     * 꺼진 모닥불({@code isLit() == false}) · 불이 아닌 블록은 무시합니다.
     */
    public CampfireHit findLitCampfire(Location loc) {
        if (loc == null) {
            return null;
        }
        World world = loc.getWorld();
        if (world == null) {
            return null;
        }
        double radius = plugin.rpgConfig().campfireRestRadius();
        double radiusSq = radius * radius;
        int minX = (int) Math.floor(loc.getX() - radius - 1.0);
        int maxX = (int) Math.floor(loc.getX() + radius + 1.0);
        int minZ = (int) Math.floor(loc.getZ() - radius - 1.0);
        int maxZ = (int) Math.floor(loc.getZ() + radius + 1.0);
        int baseY = loc.getBlockY();
        CampfireHit best = null;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                double dx = (x + 0.5) - loc.getX();
                double dz = (z + 0.5) - loc.getZ();
                double horizontalSq = dx * dx + dz * dz;
                if (horizontalSq > radiusSq) {
                    continue;
                }
                for (int dy = -VERTICAL_RADIUS; dy <= VERTICAL_RADIUS; dy++) {
                    int y = baseY + dy;
                    if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
                        continue;
                    }
                    Block block = world.getBlockAt(x, y, z);
                    Material type = block.getType();
                    if (type != Material.CAMPFIRE && type != Material.SOUL_CAMPFIRE) {
                        continue;
                    }
                    BlockData data = block.getBlockData();
                    if (!(data instanceof Campfire campfire) || !campfire.isLit()) {
                        continue;
                    }
                    double distSq = horizontalSq + (double) dy * dy;
                    if (best == null || distSq < best.distanceSq()) {
                        best = new CampfireHit(
                                type == Material.SOUL_CAMPFIRE ? CampfireKind.SOUL : CampfireKind.NORMAL,
                                x, y, z, distSq);
                    }
                }
            }
        }
        return best;
    }

    /** 회복 연출 — 머리 위 {@code Particle.HEART} 1개 + 액션바 안내. */
    private void playRestEffects(Player player) {
        try {
            Location heart = player.getLocation().clone().add(0.0, 2.0, 0.0);
            player.getWorld().spawnParticle(Particle.HEART, heart, 1, 0.25, 0.15, 0.25, 0.0);
        } catch (RuntimeException ignored) {
            // 파티클 실패가 회복 자체를 막지는 않습니다.
        }
        String template = Msg.template(plugin, MESSAGE_KEY, DEFAULT_MESSAGE);
        Msg.actionBarRaw(player, template, Map.of());
    }

    /**
     * 공격·피격 기록 — 공격자(플레이어 · 투사체 발사자)와 피격자(플레이어)의 마지막 전투 시각을 갱신합니다.
     * 취소된 피해는 실제 전투가 아니므로 ignoreCancelled 로 제외합니다.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        long now = System.currentTimeMillis();
        Entity victim = event.getEntity();
        if (victim instanceof Player player) {
            markCombatAt(player.getUniqueId(), now);
        }
        Entity damager = event.getDamager();
        if (damager instanceof Player player) {
            markCombatAt(player.getUniqueId(), now);
        } else if (damager instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Player player) {
                markCombatAt(player.getUniqueId(), now);
            }
        }
    }

    /** 퇴장 시 마지막 전투 시각 정리(메모리 누수 방지). */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        clearPlayer(event.getPlayer().getUniqueId());
    }
}
