package com.roy.roymob.boss;

import com.roy.roymob.RoyMobPlugin;
import com.roy.roymob.api.ActiveBossInfo;
import com.roy.roymob.config.MobConfig;
import com.roy.roymob.item.MobItemFactory;
import com.roy.roymob.util.Msg;
import com.roy.roymob.visual.BossVisualService;
import com.roy.roycore.RoyCorePlugin;
import java.util.ArrayList;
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
        final BossBar bar;
        final Set<UUID> viewers = new HashSet<>();
        public final double maxHealth;
        int patternIndex;
        long nextPatternTick;
        boolean finalPhase;

        ActiveBoss(UUID instanceId, BossType type, LivingEntity entity, double multiplier, String source,
                   boolean dropReward, BossBar bar, double maxHealth) {
            this.instanceId = instanceId;
            this.type = type;
            this.entity = entity;
            this.multiplier = multiplier;
            this.source = source;
            this.dropReward = dropReward;
            this.bar = bar;
            this.maxHealth = maxHealth;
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
        BossBar bar = null;
        if (config.bossbarEnabled()) {
            bar = BossBar.bossBar(Msg.parse(config.bossBarTitle(type), Map.of()), 1.0f,
                    config.bossBarColor(type), BossBar.Overlay.PROGRESS);
        }
        ActiveBoss boss = new ActiveBoss(instanceId, type, entity, mult,
                source == null ? SOURCE_COMMAND : source, dropReward, bar, maxHealth);
        boss.nextPatternTick = Bukkit.getCurrentTick() + config.patternIntervalTicks();
        active.put(entity.getUniqueId(), boss);
        visuals.apply(boss); // 0.2.0 외형 장비 장착 + (기간토스) 투구 ItemDisplay · 상태 등록
        updateViewers(boss);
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
    // 임시 연출 엔티티 추적
    // ------------------------------------------------------------------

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
                if (b.bar != null) {
                    b.bar.progress((float) (hp / maxHp));
                }
                updateViewers(b);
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
        if (b == null) {
            return;
        }
        cleanup(b);
        Location loc = entity.getLocation();
        if (b.dropReward && config.dropMaterialAmount() > 0) {
            ItemStack material = items.createMaterial(b.type.id(), config.dropMaterialAmount());
            if (material != null) {
                boolean granted = false;
                if (killer != null && killer.isOnline()) {
                    // RoyCore 는 softdepend — 미설치 환경에서는 클래스를 건드리지 않고 인벤토리/드랍으로 폴백합니다.
                    if (Bukkit.getPluginManager().getPlugin("RoyCore") != null) {
                        try {
                            RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
                            if (core != null && core.getAttendanceService() != null) {
                                granted = core.getAttendanceService().grantItemsSafely(killer, List.of(material), "roymob:boss-drop");
                            }
                        } catch (RuntimeException | LinkageError ignored) {
                            granted = false;
                        }
                    }
                    if (!granted) {
                        try {
                            Map<Integer, ItemStack> leftover = killer.getInventory().addItem(material);
                            if (leftover == null || leftover.isEmpty()) {
                                granted = true;
                            } else if (loc.getWorld() != null) {
                                for (ItemStack rest : leftover.values()) {
                                    loc.getWorld().dropItemNaturally(loc.clone().add(0, 1.0, 0), rest);
                                }
                                granted = true;
                            }
                        } catch (RuntimeException ignored) {
                            granted = false;
                        }
                    }
                }
                if (!granted && loc.getWorld() != null) {
                    try {
                        loc.getWorld().dropItemNaturally(loc.clone().add(0, 1.0, 0), material);
                    } catch (RuntimeException ignored) {
                        // 무시
                    }
                }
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
                + " killer=" + (killer == null ? "-" : killer.getName()) + " source=" + b.source);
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
        if (b.bar == null || b.entity == null || b.entity.getWorld() == null) {
            return;
        }
        Location loc = b.entity.getLocation();
        double range = config.bossbarRange();
        double r2 = range * range;
        Set<UUID> wanted = new HashSet<>();
        for (Player p : b.entity.getWorld().getPlayers()) {
            if (p == null || !p.isOnline()) {
                continue;
            }
            try {
                if (p.getLocation().distanceSquared(loc) <= r2) {
                    wanted.add(p.getUniqueId());
                }
            } catch (IllegalArgumentException ignored) {
                // 무시
            }
        }
        for (UUID id : new ArrayList<>(b.viewers)) {
            if (!wanted.contains(id)) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    try {
                        p.hideBossBar(b.bar);
                    } catch (RuntimeException ignored) {
                        // 무시
                    }
                }
                b.viewers.remove(id);
            }
        }
        for (UUID id : wanted) {
            if (b.viewers.add(id)) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    try {
                        p.showBossBar(b.bar);
                    } catch (RuntimeException ignored) {
                        // 무시
                    }
                }
            }
        }
    }

    void cleanup(ActiveBoss b) {
        if (b == null) {
            return;
        }
        try {
            visuals.remove(b.entityId()); // 추적 ItemDisplay(기간토스 투구) 100% 제거
        } catch (RuntimeException ignored) {
            // 무시
        }
        if (b.bar == null) {
            return;
        }
        for (UUID id : new ArrayList<>(b.viewers)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                try {
                    p.hideBossBar(b.bar);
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
