package com.roy.roymob.boss;

import com.roy.roymob.RoyMobPlugin;
import com.roy.roymob.api.ActiveBossInfo;
import com.roy.roymob.config.MobConfig;
import com.roy.roymob.item.MobItemFactory;
import com.roy.roymob.util.Msg;
import com.roy.roymob.visual.BossVisualService;
import com.roy.roycore.RoyCorePlugin;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/**
 * RoyMob 보스 매니저 — 보스 소환 · 보스바 · 타겟 · 패턴 순환 · 최종 페이즈(HP ≤ 30%) · 처치/정리.
 * 지형을 영구 파괴/변경/점화하는 코드는 이 클래스와 {@link BossPatterns} 어디에도 없습니다.
 */
public final class BossManager {
    public static final String SOURCE_COMMAND = "command";
    public static final String SOURCE_FIELD = "field";
    public static final String SOURCE_TOWER = "tower";
    /** 바닐라 MAX_HEALTH 속성 상한 (이 이상은 체력이 오르지 않음). */
    public static final double MAX_HEALTH_CAP = 1024.0;

    /** 활성 보스 1마리. */
    public static final class ActiveBoss {
        public final UUID instanceId;
        public final BossType type;
        public final LivingEntity entity;
        public final double multiplier;
        public final String source;
        public final boolean dropReward;
        /** 0.2.1: 플레이어별 보스바(viewer UUID → 그 플레이어 전용 BossBar — 제목에 거리 표시). */
        final Map<UUID, BossBar> bars = new HashMap<>();
        final Set<UUID> viewers = new HashSet<>();
        public final double maxHealth;
        /** 0.2.2: 보스 스폰 지점(리쉬 거리 계산 기준). */
        public final Location origin;
        int patternIndex;
        long nextPatternTick;
        boolean finalPhase;
        /** 0.2.2: 마지막 전투(피해/공격) 서버 틱 · 마지막 플레이어 공격자 UUID. */
        long lastCombatTick;
        UUID lastDamager;
        Player lastDamagerPlayer;
        /** 0.2.2: 리쉬(체력 회복) 상태. */
        boolean leashing;
        boolean leashAnnounced;
        long lastLeashTick;
        long lastLeashNoticeTick;
        double leashHealed;
        int leashAnnounceCount;

        ActiveBoss(UUID instanceId, BossType type, LivingEntity entity, double multiplier, String source,
                   boolean dropReward, double maxHealth, Location origin) {
            this.instanceId = instanceId;
            this.type = type;
            this.entity = entity;
            this.multiplier = multiplier;
            this.source = source;
            this.dropReward = dropReward;
            this.maxHealth = maxHealth;
            this.origin = origin == null ? null : origin.clone();
        }

        public UUID entityId() {
            return entity.getUniqueId();
        }

        public BossType type() {
            return type;
        }

        public boolean finalPhase() {
            return finalPhase;
        }

        /** 공격력 공통 배율 — 1 + (multiplier - 1) × multiplier-atk-factor. */
        double attackScale(MobConfig config) {
            return Math.max(0.1, 1.0 + (multiplier - 1.0) * config.multiplierAtkFactor());
        }
    }

    private final RoyMobPlugin plugin;
    private final MobConfig config;
    private final MobItemFactory items;
    private final BossPatterns patterns;
    private final BossVisualService visuals;
    private final Map<UUID, ActiveBoss> active = new LinkedHashMap<>();
    private final Set<UUID> fallingBlocks = new HashSet<>();
    private final Set<UUID> projectiles = new HashSet<>();
    private BukkitTask tickTask;

    public BossManager(RoyMobPlugin plugin, MobConfig config, MobItemFactory items) {
        this.plugin = plugin;
        this.config = config;
        this.items = items;
        this.patterns = new BossPatterns(plugin, config, this);
        this.visuals = new BossVisualService(plugin, config, items);
    }

    /** 0.2.0 보스 외형(장비·오라) 서비스. */
    public BossVisualService visuals() {
        return visuals;
    }

    // ------------------------------------------------------------------
    // 생명주기
    // ------------------------------------------------------------------

    public void start() {
        stop();
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 10L, 10L);
        visuals.start();
    }

    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (visuals != null) {
            visuals.stop();
        }
    }

    /** 서버 종료: 활성 보스·보스바·임시 연출 엔티티를 모두 정리합니다. */
    public void shutdown() {
        stop();
        clearAll();
        for (UUID id : new ArrayList<>(fallingBlocks)) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) {
                try {
                    e.remove();
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        fallingBlocks.clear();
        for (UUID id : new ArrayList<>(projectiles)) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) {
                try {
                    e.remove();
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        projectiles.clear();
        if (visuals != null) {
            visuals.shutdown();
        }
    }

    public boolean isTickTaskRunning() {
        return tickTask != null && !tickTask.isCancelled();
    }

    // ------------------------------------------------------------------
    // 소환 · 제거
    // ------------------------------------------------------------------

    public UUID spawnBoss(BossType type, Location location, double multiplier, String source, boolean dropReward) {
        if (type == null || location == null || location.getWorld() == null) {
            return null;
        }
        World world = location.getWorld();
        double mult = Double.isFinite(multiplier) ? Math.max(0.1, Math.min(50.0, multiplier)) : 1.0;
        EntityType entityType = config.bossEntity(type);
        Class<? extends Entity> cls = entityType == null ? null : entityType.getEntityClass();
        if (cls == null || !LivingEntity.class.isAssignableFrom(cls)) {
            plugin.getLogger().warning("보스 엔티티 타입이 잘못되었습니다: " + type.id() + " → " + entityType);
            return null;
        }
        // 소환 좌표의 청크를 먼저 불러옵니다(멀리서 좌표를 지정해도 엔티티가 유효하게 생성되도록).
        try {
            world.getChunkAt(location.getBlockX() >> 4, location.getBlockZ() >> 4).load(true);
        } catch (RuntimeException ignored) {
            // 청크 로드 실패해도 소환 시도
        }
        LivingEntity entity;
        try {
            entity = world.spawn(location.clone(), cls.asSubclass(LivingEntity.class),
                    CreatureSpawnEvent.SpawnReason.CUSTOM, true, null);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("보스 소환 실패: " + type.id() + " @ " + fmt(location) + " — " + ex.getMessage());
            return null;
        }
        if (entity == null) {
            return null;
        }
        UUID instanceId = UUID.randomUUID();
        // 바닐라 MAX_HEALTH 속성 상한은 1024 — 그 이상은 적용되지 않으므로 배율 결과를 1024로 고정합니다.
        double maxHealth = Math.max(1.0, Math.min(MAX_HEALTH_CAP, config.bossBaseMaxHealth() * mult));
        double atkScale = Math.max(0.1, 1.0 + (mult - 1.0) * config.multiplierAtkFactor());
        try {
            var pdc = entity.getPersistentDataContainer();
            pdc.set(BossKeys.PDC_BOSS, PersistentDataType.STRING, type.id());
            pdc.set(BossKeys.PDC_BOSS_UID, PersistentDataType.STRING, instanceId.toString());
            pdc.set(BossKeys.PDC_SOURCE, PersistentDataType.STRING, source == null ? SOURCE_COMMAND : source);
            // 0.2.2: 처치 보상 지급 여부를 PDC에 영구 저장 — active 맵이 비워진 뒤(언로드·재시작·리로드)에도 보상 재현
            pdc.set(BossKeys.PDC_DROP_REWARD, PersistentDataType.STRING, dropReward ? "1" : "0");
            entity.setPersistent(true);
            entity.setRemoveWhenFarAway(false);
            entity.customName(Msg.parse(config.bossName(type), Map.of()));
            entity.setCustomNameVisible(true);
            entity.setFireTicks(0);
            entity.setFallDistance(0.0f);
            setAttr(entity, Attribute.MAX_HEALTH, maxHealth);
            setAttr(entity, Attribute.ATTACK_DAMAGE, config.bossBaseAttackDamage() * atkScale);
            setAttr(entity, Attribute.ARMOR, config.bossBaseArmor());
            setAttr(entity, Attribute.KNOCKBACK_RESISTANCE, config.bossBaseKnockbackResistance());
            setAttr(entity, Attribute.MOVEMENT_SPEED, config.bossBaseMovementSpeed());
            setAttr(entity, Attribute.FOLLOW_RANGE, config.bossBaseFollowRange());
            setAttr(entity, Attribute.SCALE, config.bossBaseScale());
            try {
                entity.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE,
                        PotionEffect.INFINITE_DURATION, 0, true, false, false));
            } catch (RuntimeException ignored) {
                // 무시
            }
            try {
                AttributeInstance hpAttr = entity.getAttribute(Attribute.MAX_HEALTH);
                entity.setHealth(hpAttr == null ? maxHealth : Math.max(1.0, hpAttr.getValue()));
            } catch (RuntimeException ignored) {
                // 무시
            }
            // 속성 반영 직후 체력이 최대치로 안 올라가는 경우(몹별 attribute 갱신 지연) 다음 틱에 한 번 더 보정합니다.
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    if (entity.isValid() && !entity.isDead()) {
                        AttributeInstance hpAttr = entity.getAttribute(Attribute.MAX_HEALTH);
                        double full = hpAttr == null ? maxHealth : hpAttr.getValue();
                        if (entity.getHealth() < full) {
                            entity.setHealth(full);
                        }
                    }
                } catch (RuntimeException ignored) {
                    // 무시
                }
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("보스 속성 적용 실패: " + type.id() + " — " + ex.getMessage());
        }
        ActiveBoss boss = new ActiveBoss(instanceId, type, entity, mult,
                source == null ? SOURCE_COMMAND : source, dropReward, maxHealth, location.clone());
        boss.nextPatternTick = Bukkit.getCurrentTick() + config.patternIntervalTicks();
        boss.lastCombatTick = Bukkit.getCurrentTick();
        active.put(entity.getUniqueId(), boss);
        visuals.apply(boss); // 0.2.0 외형 장비 장착 + (기간토스) 투구 ItemDisplay · 상태 등록 + 0.2.1 발광 윤곽선
        updateViewers(boss); // 0.2.1: 플레이어별 보스바(거리 표시) 표시/갱신
        Player nearest = nearestPlayer(location, config.bossBaseFollowRange());
        if (nearest != null && entity instanceof Mob mob) {
            try {
                mob.setTarget(nearest);
            } catch (RuntimeException ignored) {
                // 일부 몹은 setTarget 불가 — 무시
            }
        }
        plugin.getLogger().info("RoyMob 보스 소환: " + type.id() + " world=" + world.getName()
                + " at=" + fmt(location) + " mult=" + mult + " source=" + boss.source);
        return entity.getUniqueId();
    }

    private static void setAttr(LivingEntity entity, Attribute attribute, double value) {
        try {
            AttributeInstance attr = entity.getAttribute(attribute);
            if (attr != null) {
                attr.setBaseValue(value);
            }
        } catch (RuntimeException ignored) {
            // 속성 미지원 몹 — 무시
        }
    }

    public UUID spawnBoss(String bossId, Location location, double multiplier, String source, boolean dropReward) {
        return spawnBoss(BossType.byIdOrNull(bossId), location, multiplier, source, dropReward);
    }

    public boolean removeBoss(UUID entityId) {
        if (entityId == null) {
            return false;
        }
        ActiveBoss boss = active.remove(entityId);
        if (boss == null) {
            return false;
        }
        cleanup(boss);
        Entity entity = Bukkit.getEntity(entityId);
        if (entity != null && entity.isValid()) {
            try {
                entity.remove();
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        return true;
    }

    public int clearAll() {
        int count = 0;
        for (UUID id : new ArrayList<>(active.keySet())) {
            if (removeBoss(id)) {
                count++;
            }
        }
        return count;
    }

    public int activeCount() {
        return active.size();
    }

    public List<ActiveBoss> snapshot() {
        return new ArrayList<>(active.values());
    }

    public ActiveBoss activeOf(UUID entityId) {
        return entityId == null ? null : active.get(entityId);
    }

    public boolean isActive(ActiveBoss boss) {
        if (boss == null) {
            return false;
        }
        ActiveBoss current = active.get(boss.entity.getUniqueId());
        return current == boss && boss.entity.isValid() && !boss.entity.isDead();
    }

    public List<ActiveBossInfo> activeBosses() {
        List<ActiveBossInfo> list = new ArrayList<>();
        for (ActiveBoss b : active.values()) {
            Entity e = b.entity;
            if (e == null || !e.isValid()) {
                continue;
            }
            Location loc = e.getLocation();
            list.add(new ActiveBossInfo(b.type.id(), e.getUniqueId(),
                    loc.getWorld() == null ? "?" : loc.getWorld().getName(),
                    loc.getX(), loc.getY(), loc.getZ(),
                    b.entity.getHealth(), b.maxHealth, b.finalPhase, b.source, b.multiplier));
        }
        return list;
    }

    // ------------------------------------------------------------------
    // 0.2.2 보스바 가시성 조회 (RoyRPG XpBossBarService 연동)
    // ------------------------------------------------------------------

    /**
     * 0.2.2: 이 플레이어에게 지금 RoyMob 보스바(보스 HP 바)가 표시 중인지 여부.
     * 활성 보스 중 하나라도 그 플레이어에게 보스바를 보여주고 있으면 true.
     */
    public boolean isBossBarVisibleTo(UUID playerUuid) {
        if (playerUuid == null) {
            return false;
        }
        for (ActiveBoss b : active.values()) {
            if (b.bars.containsKey(playerUuid)) {
                return true;
            }
        }
        return false;
    }

    /** 0.2.2: 이 플레이어에게 표시 중인 RoyMob 보스바가 하나라도 있는지. */
    public boolean hasActiveBossBarFor(Player player) {
        return player != null && isBossBarVisibleTo(player.getUniqueId());
    }

    // ------------------------------------------------------------------
    // 0.2.2 보스 리쉬 (거리 이탈 / 비전투 체력 회복)
    // ------------------------------------------------------------------

    /** 전투 표시 — 보스가 플레이어에게 피해를 주거나 플레이어에게서 피해를 받았을 때 호출합니다. */
    public void markCombat(Entity bossEntity, Player attacker) {
        if (bossEntity == null) {
            return;
        }
        ActiveBoss b = active.get(bossEntity.getUniqueId());
        if (b == null) {
            return;
        }
        b.lastCombatTick = Bukkit.getCurrentTick();
        if (attacker != null) {
            b.lastDamager = attacker.getUniqueId();
            b.lastDamagerPlayer = attacker;
        }
    }

    /** 테스트·디버그용: 마지막 전투 틱을 강제로 뒤로 돌립니다(비전투 경과 시간 시뮬레이션). */
    public boolean debugSetLastCombatTick(UUID entityId, long tick) {
        ActiveBoss b = activeOf(entityId);
        if (b == null) {
            return false;
        }
        b.lastCombatTick = tick;
        return true;
    }

    /** 0.2.2 진단용: 이 보스가 리쉬(체력 회복) 상태인지. */
    public boolean isLeashing(UUID entityId) {
        ActiveBoss b = activeOf(entityId);
        return b != null && b.leashing;
    }

    /** 0.2.2 진단용: 이 보스의 스폰 지점(origin)으로부터 현재 거리(다른 월드면 -1). */
    public double leashDistance(UUID entityId) {
        ActiveBoss b = activeOf(entityId);
        if (b == null || b.origin == null || b.origin.getWorld() == null) {
            return -1.0;
        }
        try {
            Location loc = b.entity.getLocation();
            if (loc.getWorld() == null || !loc.getWorld().equals(b.origin.getWorld())) {
                return -1.0;
            }
            return loc.distance(b.origin);
        } catch (RuntimeException ex) {
            return -1.0;
        }
    }

    /** 0.2.2 진단용: 이 보스가 지금까지 리쉬로 회복한 누적 체력. */
    public double leashHealed(UUID entityId) {
        ActiveBoss b = activeOf(entityId);
        return b == null ? 0.0 : b.leashHealed;
    }

    /** 0.2.2 진단용: 이 보스의 리쉬 안내를 이미 보냈는지. */
    public boolean isLeashAnnounced(UUID entityId) {
        ActiveBoss b = activeOf(entityId);
        return b != null && b.leashAnnounced;
    }

    /** 0.2.2 진단용: 이 보스의 리쉬 안내 메시지 누적 발송 횟수(중복 스팸 방지 확인 — 리쉬 회차당 1회). */
    public int leashAnnounceCount(UUID entityId) {
        ActiveBoss b = activeOf(entityId);
        return b == null ? 0 : b.leashAnnounceCount;
    }

    /**
     * 0.2.2: 보스 1마리 리쉬 판정·회복 처리 (tick 10틱마다 호출).
     * — 스폰 지점에서 {@code boss.leash.max-distance} 이상 벗어났거나,
     * — 마지막 전투 후 {@code boss.leash.out-of-combat-seconds} 초 이상 지났으면 발동.
     * 발동 중에는 초당 최대 체력의 {@code heal-percent-per-second}% 씩 서서히 회복(최대 체력 상한).
     */
    private void tickLeash(ActiveBoss b, long now) {
        if (!config.bossLeashEnabled() || b.source == null
                || config.bossLeashExcludedSources().contains(b.source.toLowerCase(java.util.Locale.ROOT))) {
            resetLeash(b);
            return;
        }
        double maxHp;
        double hp;
        try {
            maxHp = Math.max(1.0, b.maxHealth);
            hp = Math.max(0.0, Math.min(maxHp, b.entity.getHealth()));
        } catch (RuntimeException ex) {
            return;
        }
        Location origin = b.origin;
        boolean strayed;
        try {
            Location loc = b.entity.getLocation();
            if (origin == null || origin.getWorld() == null || loc.getWorld() == null
                    || !loc.getWorld().equals(origin.getWorld())) {
                strayed = true;
            } else {
                strayed = loc.distance(origin) > config.bossLeashMaxDistance();
            }
        } catch (RuntimeException ex) {
            strayed = false;
        }
        double outOfCombatSeconds = config.bossLeashOutOfCombatSeconds();
        boolean idle = outOfCombatSeconds > 0.0
                && (now - b.lastCombatTick) >= (long) Math.ceil(outOfCombatSeconds * 20.0);
        boolean shouldHeal = (strayed || idle) && hp < maxHp - 1.0e-6 && config.bossLeashHealPercentPerSecond() > 0.0;
        if (!shouldHeal) {
            resetLeash(b);
            return;
        }
        if (!b.leashing) {
            b.leashing = true;
            b.lastLeashTick = now;
            if (config.bossLeashAnnounce() && !b.leashAnnounced) {
                b.leashAnnounced = true;
                b.leashAnnounceCount++;
                announceLeash(b, strayed);
            }
        }
        long dtTicks = Math.max(0L, now - b.lastLeashTick);
        b.lastLeashTick = now;
        if (dtTicks > 0L) {
            double heal = maxHp * (config.bossLeashHealPercentPerSecond() / 100.0) * (dtTicks / 20.0);
            if (heal > 0.0) {
                double next = Math.min(maxHp, hp + heal);
                try {
                    b.entity.setHealth(next);
                    b.leashHealed += (next - hp);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        // 회복 중 1초마다 액션바 안내 + (선택) 안전한 스폰 지점 복귀
        if (now - b.lastLeashNoticeTick >= 20L) {
            b.lastLeashNoticeTick = now;
            sendLeashActionBar(b, maxHp, hp);
            if (config.bossLeashReturnHome()) {
                tryReturnHome(b);
            }
        }
    }

    private void resetLeash(ActiveBoss b) {
        if (b == null) {
            return;
        }
        b.leashing = false;
        b.leashAnnounced = false;
        b.lastLeashTick = 0L;
        b.lastLeashNoticeTick = 0L;
    }

    private void announceLeash(ActiveBoss b, boolean strayed) {
        String bossPlain = Msg.plain(config.bossName(b.type), Map.of());
        String tpl = Msg.template(plugin, "boss-leash",
                "<yellow><bold>⚠ {boss}</bold>가 전장을 벗어나 체력을 회복합니다!</yellow>");
        Component msg = Msg.parse(tpl, Map.of("boss", bossPlain));
        Location loc = b.entity.getLocation();
        for (Player p : playersNear(loc, 48.0)) {
            try {
                p.sendMessage(msg);
                p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 0.8f);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        plugin.getLogger().info("RoyMob 보스 리쉬 발동: " + b.type.id() + " — "
                + (strayed ? "거리 이탈" : "비전투") + " · 체력 회복 시작");
    }

    private void sendLeashActionBar(ActiveBoss b, double maxHp, double hp) {
        String bossPlain = Msg.plain(config.bossName(b.type), Map.of());
        int percent = (int) Math.round(Math.max(0.0, Math.min(1.0, hp / maxHp)) * 100.0);
        String tpl = Msg.template(plugin, "boss-leash-actionbar",
                "<yellow>⚠ {boss} 체력 회복 중</yellow> <white>({percent}%)</white>");
        Component msg = Msg.parse(tpl, Map.of("boss", bossPlain, "percent", String.valueOf(percent)));
        Location loc = b.entity.getLocation();
        for (Player p : playersNear(loc, 48.0)) {
            try {
                p.sendActionBar(msg);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    /** return-home: true 일 때만 — 스폰 지점 주변의 안전한(발·머리 칸이 비어 있고 아래가 고체인) 자리로 조용히 이동. */
    private void tryReturnHome(ActiveBoss b) {
        Location origin = b.origin;
        if (origin == null || origin.getWorld() == null) {
            return;
        }
        try {
            Location cur = b.entity.getLocation();
            if (cur.getWorld() == null || !cur.getWorld().equals(origin.getWorld())) {
                return;
            }
            if (cur.distance(origin) <= 4.0) {
                return;
            }
            Location safe = findSafeSpot(origin);
            if (safe != null) {
                b.entity.teleport(safe);
            }
        } catch (RuntimeException ignored) {
            // 무시 — 텔레포트가 막히면 회복만 계속
        }
    }

    private static Location findSafeSpot(Location origin) {
        for (int dy = 0; dy <= 4; dy++) {
            Location cand = origin.clone().add(0.0, dy, 0.0);
            if (cand.getBlock().isPassable() && cand.clone().add(0.0, 1.0, 0.0).getBlock().isPassable()
                    && !cand.clone().add(0.0, -1.0, 0.0).getBlock().isPassable()) {
                return cand;
            }
        }
        return null;
    }

    public void trackFallingBlock(UUID id) {
        if (id != null) {
            fallingBlocks.add(id);
        }
    }

    public void untrackFallingBlock(UUID id) {
        if (id != null) {
            fallingBlocks.remove(id);
        }
    }

    public void trackProjectile(UUID id) {
        if (id != null) {
            projectiles.add(id);
        }
    }

    public void untrackProjectile(UUID id) {
        if (id != null) {
            projectiles.remove(id);
        }
    }

    // ------------------------------------------------------------------
    // 틱 — 보스바 · 최종 페이즈 · 타겟 · 패턴 순환
    // ------------------------------------------------------------------

    public void tick() {
        if (active.isEmpty()) {
            return;
        }
        long now = Bukkit.getCurrentTick();
        for (ActiveBoss b : new ArrayList<>(active.values())) {
            if (b.entity == null || !b.entity.isValid() || b.entity.isDead()) {
                active.remove(b.entity.getUniqueId());
                cleanup(b);
                continue;
            }
            try {
                double maxHp = Math.max(1.0, b.maxHealth);
                double hp = Math.max(0.0, Math.min(maxHp, b.entity.getHealth()));
                // 0.2.1: 보스바 진행도·제목(플레이어별 거리)는 updateViewers 가 갱신합니다.
                updateViewers(b);
                // 0.2.2: 보스 리쉬 — 이탈/비전투 시 서서히 체력 회복
                try {
                    tickLeash(b, now);
                } catch (RuntimeException ex) {
                    plugin.getLogger().log(Level.WARNING, "보스 리쉬 처리 오류: " + b.type.id(), ex);
                }
                if (!b.finalPhase && (hp / maxHp) <= config.finalPhaseHpRatio()) {
                    enterFinalPhase(b);
                }
                Player target = nearestPlayer(b.entity.getLocation(), config.bossBaseFollowRange());
                if (target != null && b.entity instanceof Mob mob) {
                    try {
                        mob.setTarget(target);
                    } catch (RuntimeException ignored) {
                        // 무시
                    }
                }
                if (now >= b.nextPatternTick) {
                    try {
                        patterns.run(b, b.patternIndex % 3);
                    } catch (RuntimeException ex) {
                        plugin.getLogger().log(Level.WARNING, "보스 패턴 처리 오류: " + b.type.id(), ex);
                    }
                    b.patternIndex++;
                    long interval = config.patternIntervalTicks();
                    if (b.finalPhase) {
                        interval = Math.max(10L, Math.round(interval * config.finalPhaseIntervalFactor()));
                    }
                    b.nextPatternTick = now + Math.max(10L, interval);
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "보스 틱 처리 오류: " + b.type.id(), ex);
            }
        }
    }

    /** 테스트·디버그용: 다음 틱을 기다리지 않고 즉시 1회 실행합니다. */
    public void tickNow() {
        tick();
    }

    public void enterFinalPhase(ActiveBoss b) {
        if (b == null || b.finalPhase) {
            return;
        }
        b.finalPhase = true;
        try {
            if (b.type == BossType.IGNIS) {
                b.entity.setVisualFire(true); // 이그니스 최종 페이즈 "전신 발화" (클라이언트 연출 전용 · 주변 블록 점화 없음)
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        Location loc = b.entity.getLocation();
        String tpl = Msg.template(plugin, "final-phase",
                "<red><bold>⚠ {boss} — 최종 페이즈!</bold></red>");
        Component msg = Msg.parse(tpl, Map.of("boss", Msg.plain(config.bossName(b.type), Map.of())));
        for (Player p : playersNear(loc, 48.0)) {
            try {
                p.sendMessage(msg);
                p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 0.7f);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        plugin.getLogger().info("RoyMob 최종 페이즈 진입: " + b.type.id()
                + " (HP " + Math.round(b.entity.getHealth()) + "/" + Math.round(b.maxHealth) + ")");
    }

    /** 테스트용: 엔티티 UUID 로 최종 페이즈 강제 진입. */
    public boolean forceFinalPhase(UUID entityId) {
        ActiveBoss b = activeOf(entityId);
        if (b == null || !isActive(b)) {
            return false;
        }
        enterFinalPhase(b);
        return true;
    }

    /** 테스트용: 패턴 인덱스(0~2)를 즉시 1회 실행. */
    public boolean forcePattern(UUID entityId, int patternIndex) {
        ActiveBoss b = activeOf(entityId);
        if (b == null || !isActive(b)) {
            return false;
        }
        patterns.run(b, Math.floorMod(patternIndex, 3));
        return true;
    }

    // ------------------------------------------------------------------
    // 처치
    // ------------------------------------------------------------------

    public void handleDeath(LivingEntity entity, Player killer) {
        if (entity == null) {
            return;
        }
        ActiveBoss b = active.remove(entity.getUniqueId());
        boolean restoredFromPdc = false;
        if (b == null) {
            // 0.2.2: 청크 언로드·재시작·리로드로 active 맵이 비어 있어도 엔티티 PDC로 보상·알림을 복원합니다(유실 0).
            b = reconstructFromPdc(entity);
            if (b == null) {
                return;
            }
            restoredFromPdc = true;
        }
        cleanup(b);
        Location loc = entity.getLocation();
        Player recipient = resolveRewardRecipient(b, killer);
        if (b.dropReward && config.dropMaterialAmount() > 0) {
            ItemStack material = items.createMaterial(b.type.id(), config.dropMaterialAmount());
            if (material != null) {
                grantBossReward(b, material, loc, recipient);
            }
        }
        String bossPlain = Msg.plain(config.bossName(b.type), Map.of());
        String tpl = Msg.template(plugin, "boss-defeated", "<gold><bold>☠ {boss}</bold> 처치 완료!</gold>");
        Component msg = Msg.parse(tpl, Map.of("boss", bossPlain, "player", killer == null ? "?" : killer.getName()));
        for (Player p : playersNear(loc, 48.0)) {
            try {
                p.sendMessage(msg);
                p.playSound(p.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        plugin.getLogger().info("RoyMob 보스 처치: " + b.type.id()
                + " killer=" + (killer == null ? "-" : killer.getName()) + " source=" + b.source
                + " pdcRestored=" + restoredFromPdc);
    }

    /**
     * 0.2.2: active 맵에 없는 보스(언로드·재시작·리로드)의 엔티티 PDC에서 ActiveBoss 를 복원합니다.
     * 읽는 키: {@code roymc:mob_boss}(또는 별칭 {@code roymc:mob_boss_id}) · {@code roymc:mob_source} ·
     * {@code roymc:drop_reward}("1"/"0" · 없으면 true).
     */
    private ActiveBoss reconstructFromPdc(LivingEntity entity) {
        String bossId = null;
        String source = SOURCE_COMMAND;
        boolean dropReward = true;
        try {
            var pdc = entity.getPersistentDataContainer();
            bossId = pdc.get(BossKeys.PDC_BOSS, PersistentDataType.STRING);
            if (bossId == null || bossId.isBlank()) {
                bossId = pdc.get(BossKeys.PDC_BOSS_ALIAS, PersistentDataType.STRING);
            }
            if (bossId == null || bossId.isBlank()) {
                return null;
            }
            String src = pdc.get(BossKeys.PDC_SOURCE, PersistentDataType.STRING);
            if (src != null && !src.isBlank()) {
                source = src;
            }
            String flag = pdc.get(BossKeys.PDC_DROP_REWARD, PersistentDataType.STRING);
            if (flag != null) {
                String f = flag.trim();
                dropReward = !("0".equals(f) || "false".equalsIgnoreCase(f));
            }
        } catch (RuntimeException ex) {
            return null;
        }
        BossType type = BossType.byIdOrNull(bossId);
        if (type == null) {
            return null;
        }
        double maxHp = config.bossBaseMaxHealth();
        try {
            AttributeInstance attr = entity.getAttribute(Attribute.MAX_HEALTH);
            if (attr != null && attr.getValue() > 0.0) {
                maxHp = attr.getValue();
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        Location at = entity.getLocation();
        ActiveBoss b = new ActiveBoss(UUID.randomUUID(), type, entity, 1.0, source, dropReward,
                Math.max(1.0, maxHp), at == null ? null : at.clone());
        b.lastCombatTick = Bukkit.getCurrentTick();
        plugin.getLogger().info("RoyMob 보스 PDC 복원: " + type.id() + " source=" + source + " dropReward=" + dropReward);
        return b;
    }

    /** 0.2.2: 보상 수령자 — killer 우선, 없으면 마지막 플레이어 공격자(lastDamager), 그것도 없으면 null(바닥 드롭). */
    private Player resolveRewardRecipient(ActiveBoss b, Player killer) {
        if (killer != null && killer.isOnline()) {
            return killer;
        }
        if (b != null) {
            try {
                if (b.lastDamagerPlayer != null && b.lastDamagerPlayer.isOnline()) {
                    return b.lastDamagerPlayer;
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
            if (b.lastDamager != null) {
                try {
                    Player p = Bukkit.getPlayer(b.lastDamager);
                    if (p != null && p.isOnline()) {
                        return p;
                    }
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        return null;
    }

    /**
     * 0.2.2: 보스 처치 보상 지급 — drop.mode(inventory|ground) 에 따라 지급하고,
     * 어느 경우든 채팅 안내 + 사운드/반짝임을 보냅니다. killer 가 없으면 바닥 드롭(유실 0).
     */
    private void grantBossReward(ActiveBoss b, ItemStack material, Location loc, Player recipient) {
        String materialId = config.bossMaterialId(b.type);
        // 메시지에는 장식 이모지(⚡·❄·🔥·🪨)를 뺀 재료 이름만 사용 — 예: "뇌신의 정수 x1"
        String materialPlain = Msg.plain(config.materialName(materialId), Map.of()).replaceAll("^[^\\p{L}\\p{N}]+", "").trim();
        int amount = material.getAmount();
        boolean groundMode = config.dropModeGround();
        if (groundMode || recipient == null) {
            dropRewardOnGround(material, loc);
            String tpl = Msg.template(plugin, "boss-reward-ground",
                    "<gold>🎁 보스 재료가 바닥에 떨어졌습니다: <white>{material} x{amount}</white> ({x}, {y}, {z})</gold>");
            Component msg = Msg.parse(tpl, Map.of(
                    "material", materialPlain,
                    "amount", String.valueOf(amount),
                    "x", String.valueOf(loc.getBlockX()),
                    "y", String.valueOf(loc.getBlockY()),
                    "z", String.valueOf(loc.getBlockZ())));
            List<Player> targets = recipient != null ? List.of(recipient) : playersNear(loc, 48.0);
            for (Player p : targets) {
                try {
                    p.sendMessage(msg);
                    p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.2f);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
            if (targets.isEmpty()) {
                plugin.getLogger().info("RoyMob 보스 보상 바닥 드롭: " + materialPlain + " x" + amount
                        + " (" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ")");
            }
            return;
        }
        boolean pending = false;
        boolean delivered = false;
        boolean coreHandled = false;
        if (Bukkit.getPluginManager().getPlugin("RoyCore") != null) {
            try {
                RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
                if (core != null && core.getAttendanceService() != null) {
                    var attendance = core.getAttendanceService();
                    int before = attendance.getPendingCount(recipient.getUniqueId());
                    boolean ok = attendance.grantItemsSafely(recipient, List.of(material.clone()), "roymob:boss-drop");
                    int after = attendance.getPendingCount(recipient.getUniqueId());
                    if (ok) {
                        coreHandled = true;
                        if (after > before) {
                            pending = true;
                        } else {
                            delivered = true;
                        }
                    }
                }
            } catch (RuntimeException | LinkageError ignored) {
                coreHandled = false;
            }
        }
        if (!coreHandled) {
            try {
                Map<Integer, ItemStack> leftover = recipient.getInventory().addItem(material.clone());
                int leftoverAmount = 0;
                if (leftover != null) {
                    for (ItemStack rest : leftover.values()) {
                        leftoverAmount += rest.getAmount();
                    }
                }
                if (leftoverAmount <= 0) {
                    delivered = true;
                } else if (leftoverAmount < amount) {
                    for (ItemStack rest : leftover.values()) {
                        dropRewardOnGround(rest, loc);
                    }
                    delivered = true; // 일부는 인벤토리 · 남은 건 바닥 드롭(유실 0)
                } else {
                    delivered = false; // 하나도 못 넣음 — 아래에서 바닥 드롭 1회 + 바닥 드롭 메시지
                }
            } catch (RuntimeException ignored) {
                delivered = false;
            }
        }
        if (!delivered && !pending) {
            // 모든 경로 실패 — 바닥 드롭으로 유실 0 보장
            dropRewardOnGround(material, loc);
            String tpl = Msg.template(plugin, "boss-reward-ground",
                    "<gold>🎁 보스 재료가 바닥에 떨어졌습니다: <white>{material} x{amount}</white> ({x}, {y}, {z})</gold>");
            try {
                recipient.sendMessage(Msg.parse(tpl, Map.of(
                        "material", materialPlain, "amount", String.valueOf(amount),
                        "x", String.valueOf(loc.getBlockX()), "y", String.valueOf(loc.getBlockY()),
                        "z", String.valueOf(loc.getBlockZ()))));
            } catch (RuntimeException ignored) {
                // 무시
            }
            return;
        }
        String key = pending ? "boss-reward-pending" : "boss-reward-received";
        String fallback = pending
                ? "<yellow>📦 인벤토리가 가득 차 <white>{material} x{amount}</white>이(가) 대기 보관함에 보관되었습니다!</yellow>"
                : "<green>🎁 보상 획득: <white>{material} x{amount}</white> (인벤토리)</green>";
        String tpl = Msg.template(plugin, key, fallback);
        Component msg = Msg.parse(tpl, Map.of("material", materialPlain, "amount", String.valueOf(amount)));
        try {
            recipient.sendMessage(msg);
            recipient.playSound(recipient.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
            if (recipient.getWorld() != null) {
                recipient.getWorld().spawnParticle(org.bukkit.Particle.HAPPY_VILLAGER,
                        recipient.getLocation().add(0, 1.0, 0), 16, 0.4, 0.4, 0.4, 0.0);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    private static void dropRewardOnGround(ItemStack material, Location loc) {
        if (material == null || loc == null || loc.getWorld() == null) {
            return;
        }
        try {
            loc.getWorld().dropItemNaturally(loc.clone().add(0, 1.0, 0), material.clone());
            loc.getWorld().spawnParticle(org.bukkit.Particle.HAPPY_VILLAGER,
                    loc.clone().add(0, 1.0, 0), 12, 0.35, 0.35, 0.35, 0.0);
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    /** 보스 투사체(얼음 창 등) 적중 처리 — BossListener 가 호출합니다. */
    public void handleProjectileHit(String bossId, Entity hitEntity) {
        BossType type = BossType.byIdOrNull(bossId);
        if (type == null) {
            return;
        }
        if (hitEntity instanceof Player player && !player.isDead()) {
            double scale = 1.0;
            Location at = player.getLocation();
            for (ActiveBoss b : active.values()) {
                if (b.type == type && b.entity.isValid()) {
                    scale = b.attackScale(config);
                    Location bLoc = b.entity.getLocation();
                    if (bLoc.getWorld() == at.getWorld() && bLoc.distanceSquared(at) < 64.0 * 64.0) {
                        break;
                    }
                }
            }
            if (type == BossType.NIVEA) {
                double amount = config.patternValue("ice-spear-damage", 6.0) * config.damageMultiplier() * scale;
                try {
                    player.damage(amount);
                } catch (RuntimeException ignored) {
                    // 무시
                }
                try {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
                } catch (RuntimeException ignored) {
                    // 무시
                }
                try {
                    if (player.getWorld() != null) {
                        player.getWorld().spawnParticle(org.bukkit.Particle.SNOWFLAKE,
                                player.getLocation().add(0, 1.0, 0), 16, 0.3, 0.4, 0.3, 0.03);
                    }
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 조회 헬퍼 (BossPatterns · 리스너 공용)
    // ------------------------------------------------------------------

    /** center 반경 radius 안의 생존(관전·크리에이티브 제외) 플레이어. */
    public List<Player> playersNear(Location center, double radius) {
        List<Player> list = new ArrayList<>();
        if (center == null || center.getWorld() == null) {
            return list;
        }
        double r2 = radius * radius;
        for (Player p : center.getWorld().getPlayers()) {
            if (p == null || !p.isOnline() || p.isDead()) {
                continue;
            }
            GameMode mode = p.getGameMode();
            if (mode == GameMode.SPECTATOR || mode == GameMode.CREATIVE) {
                continue;
            }
            Location pl = p.getLocation();
            if (pl.getWorld() == center.getWorld() && pl.distanceSquared(center) <= r2) {
                list.add(p);
            }
        }
        return list;
    }

    public Player nearestPlayer(Location loc, double range) {
        if (loc == null || loc.getWorld() == null) {
            return null;
        }
        Player best = null;
        double bestSq = range * range;
        for (Player p : loc.getWorld().getPlayers()) {
            if (p == null || !p.isOnline() || p.isDead()) {
                continue;
            }
            GameMode mode = p.getGameMode();
            if (mode == GameMode.SPECTATOR || mode == GameMode.CREATIVE) {
                continue;
            }
            try {
                double d = p.getLocation().distanceSquared(loc);
                if (d <= bestSq) {
                    bestSq = d;
                    best = p;
                }
            } catch (IllegalArgumentException ignored) {
                // 다른 월드
            }
        }
        return best;
    }

    private void updateViewers(ActiveBoss b) {
        if (b == null || b.entity == null || b.entity.getWorld() == null) {
            return;
        }
        updateViewers(b, b.entity.getWorld().getPlayers());
    }

    /**
     * 0.2.1: 보스바 갱신 — 플레이어마다 개별 BossBar 를 만들고 제목에 그 플레이어와의 거리를 붙입니다
     * (예: {@code 🔥 염화의 군주 이그니스 [42m]} · {@code visual.bossbar.show-distance}).
     * 후보(player)가 {@code boss.bossbar.range} 안이면 없으면 만들고({@code showBossBar}) 있으면 제목·진행도를 갱신,
     * 범위 밖으로 나가면 {@code hideBossBar} 후 제거합니다. (자동 검증에서 후보 목록을 직접 넘길 수 있도록 public)
     */
    public void updateViewers(ActiveBoss b, Collection<? extends Player> candidates) {
        if (b == null || b.entity == null || b.entity.getWorld() == null) {
            return;
        }
        if (!config.bossbarEnabled()) {
            hideAllBossBars(b, candidates);
            return;
        }
        Location loc;
        try {
            loc = b.entity.getLocation();
        } catch (RuntimeException ex) {
            return;
        }
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        double range = config.bossbarRange();
        double r2 = range * range;
        double maxHp = Math.max(1.0, b.maxHealth);
        double hp;
        try {
            hp = Math.max(0.0, Math.min(maxHp, b.entity.getHealth()));
        } catch (RuntimeException ex) {
            hp = maxHp;
        }
        float progress = (float) (hp / maxHp);
        Map<UUID, Player> candidateMap = new HashMap<>();
        if (candidates != null) {
            for (Player p : candidates) {
                if (p != null && p.isOnline()) {
                    candidateMap.put(p.getUniqueId(), p);
                }
            }
        }
        Set<UUID> wanted = new HashSet<>();
        for (Map.Entry<UUID, Player> e : candidateMap.entrySet()) {
            Player p = e.getValue();
            double dist;
            try {
                double d2 = p.getLocation().distanceSquared(loc);
                if (d2 > r2) {
                    continue;
                }
                dist = Math.sqrt(d2);
            } catch (IllegalArgumentException ignored) {
                continue; // 다른 월드
            }
            wanted.add(e.getKey());
            BossBar bar = b.bars.get(e.getKey());
            Component title = bossBarTitle(b, dist);
            if (bar == null) {
                bar = BossBar.bossBar(title, progress, config.bossBarColor(b.type), BossBar.Overlay.PROGRESS);
                b.bars.put(e.getKey(), bar);
                b.viewers.add(e.getKey());
                try {
                    p.showBossBar(bar);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            } else {
                try {
                    bar.name(title);
                    bar.progress(progress);
                } catch (RuntimeException ignored) {
                    // 무시
                }
                b.viewers.add(e.getKey());
            }
        }
        for (UUID id : new ArrayList<>(b.bars.keySet())) {
            if (!wanted.contains(id)) {
                BossBar bar = b.bars.remove(id);
                b.viewers.remove(id);
                Player p = candidateMap.get(id);
                if (p == null) {
                    try {
                        p = Bukkit.getPlayer(id);
                    } catch (RuntimeException ignored) {
                        p = null;
                    }
                }
                if (p != null && bar != null) {
                    try {
                        p.hideBossBar(bar);
                    } catch (RuntimeException ignored) {
                        // 무시
                    }
                }
            }
        }
    }

    /** 0.2.1: 보스바 제목 + 플레이어별 거리 접미사(예: {@code … [42m]}). */
    private Component bossBarTitle(ActiveBoss b, double distance) {
        Component base = Msg.parse(config.bossBarTitle(b.type), Map.of());
        if (!config.bossbarShowDistance()) {
            return base;
        }
        int meters = (int) Math.round(Math.max(0.0, distance));
        String format = config.bossbarDistanceFormat();
        try {
            return base.append(Msg.parse(format, Map.of("distance", String.valueOf(meters))));
        } catch (RuntimeException ex) {
            return base;
        }
    }

    private void hideAllBossBars(ActiveBoss b, Collection<? extends Player> candidates) {
        if (b.bars.isEmpty()) {
            b.viewers.clear();
            return;
        }
        Map<UUID, Player> candidateMap = new HashMap<>();
        if (candidates != null) {
            for (Player p : candidates) {
                if (p != null) {
                    candidateMap.put(p.getUniqueId(), p);
                }
            }
        }
        for (UUID id : new ArrayList<>(b.bars.keySet())) {
            BossBar bar = b.bars.remove(id);
            Player p = candidateMap.get(id);
            if (p == null) {
                try {
                    p = Bukkit.getPlayer(id);
                } catch (RuntimeException ignored) {
                    p = null;
                }
            }
            if (p != null && bar != null) {
                try {
                    p.hideBossBar(bar);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        b.viewers.clear();
    }

    /** 0.2.1: 플레이어 접속 종료 — 그 플레이어의 개별 보스바를 정리합니다(재접속 시 새로 표시). */
    public void onPlayerQuit(Player player) {
        if (player == null) {
            return;
        }
        UUID pid = player.getUniqueId();
        for (ActiveBoss b : active.values()) {
            BossBar bar = b.bars.remove(pid);
            b.viewers.remove(pid);
            if (bar != null) {
                try {
                    player.hideBossBar(bar);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
    }

    /** 0.2.1 진단·테스트용: 지정한 플레이어에게 보이는 이 보스의 보스바 제목(없으면 null). */
    public String viewerBossBarTitle(UUID bossEntityId, UUID viewerId) {
        ActiveBoss b = activeOf(bossEntityId);
        if (b == null || viewerId == null) {
            return null;
        }
        BossBar bar = b.bars.get(viewerId);
        return bar == null ? null : Msg.plain(bar.name());
    }

    /** 0.2.1 진단·테스트용: 이 보스의 보스바가 표시 중인 플레이어 수. */
    public int bossBarViewerCount(UUID bossEntityId) {
        ActiveBoss b = activeOf(bossEntityId);
        return b == null ? 0 : b.bars.size();
    }

    void cleanup(ActiveBoss b) {
        if (b == null) {
            return;
        }
        try {
            visuals.remove(b.entityId()); // 추적 ItemDisplay(기간토스 투구) · 발광 팀 엔트리 100% 제거
        } catch (RuntimeException ignored) {
            // 무시
        }
        if (b.bars.isEmpty()) {
            b.viewers.clear();
            return;
        }
        for (UUID id : new ArrayList<>(b.bars.keySet())) {
            BossBar bar = b.bars.remove(id);
            Player p = Bukkit.getPlayer(id);
            if (p != null && bar != null) {
                try {
                    p.hideBossBar(bar);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        b.viewers.clear();
    }

    private static String fmt(Location loc) {
        return (loc.getWorld() == null ? "?" : loc.getWorld().getName())
                + " " + String.format(java.util.Locale.ROOT, "%.1f, %.1f, %.1f", loc.getX(), loc.getY(), loc.getZ());
    }

    public MobConfig config() {
        return config;
    }
}
