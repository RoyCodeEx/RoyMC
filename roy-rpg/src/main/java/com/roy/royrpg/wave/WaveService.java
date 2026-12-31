package com.roy.royrpg.wave;

import com.roy.roycore.RoyCorePlugin;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.api.event.RoyWaveBossEvent;
import com.roy.royrpg.api.event.RoyWaveEndEvent;
import com.roy.royrpg.api.event.RoyWaveStartEvent;
import com.roy.royrpg.api.event.RoyWaveStepEvent;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.hud.XpBossBarService;
import com.roy.royrpg.job.JobService;
import com.roy.royrpg.protection.ProtectionGuard;
import com.roy.royrpg.quest.QuestService;
import com.roy.royrpg.special.SpecialElement;
import com.roy.royrpg.special.SpecialMobFactory;
import com.roy.royrpg.special.SpecialRole;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.logging.Level;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.8.0 Frontier Wave 이벤트 서비스 (C-1).
 *
 * <ul>
 *   <li><b>발동</b>: {@code 도전장의 뿔피리} 우클릭 — Frontier 월드 + 마을 보호 반경 밖에서만 시작합니다.
 *       그 외(Homestead·Haven·분리 월드·보호 구역 안·이미 진행 중·동시 실행 상한 초과)는 아이템을 소모하지 않습니다.</li>
 *   <li><b>진행</b>: 총 {@code wave.total-waves}(기본 5)웨이브 · 동시 생존 상한 {@code wave.max-alive-mobs}(24)마리.
 *       초과분은 큐에 대기하고 처치되면 추가 스폰합니다. 마지막 웨이브는 {@link SpecialMobFactory}의 BOSS + 정예 웨이브입니다.</li>
 *   <li><b>스폰</b>: 시작 위치 주변 {@code wave.spawn.min-radius}~{@code max-radius}(12~24)블록 안전 지면
 *       (용암·물·벽·공중·보호 구역 회피, 실패 시 시작자 근처 폴백). 모든 몹은 가장 가까운 참가자를 즉시 인식합니다.</li>
 *   <li><b>안전 정리</b>: 전원 이탈(반경 초과 유예 {@code wave.leave-grace-seconds} 20초) · 전멸(사망) ·
 *       시간 초과 · 관리자 중지 · 서버 종료({@link #shutdown()}) → 잔여 웨이브 몹 100% 제거 + 보스바 정리 +
 *       {@link RoyWaveEndEvent} 발행.</li>
 *   <li><b>보상(클리어)</b>: 출석 코인({@code wave.rewards.coin-min}~{@code max} · 하루 {@code daily-coin-cap},
 *       별도 캡 테이블 {@code royrpg_wave_coins}) + 참가자 전원 무기 숙련도 XP 보너스(Frontier 전용 규칙 준수) + 보스 드롭.</li>
 *   <li><b>RoyVisual 연동</b>: {@code com.roy.royrpg.api.event}의 커스텀 이벤트 4종 발행.
 *       웨이브 진행 중에는 참가자의 XP 3초 보스바를 억제하고 종료 시 자동 복귀합니다.</li>
 * </ul>
 */
public final class WaveService {
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Set<Material> UNSAFE_GROUND = Set.of(
            Material.LAVA, Material.WATER, Material.FIRE, Material.SOUL_FIRE, Material.MAGMA_BLOCK,
            Material.CACTUS, Material.POWDER_SNOW, Material.SWEET_BERRY_BUSH, Material.CAMPFIRE,
            Material.SOUL_CAMPFIRE, Material.WITHER_ROSE, Material.POINTED_DRIPSTONE, Material.SCULK_CATALYST);
    private static final SpecialRole[] MELEE_ELITE_ROLES = {
            SpecialRole.CHARGER, SpecialRole.BOMBER, SpecialRole.SUMMONER, SpecialRole.ARMORED
    };

    /** 뿔피리 사용·관리자 시작 결과. */
    public enum StartOutcome {
        STARTED,
        DISABLED,
        FRONTIER_REQUIRED,
        PROTECTED,
        ALREADY_ACTIVE,
        TOO_MANY_SESSIONS
    }

    /** 웨이브 1마리 스폰 계획. */
    private record PlannedMob(EntityType type, boolean elite, boolean boss, SpecialRole role, SpecialElement element) {
    }

    /** 진행 중인 Wave 세션 1개. */
    public static final class WaveSession {
        private final UUID waveId;
        private final World world;
        private final Location center;
        private final UUID starterId;
        private final LinkedHashSet<UUID> participants = new LinkedHashSet<>();
        private final int totalWaves;
        private final int timeLimitSeconds;
        private final long startedAtMillis;

        private final LinkedHashSet<UUID> aliveMobs = new LinkedHashSet<>();
        private final LinkedHashSet<UUID> bossUuids = new LinkedHashSet<>();
        private final Deque<PlannedMob> spawnQueue = new ArrayDeque<>();
        private final Map<UUID, BossBar> bars = new HashMap<>();
        private final List<int[]> forcedChunks = new ArrayList<>();
        private int currentWave;
        private int clearedWaves;
        private int wavePlanned;
        private int waveSpawned;
        private int waveKilled;
        private boolean bossWave;
        private boolean finished;
        private long allOutSince;
        /** 0.14.4: 파티 인원수로 계산한 웨이브 전용 난이도 배율(시작 시 1회 고정). */
        private double hpMultiplier = 1.0;
        private double atkMultiplier = 1.0;
        /** 0.14.4: 리쉬(나팔 위치 48m 이탈 회복) 상태 — 몹 UUID → 회복 시작 시각(ms). */
        private final Map<UUID, Long> leashSinceMillis = new HashMap<>();
        private double leashHealed;

        private WaveSession(UUID waveId, World world, Location center, UUID starterId,
                            int totalWaves, int timeLimitSeconds, long startedAtMillis) {
            this.waveId = waveId;
            this.world = world;
            this.center = center.clone();
            this.starterId = starterId;
            this.totalWaves = totalWaves;
            this.timeLimitSeconds = timeLimitSeconds;
            this.startedAtMillis = startedAtMillis;
        }

        public UUID waveId() {
            return waveId;
        }

        public World world() {
            return world;
        }

        public Location center() {
            return center.clone();
        }

        public UUID starterId() {
            return starterId;
        }

        /** 참가자 UUID 집합 (수정 불가 복사본). */
        public Set<UUID> participants() {
            return Collections.unmodifiableSet(new LinkedHashSet<>(participants));
        }

        public int totalWaves() {
            return totalWaves;
        }

        public int timeLimitSeconds() {
            return timeLimitSeconds;
        }

        public long startedAtMillis() {
            return startedAtMillis;
        }

        /** 1부터 시작하는 현재 웨이브 번호 (시작 전 0). */
        public int currentWave() {
            return currentWave;
        }

        public int clearedWaves() {
            return clearedWaves;
        }

        public int aliveCount() {
            return aliveMobs.size();
        }

        public int queuedCount() {
            return spawnQueue.size();
        }

        /** 이번 웨이브에서 아직 처치해야 할 몹 수 (생존 + 스폰 대기 큐). */
        public int remainingCount() {
            return aliveMobs.size() + spawnQueue.size();
        }

        public int wavePlanned() {
            return wavePlanned;
        }

        public int spawnedThisWave() {
            return waveSpawned;
        }

        public int killedThisWave() {
            return waveKilled;
        }

        public boolean isBossWave() {
            return bossWave;
        }

        public boolean isFinished() {
            return finished;
        }

        public Set<UUID> aliveMobUuids() {
            return Collections.unmodifiableSet(new LinkedHashSet<>(aliveMobs));
        }

        public Set<UUID> bossUuids() {
            return Collections.unmodifiableSet(new LinkedHashSet<>(bossUuids));
        }

        /** 0.14.4: 이 세션에 적용된 파티 체력 배율. */
        public double hpMultiplier() {
            return hpMultiplier;
        }

        /** 0.14.4: 이 세션에 적용된 파티 공격력 배율. */
        public double atkMultiplier() {
            return atkMultiplier;
        }

        /** 0.14.4 진단용: 이 세션에서 리쉬로 회복된 누적 체력. */
        public double leashHealed() {
            return leashHealed;
        }
    }

    private final RoyRPGPlugin plugin;
    private final Map<UUID, WaveSession> sessions = new LinkedHashMap<>();
    private final Map<UUID, UUID> participantIndex = new HashMap<>();
    /** 온라인 플레이어 조회 — 자동 검증에서는 가짜 플레이어로 바꿔 끼웁니다. */
    private volatile Function<UUID, Player> playerLookup = Bukkit::getPlayer;
    private volatile Function<String, Player> playerNameLookup = Bukkit::getPlayerExact;
    /** 스폰 몹 대상 지정 — 기본 Mob#setTarget, 자동 검증에서는 호출 기록용으로 교체합니다. */
    private volatile BiConsumer<Mob, LivingEntity> targetSetter = Mob::setTarget;
    private BukkitTask tickTask;

    public WaveService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // 플레이어 조회 (기본 Bukkit, 자동 검증용 교체 가능)
    // ------------------------------------------------------------------

    public void setPlayerLookup(Function<UUID, Player> lookup) {
        this.playerLookup = lookup == null ? Bukkit::getPlayer : lookup;
    }

    public void setPlayerNameLookup(Function<String, Player> lookup) {
        this.playerNameLookup = lookup == null ? Bukkit::getPlayerExact : lookup;
    }

    /** 자동 검증용: 스폰 몹 setTarget 호출을 가로채 기록합니다. null이면 기본(Mob#setTarget)으로 되돌립니다. */
    public void setTargetSetter(BiConsumer<Mob, LivingEntity> setter) {
        this.targetSetter = setter == null ? Mob::setTarget : setter;
    }

    public Player lookupPlayer(UUID playerId) {
        if (playerId == null) {
            return null;
        }
        try {
            Function<UUID, Player> lookup = this.playerLookup;
            return lookup == null ? null : lookup.apply(playerId);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public Player lookupPlayerByName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            Function<String, Player> lookup = this.playerNameLookup;
            return lookup == null ? null : lookup.apply(name.trim());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 태스크 / 생명주기
    // ------------------------------------------------------------------

    public void start() {
        cleanupOrphans();
        restartTask();
    }

    public void restartTask() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        long interval = plugin.rpgConfig().waveTickIntervalTicks();
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    public boolean isTaskRunning() {
        return tickTask != null && !tickTask.isCancelled();
    }

    /** 서버 종료(onDisable): 태스크 중지 + 진행 중인 모든 세션을 CANCELLED로 정리(잔여 몹 제거·보스바 정리·End 이벤트). */
    public void shutdown() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (WaveSession session : new ArrayList<>(sessions.values())) {
            finish(session, RoyWaveEndEvent.Result.CANCELLED);
        }
        sessions.clear();
        participantIndex.clear();
    }

    /** 리로드: 태스크 간격만 다시 적용합니다. */
    public void reload() {
        restartTask();
    }

    /** 이전 세션(서버 비정상 종료 등)의 잔여 Wave 몹(PDC roymc:wave_mob)을 제거합니다. */
    public int cleanupOrphans() {
        int removed = 0;
        for (World world : Bukkit.getWorlds()) {
            try {
                for (Entity entity : new ArrayList<>(world.getEntities())) {
                    if (entity instanceof LivingEntity && isWaveMob(entity)) {
                        entity.remove();
                        removed++;
                    }
                }
            } catch (RuntimeException ignored) {
                // 월드 엔티티 조회 실패는 무시
            }
        }
        if (removed > 0) {
            plugin.getLogger().info("이전 세션의 잔여 Wave 몹 " + removed + "마리를 정리했습니다.");
        }
        return removed;
    }

    // ------------------------------------------------------------------
    // 조회
    // ------------------------------------------------------------------

    public int activeSessionCount() {
        return sessions.size();
    }

    public boolean hasActiveWave() {
        return !sessions.isEmpty();
    }

    public List<WaveSession> activeSessions() {
        return List.copyOf(sessions.values());
    }

    public WaveSession sessionByWaveId(UUID waveId) {
        return waveId == null ? null : sessions.get(waveId);
    }

    public WaveSession sessionOfPlayer(UUID playerId) {
        if (playerId == null) {
            return null;
        }
        UUID waveId = participantIndex.get(playerId);
        return waveId == null ? null : sessions.get(waveId);
    }

    /** 이 플레이어가 진행 중인 Wave의 참가자인지 — XP 보스바 억제 등에 사용합니다. */
    public boolean isParticipant(UUID playerId) {
        return playerId != null && participantIndex.containsKey(playerId);
    }

    public static boolean isWaveMob(Entity entity) {
        return readWaveTag(entity) != null;
    }

    private static String readWaveTag(Entity entity) {
        if (entity == null) {
            return null;
        }
        try {
            return entity.getPersistentDataContainer().get(WaveItemFactory.PDC_WAVE_MOB, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public static String outcomeMessageKey(StartOutcome outcome) {
        if (outcome == null) {
            return "wave-disabled";
        }
        return switch (outcome) {
            case STARTED -> "wave-started";
            case DISABLED -> "wave-disabled";
            case FRONTIER_REQUIRED -> "wave-frontier-only";
            case PROTECTED -> "wave-protected";
            case ALREADY_ACTIVE -> "wave-already-active";
            case TOO_MANY_SESSIONS -> "wave-cap-reached";
        };
    }

    // ------------------------------------------------------------------
    // 시작
    // ------------------------------------------------------------------

    /** 뿔피리·관리자 명령 공용 시작 진입점. 실패 시 아무 상태도 바꾸지 않습니다(아이템 소모는 호출부에서 STARTED일 때만). */
    public StartOutcome start(Player starter) {
        if (!plugin.rpgConfig().waveEnabled()) {
            return StartOutcome.DISABLED;
        }
        if (starter == null || !starter.isOnline()) {
            return StartOutcome.FRONTIER_REQUIRED;
        }
        World world = starter.getWorld();
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || world == null || !core.isFrontierWorld(world)) {
            return StartOutcome.FRONTIER_REQUIRED;
        }
        Location center = starter.getLocation().clone();
        if (ProtectionGuard.isProtected(plugin, center)) {
            return StartOutcome.PROTECTED;
        }
        UUID starterId = starter.getUniqueId();
        if (isParticipant(starterId) || sharesPartyWithParticipant(starterId)) {
            return StartOutcome.ALREADY_ACTIVE;
        }
        if (sessions.size() >= plugin.rpgConfig().waveMaxActiveSessions()) {
            return StartOutcome.TOO_MANY_SESSIONS;
        }

        WaveSession session = new WaveSession(UUID.randomUUID(), world, center, starterId,
                plugin.rpgConfig().waveTotalWaves(), plugin.rpgConfig().waveTimeLimitSeconds(), System.currentTimeMillis());
        session.participants.add(starterId);
        // 파티 연동: 같은 월드 + 반경(participant-radius) 안의 파티원 자동 참여
        double joinRadius = plugin.rpgConfig().waveParticipantRadius();
        double joinSq = joinRadius * joinRadius;
        if (plugin.partyService() != null) {
            for (UUID memberId : plugin.partyService().membersOf(starterId)) {
                if (memberId == null || memberId.equals(starterId) || session.participants.contains(memberId)) {
                    continue;
                }
                Player member = lookupPlayer(memberId);
                if (member == null || !member.isOnline() || member.isDead()) {
                    continue;
                }
                if (member.getWorld() != world) {
                    continue;
                }
                try {
                    if (member.getLocation().distanceSquared(center) > joinSq) {
                        continue;
                    }
                } catch (IllegalArgumentException ex) {
                    continue;
                }
                session.participants.add(memberId);
            }
        }
        sessions.put(session.waveId, session);
        for (UUID id : session.participants) {
            participantIndex.put(id, session.waveId);
        }
        // 0.14.4: 웨이브 전용 파티 난이도 배율 — 파티 인원수(참가자 수)로 계산해 시작 시 1회 고정
        session.hpMultiplier = plugin.rpgConfig().wavePartyHpMultiplier(session.participants.size());
        session.atkMultiplier = plugin.rpgConfig().wavePartyAtkMultiplier(session.participants.size());
        forceLoadChunks(session);

        // 보스바 준비 + 기존 XP 보스바 숨김(웨이브 진행 중 억제)
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player == null || !player.isOnline()) {
                continue;
            }
            if (plugin.xpBossBar() != null) {
                plugin.xpBossBar().hide(player);
            }
            BossBar bar = BossBar.bossBar(Component.empty(), 1.0f,
                    XpBossBarService.parseColor(plugin.rpgConfig().waveBossbarColor()),
                    XpBossBarService.parseOverlay(plugin.rpgConfig().waveBossbarOverlay()));
            session.bars.put(id, bar);
            player.showBossBar(bar);
        }

        Bukkit.getPluginManager().callEvent(new RoyWaveStartEvent(session.waveId, world, session.center,
                starterId, session.participants, session.totalWaves, session.timeLimitSeconds));
        Map<String, String> startedPlaceholders = Map.of(
                "waves", String.valueOf(session.totalWaves),
                "time", String.valueOf(session.timeLimitSeconds),
                "participants", String.valueOf(session.participants.size()),
                "hp_mult", formatMultiplier(session.hpMultiplier),
                "atk_mult", formatMultiplier(session.atkMultiplier));
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player == null || !player.isOnline()) {
                continue;
            }
            if (id.equals(starterId)) {
                Msg.send(player, plugin, "wave-started", startedPlaceholders);
            } else {
                Msg.send(player, plugin, "wave-joined", Map.of(
                        "player", starter.getName() == null ? "?" : starter.getName(),
                        "waves", String.valueOf(session.totalWaves),
                        "hp_mult", formatMultiplier(session.hpMultiplier),
                        "atk_mult", formatMultiplier(session.atkMultiplier)));
            }
            player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6F, 1.4F);
        }
        plugin.getLogger().info("Frontier Wave 시작: waveId=" + session.waveId + " starter=" + starter.getName()
                + " participants=" + session.participants.size() + " world=" + world.getName()
                + " center=" + fmtLoc(center) + " totalWaves=" + session.totalWaves
                + " timeLimit=" + session.timeLimitSeconds + "s"
                + " hpMult=" + formatMultiplier(session.hpMultiplier) + " atkMult=" + formatMultiplier(session.atkMultiplier));
        beginWave(session, 1);
        return StartOutcome.STARTED;
    }

    private boolean sharesPartyWithParticipant(UUID playerId) {
        if (plugin.partyService() == null) {
            return false;
        }
        for (WaveSession session : sessions.values()) {
            for (UUID memberId : session.participants) {
                if (plugin.partyService().sameParty(playerId, memberId)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 웨이브 구성
    // ------------------------------------------------------------------

    private void beginWave(WaveSession session, int index) {
        session.currentWave = index;
        session.bossWave = index >= session.totalWaves;
        session.wavePlanned = 0;
        session.waveSpawned = 0;
        session.waveKilled = 0;
        session.spawnQueue.clear();
        List<PlannedMob> roster = buildRoster(session, index);
        session.spawnQueue.addAll(roster);
        session.wavePlanned = roster.size();

        Bukkit.getPluginManager().callEvent(new RoyWaveStepEvent(session.waveId, session.world, session.center,
                session.participants, index, session.totalWaves, 0, session.wavePlanned, session.bossWave));
        Map<String, String> placeholders = Map.of(
                "wave", String.valueOf(index),
                "waves", String.valueOf(session.totalWaves),
                "remaining", String.valueOf(session.wavePlanned));
        broadcast(session, session.bossWave ? "wave-boss-wave" : "wave-step", placeholders);
        updateBossbars(session);
    }

    private List<PlannedMob> buildRoster(WaveSession session, int index) {
        RpgConfig cfg = plugin.rpgConfig();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        List<EntityType> pool = new ArrayList<>();
        for (String name : cfg.waveNormalMobTypes()) {
            EntityType type = parseMonsterType(name, null);
            if (type != null && !pool.contains(type)) {
                pool.add(type);
            }
        }
        if (pool.isEmpty()) {
            pool.addAll(List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.CREEPER));
        }
        List<PlannedMob> roster = new ArrayList<>();
        if (index >= session.totalWaves) {
            // 마지막(보스) 웨이브: BOSS + 정예 + 일반
            EntityType bossType = parseMonsterType(cfg.waveBossType(), EntityType.ZOMBIE);
            SpecialRole bossRole = SpecialRole.fromId(cfg.waveBossRole());
            if (bossRole == null) {
                bossRole = SpecialRole.CHARGER;
            }
            SpecialElement bossElement = parseElement(cfg.waveBossElement());
            int bossCount = cfg.waveFinalBossCount();
            for (int i = 0; i < bossCount; i++) {
                roster.add(new PlannedMob(bossType, false, true, bossRole,
                        bossElement == null ? SpecialElement.random(rng) : bossElement));
            }
            for (int i = 0; i < cfg.waveFinalEliteCount(); i++) {
                roster.add(randomElite(pool, rng));
            }
            for (int i = 0; i < cfg.waveFinalNormalCount(); i++) {
                roster.add(new PlannedMob(randomOf(pool, rng), false, false, null, null));
            }
            Collections.shuffle(roster, rng);
        } else {
            // 1 ~ (총웨이브-1): 일반 + 정예
            int count = cfg.waveNormalBaseCount() + Math.max(0, index - 1) * cfg.waveNormalCountPerWave();
            int eliteCount = Math.max(0, Math.min(count, (int) Math.round(count * cfg.waveNormalEliteChance())));
            for (int i = 0; i < eliteCount; i++) {
                roster.add(randomElite(pool, rng));
            }
            for (int i = 0; i < count - eliteCount; i++) {
                roster.add(new PlannedMob(randomOf(pool, rng), false, false, null, null));
            }
            Collections.shuffle(roster, rng);
        }
        return roster;
    }

    private static PlannedMob randomElite(List<EntityType> pool, ThreadLocalRandom rng) {
        EntityType type = randomOf(pool, rng);
        SpecialRole role;
        if (SpecialMobFactory.isRangedType(type)) {
            role = SpecialRole.random(rng);
        } else {
            role = MELEE_ELITE_ROLES[rng.nextInt(MELEE_ELITE_ROLES.length)];
        }
        return new PlannedMob(type, true, false, role, SpecialElement.random(rng));
    }

    private static EntityType randomOf(List<EntityType> pool, ThreadLocalRandom rng) {
        return pool.get(rng.nextInt(pool.size()));
    }

    private static EntityType parseMonsterType(String raw, EntityType fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            EntityType type = EntityType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            Class<? extends Entity> cls = type.getEntityClass();
            if (cls != null && Monster.class.isAssignableFrom(cls)) {
                return type;
            }
        } catch (IllegalArgumentException ignored) {
            // 알 수 없는 타입
        }
        return fallback;
    }

    private static SpecialElement parseElement(String raw) {
        if (raw == null || raw.isBlank() || raw.trim().equalsIgnoreCase("RANDOM")) {
            return null;
        }
        return SpecialElement.fromId(raw);
    }

    // ------------------------------------------------------------------
    // 틱 처리
    // ------------------------------------------------------------------

    /** 스케줄러 주기 호출 + 자동 검증에서 직접 호출하는 공용 틱. */
    public void tick() {
        if (sessions.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (WaveSession session : new ArrayList<>(sessions.values())) {
            if (session.finished) {
                continue;
            }
            try {
                tickSession(session, now);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "Wave 틱 처리 중 오류 — 세션을 정리합니다. waveId=" + session.waveId, ex);
                finish(session, RoyWaveEndEvent.Result.CANCELLED);
            }
        }
    }

    /** 자동 검증용: 스케줄러를 기다리지 않고 틱을 즉시 1회 실행합니다. */
    public void tickNow() {
        tick();
    }

    private void tickSession(WaveSession session, long now) {
        // 1) 사망·제거된 몹 감지
        Iterator<UUID> it = session.aliveMobs.iterator();
        while (it.hasNext()) {
            UUID mobId = it.next();
            Entity entity = Bukkit.getEntity(mobId);
            if (entity == null || !entity.isValid() || (entity instanceof LivingEntity living && living.isDead())) {
                it.remove();
                session.waveKilled++;
            }
        }

        // 1-2) 0.14.4: 웨이브 리쉬 — 나팔 위치에서 48블록 이상 이탈한 몹은 초당 최대 체력 5%씩 서서히 회복(지형 변경·텔레포트 없음)
        tickLeash(session, now);

        // 2) 스폰 큐 처리 — 동시 생존 상한(max-alive-mobs)까지 batch-size마리씩
        int batch = plugin.rpgConfig().waveSpawnBatch();
        int maxAlive = plugin.rpgConfig().waveMaxAliveMobs();
        int spawnedNow = 0;
        while (spawnedNow < batch && !session.spawnQueue.isEmpty() && session.aliveMobs.size() < maxAlive) {
            PlannedMob spec = session.spawnQueue.poll();
            if (spec == null) {
                continue;
            }
            LivingEntity mob = spawnMob(session, spec);
            if (mob == null) {
                continue; // 스폰 실패한 개체는 큐에서 버립니다
            }
            session.aliveMobs.add(mob.getUniqueId());
            session.waveSpawned++;
            spawnedNow++;
            if (spec.boss()) {
                session.bossUuids.add(mob.getUniqueId());
                fireBossEvent(session, mob);
            }
        }

        // 3) 웨이브 클리어 판정
        if (session.spawnQueue.isEmpty() && session.aliveMobs.isEmpty()) {
            int clearedIndex = session.currentWave;
            session.clearedWaves = Math.max(session.clearedWaves, clearedIndex);
            Bukkit.getPluginManager().callEvent(new RoyWaveStepEvent(session.waveId, session.world, session.center,
                    session.participants, clearedIndex, session.totalWaves, session.waveSpawned, 0, session.bossWave));
            if (clearedIndex >= session.totalWaves) {
                finish(session, RoyWaveEndEvent.Result.CLEARED);
                return;
            }
            beginWave(session, clearedIndex + 1);
            return;
        }

        // 4) 제한 시간 초과
        if (now - session.startedAtMillis >= session.timeLimitSeconds * 1000L) {
            finish(session, RoyWaveEndEvent.Result.FAILED_TIMEOUT);
            return;
        }

        // 5) 전멸(사망) / 전원 이탈(반경 초과 유예)
        int online = 0;
        int alive = 0;
        int inside = 0;
        double leaveRadius = plugin.rpgConfig().waveLeaveRadius();
        double leaveSq = leaveRadius * leaveRadius;
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player == null || !player.isOnline()) {
                continue;
            }
            online++;
            if (player.isDead()) {
                continue;
            }
            alive++;
            boolean in = player.getWorld() == session.world;
            if (in) {
                try {
                    in = player.getLocation().distanceSquared(session.center) <= leaveSq;
                } catch (IllegalArgumentException ex) {
                    in = false;
                }
            }
            if (in) {
                inside++;
            }
        }
        long graceMillis = plugin.rpgConfig().waveLeaveGraceSeconds() * 1000L;
        if (online > 0 && alive == 0) {
            finish(session, RoyWaveEndEvent.Result.FAILED_DEAD);
            return;
        }
        if (online == 0 || inside == 0) {
            if (session.allOutSince == 0L) {
                session.allOutSince = now;
            }
            // leave-grace-seconds: 0이면 즉시, 기본 20초는 전원 이탈 상태가 이 시간 이상 지속되면 실패
            if (now - session.allOutSince >= graceMillis) {
                finish(session, RoyWaveEndEvent.Result.FAILED_LEFT);
                return;
            }
        } else {
            session.allOutSince = 0L;
        }

        // 6) 보스바 갱신
        updateBossbars(session);
    }

    // ------------------------------------------------------------------
    // 스폰
    // ------------------------------------------------------------------

    private LivingEntity spawnMob(WaveSession session, PlannedMob spec) {
        Location loc = findSpawnLocation(session);
        if (loc == null) {
            loc = findFallbackLocation(session);
        }
        if (loc == null) {
            return null;
        }
        LivingEntity mob = null;
        SpecialMobFactory factory = plugin.specialMobFactory();
        if (factory != null && (spec.boss() || spec.elite())) {
            if (spec.boss()) {
                mob = factory.createBoss(loc, spec.type(), spec.role(), spec.element());
            } else {
                mob = factory.createElite(loc, spec.type(), spec.role(), spec.element());
            }
        }
        if (mob == null) {
            // special.enabled=false 등으로 SpecialMobFactory가 거부하면 일반 몹으로 대체 스폰
            mob = spawnPlainMob(loc, spec.type());
        }
        if (mob == null) {
            return null;
        }
        // 0.14.4: 낮 햇빛 화상 면역(바닐라 shouldBurnInDay=false + WaveListener 의 EntityCombustEvent 취소 이중 방어)
        disableDaylightBurn(mob);
        // 0.14.4: 웨이브 전용 파티 난이도 배율(체력·공격력) 적용 — 생성 직후 1회
        applyPartyScaling(session, mob);
        try {
            mob.getPersistentDataContainer().set(WaveItemFactory.PDC_WAVE_MOB, PersistentDataType.STRING,
                    session.waveId.toString());
        } catch (RuntimeException ignored) {
            // PDC 기록 실패는 무시
        }
        try {
            mob.setPersistent(true);
        } catch (RuntimeException ignored) {
            // 무시
        }
        if (spec.boss()) {
            try {
                if (mob.customName() == null) {
                    mob.customName(Msg.parse("<dark_red><bold>[보스]</bold></dark_red> <white>"
                            + (factory == null ? spec.type().name() : factory.mobName(spec.type())) + "</white>", Map.of()));
                }
                mob.setCustomNameVisible(true);
            } catch (RuntimeException ignored) {
                // 이름표 실패 무시
            }
        }
        Player target = nearestParticipant(session, mob.getLocation());
        if (target != null && mob instanceof Mob mobEntity) {
            try {
                targetSetter.accept(mobEntity, target);
            } catch (RuntimeException ignored) {
                // 일부 몹은 setTarget 불가 — 무시
            }
        }
        return mob;
    }

    private LivingEntity spawnPlainMob(Location loc, EntityType type) {
        if (loc == null || loc.getWorld() == null || type == null) {
            return null;
        }
        Class<? extends Entity> cls = type.getEntityClass();
        if (cls == null || !Monster.class.isAssignableFrom(cls) || !LivingEntity.class.isAssignableFrom(cls)) {
            return null;
        }
        try {
            return loc.getWorld().spawn(loc, cls.asSubclass(LivingEntity.class),
                    CreatureSpawnEvent.SpawnReason.CUSTOM, false, null);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Wave 몹 소환 실패: " + type + " @ " + loc + " — " + ex.getMessage());
            return null;
        }
    }

    /**
     * 0.14.4: 웨이브 몹 낮 햇빛 화상 면역 — 좀비 계열(좀비·허스크·드라운드 등)·스켈레톤 계열(스켈레톤·스트레이·보그드)·팬텀은
     * 바닐라 {@code shouldBurnInDay=false} 로, 나머지는 {@code WaveListener} 의 EntityCombustEvent 취소로 이중 차단합니다.
     */
    private static void disableDaylightBurn(LivingEntity mob) {
        try {
            if (mob instanceof Zombie zombie) {
                zombie.setShouldBurnInDay(false);
            } else if (mob instanceof AbstractSkeleton skeleton) {
                skeleton.setShouldBurnInDay(false);
            } else if (mob instanceof Phantom phantom) {
                phantom.setShouldBurnInDay(false);
            }
        } catch (RuntimeException ignored) {
            // 일부 구현체 미지원 — EntityCombustEvent 취소가 받아줍니다
        }
    }

    /**
     * 0.14.4: 웨이브 전용 파티 난이도 배율 — 세션 시작 시 파티 인원수로 고정한 체력/공격력 배율을
     * 생성된 몹의 MAX_HEALTH · ATTACK_DAMAGE 기본값에 곱합니다(탑 applyScaling 과 동일 패턴 · 체력은 최대치로 채움).
     */
    private void applyPartyScaling(WaveSession session, LivingEntity mob) {
        if (mob == null || session == null) {
            return;
        }
        double hpMult = session.hpMultiplier;
        double atkMult = session.atkMultiplier;
        try {
            AttributeInstance maxHp = mob.getAttribute(Attribute.MAX_HEALTH);
            if (maxHp != null) {
                double base = maxHp.getBaseValue();
                maxHp.setBaseValue(base * hpMult);
                try {
                    mob.setHealth(maxHp.getValue());
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
            AttributeInstance atk = mob.getAttribute(Attribute.ATTACK_DAMAGE);
            if (atk != null) {
                atk.setBaseValue(atk.getBaseValue() * atkMult);
            }
        } catch (RuntimeException ignored) {
            // 속성 미지원 몹 — 무시
        }
    }

    /**
     * 0.14.4: 웨이브 리쉬 — 웨이브 시작(나팔 분) 좌표({@code session.center})에서
     * {@code wave.leash.max-distance}(기본 48블록 · 3D) 이상 이탈한 웨이브 몹이
     * 초당 최대 체력의 {@code wave.leash.heal-percent-per-second}(기본 5%) 씩 서서히 회복합니다.
     * 지형 변경·텔레포트는 없음. 범위 안으로 돌아오면 즉시 중지.
     */
    private void tickLeash(WaveSession session, long now) {
        if (!plugin.rpgConfig().waveLeashEnabled()) {
            session.leashSinceMillis.clear();
            return;
        }
        double maxDist = plugin.rpgConfig().waveLeashMaxDistance();
        double maxDistSq = maxDist * maxDist;
        double pct = plugin.rpgConfig().waveLeashHealPercentPerSecond();
        for (UUID mobId : new ArrayList<>(session.aliveMobs)) {
            Entity entity = Bukkit.getEntity(mobId);
            if (!(entity instanceof LivingEntity living) || !living.isValid() || living.isDead()) {
                session.leashSinceMillis.remove(mobId);
                continue;
            }
            boolean beyond = false;
            try {
                if (living.getWorld() == session.world) {
                    beyond = living.getLocation().distanceSquared(session.center) > maxDistSq;
                }
            } catch (RuntimeException ex) {
                beyond = false;
            }
            double maxHp;
            AttributeInstance maxAttr = living.getAttribute(Attribute.MAX_HEALTH);
            if (maxAttr != null && maxAttr.getValue() > 0.0) {
                maxHp = maxAttr.getValue();
            } else {
                maxHp = Math.max(1.0, living.getHealth());
            }
            double hp = living.getHealth();
            if (!beyond || pct <= 0.0 || hp >= maxHp - 1.0e-6) {
                session.leashSinceMillis.remove(mobId);
                continue;
            }
            Long since = session.leashSinceMillis.get(mobId);
            if (since == null) {
                session.leashSinceMillis.put(mobId, now);
                continue;
            }
            double dtSec = (now - since) / 1000.0;
            if (dtSec <= 0.0) {
                continue;
            }
            double heal = maxHp * (pct / 100.0) * dtSec;
            if (heal > 0.0) {
                double next = Math.min(maxHp, hp + heal);
                try {
                    living.setHealth(next);
                    session.leashHealed += (next - hp);
                    session.leashSinceMillis.put(mobId, now);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        session.leashSinceMillis.keySet().removeIf(id -> !session.aliveMobs.contains(id));
    }

    /** 0.14.4: 배율 표시용 문자열 — 정수값도 소수 첫째 자리까지 보여줍니다(1.0 · 1.5 · 2.0 · 2.5). */
    public static String formatMultiplier(double multiplier) {
        java.math.BigDecimal bd = java.math.BigDecimal.valueOf(multiplier).setScale(2, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros();
        if (bd.scale() < 1) {
            bd = bd.setScale(1, java.math.RoundingMode.UNNECESSARY);
        }
        return bd.toPlainString();
    }

    private void fireBossEvent(WaveSession session, LivingEntity boss) {
        String display;
        try {
            Component customName = boss.customName();
            display = customName == null ? "보스 " + boss.getType().name() : PLAIN.serialize(customName);
        } catch (RuntimeException ex) {
            display = "보스";
        }
        double maxHp;
        AttributeInstance attr = boss.getAttribute(Attribute.MAX_HEALTH);
        if (attr != null) {
            maxHp = attr.getValue();
        } else {
            maxHp = boss.getHealth();
        }
        Bukkit.getPluginManager().callEvent(new RoyWaveBossEvent(session.waveId, session.world, session.center,
                session.participants, boss, display, maxHp));
        broadcast(session, "wave-boss-spawn", Map.of("boss", display == null ? "보스" : display));
    }

    /** 시작 위치 주변 12~24블록(설정) 안전 지면을 찾습니다. 실패 시 null. */
    private Location findSpawnLocation(WaveSession session) {
        RpgConfig cfg = plugin.rpgConfig();
        double minR = cfg.waveSpawnMinRadius();
        double maxR = cfg.waveSpawnMaxRadius();
        int attempts = cfg.waveSpawnAttempts();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < attempts; i++) {
            double angle = rng.nextDouble() * Math.PI * 2.0;
            double dist = minR + rng.nextDouble() * Math.max(0.0, maxR - minR);
            int x = session.center.getBlockX() + (int) Math.round(Math.cos(angle) * dist);
            int z = session.center.getBlockZ() + (int) Math.round(Math.sin(angle) * dist);
            Location found = safeGround(session.world, x, z, session.center.getBlockY(), 10);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** 실패 시 폴백: 시작자 근처(없으면 시작 위치) 안전 좌표. */
    private Location findFallbackLocation(WaveSession session) {
        Location center = session.center;
        Location around = safeGround(session.world, center.getBlockX(), center.getBlockZ(), center.getBlockY(), 4);
        if (around != null) {
            return around;
        }
        Player starter = lookupPlayer(session.starterId);
        if (starter != null && starter.isOnline() && starter.getWorld() == session.world) {
            Location sl = starter.getLocation();
            Location at = safeGround(session.world, sl.getBlockX(), sl.getBlockZ(), sl.getBlockY(), 3);
            if (at != null) {
                return at;
            }
            return sl.clone();
        }
        return center.clone();
    }

    private Location safeGround(World world, int x, int z, int refY, int range) {
        int minY = Math.max(world.getMinHeight() + 1, refY - range);
        int maxY = Math.min(world.getMaxHeight() - 3, refY + range);
        for (int y = maxY; y >= minY; y--) {
            Block ground = world.getBlockAt(x, y, z);
            if (!isSafeGround(ground.getType())) {
                continue;
            }
            Block feet = world.getBlockAt(x, y + 1, z);
            Block head = world.getBlockAt(x, y + 2, z);
            if (!isPassable(feet.getType()) || !isPassable(head.getType())) {
                continue;
            }
            Location loc = new Location(world, x + 0.5, y + 1.0, z + 0.5);
            try {
                if (!world.getWorldBorder().isInside(loc)) {
                    continue;
                }
            } catch (RuntimeException ignored) {
                // 월드보더 확인 실패는 무시
            }
            if (ProtectionGuard.isProtected(plugin, loc)) {
                continue; // 마을 보호 구역 회피
            }
            return loc;
        }
        return null;
    }

    private static boolean isSafeGround(Material material) {
        if (material == null || !material.isSolid() || UNSAFE_GROUND.contains(material)) {
            return false;
        }
        return material != Material.WATER && material != Material.LAVA;
    }

    private static boolean isPassable(Material material) {
        if (material == null) {
            return false;
        }
        return material.isAir() || (!material.isSolid() && material != Material.WATER && material != Material.LAVA
                && material != Material.FIRE && material != Material.SOUL_FIRE && material != Material.POWDER_SNOW);
    }

    private Player nearestParticipant(WaveSession session, Location loc) {
        Player best = null;
        double bestSq = Double.MAX_VALUE;
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player == null || !player.isOnline() || player.isDead() || player.getWorld() != session.world) {
                continue;
            }
            double distSq;
            try {
                distSq = player.getLocation().distanceSquared(loc);
            } catch (IllegalArgumentException ex) {
                continue;
            }
            if (distSq < bestSq) {
                bestSq = distSq;
                best = player;
            }
        }
        if (best == null) {
            Player starter = lookupPlayer(session.starterId);
            if (starter != null && starter.isOnline()) {
                best = starter;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------
    // 몹 사망 · 퇴장 훅
    // ------------------------------------------------------------------

    /** Wave 몹 사망(EntityDeathEvent) — 생존 목록에서 제거하고 처치 수를 올립니다. */
    public void onWaveMobDeath(LivingEntity entity) {
        String waveTag = readWaveTag(entity);
        if (waveTag == null) {
            return;
        }
        UUID waveId;
        try {
            waveId = UUID.fromString(waveTag);
        } catch (IllegalArgumentException ex) {
            return;
        }
        WaveSession session = sessions.get(waveId);
        if (session == null || session.finished) {
            return;
        }
        if (session.aliveMobs.remove(entity.getUniqueId())) {
            session.waveKilled++;
        }
    }

    /** 참가자 퇴장 — 보스바만 숨기고 참가자 목록은 유지합니다(틱에서 오프라인=이탈로 유예 판정). */
    public void onPlayerQuit(Player player) {
        if (player == null) {
            return;
        }
        WaveSession session = sessionOfPlayer(player.getUniqueId());
        if (session == null) {
            return;
        }
        BossBar bar = session.bars.remove(player.getUniqueId());
        if (bar != null) {
            try {
                player.hideBossBar(bar);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    // ------------------------------------------------------------------
    // 보스바
    // ------------------------------------------------------------------

    private void updateBossbars(WaveSession session) {
        if (session.bars.isEmpty()) {
            return;
        }
        String format = plugin.rpgConfig().waveBossbarFormat();
        long remainSec = Math.max(0L, session.timeLimitSeconds
                - (System.currentTimeMillis() - session.startedAtMillis) / 1000L);
        String time = String.format(Locale.ROOT, "%02d:%02d", remainSec / 60L, remainSec % 60L);
        Component name = Msg.parse(format, Map.of(
                "wave", String.valueOf(Math.max(1, session.currentWave)),
                "waves", String.valueOf(session.totalWaves),
                "remaining", String.valueOf(session.remainingCount()),
                "cleared", String.valueOf(session.clearedWaves),
                "time", time));
        float progress = session.timeLimitSeconds <= 0 ? 1.0f
                : (float) Math.max(0.0, Math.min(1.0, remainSec / (double) session.timeLimitSeconds));
        for (Map.Entry<UUID, BossBar> entry : session.bars.entrySet()) {
            Player player = lookupPlayer(entry.getKey());
            if (player == null || !player.isOnline()) {
                continue;
            }
            entry.getValue().name(name);
            entry.getValue().progress(progress);
        }
    }

    // ------------------------------------------------------------------
    // 종료 · 정리 · 보상
    // ------------------------------------------------------------------

    /** 관리자 중지(/royrpg wave stop) — 진행 중인 모든 세션을 CANCELLED로 정리합니다. */
    public int stopAll() {
        int count = 0;
        for (WaveSession session : new ArrayList<>(sessions.values())) {
            finish(session, RoyWaveEndEvent.Result.CANCELLED);
            count++;
        }
        return count;
    }

    private void finish(WaveSession session, RoyWaveEndEvent.Result result) {
        if (session.finished) {
            return;
        }
        session.finished = true;

        // 1) 잔여 Wave 몹 100% 제거
        removeWaveMobs(session);
        // 2) 보스바 정리
        for (Map.Entry<UUID, BossBar> entry : session.bars.entrySet()) {
            Player player = lookupPlayer(entry.getKey());
            if (player != null && player.isOnline()) {
                try {
                    player.hideBossBar(entry.getValue());
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        session.bars.clear();
        // 3) 강제 로드 해제
        releaseChunks(session);
        // 4) 인덱스 정리
        sessions.remove(session.waveId);
        for (UUID id : session.participants) {
            participantIndex.remove(id, session.waveId);
        }
        // 5) RoyWaveEndEvent (정리 완료 후 정확히 1회)
        try {
            Bukkit.getPluginManager().callEvent(new RoyWaveEndEvent(session.waveId, session.world, session.center,
                    session.participants, result, session.clearedWaves, session.totalWaves));
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "RoyWaveEndEvent 처리 중 오류", ex);
        }
        // 6) 결과 알림 · 보상
        Map<String, String> placeholders = Map.of(
                "waves", String.valueOf(session.totalWaves),
                "cleared", String.valueOf(session.clearedWaves));
        switch (result) {
            case CLEARED -> grantClearRewards(session);
            case FAILED_DEAD -> broadcast(session, "wave-failed-dead", placeholders);
            case FAILED_TIMEOUT -> broadcast(session, "wave-failed-timeout", placeholders);
            case FAILED_LEFT -> broadcast(session, "wave-failed-left", placeholders);
            case CANCELLED -> broadcast(session, "wave-cancelled", placeholders);
        }
        plugin.getLogger().info("Frontier Wave 종료: waveId=" + session.waveId + " result=" + result
                + " cleared=" + session.clearedWaves + "/" + session.totalWaves);
    }

    private void removeWaveMobs(WaveSession session) {
        int removed = 0;
        for (UUID mobId : new ArrayList<>(session.aliveMobs)) {
            Entity entity = Bukkit.getEntity(mobId);
            if (entity != null && entity.isValid()) {
                entity.remove();
                removed++;
            }
        }
        session.aliveMobs.clear();
        session.spawnQueue.clear();
        // 추적에서 빠진 몹이 있어도 PDC 태그(roymc:wave_mob = waveId)로 반경 내를 한 번 더 훑어 제거합니다.
        String waveTag = session.waveId.toString();
        double scan = plugin.rpgConfig().waveLeaveRadius() + 32.0;
        try {
            Collection<Entity> nearby = session.world.getNearbyEntities(session.center, scan, scan, scan);
            for (Entity entity : new ArrayList<>(nearby)) {
                if (entity instanceof LivingEntity && waveTag.equals(readWaveTag(entity))) {
                    entity.remove();
                    removed++;
                }
            }
        } catch (RuntimeException ignored) {
            // 반경 스캔 실패는 무시
        }
        if (removed > 0) {
            plugin.getLogger().info("Wave 잔여 몹 " + removed + "마리를 제거했습니다. waveId=" + session.waveId);
        }
    }

    private void grantClearRewards(WaveSession session) {
        RpgConfig cfg = plugin.rpgConfig();
        int coinMin = cfg.waveRewardCoinMin();
        int coinMax = cfg.waveRewardCoinMax();
        int coinCap = cfg.waveRewardDailyCoinCap();
        double xpBonus = cfg.waveRewardWeaponXpBonus();
        String day = JobService.today();
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player == null || !player.isOnline()) {
                continue;
            }
            // 무기 숙련도 XP 보너스 — 손에 든 무기 계열, WeaponProficiencyService.addXp 내부에서 Frontier 전용 규칙 준수
            boolean xpGiven = false;
            if (xpBonus > 0.0) {
                WeaponCategory category = null;
                try {
                    category = WeaponCategory.of(player.getInventory().getItemInMainHand().getType());
                } catch (RuntimeException ignored) {
                    category = null;
                }
                if (category != null) {
                    plugin.weaponProficiency().addXp(player, category, xpBonus);
                    xpGiven = true;
                }
            }
            // 출석 코인 — royrpg_wave_coins 별도 일일 캡
            int coins = 0;
            if (coinCap > 0) {
                int used = plugin.database().getWaveCoins(id, day);
                int remaining = Math.max(0, coinCap - used);
                int roll = coinMin + (coinMax > coinMin ? ThreadLocalRandom.current().nextInt(coinMax - coinMin + 1) : 0);
                int grant = Math.min(roll, remaining);
                if (grant > 0 && core != null && core.getAttendanceService() != null
                        && core.getAttendanceService().addCoins(id, player.getName(), grant, "royrpg:wave")) {
                    plugin.database().setWaveCoins(id, day, used + grant);
                    coins = grant;
                }
            }
            // 웨이브 퀘스트(WAVE_CLEAR) 진행
            QuestService questService = plugin.questService();
            if (questService != null) {
                questService.onWaveCleared(player, session.clearedWaves);
            }
            Msg.send(player, plugin, "wave-cleared", Map.of(
                    "waves", String.valueOf(session.totalWaves),
                    "coins", String.valueOf(coins),
                    "xp", xpGiven ? String.valueOf(Math.round(xpBonus)) : "0"));
            if (coins == 0 && coinCap > 0) {
                Msg.send(player, plugin, "wave-coin-capped", Map.of("cap", String.valueOf(coinCap)));
            }
            try {
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9F, 1.1F);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    private void broadcast(WaveSession session, String key, Map<String, String> placeholders) {
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player != null && player.isOnline()) {
                Msg.send(player, plugin, key, placeholders);
            }
        }
    }

    // ------------------------------------------------------------------
    // 청크 강제 로드 · 좌표 문자열
    // ------------------------------------------------------------------

    private void forceLoadChunks(WaveSession session) {
        if (!plugin.rpgConfig().waveForceLoadChunks()) {
            return;
        }
        int radius = plugin.rpgConfig().waveForceLoadChunkRadius();
        int centerChunkX = session.center.getBlockX() >> 4;
        int centerChunkZ = session.center.getBlockZ() >> 4;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int cx = centerChunkX + dx;
                int cz = centerChunkZ + dz;
                try {
                    session.world.setChunkForceLoaded(cx, cz, true);
                    session.forcedChunks.add(new int[]{cx, cz});
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
    }

    private void releaseChunks(WaveSession session) {
        for (int[] chunk : session.forcedChunks) {
            try {
                session.world.setChunkForceLoaded(chunk[0], chunk[1], false);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        session.forcedChunks.clear();
    }

    private static String fmtLoc(Location loc) {
        if (loc == null) {
            return "?";
        }
        return String.format(Locale.ROOT, "%s %.1f, %.1f, %.1f",
                loc.getWorld() == null ? "?" : loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ());
    }
}
