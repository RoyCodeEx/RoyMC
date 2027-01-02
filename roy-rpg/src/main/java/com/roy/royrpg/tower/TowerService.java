package com.roy.royrpg.tower;

import com.roy.roycore.RoyCorePlugin;
import com.roy.royrpg.compat.CozyHook;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.api.event.RoyTowerEndEvent;
import com.roy.royrpg.api.event.RoyTowerFloorEvent;
import com.roy.royrpg.api.event.RoyTowerReviveEvent;
import com.roy.royrpg.api.event.RoyTowerStartEvent;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.db.RoyRpgDatabase;
import com.roy.royrpg.ego.EgoItemFactory;
import com.roy.royrpg.ego.EgoService;
import com.roy.royrpg.enchants.SpecialEnchant;
import com.roy.royrpg.job.JobService;
import com.roy.royrpg.mob.RoyMobHook;
import com.roy.royrpg.party.PartyService;
import com.roy.royrpg.util.ConfigFileEditor;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.wave.WaveItemFactory;
import com.roy.royrpg.weapon.WeaponCategory;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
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
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.9.0 무한의 탑 (C-2 v1.0) 서비스.
 *
 * <ul>
 *   <li><b>층 사이클</b>: 5층 1세트 반복 — 1·2층 NORMAL · 3층 MID_BOSS · 4층 REST(모닥불 쉼터 · 체크포인트 자동 저장) ·
 *       5층 BOSS. 전투 테마 4종(stone → nether → ice → end)이 세트마다 한 바퀴 돕니다.</li>
 *   <li><b>입장</b>: 로비 탑 독서대 GUI 또는 {@link #start(Player, boolean, boolean)} —
 *       솔로 = 본인 입장권 1장 / 파티 = 파티원 전원 각 1장 + 일일 도전 횟수 각 1회 차감.
 *       동시 {@code tower.max-parties}(기본 1) 세션 예약제 · 일일 {@code tower.daily-entries}(기본 2)회.</li>
 *   <li><b>사망</b>: 탑 내부 사망 시 KeepInventory·KeepLevel. 파티원이 1명이라도 살아 있으면 SPECTATOR 관전,
 *       쉼터 독서대에서 부활 티켓 1장으로 부활(SURVIVAL)합니다. 전원 전멸(WIPE) · 나가기/연결 끊김(LEAVE) ·
 *       관리자 중지(ABORT) · 서버 종료(SHUTDOWN) 시 모두 SURVIVAL 복구 + 로비 귀환 + 정리합니다.</li>
 *   <li><b>보상</b>: 전투 층 클리어마다 출석 코인 1~2(일일 캡 15 · {@code royrpg_tower_coins}) + 무기 숙련도 XP 25~40
 *       (탑 내부는 Haven이어도 XP 허용 예외) · BOSS 층 부활 티켓 랜덤 드롭 · 층 최초 돌파 보너스(설정화).</li>
 *   <li><b>RoyVisual 연동</b>: {@code com.roy.royrpg.api.event}의 Tower 커스텀 이벤트 4종을 계약(011)대로 발행.</li>
 * </ul>
 */
public final class TowerService {
    public static final String SCOPE_SOLO = "SOLO";
    public static final String SCOPE_PARTY = "PARTY";

    public static final String TYPE_NORMAL = "NORMAL";
    public static final String TYPE_MID_BOSS = "MID_BOSS";
    public static final String TYPE_REST = "REST";
    public static final String TYPE_BOSS = "BOSS";

    public static final String RESULT_WIPE = "WIPE";
    public static final String RESULT_LEAVE = "LEAVE";
    public static final String RESULT_ABORT = "ABORT";
    public static final String RESULT_SHUTDOWN = "SHUTDOWN";

    public static final String THEME_REST = "rest";

    /** 층 사이클 1세트 크기 (5층마다 쉼터·보스). */
    public static final int FLOORS_PER_SET = 5;

    /** 0.14.0: 10층 최초 1회 클리어 마일스톤 키 (DB royrpg_tower_milestones.milestone) — 에고 무기 선택 교환권. */
    public static final String MILESTONE_FLOOR10_TICKET = "floor_10_ego_ticket";

    /** 입장 결과. */
    public enum StartOutcome {
        STARTED,
        DISABLED,
        BUSY,
        NO_PARTY,
        NO_CHECKPOINT,
        BLOCKED,
        ROOMS_NOT_CONFIGURED,
        NO_BOARD
    }

    /** 탑 몹 등급. */
    public enum MobTier {
        NORMAL, MID_BOSS, BOSS
    }

    /** 몹 1마리 스폰 계획. */
    private record MobSpec(EntityType type, MobTier tier) {
    }

    /** 입장 점검에서 발견한 사유 1건 (닉네임 + 사유 메시지 키). */
    public record Blocker(UUID playerId, String playerName, String reasonKey, Map<String, String> placeholders, boolean offline) {
    }

    /** 진행 중인 무한의 탑 세션 1개. */
    public static final class TowerSession {
        private final UUID sessionId;
        private final boolean party;
        private final String partyId;
        private final String modeLabel;
        private final UUID initiatorId;
        private final LinkedHashSet<UUID> participants = new LinkedHashSet<>();
        private final Map<UUID, Location> returnLocations = new HashMap<>();
        private final LinkedHashSet<UUID> dead = new LinkedHashSet<>();
        /** 0.9.2: 사망 화면에서 아직 [리스폰]을 누르지 않아 PlayerRespawnEvent를 기다리는 참가자. */
        private final LinkedHashSet<UUID> awaitingRespawn = new LinkedHashSet<>();
        private final LinkedHashSet<UUID> aliveMobs = new LinkedHashSet<>();
        private final Map<UUID, MobTier> mobTiers = new HashMap<>();
        private final List<int[]> forcedChunks = new ArrayList<>();
        private final int startFloor;
        private final long startedAtMillis;
        private final int bestBeforeRun;
        private int currentFloor;
        private int reachedFloor;
        private int clearedFloor;
        private String floorType = "";
        private String theme = "";
        private int floorEnemyTotal;
        private TowerRoomBuilder.RoomBounds bounds;
        private Location roomOrigin;
        private boolean floorClearedHandled;
        private boolean finished;
        /** 0.14.0: 이번 BOSS 층에 RoyMob 으로 소환한 보스 ID (ignis | gigantos | ragnar | nivea · 바닐라 폴백이면 null). */
        private String currentBossId;

        private TowerSession(UUID sessionId, boolean party, String partyId, String modeLabel, UUID initiatorId,
                             int startFloor, int bestBeforeRun) {
            this.sessionId = sessionId;
            this.party = party;
            this.partyId = partyId;
            this.modeLabel = modeLabel;
            this.initiatorId = initiatorId;
            this.startFloor = startFloor;
            this.bestBeforeRun = bestBeforeRun;
            this.currentFloor = startFloor;
            this.reachedFloor = 0;
            this.clearedFloor = 0;
            this.startedAtMillis = System.currentTimeMillis();
        }

        public UUID sessionId() {
            return sessionId;
        }

        public boolean isParty() {
            return party;
        }

        public String partyId() {
            return partyId;
        }

        public String modeLabel() {
            return modeLabel;
        }

        public UUID initiatorId() {
            return initiatorId;
        }

        public List<UUID> participantIds() {
            return List.copyOf(participants);
        }

        public Set<UUID> deadUuids() {
            return Collections.unmodifiableSet(new LinkedHashSet<>(dead));
        }

        public Set<UUID> aliveMobUuids() {
            return Collections.unmodifiableSet(new LinkedHashSet<>(aliveMobs));
        }

        public int startFloor() {
            return startFloor;
        }

        public int currentFloor() {
            return currentFloor;
        }

        /** 이번 런에서 도달한 최고 층 (시작 층 포함). */
        public int reachedFloor() {
            return reachedFloor;
        }

        public int clearedFloor() {
            return clearedFloor;
        }

        public String floorType() {
            return floorType;
        }

        public String theme() {
            return theme;
        }

        public int floorEnemyTotal() {
            return floorEnemyTotal;
        }

        public int aliveMobCount() {
            return aliveMobs.size();
        }

        public int remainingCount() {
            return aliveMobs.size();
        }

        public boolean isFinished() {
            return finished;
        }

        public boolean isDead(UUID playerId) {
            return dead.contains(playerId);
        }

        /** 0.9.2: 사망 화면에서 리스폰을 기다리는 중인지(관전 전환 전). */
        public boolean isAwaitingRespawn(UUID playerId) {
            return awaitingRespawn.contains(playerId);
        }

        public TowerRoomBuilder.RoomBounds bounds() {
            return bounds;
        }

        public Location roomOrigin() {
            return roomOrigin == null ? null : roomOrigin.clone();
        }

        public long startedAtMillis() {
            return startedAtMillis;
        }

        public int bestBeforeRun() {
            return bestBeforeRun;
        }

        public MobTier mobTier(UUID mobId) {
            return mobTiers.get(mobId);
        }

        /** 0.14.0: 이번 BOSS 층의 RoyMob 보스 ID (없으면 null). */
        public String currentBossId() {
            return currentBossId;
        }
    }

    private final RoyRPGPlugin plugin;
    private final Map<UUID, TowerSession> sessions = new LinkedHashMap<>();
    private final Map<UUID, UUID> participantIndex = new HashMap<>();
    /** 사망 화면 이후 로비로 복귀해야 할 플레이어(UUID → 로비 좌표). */
    private final Map<UUID, Location> pendingReturns = new HashMap<>();
    /** 온라인 플레이어 조회 — 자동 검증에서는 가짜 플레이어로 바꿔 끼웁니다. */
    private volatile Function<UUID, Player> playerLookup = Bukkit::getPlayer;
    private volatile Function<String, Player> playerNameLookup = Bukkit::getPlayerExact;
    /** 몹 대상 지정 — 기본 Mob#setTarget, 자동 검증에서는 호출 기록용으로 교체합니다. */
    private volatile BiConsumer<Mob, LivingEntity> targetSetter = Mob::setTarget;
    private BukkitTask tickTask;

    public TowerService(RoyRPGPlugin plugin) {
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

    private String nameOf(UUID playerId) {
        Player online = lookupPlayer(playerId);
        if (online != null && online.getName() != null) {
            return online.getName();
        }
        if (plugin.partyService() != null) {
            try {
                return plugin.partyService().nameOf(playerId);
            } catch (RuntimeException ignored) {
                // 아래 폴백
            }
        }
        return playerId == null ? "?" : playerId.toString().substring(0, 8);
    }

    // ------------------------------------------------------------------
    // 생명주기 / 태스크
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
        long interval = plugin.rpgConfig().towerTickIntervalTicks();
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    public boolean isTaskRunning() {
        return tickTask != null && !tickTask.isCancelled();
    }

    public void reload() {
        restartTask();
    }

    /** 서버 종료(onDisable): 진행 중인 모든 세션을 SHUTDOWN으로 정리합니다(SURVIVAL 복구 + 로비 귀환 + 잔여 몹 제거). */
    public void shutdown() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (TowerSession session : new ArrayList<>(sessions.values())) {
            finish(session, RESULT_SHUTDOWN);
        }
        sessions.clear();
        participantIndex.clear();
    }

    /** 이전 세션(서버 비정상 종료 등)의 잔여 탑 몹(PDC roymc:tower_mob)을 제거합니다. */
    public int cleanupOrphans() {
        int removed = 0;
        for (World world : Bukkit.getWorlds()) {
            try {
                for (Entity entity : new ArrayList<>(world.getEntities())) {
                    if (entity instanceof LivingEntity && TowerItemFactory.isTowerMob(entity)) {
                        entity.remove();
                        removed++;
                    }
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        if (removed > 0) {
            plugin.getLogger().info("이전 세션의 잔여 탑 몹 " + removed + "마리를 정리했습니다.");
        }
        return removed;
    }

    // ------------------------------------------------------------------
    // 조회
    // ------------------------------------------------------------------

    public int activeSessionCount() {
        return sessions.size();
    }

    public boolean hasActiveSession() {
        return !sessions.isEmpty();
    }

    public TowerSession activeSession() {
        for (TowerSession session : sessions.values()) {
            if (!session.finished) {
                return session;
            }
        }
        return null;
    }

    public List<TowerSession> activeSessions() {
        return List.copyOf(sessions.values());
    }

    public TowerSession sessionOfPlayer(UUID playerId) {
        if (playerId == null) {
            return null;
        }
        UUID sessionId = participantIndex.get(playerId);
        TowerSession session = sessionId == null ? null : sessions.get(sessionId);
        return session == null || session.finished ? null : session;
    }

    public boolean isParticipant(UUID playerId) {
        return sessionOfPlayer(playerId) != null;
    }

    /**
     * 0.9.0: 탑 내부에서 무기 숙련도 XP 허용 예외 판정 — 탑 세션 참가자이고 탑 월드 방 안에 있을 때 true.
     * ({@link com.roy.royrpg.weapon.WeaponProficiencyService#addXp}가 Haven이어도 XP를 주도록 허용)
     */
    public boolean isInActiveTower(Player player) {
        if (player == null) {
            return false;
        }
        TowerSession session = sessionOfPlayer(player.getUniqueId());
        if (session == null || session.finished || session.bounds == null) {
            return false;
        }
        World world = towerWorld();
        if (world == null || player.getWorld() == null || !world.equals(player.getWorld())) {
            return false;
        }
        try {
            return session.bounds.containsLoose(player.getLocation());
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public static String floorTypeOf(int floor) {
        int r = ((floor - 1) % FLOORS_PER_SET) + 1;
        return switch (r) {
            case 3 -> TYPE_MID_BOSS;
            case 4 -> TYPE_REST;
            case 5 -> TYPE_BOSS;
            default -> TYPE_NORMAL;
        };
    }

    /** 전투 층 테마 로테이션 — 쉼터를 제외한 순서(1:stone · 2:nether · 3:ice · 5:end · 6:stone …). */
    public static String themeOf(int floor) {
        int combatIndex = Math.max(0, (floor - 1) - (floor / FLOORS_PER_SET));
        return TowerRoomBuilder.COMBAT_THEMES.get(combatIndex % TowerRoomBuilder.COMBAT_THEMES.size());
    }

    // ------------------------------------------------------------------
    // 방 좌표 / 자동 생성
    // ------------------------------------------------------------------

    public World towerWorld() {
        String name = plugin.rpgConfig().towerWorldName();
        World world = Bukkit.getWorld(name);
        return world == null ? null : world;
    }

    /** tower.rooms.<theme>.origin → Location (월드/좌표 미설정이면 null). */
    public Location roomOrigin(String theme) {
        if (theme == null || theme.isBlank()) {
            return null;
        }
        int[] xyz = plugin.rpgConfig().towerRoomOrigin(theme);
        if (xyz == null) {
            return null;
        }
        World world = towerWorld();
        if (world == null) {
            return null;
        }
        return new Location(world, xyz[0], xyz[1], xyz[2]);
    }

    /** 5개 테마 방이 모두 설정되어 있고 탑 월드를 불러올 수 있는지. 없으면 그 테마 이름을 돌려줍니다. */
    public String firstMissingRoomTheme() {
        if (towerWorld() == null) {
            return "__world__";
        }
        for (String theme : TowerRoomBuilder.ALL_THEMES) {
            if (roomOrigin(theme) == null) {
                return theme;
            }
        }
        return null;
    }

    /** true면 이 테마 방을 다음 진입 때 자동 생성합니다(생성 후 false로 바뀌어 OP 꾸미기를 보호). */
    private void ensureArena(String theme, Location origin) {
        if (!plugin.rpgConfig().towerAutoGenerate(theme)) {
            return;
        }
        TowerRoomBuilder.build(origin.getWorld(), origin, theme);
        flipAutoGenerate(theme);
        plugin.getLogger().info("무한의 탑 " + theme + " 방을 자동 생성했습니다. (auto-generate → false · OP 꾸미기 보호)");
    }

    private void flipAutoGenerate(String theme) {
        File file = new File(plugin.getDataFolder(), "config.yml");
        ConfigFileEditor.setValue(file, "tower.rooms." + theme + ".auto-generate", false);
        plugin.getConfig().set("tower.rooms." + theme + ".auto-generate", false);
    }

    /**
     * 방을 강제로 다시 생성합니다(관리자 명령 · 자동 생성 공용). 생성 후 auto-generate를 false로 바꿔
     * 다음 입장 때 OP가 꾸민 방을 덮어쓰지 않습니다.
     */
    public boolean generateRoom(String themeRaw, boolean force) {
        if (themeRaw == null) {
            return false;
        }
        String theme = themeRaw.toLowerCase(Locale.ROOT);
        if (!TowerRoomBuilder.isValidTheme(theme)) {
            return false;
        }
        Location origin = roomOrigin(theme);
        if (origin == null) {
            return false;
        }
        if (!force && !plugin.rpgConfig().towerAutoGenerate(theme)) {
            return false;
        }
        TowerRoomBuilder.build(origin.getWorld(), origin, theme);
        flipAutoGenerate(theme);
        return true;
    }

    public int generateAllRooms() {
        int count = 0;
        for (String theme : TowerRoomBuilder.ALL_THEMES) {
            if (generateRoom(theme, true)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 관리자 {@code /royrpg tower setroom <theme>} — 현재 서 있는 좌표를 origin으로 저장하고 방을 생성합니다.
     */
    public boolean configureRoom(String themeRaw, Location location) {
        if (location == null || themeRaw == null) {
            return false;
        }
        String theme = themeRaw.toLowerCase(Locale.ROOT);
        if (!TowerRoomBuilder.isValidTheme(theme)) {
            return false;
        }
        File file = new File(plugin.getDataFolder(), "config.yml");
        String base = "tower.rooms." + theme + ".origin.";
        boolean x = ConfigFileEditor.setValue(file, base + "x", location.getBlockX());
        boolean y = ConfigFileEditor.setValue(file, base + "y", location.getBlockY());
        boolean z = ConfigFileEditor.setValue(file, base + "z", location.getBlockZ());
        if (!(x && y && z)) {
            plugin.getConfig().set("tower.rooms." + theme + ".origin.x", location.getBlockX());
            plugin.getConfig().set("tower.rooms." + theme + ".origin.y", location.getBlockY());
            plugin.getConfig().set("tower.rooms." + theme + ".origin.z", location.getBlockZ());
            plugin.saveConfig();
        }
        plugin.getConfig().set("tower.rooms." + theme + ".auto-generate", true);
        plugin.reloadConfig();
        return generateRoom(theme, true);
    }

    // ------------------------------------------------------------------
    // 체크포인트 · 최고 층수 · 일일 횟수
    // ------------------------------------------------------------------

    /** 솔로 체크포인트 (없으면 0). */
    public int soloCheckpoint(UUID playerId) {
        RoyRpgDatabase.TowerProgressRow row = plugin.database().getTowerProgress(playerId, SCOPE_SOLO, "");
        return row == null ? 0 : row.checkpointFloor();
    }

    /** 파티 체크포인트 (이 파티 id로 저장된 것 · 없으면 0). */
    public int partyCheckpoint(UUID playerId, String partyId) {
        if (partyId == null) {
            return 0;
        }
        RoyRpgDatabase.TowerProgressRow row = plugin.database().getTowerProgress(playerId, SCOPE_PARTY, partyId);
        return row == null ? 0 : row.checkpointFloor();
    }

    /** 플레이어의 모든 범위 최고 층수. */
    public int bestFloor(UUID playerId) {
        return plugin.database().getTowerBest(playerId);
    }

    /** 일일 도전 사용 횟수 (KST 날짜 키). */
    public int dailyUsed(UUID playerId) {
        return plugin.database().getTowerDaily(playerId, JobService.today());
    }

    public int dailyRemaining(UUID playerId) {
        return Math.max(0, plugin.rpgConfig().towerDailyEntries() - dailyUsed(playerId));
    }

    /**
     * 파티 입장 시작 층 — <b>가장 낮은 체크포인트 기준</b>.
     * 구성원마다 (이 파티 체크포인트 ↔ 솔로 체크포인트 중 높은 값)을 보고, 체크포인트가 없는 구성원이 있으면 1층부터.
     */
    public int partyStartFloor(String partyId, List<UUID> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            return 1;
        }
        int lowest = Integer.MAX_VALUE;
        for (UUID id : memberIds) {
            int cp = Math.max(soloCheckpoint(id), partyCheckpoint(id, partyId));
            int effective = cp > 0 ? cp : 1;
            lowest = Math.min(lowest, effective);
        }
        return lowest == Integer.MAX_VALUE ? 1 : Math.max(1, lowest);
    }

    // ------------------------------------------------------------------
    // 입장 점검 (GUI 표시 + 차단 메시지 공용)
    // ------------------------------------------------------------------

    /** 입장 파티원 목록(uuid) — 솔로면 [본인]. */
    public List<UUID> resolveMemberIds(Player initiator, boolean partyMode) {
        if (initiator == null) {
            return List.of();
        }
        if (partyMode && plugin.partyService() != null) {
            PartyService.Party party = plugin.partyService().partyOf(initiator.getUniqueId());
            if (party != null && party.size() >= 2) {
                return plugin.partyService().orderedMembers(party);
            }
        }
        return List.of(initiator.getUniqueId());
    }

    /** 입장 가능 여부·사유를 조사합니다(상태 변경 없음). */
    public List<Blocker> checkEntry(Player initiator, boolean partyMode) {
        List<Blocker> blockers = new ArrayList<>();
        if (initiator == null) {
            return blockers;
        }
        if (partyMode) {
            PartyService.Party party = plugin.partyService() == null ? null
                    : plugin.partyService().partyOf(initiator.getUniqueId());
            if (party == null || party.size() < 2) {
                return blockers; // NO_PARTY로 처리
            }
        }
        int daily = plugin.rpgConfig().towerDailyEntries();
        String day = JobService.today();
        for (UUID id : resolveMemberIds(initiator, partyMode)) {
            String name = nameOf(id);
            Player member = lookupPlayer(id);
            if (member == null || !member.isOnline()) {
                blockers.add(new Blocker(id, name, "tower-reason-offline", Map.of(), true));
                continue;
            }
            if (TowerItemFactory.countTickets(member) < 1) {
                blockers.add(new Blocker(id, name, "tower-reason-no-ticket", Map.of(), false));
            }
            int used = plugin.database().getTowerDaily(id, day);
            if (used >= daily) {
                blockers.add(new Blocker(id, name, "tower-reason-no-daily",
                        Map.of("used", String.valueOf(used), "max", String.valueOf(daily)), false));
            }
        }
        return blockers;
    }

    /** 입장 차단 메시지(헤더 + 닉네임·사유 + 오프라인 안내)를 신청자에게 보냅니다. */
    public void sendBlockers(Player initiator, List<Blocker> blockers) {
        if (initiator == null || blockers == null || blockers.isEmpty()) {
            return;
        }
        Msg.send(initiator, plugin, "tower-entry-blocked-header", Map.of());
        List<String> offlineNames = new ArrayList<>();
        for (Blocker blocker : blockers) {
            String reason = plainMsg(blocker.reasonKey(), blocker.placeholders());
            Msg.send(initiator, plugin, "tower-entry-blocked-member", Map.of(
                    "player", blocker.playerName(),
                    "reason", reason));
            if (blocker.offline()) {
                offlineNames.add(blocker.playerName());
            }
        }
        if (!offlineNames.isEmpty()) {
            Msg.send(initiator, plugin, "tower-entry-offline-note",
                    Map.of("players", String.join(", ", offlineNames)));
        }
    }

    private String plainMsg(String key, Map<String, String> placeholders) {
        String template = plugin.getConfig().getString("messages." + key, key);
        return Msg.plain(Msg.parse(template, placeholders == null ? Map.of() : placeholders));
    }

    // ------------------------------------------------------------------
    // 시작
    // ------------------------------------------------------------------

    /**
     * 탑 입장. 실패 시 아무 상태도 바꾸지 않습니다(티켓·도전 횟수 미차감).
     *
     * @param initiator      신청자(솔로 본인 또는 파티원 중 신청자)
     * @param partyMode      true면 파티 입장
     * @param fromCheckpoint true면 체크포인트 시작(파티는 가장 낮은 체크포인트 기준)
     */
    public StartOutcome start(Player initiator, boolean partyMode, boolean fromCheckpoint) {
        RpgConfig cfg = plugin.rpgConfig();
        if (!cfg.towerEnabled()) {
            return StartOutcome.DISABLED;
        }
        if (initiator == null || !initiator.isOnline()) {
            return StartOutcome.BLOCKED;
        }
        String missing = firstMissingRoomTheme();
        if (missing != null) {
            if ("__world__".equals(missing)) {
                Msg.send(initiator, plugin, "tower-world-missing", Map.of("world", cfg.towerWorldName()));
            } else {
                Msg.send(initiator, plugin, "tower-room-missing", Map.of("theme", missing));
            }
            return StartOutcome.ROOMS_NOT_CONFIGURED;
        }
        if (activeSessionCount() >= cfg.towerMaxParties()) {
            Msg.send(initiator, plugin, "tower-busy", Map.of());
            return StartOutcome.BUSY;
        }
        boolean party = false;
        String partyId = null;
        if (partyMode) {
            PartyService.Party partyObj = plugin.partyService() == null ? null
                    : plugin.partyService().partyOf(initiator.getUniqueId());
            if (partyObj == null || partyObj.size() < 2) {
                Msg.send(initiator, plugin, "tower-party-not-found", Map.of());
                return StartOutcome.NO_PARTY;
            }
            party = true;
            partyId = partyObj.partyId();
        }
        List<UUID> memberIds = resolveMemberIds(initiator, party);
        int startFloor;
        if (fromCheckpoint) {
            if (party) {
                startFloor = partyStartFloor(partyId, memberIds);
            } else {
                startFloor = soloCheckpoint(initiator.getUniqueId());
                if (startFloor <= 0) {
                    Msg.send(initiator, plugin, "tower-reason-no-checkpoint", Map.of());
                    return StartOutcome.NO_CHECKPOINT;
                }
            }
        } else {
            startFloor = 1;
        }
        startFloor = Math.max(1, startFloor);

        List<Blocker> blockers = checkEntry(initiator, party);
        if (!blockers.isEmpty()) {
            sendBlockers(initiator, blockers);
            return StartOutcome.BLOCKED;
        }

        // 통과: 입장권 1장씩 소모 + 일일 도전 횟수 1회씩 차감
        String day = JobService.today();
        for (UUID id : memberIds) {
            Player member = lookupPlayer(id);
            if (member == null || !member.isOnline()) {
                continue;
            }
            TowerItemFactory.consumeOne(member, true);
            plugin.database().setTowerDaily(id, day, plugin.database().getTowerDaily(id, day) + 1);
        }

        int bestBefore = 0;
        for (UUID id : memberIds) {
            bestBefore = Math.max(bestBefore, bestFloor(id));
        }
        String modeLabel = party ? "파티" : "솔로";
        TowerSession session = new TowerSession(UUID.randomUUID(), party, partyId, modeLabel,
                initiator.getUniqueId(), startFloor, bestBefore);
        for (UUID id : memberIds) {
            Player member = lookupPlayer(id);
            if (member == null || !member.isOnline()) {
                continue;
            }
            session.participants.add(id);
            session.returnLocations.put(id, member.getLocation().clone());
        }
        if (session.participants.isEmpty()) {
            return StartOutcome.BLOCKED;
        }
        sessions.put(session.sessionId, session);
        for (UUID id : session.participants) {
            participantIndex.put(id, session.sessionId);
        }

        // RoyTowerStartEvent — 입장 시 정확히 1회
        Bukkit.getPluginManager().callEvent(new RoyTowerStartEvent(
                onlinePlayers(session), session.party, session.startFloor, session.modeLabel));

        // 0.15.4: 탑 입장 시 아늑함 외출 보너스 해제 (RoyCore 1.8.0 CozyApi.clearActiveBoon · 미설치/구버전/remove-in-tower false 시 무시)
        for (UUID id : session.participants) {
            CozyHook.clearActiveBoon(id);
        }

        Map<String, String> started = Map.of(
                "mode", session.modeLabel,
                "floor", String.valueOf(session.startFloor),
                "participants", String.valueOf(session.participants.size()));
        for (UUID id : session.participants) {
            Player member = lookupPlayer(id);
            if (member == null || !member.isOnline()) {
                continue;
            }
            if (id.equals(session.initiatorId)) {
                Msg.send(member, plugin, "tower-entry-started", started);
            } else {
                Msg.send(member, plugin, "tower-entry-joined", Map.of(
                        "player", initiator.getName() == null ? "?" : initiator.getName(),
                        "floor", String.valueOf(session.startFloor)));
            }
        }
        plugin.getLogger().info("무한의 탑 입장: sessionId=" + session.sessionId + " mode=" + session.modeLabel
                + " starter=" + initiator.getName() + " participants=" + session.participants.size()
                + " startFloor=" + session.startFloor);
        beginFloor(session, session.startFloor);
        return StartOutcome.STARTED;
    }

    private List<Player> onlinePlayers(TowerSession session) {
        List<Player> list = new ArrayList<>();
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player != null && player.isOnline()) {
                list.add(player);
            }
        }
        return list;
    }

    // ------------------------------------------------------------------
    // 층 시작
    // ------------------------------------------------------------------

    /** 층 시작 — RoyTowerFloorEvent는 이 메서드에서 층마다 정확히 1회 발행합니다(클리어 시 재발행 금지). */
    private void beginFloor(TowerSession session, int floor) {
        if (session.finished) {
            return;
        }
        String floorType = floorTypeOf(floor);
        String theme = TYPE_REST.equals(floorType) ? THEME_REST : themeOf(floor);
        Location origin = roomOrigin(theme);
        if (origin == null) {
            Msg.send(plugin.getServer().getConsoleSender(), plugin, "tower-room-missing", Map.of("theme", theme));
            finish(session, RESULT_ABORT);
            return;
        }
        World world = origin.getWorld();
        ensureArena(theme, origin);
        TowerRoomBuilder.RoomBounds bounds = TowerRoomBuilder.boundsFor(origin);
        forceLoad(session, world, bounds, origin);

        clearMobs(session);
        session.currentFloor = floor;
        session.reachedFloor = Math.max(session.reachedFloor, floor);
        session.floorType = floorType;
        session.theme = theme;
        session.bounds = bounds;
        session.roomOrigin = origin.clone();
        session.floorClearedHandled = TYPE_REST.equals(floorType);
        session.currentBossId = null;

        // 참가자 배치
        Location spawn = bounds.spawnLocation(world);
        Location center = bounds.centerLocation(world);
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player == null || !player.isOnline()) {
                continue;
            }
            try {
                if (session.dead.contains(id) || player.getGameMode() == GameMode.SPECTATOR) {
                    player.teleport(center);
                } else {
                    player.setGameMode(GameMode.SURVIVAL);
                    player.teleport(spawn);
                    resetPlayerBody(player);
                }
            } catch (RuntimeException ignored) {
                // 텔레포트 실패(월드 언로드 등)는 무시
            }
        }

        if (TYPE_REST.equals(floorType)) {
            session.floorEnemyTotal = 0;
            updateProgress(session, floor, true);
            Map<String, String> placeholders = Map.of("floor", String.valueOf(floor));
            broadcast(session, "tower-rest-reached", placeholders);
            broadcast(session, "tower-checkpoint-saved", placeholders);
            Bukkit.getPluginManager().callEvent(new RoyTowerFloorEvent(
                    onlinePlayers(session), floor, TYPE_REST, THEME_REST, 0, true));
            return;
        }

        // 0.14.0: 5층 단위 BOSS 층 — RoyMob(softdepend) 설치 시 보스 4종 중 랜덤 1종 소환 (동급 스펙 × 층수 공통 배율)
        if (TYPE_BOSS.equals(floorType) && floor % FLOORS_PER_SET == 0
                && plugin.rpgConfig().towerBossEnabled() && RoyMobHook.available()) {
            UUID royMobBoss = spawnRoyMobBoss(session, bounds, world, floor);
            if (royMobBoss != null) {
                session.floorEnemyTotal = 1;
                broadcast(session, "tower-floor-boss", Map.of(
                        "floor", String.valueOf(floor),
                        "type", floorType,
                        "theme", theme,
                        "enemies", "1"));
                Bukkit.getPluginManager().callEvent(new RoyTowerFloorEvent(
                        onlinePlayers(session), floor, floorType, theme, 1, false));
                return;
            }
            // 소환 실패 → 아래 기존 바닐라 보스 폴백으로 계속 진행
        }
        List<MobSpec> specs = planMobs(session, floorType, theme, floor);
        session.floorEnemyTotal = specs.size();
        for (MobSpec spec : specs) {
            LivingEntity mob = spawnTowerMob(session, spec, bounds, world);
            if (mob == null) {
                continue;
            }
            session.aliveMobs.add(mob.getUniqueId());
            session.mobTiers.put(mob.getUniqueId(), spec.tier());
        }
        String msgKey = switch (floorType) {
            case TYPE_BOSS -> "tower-floor-boss";
            case TYPE_MID_BOSS -> "tower-floor-mid-boss";
            default -> "tower-floor-start";
        };
        broadcast(session, msgKey, Map.of(
                "floor", String.valueOf(floor),
                "type", floorType,
                "theme", theme,
                "enemies", String.valueOf(specs.size())));
        Bukkit.getPluginManager().callEvent(new RoyTowerFloorEvent(
                onlinePlayers(session), floor, floorType, theme, specs.size(), false));
    }

    private void broadcast(TowerSession session, String key, Map<String, String> placeholders) {
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player != null && player.isOnline()) {
                Msg.send(player, plugin, key, placeholders);
            }
        }
    }

    private void resetPlayerBody(Player player) {
        try {
            player.setFallDistance(0.0f);
            player.setFireTicks(0);
            double max = 20.0;
            try {
                AttributeInstance attr = player.getAttribute(Attribute.MAX_HEALTH);
                if (attr != null) {
                    max = attr.getValue();
                }
            } catch (RuntimeException ignored) {
                // 폴백 max
            }
            player.setHealth(Math.max(1.0, max));
            player.setFoodLevel(20);
            player.setSaturation(20.0f);
        } catch (RuntimeException ignored) {
            // 가짜 플레이어 등에서 일부 속성이 없을 수 있음
        }
    }

    private void clearEffects(Player player) {
        try {
            for (PotionEffect effect : new ArrayList<>(player.getActivePotionEffects())) {
                player.removePotionEffect(effect.getType());
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    private void forceLoad(TowerSession session, World world, TowerRoomBuilder.RoomBounds bounds, Location origin) {
        try {
            int minCx = bounds.minX() >> 4;
            int maxCx = bounds.maxX() >> 4;
            int minCz = bounds.minZ() >> 4;
            int maxCz = bounds.maxZ() >> 4;
            for (int cx = minCx; cx <= maxCx; cx++) {
                for (int cz = minCz; cz <= maxCz; cz++) {
                    boolean already = false;
                    for (int[] chunk : session.forcedChunks) {
                        if (chunk[0] == cx && chunk[1] == cz) {
                            already = true;
                            break;
                        }
                    }
                    world.getChunkAt(cx, cz).load(true);
                    if (!already) {
                        world.setChunkForceLoaded(cx, cz, true);
                        session.forcedChunks.add(new int[]{cx, cz});
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // 청크 로드 실패는 무시
        }
    }

    private void releaseChunks(TowerSession session) {
        World world = towerWorld();
        if (world == null) {
            session.forcedChunks.clear();
            return;
        }
        for (int[] chunk : session.forcedChunks) {
            try {
                world.setChunkForceLoaded(chunk[0], chunk[1], false);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        session.forcedChunks.clear();
    }

    // ------------------------------------------------------------------
    // 몹 계획 / 스폰
    // ------------------------------------------------------------------

    // ------------------------------------------------------------------
    // 0.14.0 RoyMob 보스 연동 (5층 단위 BOSS 층)
    // ------------------------------------------------------------------

    /** 층수/파티 인원 공통 배율 — 보스 4종 모두 같은 배율을 적용합니다(무기별 계급 없음). */
    public double towerBossMultiplier(TowerSession session, int floor) {
        RpgConfig cfg = plugin.rpgConfig();
        double hpMult = Math.min(cfg.towerMaxHpMultiplier(), 1.0 + Math.max(0, floor - 1) * cfg.towerHpPerFloor());
        int members = session == null ? 1 : Math.max(1, session.participants.size());
        hpMult *= cfg.towerPartyHpMultiplier(members);
        return Math.max(0.1, hpMult);
    }

    /**
     * BOSS 층에 RoyMob 보스 1마리를 소환하고 탑 몹으로 등록합니다.
     * 실패하면 null → 호출부가 기존 바닐라 보스로 폴백합니다.
     */
    private UUID spawnRoyMobBoss(TowerSession session, TowerRoomBuilder.RoomBounds bounds, World world, int floor) {
        String bossId = RoyMobHook.randomBossId();
        if (bossId == null) {
            return null;
        }
        Location spawnLoc = findMobSpawnLocation(bounds, world);
        if (spawnLoc == null) {
            spawnLoc = bounds.spawnLocation(world).clone().add(3.0, 0.0, 3.0);
        }
        double multiplier = towerBossMultiplier(session, floor);
        UUID uuid = RoyMobHook.spawnBoss(bossId, spawnLoc, multiplier, "tower", false);
        if (uuid == null) {
            plugin.getLogger().warning("무한의 탑 " + floor + "층 RoyMob 보스(" + bossId + ") 소환 실패 — 바닐라 보스로 폴백");
            return null;
        }
        Entity entity = Bukkit.getEntity(uuid);
        if (!(entity instanceof LivingEntity living)) {
            return null;
        }
        try {
            // 탑 몹 표식 — 사망 시 TowerListener(EntityDeathEvent) → onTowerMobDeath → 층 클리어·보상
            living.getPersistentDataContainer().set(TowerItemFactory.PDC_TOWER_MOB, PersistentDataType.STRING,
                    session.sessionId.toString());
            living.setPersistent(true);
        } catch (RuntimeException ignored) {
            // PDC 실패해도 세션 목록 추적으로 진행
        }
        session.currentBossId = bossId;
        session.aliveMobs.add(uuid);
        session.mobTiers.put(uuid, MobTier.BOSS);
        plugin.getLogger().info("무한의 탑 " + floor + "층 RoyMob 보스 소환: " + bossId + " 배율=" + multiplier
                + " sessionId=" + session.sessionId);
        return uuid;
    }

    private List<MobSpec> planMobs(TowerSession session, String floorType, String theme, int floor) {
        RpgConfig cfg = plugin.rpgConfig();
        int cap = cfg.towerMaxAliveMobs();
        int setIndex = Math.max(0, (floor - 1) / FLOORS_PER_SET);
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        List<EntityType> pool = new ArrayList<>();
        for (String name : cfg.towerThemeMobTypes(theme)) {
            EntityType type = parseMonsterType(name, null);
            if (type != null && !pool.contains(type)) {
                pool.add(type);
            }
        }
        if (pool.isEmpty()) {
            pool.addAll(List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.CREEPER));
        }
        List<MobSpec> specs = new ArrayList<>();
        switch (floorType) {
            case TYPE_MID_BOSS -> {
                EntityType bossType = parseMonsterType(cfg.towerThemeMidBossType(theme), pool.get(0));
                specs.add(new MobSpec(bossType, MobTier.MID_BOSS));
                int adds = Math.min(cap - specs.size(), cfg.towerMidBossAddsBase() + setIndex * cfg.towerMidBossAddsPerSet());
                for (int i = 0; i < adds; i++) {
                    specs.add(new MobSpec(pool.get(rng.nextInt(pool.size())), MobTier.NORMAL));
                }
            }
            case TYPE_BOSS -> {
                EntityType bossType = parseMonsterType(cfg.towerThemeBossType(theme), pool.get(0));
                specs.add(new MobSpec(bossType, MobTier.BOSS));
                int adds = Math.min(cap - specs.size(), cfg.towerBossAddsBase() + setIndex * cfg.towerBossAddsPerSet());
                for (int i = 0; i < adds; i++) {
                    specs.add(new MobSpec(pool.get(rng.nextInt(pool.size())), MobTier.NORMAL));
                }
            }
            default -> {
                int count = Math.min(cap, Math.max(1,
                        cfg.towerNormalBaseCount() + Math.max(0, floor - 1) * cfg.towerNormalCountPerFloor()));
                for (int i = 0; i < count; i++) {
                    specs.add(new MobSpec(pool.get(rng.nextInt(pool.size())), MobTier.NORMAL));
                }
            }
        }
        return specs;
    }

    private static EntityType parseMonsterType(String raw, EntityType fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            EntityType type = EntityType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            Class<? extends Entity> cls = type.getEntityClass();
            if (cls != null && Monster.class.isAssignableFrom(cls) && LivingEntity.class.isAssignableFrom(cls)) {
                return type;
            }
        } catch (IllegalArgumentException ignored) {
            // 알 수 없는 타입
        }
        return fallback;
    }

    private LivingEntity spawnTowerMob(TowerSession session, MobSpec spec, TowerRoomBuilder.RoomBounds bounds, World world) {
        Location loc = findMobSpawnLocation(bounds, world);
        if (loc == null) {
            return null;
        }
        Class<? extends Entity> cls = spec.type().getEntityClass();
        if (cls == null || !Monster.class.isAssignableFrom(cls) || !LivingEntity.class.isAssignableFrom(cls)) {
            return null;
        }
        LivingEntity mob;
        try {
            mob = world.spawn(loc, cls.asSubclass(LivingEntity.class), CreatureSpawnEvent.SpawnReason.CUSTOM, false, null);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("탑 몹 소환 실패: " + spec.type() + " @ " + loc + " — " + ex.getMessage());
            return null;
        }
        if (mob == null) {
            return null;
        }
        try {
            mob.getPersistentDataContainer().set(TowerItemFactory.PDC_TOWER_MOB, PersistentDataType.STRING,
                    session.sessionId.toString());
            mob.setPersistent(true);
        } catch (RuntimeException ignored) {
            // PDC 실패 무시
        }
        applyScaling(session, mob, spec.tier());
        if (spec.tier() != MobTier.NORMAL) {
            try {
                String label = spec.tier() == MobTier.BOSS
                        ? "<dark_red><bold>[탑 보스]</bold></dark_red> <white>{mob}</white>"
                        : "<gold><bold>[중간보스]</bold></gold> <white>{mob}</white>";
                String korean = plugin.rpgConfig().scalingMobName(spec.type());
                mob.customName(Msg.parse(label, Map.of("mob", korean == null ? spec.type().name() : korean)));
                mob.setCustomNameVisible(true);
            } catch (RuntimeException ignored) {
                // 이름표 실패 무시
            }
        }
        Player target = nearestAliveParticipant(session, loc);
        if (target != null && mob instanceof Mob mobEntity) {
            try {
                targetSetter.accept(mobEntity, target);
            } catch (RuntimeException ignored) {
                // 일부 몹은 setTarget 불가 — 무시
            }
        }
        return mob;
    }

    private Location findMobSpawnLocation(TowerRoomBuilder.RoomBounds bounds, World world) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int minX = bounds.minX() + 2;
        int maxX = bounds.maxX() - 2;
        int minZ = bounds.minZ() + 2;
        int maxZ = bounds.maxZ() - 2;
        for (int attempt = 0; attempt < 60; attempt++) {
            int x = minX + rng.nextInt(Math.max(1, maxX - minX + 1));
            int z = minZ + rng.nextInt(Math.max(1, maxZ - minZ + 1));
            double dx = (x + 0.5) - bounds.spawnX();
            double dz = (z + 0.5) - bounds.spawnZ();
            if (dx * dx + dz * dz < 16.0) {
                continue; // 플레이어 스폰 지점 4블록 반경은 피함
            }
            Block below = world.getBlockAt(x, bounds.floorY(), z);
            Block feet = world.getBlockAt(x, bounds.minY(), z);
            if (!below.getType().isSolid() || !feet.isPassable()) {
                continue;
            }
            return new Location(world, x + 0.5, bounds.minY(), z + 0.5);
        }
        return new Location(world, bounds.spawnX() + 3.0, bounds.spawnY(), bounds.spawnZ() + 3.0);
    }

    private void applyScaling(TowerSession session, LivingEntity mob, MobTier tier) {
        RpgConfig cfg = plugin.rpgConfig();
        int floor = session.currentFloor;
        double hpMult = Math.min(cfg.towerMaxHpMultiplier(), 1.0 + Math.max(0, floor - 1) * cfg.towerHpPerFloor());
        double atkMult = Math.min(cfg.towerMaxAtkMultiplier(), 1.0 + Math.max(0, floor - 1) * cfg.towerAtkPerFloor());
        hpMult *= cfg.towerPartyHpMultiplier(session.participants.size());
        double scale = 1.0;
        if (tier == MobTier.MID_BOSS) {
            hpMult *= cfg.towerTierDouble("mid-boss", "hp-multiplier", 2.5);
            atkMult *= cfg.towerTierDouble("mid-boss", "atk-multiplier", 1.4);
            scale = cfg.towerTierDouble("mid-boss", "scale", 1.25);
        } else if (tier == MobTier.BOSS) {
            hpMult *= cfg.towerTierDouble("boss", "hp-multiplier", 4.0);
            atkMult *= cfg.towerTierDouble("boss", "atk-multiplier", 1.6);
            scale = cfg.towerTierDouble("boss", "scale", 1.4);
        }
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
            if (scale > 1.0) {
                AttributeInstance scaleAttr = mob.getAttribute(Attribute.SCALE);
                if (scaleAttr != null) {
                    scaleAttr.setBaseValue(scale);
                }
            }
        } catch (RuntimeException ignored) {
            // 속성 적용 실패 무시
        }
    }

    private Player nearestAliveParticipant(TowerSession session, Location loc) {
        Player best = null;
        double bestSq = Double.MAX_VALUE;
        for (UUID id : session.participants) {
            if (session.dead.contains(id)) {
                continue;
            }
            Player player = lookupPlayer(id);
            if (player == null || !player.isOnline() || player.isDead()) {
                continue;
            }
            try {
                double distSq = player.getWorld() == loc.getWorld()
                        ? player.getLocation().distanceSquared(loc) : Double.MAX_VALUE;
                if (distSq < bestSq) {
                    bestSq = distSq;
                    best = player;
                }
            } catch (IllegalArgumentException ignored) {
                // 다른 월드 등
            }
        }
        return best;
    }

    // ------------------------------------------------------------------
    // 몹 사망 · 층 클리어
    // ------------------------------------------------------------------

    /** 탑 몹 사망(EntityDeathEvent) — 생존 목록에서 제거하고, 마지막 몹이면 층 클리어 처리. */
    public void onTowerMobDeath(LivingEntity entity, Player killer) {
        if (entity == null) {
            return;
        }
        String tag = TowerItemFactory.readTowerMobTag(entity);
        if (tag == null) {
            return;
        }
        UUID sessionId;
        try {
            sessionId = UUID.fromString(tag);
        } catch (IllegalArgumentException ex) {
            return;
        }
        TowerSession session = sessions.get(sessionId);
        if (session == null || session.finished) {
            return;
        }
        MobTier tier = session.mobTiers.remove(entity.getUniqueId());
        if (!session.aliveMobs.remove(entity.getUniqueId())) {
            return;
        }
        if (tier == MobTier.BOSS) {
            rollBossReviveDrop(session, killer);
            // 0.10.0: 5층 단위 보스 처치 → 각성석 파편 (config tower.rewards.ego-fragment.*)
            rollBossFragmentDrop(session, killer, session.currentFloor);
        }
        checkFloorClear(session);
    }

    private void checkFloorClear(TowerSession session) {
        if (session.finished || session.floorClearedHandled) {
            return;
        }
        if (!session.aliveMobs.isEmpty()) {
            return;
        }
        if (TYPE_REST.equals(session.floorType)) {
            return;
        }
        session.floorClearedHandled = true;
        handleFloorCleared(session);
    }

    private void handleFloorCleared(TowerSession session) {
        int floor = session.currentFloor;
        session.clearedFloor = floor;
        session.reachedFloor = Math.max(session.reachedFloor, floor);
        updateProgress(session, floor, false);

        RpgConfig cfg = plugin.rpgConfig();
        int coinMin = cfg.towerRewardFloorCoinMin();
        int coinMax = cfg.towerRewardFloorCoinMax();
        int coinCap = cfg.towerRewardDailyCoinCap();
        int xpMin = cfg.towerRewardFloorXpMin();
        int xpMax = cfg.towerRewardFloorXpMax();
        String day = JobService.today();
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player == null || !player.isOnline()) {
                continue;
            }
            int coins = 0;
            if (coinCap > 0) {
                int used = plugin.database().getTowerCoins(id, day);
                int remaining = Math.max(0, coinCap - used);
                int roll = coinMin + (coinMax > coinMin ? rng.nextInt(coinMax - coinMin + 1) : 0);
                int grant = Math.min(roll, remaining);
                if (grant > 0 && core != null && core.getAttendanceService() != null
                        && core.getAttendanceService().addCoins(id, player.getName(), grant, "royrpg:tower")) {
                    plugin.database().setTowerCoins(id, day, used + grant);
                    coins = grant;
                }
            }
            int xp = 0;
            if (xpMax > 0) {
                int xpRoll = xpMin + (xpMax > xpMin ? rng.nextInt(xpMax - xpMin + 1) : 0);
                WeaponCategory category = null;
                try {
                    category = WeaponCategory.of(player.getInventory().getItemInMainHand().getType());
                } catch (RuntimeException ignored) {
                    category = null;
                }
                if (category != null && xpRoll > 0) {
                    plugin.weaponProficiency().addXp(player, category, xpRoll);
                    xp = xpRoll;
                }
            }
            Msg.send(player, plugin, "tower-floor-cleared", Map.of(
                    "floor", String.valueOf(floor),
                    "coins", String.valueOf(coins),
                    "xp", String.valueOf(xp)));
            if (coins == 0 && coinCap > 0) {
                Msg.send(player, plugin, "tower-coin-capped", Map.of("cap", String.valueOf(coinCap)));
            }
            grantFirstClearBonus(session, player, floor);
            grantRoyMobBossRewards(session, player, floor);
            try {
                player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 0.8F, 1.2F);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        beginFloor(session, floor + 1);
    }

    /**
     * 0.14.0: RoyMob 보스로 클리어한 BOSS 층 보상.
     *  - 모든 5층 단위(floor % 5 == 0): 참여 파티원 전원에게 개인별 각성석 1개 + 해당 보스 전용 강화재료 1개 확정 지급.
     *  - 10층 최초 1회 클리어(플레이어별 영구 · DB royrpg_tower_milestones): 에고 무기 선택 교환권 1장.
     *    이미 받은 플레이어/재도전 시에는 5층과 동일하게 각성석 + 전용 재료만 지급됩니다.
     * 인벤토리가 가득 차도 RoyCore 대기 보관함(grantItemsSafely)으로 넘어가 분실되지 않으며 /royrpg ego claim 으로 수령합니다.
     */
    private void grantRoyMobBossRewards(TowerSession session, Player player, int floor) {
        if (player == null || floor <= 0 || floor % FLOORS_PER_SET != 0) {
            return;
        }
        if (!RoyMobHook.available()) {
            return;
        }
        String bossId = session.currentBossId;
        RpgConfig cfg = plugin.rpgConfig();
        if (bossId == null || !cfg.towerBossEnabled()) {
            return;
        }
        EgoService ego = plugin.egoService();
        if (ego == null) {
            return;
        }
        List<ItemStack> rewards = new ArrayList<>();
        int stones = cfg.towerBossStoneReward();
        if (stones > 0) {
            rewards.addAll(ego.items().createItemStacks(EgoItemFactory.ITEM_STONE, stones));
        }
        int mats = cfg.towerBossMaterialReward();
        ItemStack material = mats > 0 ? RoyMobHook.createMaterial(bossId, mats) : null;
        if (material != null) {
            rewards.add(material);
        }
        if (!rewards.isEmpty()) {
            grantSafely(player, rewards, "royrpg:tower:boss-clear");
            Msg.send(player, plugin, "tower-boss-reward", Map.of(
                    "floor", String.valueOf(floor),
                    "boss", RoyMobHook.bossPlainName(bossId),
                    "stone", String.valueOf(stones),
                    "material", material == null ? "-" : RoyMobHook.materialPlainName(bossId),
                    "material_amount", String.valueOf(material == null ? 0 : mats)));
        }
        if (floor == 10) {
            int ticketAmount = cfg.towerFloor10TicketAmount();
            if (ticketAmount <= 0) {
                return;
            }
            if (plugin.database().claimTowerMilestone(player.getUniqueId(), MILESTONE_FLOOR10_TICKET)) {
                List<ItemStack> tickets = ego.items().createSelectTicketStacks(ticketAmount);
                grantSafely(player, tickets, "royrpg:tower:floor10-ticket");
                Msg.send(player, plugin, "tower-boss-ticket", Map.of(
                        "floor", "10",
                        "item", ego.items().itemPlainName(EgoItemFactory.ITEM_SELECT_TICKET),
                        "amount", String.valueOf(ticketAmount)));
                try {
                    player.playSound(player.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9F, 1.2F);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            } else {
                Msg.send(player, plugin, "tower-boss-ticket-already", Map.of());
            }
        }
    }

    /** 아이템 안전 지급 — RoyCore 대기 보관함(grantItemsSafely) 우선, 없으면 인벤토리 → 남으면 발밑 드랍(분실 방지). */
    private void grantSafely(Player player, List<ItemStack> items, String source) {
        if (player == null || items == null || items.isEmpty()) {
            return;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core != null && core.getAttendanceService() != null) {
            try {
                if (core.getAttendanceService().grantItemsSafely(player, items, source)) {
                    return;
                }
            } catch (RuntimeException ignored) {
                // 아래 폴백
            }
        }
        List<ItemStack> leftovers = new ArrayList<>();
        for (ItemStack item : items) {
            if (item == null || item.getType().isAir() || item.getAmount() <= 0) {
                continue;
            }
            try {
                Map<Integer, ItemStack> left = player.getInventory().addItem(item);
                if (left != null) {
                    leftovers.addAll(left.values());
                }
            } catch (RuntimeException ex) {
                leftovers.add(item);
            }
        }
        for (ItemStack rest : leftovers) {
            try {
                if (player.getWorld() != null) {
                    player.getWorld().dropItemNaturally(player.getLocation(), rest);
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    private void rollBossReviveDrop(TowerSession session, Player killer) {
        double chance = plugin.rpgConfig().towerBossReviveTicketChance();
        if (chance <= 0.0) {
            return;
        }
        if (ThreadLocalRandom.current().nextDouble() >= chance) {
            return;
        }
        Player receiver = null;
        if (killer != null && session.participants.contains(killer.getUniqueId()) && killer.isOnline()) {
            receiver = killer;
        } else {
            for (UUID id : session.participants) {
                Player candidate = lookupPlayer(id);
                if (candidate != null && candidate.isOnline()) {
                    receiver = candidate;
                    break;
                }
            }
        }
        if (receiver == null) {
            return;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || core.getAttendanceService() == null) {
            return;
        }
        core.getAttendanceService().grantItemSafely(receiver, TowerItemFactory.createReviveOne(),
                "royrpg:tower:boss-drop");
        broadcast(session, "tower-revive-ticket-drop", Map.of("player", receiver.getName() == null ? "?" : receiver.getName()));
    }

    /** 0.10.0: 5층 단위 보스 처치 시 각성석 파편 지급 (확률·수량 config). */
    private void rollBossFragmentDrop(TowerSession session, Player killer, int floor) {
        if (floor <= 0 || floor % FLOORS_PER_SET != 0) {
            return;
        }
        double chance = plugin.rpgConfig().towerBossFragmentChance();
        int min = plugin.rpgConfig().towerBossFragmentMin();
        int max = plugin.rpgConfig().towerBossFragmentMax();
        if (chance <= 0.0 || max <= 0) {
            return;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        if (rng.nextDouble() >= chance) {
            return;
        }
        int amount = min + (max > min ? rng.nextInt(max - min + 1) : 0);
        if (amount <= 0) {
            return;
        }
        EgoService ego = plugin.egoService();
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (ego == null || core == null || core.getAttendanceService() == null) {
            return;
        }
        Player receiver = null;
        if (killer != null && session.participants.contains(killer.getUniqueId()) && killer.isOnline()) {
            receiver = killer;
        } else {
            for (UUID id : session.participants) {
                Player candidate = lookupPlayer(id);
                if (candidate != null && candidate.isOnline()) {
                    receiver = candidate;
                    break;
                }
            }
        }
        if (receiver == null) {
            return;
        }
        List<ItemStack> stacks = ego.items().createItemStacks(EgoItemFactory.ITEM_FRAGMENT, amount);
        if (core.getAttendanceService().grantItemsSafely(receiver, stacks, "royrpg:tower:boss-drop")) {
            broadcast(session, "tower-fragment-drop", Map.of(
                    "player", receiver.getName() == null ? "?" : receiver.getName(),
                    "amount", String.valueOf(amount)));
        }
    }

    private void grantFirstClearBonus(TowerSession session, Player player, int floor) {
        ConfigurationSection section = plugin.rpgConfig().towerFirstClearSection();
        if (section == null) {
            return;
        }
        ConfigurationSection floorSection = section.getConfigurationSection(String.valueOf(floor));
        if (floorSection == null) {
            return;
        }
        // 0.10.0: 기존 item·amount(첫 보상) + extra-items(같은 층 추가 보상 목록)를 함께 지급합니다.
        List<String[]> grants = new ArrayList<>();
        String primary = floorSection.getString("item", "none");
        if (primary != null && !primary.isBlank() && !primary.equalsIgnoreCase("none")) {
            grants.add(new String[]{primary.toLowerCase(Locale.ROOT),
                    String.valueOf(Math.max(1, floorSection.getInt("amount", 1)))});
        }
        for (Map<?, ?> extra : floorSection.getMapList("extra-items")) {
            if (extra == null) {
                continue;
            }
            Object itemObj = extra.get("item");
            if (itemObj == null) {
                continue;
            }
            String kind = String.valueOf(itemObj).toLowerCase(Locale.ROOT);
            if (kind.isBlank() || kind.equals("none")) {
                continue;
            }
            int amount = 1;
            Object amtObj = extra.get("amount");
            if (amtObj instanceof Number number) {
                amount = number.intValue();
            } else if (amtObj != null) {
                try {
                    amount = Integer.parseInt(String.valueOf(amtObj).trim());
                } catch (NumberFormatException ignored) {
                    amount = 1;
                }
            }
            grants.add(new String[]{kind, String.valueOf(Math.max(1, amount))});
        }
        if (grants.isEmpty()) {
            return;
        }
        if (!plugin.database().markTowerFirstClear(player.getUniqueId(), floor)) {
            return;
        }
        for (String[] grant : grants) {
            int amount = Integer.parseInt(grant[1]);
            String display = giveFirstClearItem(player, grant[0], amount);
            if (display != null) {
                Msg.send(player, plugin, "tower-first-clear", Map.of(
                        "floor", String.valueOf(floor),
                        "item", display,
                        "amount", String.valueOf(amount)));
            }
        }
    }

    private String giveFirstClearItem(Player player, String kind, int amount) {
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || core.getAttendanceService() == null) {
            return null;
        }
        switch (kind) {
            case "special_book" -> {
                SpecialEnchant enchant = plugin.pickShopEnchant();
                if (enchant == null) {
                    return null;
                }
                ItemStack[] books = plugin.enchantBooks().createBooks(enchant, amount).toArray(new ItemStack[0]);
                if (core.getAttendanceService().grantItemsSafely(player, List.of(books), "royrpg:tower:first-clear")) {
                    return "특수 인챈트 북(" + enchant.displayName() + ")";
                }
                return null;
            }
            case "wave_horn" -> {
                if (core.getAttendanceService().grantItemsSafely(player, WaveItemFactory.createStacks(amount),
                        "royrpg:tower:first-clear")) {
                    return "도전장의 뿔피리";
                }
                return null;
            }
            case "revive_ticket" -> {
                if (core.getAttendanceService().grantItemsSafely(player, TowerItemFactory.createReviveStacks(amount),
                        "royrpg:tower:first-clear")) {
                    return "무한의 탑 부활 티켓";
                }
                return null;
            }
            // 0.10.0: 에고 재료·파편·각성석·에고 검 최초 돌파 보상
            case "ego_material" -> {
                return giveEgoFirstClear(player, EgoItemFactory.ITEM_MATERIAL, amount);
            }
            case "ego_fragment" -> {
                return giveEgoFirstClear(player, EgoItemFactory.ITEM_FRAGMENT, amount);
            }
            case "ego_awakening_stone", "ego_stone" -> {
                return giveEgoFirstClear(player, EgoItemFactory.ITEM_STONE, amount);
            }
            case "ego_sword" -> {
                EgoService ego = plugin.egoService();
                if (ego == null || core.getAttendanceService() == null) {
                    return null;
                }
                List<ItemStack> swords = new ArrayList<>();
                for (int i = 0; i < Math.max(1, amount); i++) {
                    swords.add(ego.items().createSword(RpgConfig.EGO_FLAME_SWORD, 0, ""));
                }
                if (core.getAttendanceService().grantItemsSafely(player, swords, "royrpg:tower:first-clear")) {
                    return ego.items().swordPlainName(RpgConfig.EGO_FLAME_SWORD);
                }
                return null;
            }
            default -> {
                return null;
            }
        }
    }

    private String giveEgoFirstClear(Player player, String itemType, int amount) {
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        EgoService ego = plugin.egoService();
        if (core == null || core.getAttendanceService() == null || ego == null) {
            return null;
        }
        List<ItemStack> stacks = ego.items().createItemStacks(itemType, amount);
        if (core.getAttendanceService().grantItemsSafely(player, stacks, "royrpg:tower:first-clear")) {
            return ego.items().itemPlainName(itemType);
        }
        return null;
    }

    // ------------------------------------------------------------------
    // 사망 · 관전 · 부활
    // ------------------------------------------------------------------

    /**
     * 참가자 사망 처리(PlayerDeathEvent에서 호출 · KeepInventory/KeepLevel 설정 후).
     * 파티원이 남아 있으면 관전 대기(dead 목록), 전원이 쓰러졌으면 WIPE로 종료합니다.
     */
    public void handleParticipantDeath(Player player) {
        if (player == null) {
            return;
        }
        TowerSession session = sessionOfPlayer(player.getUniqueId());
        if (session == null || session.finished) {
            return;
        }
        session.dead.add(player.getUniqueId());
        // 0.9.2: PlayerDeathEvent 시점에는 player.isDead()가 false일 수 있으므로 별도로 '리스폰 대기'를 표시합니다.
        session.awaitingRespawn.add(player.getUniqueId());
        if (countAliveOnline(session) == 0) {
            finish(session, RESULT_WIPE);
            return;
        }
        Msg.send(player, plugin, "tower-spectator", Map.of("floor", String.valueOf(session.currentFloor)));
    }

    private int countAliveOnline(TowerSession session) {
        int alive = 0;
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player == null || !player.isOnline()) {
                continue;
            }
            if (session.dead.contains(id)) {
                continue;
            }
            if (player.isDead()) {
                continue;
            }
            alive++;
        }
        return alive;
    }

    /** PlayerRespawnEvent에서 호출: 리스폰 위치를 정합니다(탑 관전 or 로비 귀환). */
    public Location respawnLocationFor(Player player) {
        if (player == null) {
            return null;
        }
        TowerSession session = sessionOfPlayer(player.getUniqueId());
        if (session != null && !session.finished) {
            if (session.dead.contains(player.getUniqueId()) && session.bounds != null && towerWorld() != null) {
                return session.bounds.centerLocation(towerWorld());
            }
            return null;
        }
        return pendingReturns.get(player.getUniqueId());
    }

    /** 리스폰 직후(다음 틱) 호출: 관전 모드 전환 또는 로비 복구. */
    public void onParticipantRespawn(Player player) {
        if (player == null) {
            return;
        }
        TowerSession session = sessionOfPlayer(player.getUniqueId());
        if (session != null && !session.finished) {
            if (session.dead.contains(player.getUniqueId())) {
                try {
                    player.setGameMode(GameMode.SPECTATOR);
                    if (session.bounds != null && towerWorld() != null) {
                        player.teleport(session.bounds.centerLocation(towerWorld()));
                    }
                } catch (RuntimeException ignored) {
                    // 무시
                }
                // 0.9.2: 리스폰 이벤트가 끝났으니 관전 상태로 확정합니다(이후 종료 시에는 즉시 로비 복귀 대상).
                session.awaitingRespawn.remove(player.getUniqueId());
            }
            return;
        }
        Location lobby = pendingReturns.remove(player.getUniqueId());
        if (lobby != null) {
            restoreToLobby(player, lobby);
        }
    }

    /** 쉼터 독서대에서 부활 티켓 1장으로 사망한 파티원 1명을 부활시킵니다. */
    public boolean revive(Player reviver, UUID targetId) {
        if (reviver == null || targetId == null) {
            return false;
        }
        TowerSession session = sessionOfPlayer(reviver.getUniqueId());
        if (session == null || session.finished) {
            Msg.send(reviver, plugin, "tower-not-participant", Map.of());
            return false;
        }
        if (session.dead.contains(reviver.getUniqueId()) || reviver.isDead()) {
            Msg.send(reviver, plugin, "tower-not-participant", Map.of());
            return false;
        }
        if (!TYPE_REST.equals(session.floorType)) {
            Msg.send(reviver, plugin, "tower-revive-not-rest", Map.of());
            return false;
        }
        if (!session.dead.contains(targetId)) {
            Msg.send(reviver, plugin, "tower-revive-no-target", Map.of());
            return false;
        }
        Player target = lookupPlayer(targetId);
        if (target == null || !target.isOnline()) {
            Msg.send(reviver, plugin, "tower-revive-target-offline", Map.of("target", nameOf(targetId)));
            return false;
        }
        int have = TowerItemFactory.countReviveTickets(reviver);
        if (have < 1) {
            Msg.send(reviver, plugin, "tower-revive-no-ticket", Map.of("count", String.valueOf(have)));
            return false;
        }
        TowerItemFactory.consumeOne(reviver, false);
        session.dead.remove(targetId);
        session.awaitingRespawn.remove(targetId);
        try {
            target.setGameMode(GameMode.SURVIVAL);
            if (session.bounds != null && towerWorld() != null) {
                target.teleport(session.bounds.spawnLocation(towerWorld()));
            }
            clearEffects(target);
            resetPlayerBody(target);
        } catch (RuntimeException ignored) {
            // 무시
        }
        int left = TowerItemFactory.countReviveTickets(reviver);
        Msg.send(reviver, plugin, "tower-revive-success", Map.of(
                "target", target.getName() == null ? "?" : target.getName(),
                "left", String.valueOf(left)));
        Msg.send(target, plugin, "tower-revived", Map.of(
                "reviver", reviver.getName() == null ? "?" : reviver.getName()));
        Bukkit.getPluginManager().callEvent(new RoyTowerReviveEvent(reviver, target, session.currentFloor));
        return true;
    }

    /** 쉼터 독서대 GUI의 [다음 층 출발]. */
    public boolean nextFloorFromRest(Player player) {
        if (player == null) {
            return false;
        }
        TowerSession session = sessionOfPlayer(player.getUniqueId());
        if (session == null || session.finished) {
            Msg.send(player, plugin, "tower-not-in-session", Map.of());
            return false;
        }
        if (session.dead.contains(player.getUniqueId())) {
            Msg.send(player, plugin, "tower-not-participant", Map.of());
            return false;
        }
        if (!TYPE_REST.equals(session.floorType)) {
            Msg.send(player, plugin, "tower-not-rest-floor", Map.of());
            return false;
        }
        int next = session.currentFloor + 1;
        Msg.send(player, plugin, "tower-rest-next", Map.of("floor", String.valueOf(next)));
        beginFloor(session, next);
        return true;
    }

    /** 쉼터 독서대 GUI의 [탑 나가기] · /royrpg tower leave. */
    public boolean leave(Player player) {
        if (player == null) {
            return false;
        }
        TowerSession session = sessionOfPlayer(player.getUniqueId());
        if (session == null || session.finished) {
            Msg.send(player, plugin, "tower-not-in-session", Map.of());
            return false;
        }
        finish(session, RESULT_LEAVE);
        return true;
    }

    /** 관리자 중지(/royrpg tower stop) — 진행 중인 모든 세션을 ABORT로 정리합니다. */
    public int stopAll() {
        int count = 0;
        for (TowerSession session : new ArrayList<>(sessions.values())) {
            if (!session.finished) {
                finish(session, RESULT_ABORT);
                count++;
            }
        }
        return count;
    }

    /** 참가자 연결 끊김 — 본인을 로비로 복구하고 진행 중인 런을 LEAVE로 정리합니다(파티 강제 해제 없음). */
    public void onPlayerQuit(Player player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueId();
        // 0.9.2: 살아서 나가는 플레이어에게 남아 있던 '리스폰 대기' 예약은 다음 사망에 잘못 적용되지 않도록 정리합니다.
        if (!player.isDead() && !isParticipantAwaitingRespawn(id)) {
            pendingReturns.remove(id);
        }
        TowerSession session = sessionOfPlayer(id);
        if (session == null || session.finished) {
            return;
        }
        Location lobby = safeLobbyLocation(session, id);
        try {
            if (player.isDead() || session.awaitingRespawn.contains(id)) {
                if (lobby != null) {
                    pendingReturns.put(id, lobby);
                }
            } else if (player.isOnline()) {
                restoreToLobby(player, lobby);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        finish(session, RESULT_LEAVE);
    }

    private boolean isParticipantAwaitingRespawn(UUID id) {
        TowerSession session = sessionOfPlayer(id);
        return session != null && !session.finished && session.awaitingRespawn.contains(id);
    }

    /**
     * 0.9.2: 살아 있는 상태로 재접속한 플레이어에게 남아 있는 리스폰 복귀 예약을 버립니다
     * (사망 화면에서 나간 뒤 살아서 돌아온 경우 다음 사망에 엉뚱한 로비로 끌려가지 않도록).
     */
    public void clearStalePendingReturn(Player player) {
        if (player == null) {
            return;
        }
        if (!player.isDead() && !isParticipantAwaitingRespawn(player.getUniqueId())) {
            pendingReturns.remove(player.getUniqueId());
        }
    }

    // ------------------------------------------------------------------
    // 종료
    // ------------------------------------------------------------------

    private void finish(TowerSession session, String result) {
        if (session.finished) {
            return;
        }
        session.finished = true;

        clearMobs(session);
        releaseChunks(session);
        if (session.reachedFloor > 0) {
            updateProgress(session, session.reachedFloor, false);
        }
        boolean newRecord = session.reachedFloor > session.bestBeforeRun;
        List<Player> online = onlinePlayers(session);

        sessions.remove(session.sessionId);
        for (UUID id : session.participants) {
            participantIndex.remove(id, session.sessionId);
        }

        // 무조건 SURVIVAL 복구 + 로비 안전 귀환
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player == null || !player.isOnline()) {
                continue;
            }
            Location lobby = safeLobbyLocation(session, id);
            if (lobby == null) {
                continue;
            }
            // 0.9.2: PlayerDeathEvent 시점에는 player.isDead()가 false일 수 있어 session.dead/awaitingRespawn까지 확인합니다.
            // 사망 상태에서는 텔레포트·게임모드 변경이 무시/덮어쓰기되므로 [리스폰](PlayerRespawnEvent) 때 한 번에 복귀합니다.
            boolean awaitingRespawn = player.isDead() || session.awaitingRespawn.contains(id);
            try {
                if (awaitingRespawn) {
                    pendingReturns.put(id, lobby);
                } else {
                    restoreToLobby(player, lobby);
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }

        // RoyTowerEndEvent — 종료 시 정확히 1회
        try {
            Bukkit.getPluginManager().callEvent(new RoyTowerEndEvent(online, result, session.reachedFloor, newRecord));
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "RoyTowerEndEvent 처리 중 오류", ex);
        }

        Map<String, String> placeholders = Map.of("floor", String.valueOf(session.reachedFloor));
        String key = switch (result) {
            case RESULT_WIPE -> "tower-end-wipe";
            case RESULT_ABORT -> "tower-end-abort";
            case RESULT_SHUTDOWN -> "tower-end-shutdown";
            default -> "tower-end-leave";
        };
        for (Player player : online) {
            Msg.send(player, plugin, key, placeholders);
            if (!RESULT_SHUTDOWN.equals(result)) {
                int best = bestFloor(player.getUniqueId());
                if (newRecord) {
                    Msg.send(player, plugin, "tower-end-record", Map.of("best", String.valueOf(best)));
                }
            }
            try {
                player.playSound(player.getLocation(), result.equals(RESULT_WIPE)
                        ? org.bukkit.Sound.ENTITY_WITHER_SPAWN : org.bukkit.Sound.BLOCK_NOTE_BLOCK_PLING, 0.7F, 1.0F);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        plugin.getLogger().info("무한의 탑 종료: sessionId=" + session.sessionId + " result=" + result
                + " reachedFloor=" + session.reachedFloor + " newRecord=" + newRecord);
    }

    private void updateProgress(TowerSession session, int floor, boolean checkpoint) {
        for (UUID id : session.participants) {
            if (session.party) {
                if (checkpoint) {
                    plugin.database().saveTowerCheckpoint(id, SCOPE_PARTY, session.partyId, floor);
                } else {
                    plugin.database().updateTowerBest(id, SCOPE_PARTY, session.partyId, floor);
                }
            } else {
                if (checkpoint) {
                    plugin.database().saveTowerCheckpoint(id, SCOPE_SOLO, "", floor);
                } else {
                    plugin.database().updateTowerBest(id, SCOPE_SOLO, "", floor);
                }
            }
        }
    }

    private void restoreToLobby(Player player, Location lobby) {
        if (player == null || lobby == null) {
            return;
        }
        try {
            player.setGameMode(GameMode.SURVIVAL);
        } catch (RuntimeException ignored) {
            // 무시
        }
        try {
            player.teleport(lobby);
        } catch (RuntimeException ignored) {
            // 무시
        }
        resetPlayerBody(player);
    }

    /** 로비 복귀 폴백: 등록된 탑 게시판 앞 → 탑 월드 스폰 → (탑 방 안이면) 일반 월드 스폰. */
    public Location defaultLobbyLocation() {
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core != null && core.getTowerService() != null) {
            Location board = core.getTowerService().boardLocation();
            if (board != null) {
                Location boardLobby = board.clone().add(0.5, 0.0, 2.5);
                // 0.9.2: 게시판 좌표가 실수로 탑 방 안이면 쓰지 않습니다.
                if (!isInsideTowerRoom(boardLobby)) {
                    return boardLobby;
                }
            }
        }
        World world = towerWorld();
        if (world != null) {
            Location spawn = world.getSpawnLocation().clone().add(0.5, 0.0, 0.5);
            if (!isInsideTowerRoom(spawn)) {
                return spawn;
            }
        }
        for (World w : Bukkit.getWorlds()) {
            Location spawn = w.getSpawnLocation().clone().add(0.5, 0.0, 0.5);
            if (!isInsideTowerRoom(spawn)) {
                return spawn;
            }
        }
        return world == null ? null : world.getSpawnLocation().clone().add(0.5, 0.0, 0.5);
    }

    /**
     * 0.9.2: 로비 복귀 좌표 안전 보정 — 입장 시 저장한 좌표가 없거나(null) 탑 방 내부면
     * 기본 로비 좌표로 폴백합니다(사망 후 탑 안에 갇히는 것을 막는 방어선).
     */
    private Location safeLobbyLocation(TowerSession session, UUID id) {
        Location stored = session == null || id == null ? null : session.returnLocations.get(id);
        if (isUsableLobby(stored)) {
            return stored.clone();
        }
        Location fallback = defaultLobbyLocation();
        if (fallback != null) {
            return fallback.clone();
        }
        return stored == null ? null : stored.clone();
    }

    private boolean isUsableLobby(Location loc) {
        return loc != null && loc.getWorld() != null && !isInsideTowerRoom(loc);
    }

    /** loc이 탑 월드의 탑 방(설정된 테마 방 · 진행 중 세션 방) 범위 안인지. */
    private boolean isInsideTowerRoom(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return false;
        }
        World world = towerWorld();
        if (world == null || !world.equals(loc.getWorld())) {
            return false;
        }
        for (String theme : TowerRoomBuilder.ALL_THEMES) {
            Location origin = roomOrigin(theme);
            if (origin != null && TowerRoomBuilder.boundsFor(origin).containsLoose(loc)) {
                return true;
            }
        }
        for (TowerSession active : sessions.values()) {
            if (active.bounds != null && active.bounds.containsLoose(loc)) {
                return true;
            }
        }
        return false;
    }

    private void clearMobs(TowerSession session) {
        for (UUID mobId : new ArrayList<>(session.aliveMobs)) {
            Entity entity = Bukkit.getEntity(mobId);
            if (entity != null && entity.isValid()) {
                entity.remove();
            }
        }
        session.aliveMobs.clear();
        session.mobTiers.clear();
        // 추적에서 빠진 몹이 있어도 PDC 태그(roymc:tower_mob = sessionId)로 주변을 한 번 더 훑어 제거합니다.
        String tag = session.sessionId.toString();
        Location origin = session.roomOrigin;
        if (origin != null && origin.getWorld() != null) {
            try {
                for (Entity entity : new ArrayList<>(origin.getWorld().getNearbyEntities(origin, 40, 40, 40))) {
                    if (entity instanceof LivingEntity && tag.equals(TowerItemFactory.readTowerMobTag(entity))) {
                        entity.remove();
                    }
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    // ------------------------------------------------------------------
    // 틱 (관전자 이탈 방지 · 몹 정합성)
    // ------------------------------------------------------------------

    public void tick() {
        if (sessions.isEmpty()) {
            return;
        }
        for (TowerSession session : new ArrayList<>(sessions.values())) {
            if (session.finished) {
                continue;
            }
            try {
                tickSession(session);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "탑 틱 처리 중 오류 — 세션을 정리합니다. sessionId=" + session.sessionId, ex);
                finish(session, RESULT_ABORT);
            }
        }
    }

    /** 자동 검증용: 스케줄러를 기다리지 않고 틱을 즉시 1회 실행합니다. */
    public void tickNow() {
        tick();
    }

    private void tickSession(TowerSession session) {
        // 1) 생존 목록에서 죽거나 사라진 몹 제거
        Iterator<UUID> it = session.aliveMobs.iterator();
        boolean changed = false;
        while (it.hasNext()) {
            UUID mobId = it.next();
            Entity entity = Bukkit.getEntity(mobId);
            if (entity == null || !entity.isValid() || (entity instanceof LivingEntity living && living.isDead())) {
                it.remove();
                session.mobTiers.remove(mobId);
                changed = true;
            }
        }
        if (changed) {
            checkFloorClear(session);
            if (session.finished) {
                return;
            }
        }
        // 2) 관전자·낙하 이탈 방지
        TowerRoomBuilder.RoomBounds bounds = session.bounds;
        World world = towerWorld();
        if (bounds != null && world != null) {
            for (UUID id : session.dead) {
                Player player = lookupPlayer(id);
                if (player == null || !player.isOnline()) {
                    continue;
                }
                try {
                    if (player.getWorld() != world || !bounds.containsLoose(player.getLocation())) {
                        player.teleport(bounds.centerLocation(world));
                    }
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
            for (UUID id : session.participants) {
                if (session.dead.contains(id)) {
                    continue;
                }
                Player player = lookupPlayer(id);
                if (player == null || !player.isOnline() || player.isDead()) {
                    continue;
                }
                try {
                    if (player.getWorld() == world && player.getLocation().getY() < bounds.floorY() - 8) {
                        player.teleport(bounds.spawnLocation(world));
                    }
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        // 3) 전원 오프라인
        boolean anyOnline = false;
        for (UUID id : session.participants) {
            Player player = lookupPlayer(id);
            if (player != null && player.isOnline()) {
                anyOnline = true;
                break;
            }
        }
        if (!anyOnline) {
            finish(session, RESULT_LEAVE);
        }
    }

    // ------------------------------------------------------------------
    // 관리자 초기화
    // ------------------------------------------------------------------

    /** /royrpg reset <플레이어> tower (및 all) — 플레이어의 탑 기록 4종 테이블 행을 삭제합니다. */
    public void resetPlayer(UUID playerId) {
        if (playerId == null) {
            return;
        }
        plugin.database().deleteTowerPlayer(playerId);
    }

    // ------------------------------------------------------------------
    // 상태 조회 (관리자 status · GUI)
    // ------------------------------------------------------------------

    /** 방 블록이 현재 쉼터 세션의 독서대인지: 쉼터(REST) 층 방 내부의 LECTERN. */
    public TowerSession restSessionAt(Block block) {
        if (block == null || block.getType() != org.bukkit.Material.LECTERN) {
            return null;
        }
        World world = towerWorld();
        if (world == null || block.getWorld() != world) {
            return null;
        }
        for (TowerSession session : sessions.values()) {
            if (session.finished || !TYPE_REST.equals(session.floorType) || session.bounds == null) {
                continue;
            }
            if (session.bounds.containsInterior(block.getLocation())) {
                return session;
            }
        }
        return null;
    }

    /** 테스트·GUI용: 현재 층의 방 범위. */
    public TowerRoomBuilder.RoomBounds boundsOf(TowerSession session) {
        return session == null ? null : session.bounds;
    }
}
