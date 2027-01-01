package com.roy.royrpg.trader;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.attendance.AttendanceService;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.mob.RoyMobHook;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TraderLlama;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * RoyRPG 0.15.3 — Frontier 전용 떠돌이 상인(유랑 상인) 서비스 ({@code frontier-trader.*}).
 *
 * <p><b>출현 규칙</b></p>
 * <ul>
 *   <li><b>Frontier 월드 전용</b> — 자동 출현은 {@code RoyCore.isFrontierWorld(world)} 일 때만.
 *       Homestead·Haven·분리 월드에서는 절대 자동 스폰하지 않습니다(OP {@code --force} 테스트만 예외).</li>
 *   <li><b>서버 전체 동시 1명</b> — 상인이 떠 있는 동안에는 다음 스폰을 하지 않습니다.</li>
 *   <li><b>주기적 랜덤 체크</b> — {@code spawn-interval-min/max-minutes}(기본 120~180분) 간격마다 체크하고,
 *       Frontier 월드에 접속 중인 플레이어가 있을 때 그 플레이어 반경 {@code spawn-radius}(기본 24~48블록)의
 *       안전한 평지 지면(액체·용암·나뭇잎·나무·동굴 천장 제외)에 스폰합니다.</li>
 *   <li><b>출현 알림</b> — 서버 전체 방송({@code messages.trader-spawn-broadcast} · 월드·좌표 x,y,z·남은 체류 시간, MiniMessage).</li>
 *   <li><b>체류·퇴장</b> — {@code stay-seconds}(기본 900초 = 15분)가 지나면 연기 파티클(옵션) + 퇴장 방송(옵션) + 엔티티 정리.
 *       플러그인 disable·서버 종료 시에는 남은 상인을 조용히 제거합니다.</li>
 * </ul>
 *
 * <p><b>엔티티</b> — {@link WanderingTrader} 에 PDC {@code roymc:wandering_trader=1} ·
 * 시드 {@code roymc:wandering_trader_seed} · 세션 {@code roymc:wandering_trader_session} 을 붙이고,
 * 이름표 {@code <gold><bold>✦ 유랑 상인</bold></gold>} · 무적 · 자연 소멸 방지 · AI OFF 로 고정합니다.
 * 바닐라 거래창은 우클릭 이벤트를 취소하고 커스텀 GUI({@link TraderGui})를 엽니다.</p>
 *
 * <p><b>판매 품목</b> — 스폰 시 시드 1회 고정. {@code slots}(기본 5칸)을 가중치로 뽑고,
 * {@code rare-slot.chance}(기본 0.08 = 8%)로 보스 전용 재료 1종(희귀 보너스 슬롯)을 추가합니다.
 * RoyMob 이 없거나 비활성이면 희귀 슬롯은 조용히 스킵합니다(클래스 로드 오류 없음).</p>
 *
 * <p><b>결제</b> — RoyCore 출석 코인({@link AttendanceService#trySpendCoins(UUID, long)}) 전용.
 * 구매 한도는 플레이어 UUID별로 이번 스폰 세션 동안만 추적하며, 아이템 지급은
 * {@link AttendanceService#grantItemsSafely(Player, List, String)} 로 처리해 인벤토리가 가득 차면
 * RoyCore 대기 보관함으로 폴백합니다(실패 시 차감한 코인은 환불).</p>
 */
public final class FrontierTraderService implements Listener {
    /** PDC 태그: 유랑 상인 엔티티 식별 (roymc:wandering_trader = "1"). */
    public static final NamespacedKey PDC_TRADER_TAG = new NamespacedKey("roymc", "wandering_trader");
    /** PDC 태그: 스폰 시 고정한 품목 시드 (roymc:wandering_trader_seed · LONG). */
    public static final NamespacedKey PDC_TRADER_SEED = new NamespacedKey("roymc", "wandering_trader_seed");
    /** PDC 태그: 스폰 세션 UUID (roymc:wandering_trader_session · STRING). */
    public static final NamespacedKey PDC_TRADER_SESSION = new NamespacedKey("roymc", "wandering_trader_session");
    public static final String TAG_VALUE = "1";

    /** 기본 이름표 (MiniMessage). */
    public static final String DEFAULT_NAME = "<gold><bold>✦ 유랑 상인</bold></gold>";
    /** 기본 출현 방송 (MiniMessage). */
    public static final String DEFAULT_SPAWN_BROADCAST =
            "<gold><bold>✦ 유랑 상인</bold></gold><gray>이 Frontier에 나타났습니다!</gray> <dark_gray>·</dark_gray> "
                    + "<white>{world} {x}, {y}, {z}</white> <dark_gray>·</dark_gray> <yellow>{time} 뒤 떠납니다</yellow>";
    /** 기본 퇴장 방송 (MiniMessage). */
    public static final String DEFAULT_DESPAWN_BROADCAST =
            "<gray>✦ 유랑 상인이 짐을 챙겨 떠났습니다.</gray> <gray>({world} {x}, {y}, {z})</gray>";

    private static final int MAX_ATTEMPTS = 48;
    private static final double MAX_VERTICAL_DEVIATION = 32.0;
    /** 출현 위치로 쓰면 안 되는 지면 재질(액체·용암·나뭇잎 계열 외 위험 블록). */
    private static final java.util.Set<Material> UNSAFE_GROUND = java.util.Set.of(
            Material.WATER, Material.LAVA, Material.POWDER_SNOW, Material.CACTUS, Material.MAGMA_BLOCK,
            Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.FIRE, Material.SOUL_FIRE,
            Material.SWEET_BERRY_BUSH, Material.WITHER_ROSE, Material.BUBBLE_COLUMN, Material.NETHER_PORTAL);

    /** 스폰 결과 상태. */
    public enum SpawnStatus {
        OK, DISABLED, ALREADY_ACTIVE, NOT_FRONTIER, NO_ANCHOR, NO_LOCATION, WORLD_FAILED
    }

    /** 스폰 결과. */
    public record SpawnResult(SpawnStatus status, Location location) {
        public boolean success() {
            return status == SpawnStatus.OK;
        }
    }

    /** 구매 결과 상태. */
    public enum PurchaseResult {
        SUCCESS, TRADER_GONE, INVALID_OFFER, LIMIT_REACHED, INSUFFICIENT_COINS, UNAVAILABLE, FAILED
    }

    /** 구매 결과(+메시지용 잔액·남은 한도). */
    public record PurchaseOutcome(PurchaseResult result, TraderOffer offer, long balance, int remaining) {
    }

    /** 현재 떠 있는 유랑 상인 세션 1건(스폰 시 1회 고정 품목 + UUID별 구매 기록). */
    public static final class ActiveTrader {
        private final UUID sessionId;
        private final UUID entityId;
        private final Location location;
        private final long spawnedAtMillis;
        private final long expiresAtMillis;
        private final long seed;
        private final List<TraderOffer> offers;
        private final Map<UUID, Map<String, Integer>> purchases = new ConcurrentHashMap<>();
        private transient WanderingTrader entity;

        ActiveTrader(UUID sessionId, UUID entityId, Location location, long spawnedAtMillis,
                     long expiresAtMillis, long seed, List<TraderOffer> offers) {
            this.sessionId = sessionId;
            this.entityId = entityId;
            this.location = location == null ? null : location.clone();
            this.spawnedAtMillis = spawnedAtMillis;
            this.expiresAtMillis = expiresAtMillis;
            this.seed = seed;
            this.offers = offers == null ? List.of() : List.copyOf(offers);
        }

        void attachEntity(WanderingTrader entity) {
            this.entity = entity;
        }

        public UUID sessionId() {
            return sessionId;
        }

        public UUID entityId() {
            return entityId;
        }

        public Location location() {
            return location == null ? null : location.clone();
        }

        public long spawnedAtMillis() {
            return spawnedAtMillis;
        }

        public long expiresAtMillis() {
            return expiresAtMillis;
        }

        public long seed() {
            return seed;
        }

        /** 스폰 시 시드로 고정된 판매 품목 목록(불변). */
        public List<TraderOffer> offers() {
            return offers;
        }

        public WanderingTrader entity() {
            return entity;
        }

        /** 남은 체류 시간(초, 올림 · 0 이상). */
        public int remainingSeconds(long now) {
            long remainMs = expiresAtMillis - now;
            if (remainMs <= 0L) {
                return 0;
            }
            return (int) Math.min(Integer.MAX_VALUE, (remainMs + 999L) / 1000L);
        }

        /** 이번 스폰 세션에서 이 플레이어가 해당 품목을 구매한 수량. */
        public int purchased(UUID playerId, String offerId) {
            if (playerId == null || offerId == null) {
                return 0;
            }
            Map<String, Integer> mine = purchases.get(playerId);
            if (mine == null) {
                return 0;
            }
            Integer count = mine.get(offerId);
            return count == null ? 0 : count;
        }

        /** 구매 1건 기록 후 누적 구매 수량을 돌려줍니다. */
        public int recordPurchase(UUID playerId, String offerId) {
            if (playerId == null || offerId == null) {
                return 0;
            }
            Map<String, Integer> mine = purchases.computeIfAbsent(playerId, k -> new ConcurrentHashMap<>());
            return mine.merge(offerId, 1, Integer::sum);
        }
    }

    private final RoyRPGPlugin plugin;
    /** 플레이어 우클릭 중복(InteractAtEntity + InteractEntity) 방지용 디바운스. */
    private final Map<UUID, Long> lastOpenAt = new ConcurrentHashMap<>();
    private BukkitTask checkTask;
    private BukkitTask auraTask;
    private volatile ActiveTrader active;
    private volatile long nextSpawnAtMillis;
    private volatile String lastSpawnBroadcast = "";
    private volatile String lastDespawnBroadcast = "";
    private long spawnCount;
    private long despawnCount;
    private long expireCount;
    private long auraParticleTicks;

    public FrontierTraderService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // 생명주기
    // ------------------------------------------------------------------

    /** 주기 태스크(출현 체크 + 오라 파티클) 시작. 이미 있으면 취소 후 다시 시작합니다. */
    public void start() {
        stop();
        int checkTicks = plugin.rpgConfig().frontierTraderCheckIntervalTicks();
        checkTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickSafe, checkTicks, checkTicks);
        int auraTicks = plugin.rpgConfig().frontierTraderAuraIntervalTicks();
        auraTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::auraTickSafe, auraTicks, auraTicks);
        if (nextSpawnAtMillis <= 0L) {
            rollNextSpawn(System.currentTimeMillis());
        }
    }

    /** config reload 후 태스크 간격을 다시 읽습니다(떠 있는 상인은 유지). */
    public void restart() {
        stop();
        start();
    }

    /** 주기 태스크 취소. */
    public void stop() {
        if (checkTask != null) {
            checkTask.cancel();
            checkTask = null;
        }
        if (auraTask != null) {
            auraTask.cancel();
            auraTask = null;
        }
    }

    /** 플러그인 disable·서버 종료 — 남은 상인을 방송 없이 깨끗이 제거합니다. */
    public void shutdown() {
        stop();
        despawnInternal(false, false);
        nextSpawnAtMillis = 0L;
        lastOpenAt.clear();
    }

    public boolean isRunning() {
        return checkTask != null && !checkTask.isCancelled();
    }

    public ActiveTrader activeTrader() {
        return active;
    }

    public boolean hasActiveTrader() {
        return active != null;
    }

    public long nextSpawnAtMillis() {
        return nextSpawnAtMillis;
    }

    public long spawnCount() {
        return spawnCount;
    }

    public long despawnCount() {
        return despawnCount;
    }

    public long expireCount() {
        return expireCount;
    }

    public long auraParticleTicks() {
        return auraParticleTicks;
    }

    public String lastSpawnBroadcast() {
        return lastSpawnBroadcast;
    }

    public String lastDespawnBroadcast() {
        return lastDespawnBroadcast;
    }

    /** 남은 체류 시간(초 · 활성 상인이 없으면 0). */
    public int remainingSeconds() {
        ActiveTrader cur = active;
        return cur == null ? 0 : cur.remainingSeconds(System.currentTimeMillis());
    }

    // ------------------------------------------------------------------
    // 주기 태스크
    // ------------------------------------------------------------------

    private void tickSafe() {
        try {
            tick();
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "유랑 상인 출현 체크 중 오류", ex);
        }
    }

    /** 출현 체크 1회 — 활성 상인이 있으면 만료만 확인, 없으면 다음 출현 시각·조건을 확인합니다. */
    public void tick() {
        long now = System.currentTimeMillis();
        ActiveTrader cur = active;
        if (cur != null) {
            WanderingTrader entity = cur.entity();
            if (entity == null || !entity.isValid() || entity.isDead()) {
                // 외부(/kill · 청크 언로드 등)에서 사라진 경우 조용히 정리
                active = null;
                despawnCount++;
                if (nextSpawnAtMillis <= now) {
                    rollNextSpawn(now);
                }
                return;
            }
            if (now >= cur.expiresAtMillis()) {
                expire(now);
            }
            return;
        }
        if (!plugin.rpgConfig().frontierTraderEnabled()) {
            return;
        }
        if (now < nextSpawnAtMillis) {
            return;
        }
        Player anchor = pickFrontierAnchor();
        if (anchor == null) {
            // Frontier에 아무도 없으면 시각이 지나도 기다렸다가, 입장한 순간 다음 체크에 출현합니다.
            return;
        }
        SpawnResult result = autoSpawnNear(anchor);
        if (result.success()) {
            rollNextSpawn(now);
        } else if (result.status() == SpawnStatus.NO_LOCATION) {
            nextSpawnAtMillis = now + 5000L;
        } else if (result.status() == SpawnStatus.DISABLED) {
            rollNextSpawn(now);
        }
    }

    private void auraTickSafe() {
        try {
            auraTick();
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.FINE, "유랑 상인 오라 파티클 오류: " + ex.getMessage());
        }
    }

    /** 은은한 반짝이 오라 파티클 1회. */
    public void auraTick() {
        if (!plugin.rpgConfig().frontierTraderAuraEnabled()) {
            return;
        }
        ActiveTrader cur = active;
        if (cur == null) {
            return;
        }
        WanderingTrader entity = cur.entity();
        if (entity == null || !entity.isValid()) {
            return;
        }
        Location base = entity.getLocation();
        World world = base.getWorld();
        if (world == null) {
            return;
        }
        Particle particle = resolveAuraParticle();
        double phase = plugin.getServer().getCurrentTick() * 0.22D;
        for (int i = 0; i < 4; i++) {
            double angle = phase + (Math.PI / 2.0D) * i;
            double x = base.getX() + Math.cos(angle) * 0.75D;
            double z = base.getZ() + Math.sin(angle) * 0.75D;
            double y = base.getY() + 0.35D + 0.45D * (i % 2);
            world.spawnParticle(particle, new Location(world, x, y, z), 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        auraParticleTicks++;
    }

    private Particle resolveAuraParticle() {
        String raw = plugin.rpgConfig().frontierTraderAuraParticle();
        if (raw == null || raw.isBlank()) {
            return Particle.END_ROD;
        }
        try {
            return Particle.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return Particle.END_ROD;
        }
    }

    private void rollNextSpawn(long now) {
        double min = plugin.rpgConfig().frontierTraderSpawnIntervalMinMinutes();
        double max = plugin.rpgConfig().frontierTraderSpawnIntervalMaxMinutes();
        double minutes = max <= min ? min : min + ThreadLocalRandom.current().nextDouble() * (max - min);
        nextSpawnAtMillis = now + Math.max(1000L, (long) Math.round(minutes * 60_000.0D));
    }

    private Player pickFrontierAnchor() {
        List<Player> candidates = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player == null || !player.isOnline() || player.isDead()) {
                continue;
            }
            if (isFrontierWorld(player.getWorld())) {
                candidates.add(player);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    /** RoyCore 월드 판정 재사용 — Frontier 월드일 때만 true. */
    public boolean isFrontierWorld(World world) {
        if (world == null) {
            return false;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        return core != null && core.isFrontierWorld(world);
    }

    // ------------------------------------------------------------------
    // 스폰
    // ------------------------------------------------------------------

    /**
     * 자동 출현 1회 시도 — {@code anchor} 가 Frontier 월드에 있어야 합니다.
     * (주기 태스크가 Frontier 접속 플레이어를 골라 호출하며, 테스트에서도 직접 호출할 수 있습니다.)
     */
    public SpawnResult autoSpawnNear(Player anchor) {
        if (!plugin.rpgConfig().frontierTraderEnabled()) {
            return new SpawnResult(SpawnStatus.DISABLED, null);
        }
        ActiveTrader cur = active;
        if (cur != null) {
            return new SpawnResult(SpawnStatus.ALREADY_ACTIVE, cur.location());
        }
        if (anchor == null || anchor.getWorld() == null) {
            return new SpawnResult(SpawnStatus.NO_ANCHOR, null);
        }
        if (!isFrontierWorld(anchor.getWorld())) {
            return new SpawnResult(SpawnStatus.NOT_FRONTIER, null);
        }
        double min = plugin.rpgConfig().frontierTraderSpawnRadiusMin();
        double max = plugin.rpgConfig().frontierTraderSpawnRadiusMax();
        Location spot = findSpawnLocation(anchor.getLocation(), min, max, MAX_ATTEMPTS);
        if (spot == null) {
            return new SpawnResult(SpawnStatus.NO_LOCATION, null);
        }
        return spawnAt(spot, "auto", true);
    }

    /**
     * OP 테스트·관리 명령용 소환.
     *
     * <ul>
     *   <li>{@code force=false} — Frontier 월드에서만, 현재 위치 근처(4~12블록) 안전 평지에 소환(실패 시 24~48블록 재시도).</li>
     *   <li>{@code force=true} — 월드 제한 무시(현재 위치 2~6블록 근처, 없으면 발밑), 떠 있던 상인은 조용히 교체.</li>
     * </ul>
     */
    public SpawnResult manualSpawn(Player player, boolean force) {
        if (player == null || player.getWorld() == null) {
            return new SpawnResult(SpawnStatus.NO_ANCHOR, null);
        }
        if (!force && !isFrontierWorld(player.getWorld())) {
            return new SpawnResult(SpawnStatus.NOT_FRONTIER, null);
        }
        ActiveTrader existing = active;
        if (existing != null) {
            if (!force) {
                return new SpawnResult(SpawnStatus.ALREADY_ACTIVE, existing.location());
            }
            despawnInternal(false, false);
        }
        Location spot;
        if (force) {
            spot = findSpawnLocation(player.getLocation(), 2.0D, 6.0D, 24);
            if (spot == null) {
                spot = fallbackStandLocation(player.getLocation());
            }
        } else {
            spot = findSpawnLocation(player.getLocation(), 4.0D, 12.0D, 32);
            if (spot == null) {
                double min = plugin.rpgConfig().frontierTraderSpawnRadiusMin();
                double max = plugin.rpgConfig().frontierTraderSpawnRadiusMax();
                spot = findSpawnLocation(player.getLocation(), min, max, MAX_ATTEMPTS);
            }
        }
        if (spot == null) {
            return new SpawnResult(SpawnStatus.NO_LOCATION, null);
        }
        SpawnResult result = spawnAt(spot, force ? "command-force" : "command", true);
        if (result.success()) {
            rollNextSpawn(System.currentTimeMillis());
        }
        return result;
    }

    /**
     * 지정 위치에 유랑 상인을 실제로 소환합니다.
     * {@code source} 가 {@code "command-force"} 가 아니면 Frontier 월드가 아니면 거부합니다.
     */
    public synchronized SpawnResult spawnAt(Location location, String source, boolean broadcast) {
        if (location == null || location.getWorld() == null) {
            return new SpawnResult(SpawnStatus.NO_LOCATION, null);
        }
        World world = location.getWorld();
        boolean forceSource = "command-force".equals(source);
        if (!forceSource && !isFrontierWorld(world)) {
            return new SpawnResult(SpawnStatus.NOT_FRONTIER, location);
        }
        if (active != null) {
            return new SpawnResult(SpawnStatus.ALREADY_ACTIVE, active.location());
        }
        long now = System.currentTimeMillis();
        long seed = ThreadLocalRandom.current().nextLong();
        List<TraderOffer> offers = buildOffers(seed);
        UUID sessionId = UUID.randomUUID();
        WanderingTrader trader;
        try {
            trader = world.spawn(location, WanderingTrader.class);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "유랑 상인 소환 실패: " + ex.getMessage(), ex);
            return new SpawnResult(SpawnStatus.WORLD_FAILED, location);
        }
        if (trader == null) {
            return new SpawnResult(SpawnStatus.WORLD_FAILED, location);
        }
        try {
            configureTrader(trader, sessionId, seed);
            removeNearbyTraderLlamas(trader);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "유랑 상인 설정 실패 — 엔티티를 제거합니다: " + ex.getMessage(), ex);
            try {
                trader.remove();
            } catch (RuntimeException ignored) {
                // 무시
            }
            return new SpawnResult(SpawnStatus.WORLD_FAILED, location);
        }
        Location spawnLoc = trader.getLocation() == null ? location.clone() : trader.getLocation().clone();
        long staySeconds = plugin.rpgConfig().frontierTraderStaySeconds();
        ActiveTrader session = new ActiveTrader(sessionId, trader.getUniqueId(), spawnLoc, now,
                now + staySeconds * 1000L, seed, offers);
        session.attachEntity(trader);
        active = session;
        spawnCount++;
        if (broadcast) {
            broadcastSpawn(session, now);
        }
        return new SpawnResult(SpawnStatus.OK, spawnLoc);
    }

    private void configureTrader(WanderingTrader trader, UUID sessionId, long seed) {
        String rawName = plugin.getConfig().getString("frontier-trader.name", DEFAULT_NAME);
        trader.customName(Msg.parse(rawName == null || rawName.isBlank() ? DEFAULT_NAME : rawName, Map.of()));
        trader.setCustomNameVisible(true);
        trader.setInvulnerable(true);
        trader.setPersistent(false);
        trader.setRemoveWhenFarAway(false);
        trader.setDespawnDelay(Integer.MAX_VALUE);
        trader.setCanDrinkPotion(false);
        trader.setCanDrinkMilk(false);
        trader.setAI(false);
        trader.setCollidable(false);
        trader.setCanPickupItems(false);
        trader.setSilent(false);
        trader.setGravity(true);
        PersistentDataContainer pdc = trader.getPersistentDataContainer();
        pdc.set(PDC_TRADER_TAG, PersistentDataType.STRING, TAG_VALUE);
        pdc.set(PDC_TRADER_SESSION, PersistentDataType.STRING, sessionId.toString());
        pdc.set(PDC_TRADER_SEED, PersistentDataType.LONG, seed);
    }

    private void removeNearbyTraderLlamas(WanderingTrader trader) {
        try {
            for (Entity nearby : trader.getNearbyEntities(4.0D, 4.0D, 4.0D)) {
                if (nearby instanceof TraderLlama llama) {
                    llama.remove();
                }
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    /**
     * 시드로 판매 품목을 1회 고정 생성합니다.
     * 같은 시드 → 항상 같은 품목(테스트 재현 가능). 희귀 슬롯은 {@code rare-slot.chance} 확률로 맨 뒤에 추가됩니다.
     */
    public List<TraderOffer> buildOffers(long seed) {
        RpgConfig cfg = plugin.rpgConfig();
        Random rng = new Random(seed);
        List<RpgConfig.TraderItemSetting> pool = new ArrayList<>();
        for (RpgConfig.TraderItemSetting setting : cfg.frontierTraderItemSettings()) {
            if (setting == null || !setting.enabled() || setting.weight() <= 0.0D) {
                continue;
            }
            if (!TraderItem.isKnownItem(setting.id())) {
                continue;
            }
            pool.add(setting);
        }
        int slots = Math.min(Math.min(cfg.frontierTraderSlots(), TraderGui.MAX_COMMON_OFFERS), pool.size());
        List<TraderOffer> offers = new ArrayList<>();
        for (int i = 0; i < slots; i++) {
            double total = 0.0D;
            for (RpgConfig.TraderItemSetting setting : pool) {
                total += setting.weight();
            }
            if (total <= 0.0D) {
                break;
            }
            double roll = rng.nextDouble() * total;
            int pick = pool.size() - 1;
            double acc = 0.0D;
            for (int j = 0; j < pool.size(); j++) {
                acc += pool.get(j).weight();
                if (roll < acc) {
                    pick = j;
                    break;
                }
            }
            RpgConfig.TraderItemSetting chosen = pool.remove(pick);
            offers.add(TraderOffer.normal(chosen.id(), chosen.price(), chosen.limit(), chosen.amount()));
        }
        // 희귀 보너스 슬롯 — 보스 전용 재료 4종 중 랜덤 1종. RoyMob 미설치/비활성이면 조용히 스킵.
        if (cfg.frontierTraderRareSlotEnabled()) {
            boolean hit;
            try {
                hit = rng.nextDouble() < cfg.frontierTraderRareSlotChance();
            } catch (RuntimeException ex) {
                hit = false;
            }
            if (hit) {
                try {
                    if (RoyMobHook.available()) {
                        List<String> bosses = new ArrayList<>(cfg.frontierTraderRareBosses());
                        for (int i = bosses.size() - 1; i > 0; i--) {
                            int j = rng.nextInt(i + 1);
                            Collections.swap(bosses, i, j);
                        }
                        for (String rawBoss : bosses) {
                            if (rawBoss == null || rawBoss.isBlank()) {
                                continue;
                            }
                            String bossId = rawBoss.trim().toLowerCase(Locale.ROOT);
                            ItemStack probe;
                            try {
                                probe = RoyMobHook.createMaterial(bossId, 1);
                            } catch (RuntimeException | LinkageError ex) {
                                probe = null;
                            }
                            if (probe == null) {
                                continue;
                            }
                            offers.add(TraderOffer.bossMaterial(bossId, cfg.frontierTraderRarePrice(),
                                    cfg.frontierTraderRareLimit(), cfg.frontierTraderRareAmount()));
                            break;
                        }
                    }
                } catch (RuntimeException | LinkageError ex) {
                    plugin.getLogger().log(Level.FINE, "유랑 상인 희귀 슬롯(RoyMob 연동) 스킵: " + ex.getMessage());
                }
            }
        }
        return List.copyOf(offers);
    }

    // ------------------------------------------------------------------
    // 퇴장·정리
    // ------------------------------------------------------------------

    /** 자연 만료(체류 시간 종료) — 연기 파티클 + 퇴장 방송(옵션) + 엔티티 제거. */
    public synchronized void expire(long now) {
        ActiveTrader cur = active;
        if (cur == null) {
            return;
        }
        active = null;
        expireCount++;
        despawnCount++;
        Location loc = currentLocation(cur);
        if (plugin.rpgConfig().frontierTraderExitParticles()) {
            spawnExitParticles(loc);
        }
        if (plugin.rpgConfig().frontierTraderExitBroadcast()) {
            broadcastDespawn(loc);
        }
        removeEntity(cur);
    }

    /**
     * 관리 명령·OP 테스트용 제거.
     *
     * @param broadcast true면 config {@code exit-broadcast} 에 따라 퇴장 방송을 보냅니다.
     */
    public boolean despawn(boolean broadcast) {
        return despawnInternal(broadcast, false);
    }

    private synchronized boolean despawnInternal(boolean broadcast, boolean particles) {
        ActiveTrader cur = active;
        if (cur == null) {
            return false;
        }
        active = null;
        despawnCount++;
        Location loc = currentLocation(cur);
        if (particles) {
            spawnExitParticles(loc);
        }
        if (broadcast && plugin.rpgConfig().frontierTraderExitBroadcast()) {
            broadcastDespawn(loc);
        }
        removeEntity(cur);
        return true;
    }

    private Location currentLocation(ActiveTrader cur) {
        Location loc = cur.location();
        WanderingTrader entity = cur.entity();
        if (entity != null && entity.isValid() && entity.getLocation() != null) {
            loc = entity.getLocation().clone();
        }
        return loc;
    }

    private void removeEntity(ActiveTrader cur) {
        WanderingTrader entity = cur.entity();
        if (entity != null) {
            try {
                if (entity.isValid()) {
                    entity.remove();
                }
                return;
            } catch (RuntimeException ignored) {
                // 아래 UUID 폴백 시도
            }
        }
        try {
            Entity fallback = Bukkit.getEntity(cur.entityId());
            if (fallback != null && fallback.isValid()) {
                fallback.remove();
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    /** 만료 연출 — 연기 파티클 4종 + 소화 사운드. */
    public void spawnExitParticles(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        World world = loc.getWorld();
        Location center = loc.clone().add(0.0D, 1.0D, 0.0D);
        try {
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, center, 14, 0.35D, 0.55D, 0.35D, 0.01D);
            world.spawnParticle(Particle.LARGE_SMOKE, center, 30, 0.45D, 0.7D, 0.45D, 0.015D);
            world.spawnParticle(Particle.POOF, center, 18, 0.4D, 0.6D, 0.4D, 0.02D);
            world.spawnParticle(Particle.CLOUD, center, 10, 0.5D, 0.3D, 0.5D, 0.02D);
            world.playSound(center, Sound.BLOCK_FIRE_EXTINGUISH, 1.0F, 0.9F);
            world.playSound(center, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6F, 1.4F);
        } catch (RuntimeException ignored) {
            // 연출 실패가 정리 자체를 막지 않습니다.
        }
    }

    // ------------------------------------------------------------------
    // 방송
    // ------------------------------------------------------------------

    private void broadcastSpawn(ActiveTrader session, long now) {
        Location loc = session.location();
        int remaining = session.remainingSeconds(now);
        Map<String, String> placeholders = placeholders(loc, remaining);
        String template = Msg.template(plugin, "trader-spawn-broadcast", DEFAULT_SPAWN_BROADCAST);
        Component message = Msg.parse(template, placeholders);
        lastSpawnBroadcast = Msg.plain(message);
        try {
            Bukkit.getServer().broadcast(message);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.FINE, "유랑 상인 출현 방송 실패: " + ex.getMessage());
        }
    }

    private void broadcastDespawn(Location loc) {
        Map<String, String> placeholders = placeholders(loc, 0);
        String template = Msg.template(plugin, "trader-despawn-broadcast", DEFAULT_DESPAWN_BROADCAST);
        Component message = Msg.parse(template, placeholders);
        lastDespawnBroadcast = Msg.plain(message);
        try {
            Bukkit.getServer().broadcast(message);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.FINE, "유랑 상인 퇴장 방송 실패: " + ex.getMessage());
        }
    }

    private static Map<String, String> placeholders(Location loc, int remainingSeconds) {
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("world", loc == null || loc.getWorld() == null ? "?" : loc.getWorld().getName());
        ph.put("x", loc == null ? "?" : String.valueOf(loc.getBlockX()));
        ph.put("y", loc == null ? "?" : String.valueOf(loc.getBlockY()));
        ph.put("z", loc == null ? "?" : String.valueOf(loc.getBlockZ()));
        ph.put("seconds", String.valueOf(Math.max(0, remainingSeconds)));
        ph.put("minutes", String.valueOf(Math.max(1, (remainingSeconds + 59) / 60)));
        ph.put("time", formatDuration(remainingSeconds));
        return ph;
    }

    /** 초 → 한국어 체류 시간 문자열 (예: 900 → "15분" · 90 → "1분 30초" · 45 → "45초"). */
    public static String formatDuration(int seconds) {
        int safe = Math.max(0, seconds);
        if (safe >= 60) {
            int minutes = safe / 60;
            int rest = safe % 60;
            return rest == 0 ? minutes + "분" : minutes + "분 " + rest + "초";
        }
        return safe + "초";
    }

    // ------------------------------------------------------------------
    // 판매 위치 탐색
    // ------------------------------------------------------------------

    /**
     * {@code center} 반경 [{@code minRadius}, {@code maxRadius}] 블록 안에서 안전한 평지 지면을 찾습니다.
     * 액체·용암·나뭇잎·나무·동굴 천장·급경사는 제외합니다.
     */
    public Location findSpawnLocation(Location center, double minRadius, double maxRadius, int attempts) {
        if (center == null || center.getWorld() == null) {
            return null;
        }
        World world = center.getWorld();
        double lo = Math.max(0.0D, Math.min(minRadius, maxRadius));
        double hi = Math.max(lo, Math.max(minRadius, maxRadius));
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < Math.max(1, attempts); i++) {
            double angle = rng.nextDouble() * Math.PI * 2.0D;
            double radius = hi <= lo ? lo : lo + rng.nextDouble() * (hi - lo);
            int bx = (int) Math.floor(center.getX() + Math.cos(angle) * radius);
            int bz = (int) Math.floor(center.getZ() + Math.sin(angle) * radius);
            Location spot = safeSurfaceSpot(world, bx, bz, center.getY());
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    /**
     * (bx,bz) 기둥에서 하늘이 열린 안전한 평지 지면을 찾습니다.
     * 지면 높이는 최고 블록(나뭇잎·풀 등)에서 아래로 최대 6칸 내려가며 단단한 안전 지면을 찾습니다.
     */
    private Location safeSurfaceSpot(World world, int bx, int bz, double refY) {
        int groundY = surfaceGroundY(world, bx, bz);
        if (groundY < 0) {
            return null;
        }
        // 발·머리 공간 2칸이 비어 있고 통과 가능해야 합니다.
        if (!isStandableSpace(world.getBlockAt(bx, groundY + 1, bz))
                || !isStandableSpace(world.getBlockAt(bx, groundY + 2, bz))) {
            return null;
        }
        if (Math.abs(groundY - refY) > MAX_VERTICAL_DEVIATION) {
            return null;
        }
        // 평지: 상하좌우 4방향 지면 높이 차이 ±1 이내
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            int neighborY = surfaceGroundY(world, bx + d[0], bz + d[1]);
            if (neighborY < 0 || Math.abs(neighborY - groundY) > 1) {
                return null;
            }
        }
        return new Location(world, bx + 0.5D, groundY + 1.0D, bz + 0.5D);
    }

    /**
     * (bx,bz) 기둥의 안전한 지면 Y — 최고 블록에서 아래로 내려가며 풀·꽃 같은 비고체 통과 블록은 건너뛰고,
     * 액체·나뭇잎·나무·위험 블록은 후보에서 제외합니다. 없으면 -1.
     */
    private int surfaceGroundY(World world, int bx, int bz) {
        int topY;
        try {
            topY = world.getHighestBlockYAt(bx, bz);
        } catch (RuntimeException ex) {
            return -1;
        }
        for (int dy = 0; dy <= 6; dy++) {
            int cy = topY - dy;
            if (cy <= world.getMinHeight() || cy + 2 >= world.getMaxHeight()) {
                return -1;
            }
            Block block = world.getBlockAt(bx, cy, bz);
            Material type = block.getType();
            if (type.isAir()) {
                continue;
            }
            if (block.isLiquid()) {
                return -1;
            }
            if (!block.isSolid()) {
                // 풀·꽃·MLA 같은 통과 가능한 식생은 건너뛰고 그 아래 지면을 봅니다.
                if (block.isPassable()) {
                    continue;
                }
                return -1;
            }
            return isSafeGround(block) ? cy : -1;
        }
        return -1;
    }

    private static boolean isSafeGround(Block block) {
        Material type = block.getType();
        if (!block.isSolid() || block.isLiquid()) {
            return false;
        }
        if (Tag.LEAVES.isTagged(type) || Tag.LOGS.isTagged(type)) {
            return false;
        }
        if (UNSAFE_GROUND.contains(type)) {
            return false;
        }
        return true;
    }

    private static boolean isStandableSpace(Block block) {
        Material type = block.getType();
        if (type.isAir()) {
            return true;
        }
        return !block.isLiquid() && !block.isSolid() && block.isPassable();
    }

    private Location fallbackStandLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return null;
        }
        World world = loc.getWorld();
        int bx = loc.getBlockX();
        int bz = loc.getBlockZ();
        int by = loc.getBlockY();
        for (int dy = 0; dy <= 4; dy++) {
            int gy = by - dy;
            if (gy - 1 <= world.getMinHeight()) {
                break;
            }
            Block ground = world.getBlockAt(bx, gy - 1, bz);
            if (isSafeGround(ground) && isStandableSpace(world.getBlockAt(bx, gy, bz))
                    && isStandableSpace(world.getBlockAt(bx, gy + 1, bz))) {
                return new Location(world, bx + 0.5D, gy, bz + 0.5D);
            }
        }
        return new Location(world, bx + 0.5D, by, bz + 0.5D);
    }

    // ------------------------------------------------------------------
    // 구매 처리 (RoyCore 출석 코인 · UUID별 한도 · 대기 보관함 폴백)
    // ------------------------------------------------------------------

    /**
     * 유랑 상인 상품 1건을 구매합니다.
     *
     * <p>순서: 세션·품목 확인 → UUID별 한도 확인 → 잔액 확인 → 지급 아이템 생성(가능 여부 선확인)
     * → 코인 차감 → 안전 지급(RoyCore 대기 보관함 폴백) → 실패 시 코인 환불 → 구매 기록.</p>
     */
    public PurchaseOutcome purchase(Player player, UUID sessionId, int offerIndex) {
        ActiveTrader cur = active;
        if (cur == null || sessionId == null || !cur.sessionId().equals(sessionId)) {
            return new PurchaseOutcome(PurchaseResult.TRADER_GONE, null, 0L, 0);
        }
        List<TraderOffer> offers = cur.offers();
        if (offerIndex < 0 || offerIndex >= offers.size()) {
            return new PurchaseOutcome(PurchaseResult.INVALID_OFFER, null, 0L, 0);
        }
        TraderOffer offer = offers.get(offerIndex);
        if (player == null) {
            return new PurchaseOutcome(PurchaseResult.FAILED, offer, 0L, 0);
        }
        UUID playerId = player.getUniqueId();
        int bought = cur.purchased(playerId, offer.id());
        int remainingBefore = Math.max(0, offer.limit() - bought);
        if (remainingBefore <= 0) {
            return new PurchaseOutcome(PurchaseResult.LIMIT_REACHED, offer, balanceOf(playerId), 0);
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        AttendanceService attendance = core == null ? null : core.getAttendanceService();
        if (attendance == null) {
            return new PurchaseOutcome(PurchaseResult.UNAVAILABLE, offer, 0L, remainingBefore);
        }
        long balance = attendance.getBalance(playerId);
        if (balance < offer.price()) {
            return new PurchaseOutcome(PurchaseResult.INSUFFICIENT_COINS, offer, balance, remainingBefore);
        }
        List<ItemStack> stacks;
        try {
            stacks = TraderItem.deliveryStacks(plugin, offer);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "유랑 상인 품목 생성 실패: " + offer.id(), ex);
            stacks = List.of();
        }
        if (stacks == null || stacks.isEmpty()) {
            return new PurchaseOutcome(PurchaseResult.FAILED, offer, balance, remainingBefore);
        }
        if (offer.price() > 0L && !attendance.trySpendCoins(playerId, offer.price())) {
            long updated = attendance.getBalance(playerId);
            return new PurchaseOutcome(PurchaseResult.INSUFFICIENT_COINS, offer, updated, remainingBefore);
        }
        boolean delivered;
        try {
            delivered = attendance.grantItemsSafely(player, stacks, "trader:" + offer.id());
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "유랑 상인 아이템 지급 실패: " + offer.id(), ex);
            delivered = false;
        }
        if (!delivered) {
            if (offer.price() > 0L) {
                try {
                    attendance.addCoins(playerId, player.getName(), offer.price(), "trader-refund");
                } catch (RuntimeException ignored) {
                    // 환불 실패 로그는 RoyCore 가 남깁니다.
                }
            }
            return new PurchaseOutcome(PurchaseResult.FAILED, offer, attendance.getBalance(playerId), remainingBefore);
        }
        cur.recordPurchase(playerId, offer.id());
        int remaining = Math.max(0, offer.limit() - cur.purchased(playerId, offer.id()));
        return new PurchaseOutcome(PurchaseResult.SUCCESS, offer, attendance.getBalance(playerId), remaining);
    }

    private static long balanceOf(UUID playerId) {
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        AttendanceService attendance = core == null ? null : core.getAttendanceService();
        return attendance == null ? 0L : attendance.getBalance(playerId);
    }

    // ------------------------------------------------------------------
    // 엔티티 상호작용 (바닐라 거래창 차단 → 커스텀 GUI)
    // ------------------------------------------------------------------

    /** PDC 태그로 우리 유랑 상인인지 판별. */
    public static boolean isTraderEntity(Entity entity) {
        if (entity == null) {
            return false;
        }
        try {
            String tag = entity.getPersistentDataContainer().get(PDC_TRADER_TAG, PersistentDataType.STRING);
            return TAG_VALUE.equals(tag);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (!isTraderEntity(event.getRightClicked())) {
            return;
        }
        event.setCancelled(true);
        handleInteract(event.getPlayer(), event.getRightClicked(), event.getHand());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent event) {
        if (!isTraderEntity(event.getRightClicked())) {
            return;
        }
        event.setCancelled(true);
        handleInteract(event.getPlayer(), event.getRightClicked(), event.getHand());
    }

    private void handleInteract(Player player, Entity clicked, EquipmentSlot hand) {
        if (player == null || clicked == null) {
            return;
        }
        if (hand != null && hand != EquipmentSlot.HAND) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastOpenAt.get(player.getUniqueId());
        if (last != null && now - last < 250L) {
            return;
        }
        lastOpenAt.put(player.getUniqueId(), now);
        ActiveTrader cur = active;
        if (cur == null || !cur.entityId().equals(clicked.getUniqueId())) {
            Msg.send(player, plugin, "trader-gone", Map.of());
            return;
        }
        TraderGui gui = plugin.traderGui();
        if (gui != null) {
            gui.open(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onEntityDamage(EntityDamageEvent event) {
        if (isTraderEntity(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        lastOpenAt.remove(event.getPlayer().getUniqueId());
    }
}
