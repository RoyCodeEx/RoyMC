package com.roy.roymob.field;

import com.roy.roymob.RoyMobPlugin;
import com.roy.roymob.boss.BossManager;
import com.roy.roymob.boss.BossManager.ActiveBoss;
import com.roy.roymob.boss.BossType;
import com.roy.roymob.config.MobConfig;
import com.roy.roymob.util.Msg;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Biome;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/**
 * Frontier 필드 보스 스폰 서비스.
 *
 * <ul>
 *   <li><b>Homestead 절대 금지</b>: {@code allowed-worlds}(기본 Frontier)에 있고 {@code forbidden-worlds}(기본 Homestead)에
 *       없는 월드에서만 스폰합니다(금지 목록 우선).</li>
 *   <li>주기 타이머({@code interval-seconds}, 기본 3600초)마다 근처 플레이어가 있을 때만 1회 시도.</li>
 *   <li>바이옴 가중치로 보스 4종 중 선택 — 매칭 바이옴이 없으면 {@code fallback-random} 으로 랜덤 1종.</li>
 *   <li>동시 활성 필드 보스 상한 {@code max-active}(기본 1).</li>
 *   <li>서버 전체 알림 + 좌표 힌트 공지.</li>
 * </ul>
 */
public final class FieldBossService {
    private final RoyMobPlugin plugin;
    private final MobConfig config;
    private final BossManager bossManager;
    /** 온라인 플레이어 조회 — 자동 검증에서는 가짜 플레이어 목록으로 교체합니다. */
    private volatile Supplier<List<Player>> playerSource = () -> new ArrayList<>(Bukkit.getOnlinePlayers());
    /** 0.3.0: 진(眞) 보스 승격 확률 롤(0.0~1.0) — 자동 검증에서는 고정값으로 교체할 수 있습니다. */
    private volatile java.util.function.DoubleSupplier trueBossRoll = () -> ThreadLocalRandom.current().nextDouble();
    private BukkitTask task;
    private long elapsedSeconds;

    public FieldBossService(RoyMobPlugin plugin, MobConfig config, BossManager bossManager) {
        this.plugin = plugin;
        this.config = config;
        this.bossManager = bossManager;
    }

    public void setPlayerSource(Supplier<List<Player>> source) {
        this.playerSource = source == null ? () -> new ArrayList<>(Bukkit.getOnlinePlayers()) : source;
    }

    /** 0.3.0: 진(眞) 보스 승격 확률 롤 교체(자동 검증용 · null 이면 기본 ThreadLocalRandom). */
    public void setTrueBossRoll(java.util.function.DoubleSupplier roll) {
        this.trueBossRoll = roll == null ? () -> ThreadLocalRandom.current().nextDouble() : roll;
    }

    /** 0.3.0: 필드 보스 1마리를 진(眞) 보스로 승격할지 — field-boss.true-boss-chance(기본 0.15) 확률. */
    public boolean rollTrueBoss() {
        double chance = config.fieldTrueBossChance();
        if (chance <= 0.0) {
            return false;
        }
        if (chance >= 1.0) {
            return true;
        }
        double roll;
        try {
            roll = trueBossRoll.getAsDouble();
        } catch (RuntimeException ex) {
            roll = ThreadLocalRandom.current().nextDouble();
        }
        return roll < chance;
    }

    public void start() {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickSecond, 20L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public boolean isTaskRunning() {
        return task != null && !task.isCancelled();
    }

    /** 테스트용: 경과 시간을 즉시 주기 끝까지 올리고 1회 시도합니다. */
    public boolean triggerNow() {
        elapsedSeconds = 0;
        return attemptFieldSpawn();
    }

    private void tickSecond() {
        if (!config.fieldEnabled()) {
            return;
        }
        elapsedSeconds++;
        if (elapsedSeconds < config.fieldIntervalSeconds()) {
            return;
        }
        elapsedSeconds = 0;
        attemptFieldSpawn();
    }

    // ------------------------------------------------------------------
    // 월드 허용 판정
    // ------------------------------------------------------------------

    public boolean isWorldAllowed(String worldName) {
        if (worldName == null) {
            return false;
        }
        String name = worldName.trim();
        for (String forbidden : config.fieldForbiddenWorlds()) {
            if (forbidden != null && forbidden.trim().equalsIgnoreCase(name)) {
                return false; // Homestead 등 금지 월드 우선 — 절대 스폰 금지
            }
        }
        for (String allowed : config.fieldAllowedWorlds()) {
            if (allowed != null && allowed.trim().equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    public boolean isWorldAllowed(World world) {
        return world != null && isWorldAllowed(world.getName());
    }

    /** 현재 활성 중인 필드 보스 수. */
    public int activeFieldBossCount() {
        int n = 0;
        for (ActiveBoss b : bossManager.snapshot()) {
            if (BossManager.SOURCE_FIELD.equals(b.source)) {
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------
    // 바이옴 가중치 선택
    // ------------------------------------------------------------------

    /** 바이옴(소문자 키) + 날씨로 보스 4종 가중치 계산. 매칭 없으면 모두 0. */
    public Map<BossType, Double> weightsForBiome(String biomeKey, World world) {
        Map<BossType, Double> weights = new LinkedHashMap<>();
        String key = biomeKey == null ? "" : biomeKey.trim().toLowerCase(Locale.ROOT);
        boolean storm = world != null && world.hasStorm();
        boolean thunder = world != null && world.isThundering();
        for (BossType type : BossType.values()) {
            double w = config.bossBiomes(type).contains(key) ? 1.0 : 0.0;
            if (w > 0.0 && type == BossType.RAGNAR) {
                if (thunder) {
                    w *= config.fieldThunderWeightMultiplier();
                } else if (storm) {
                    w *= config.fieldStormWeightMultiplier();
                }
            }
            weights.put(type, w);
        }
        return weights;
    }

    /**
     * 바이옴에 맞는 보스를 가중치로 고릅니다. 매칭 바이옴이 없으면 {@code fallback-random} 이면 랜덤 1종,
     * 아니면 null.
     */
    public BossType pickBossForBiome(String biomeKey, World world) {
        Map<BossType, Double> weights = weightsForBiome(biomeKey, world);
        double total = 0.0;
        for (double w : weights.values()) {
            total += w;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        if (total <= 0.0) {
            if (!config.fieldFallbackRandom()) {
                return null;
            }
            return BossType.values()[rng.nextInt(BossType.values().length)];
        }
        double roll = rng.nextDouble() * total;
        double acc = 0.0;
        for (Map.Entry<BossType, Double> e : weights.entrySet()) {
            acc += e.getValue();
            if (roll < acc) {
                return e.getKey();
            }
        }
        return BossType.values()[0];
    }

    // ------------------------------------------------------------------
    // 필드 스폰 시도
    // ------------------------------------------------------------------

    public boolean attemptFieldSpawn() {
        if (!config.fieldEnabled()) {
            return false;
        }
        int max = config.fieldMaxActive();
        if (activeFieldBossCount() >= max) {
            plugin.getLogger().info(Msg.template(plugin, "field-boss-skipped-max",
                    "필드 보스 상한(max-active={max})에 도달해 이번 주기는 건너뜁니다.")
                    .replace("{max}", String.valueOf(max)));
            return false;
        }
        List<Player> players = new ArrayList<>();
        for (Player p : playerSource.get()) {
            if (p != null && p.isOnline() && p.getWorld() != null && isWorldAllowed(p.getWorld())) {
                players.add(p);
            }
        }
        if (players.isEmpty()) {
            return false; // 허용 월드(Frontier)에 플레이어 없음 — Homestead 등은 절대 스폰 금지
        }
        Player anchor = players.get(ThreadLocalRandom.current().nextInt(players.size()));
        World world = anchor.getWorld();
        double nearby = config.fieldNearbyRadius();
        boolean hasNearby = false;
        for (Player p : players) {
            if (p.getWorld() == world && p.getLocation().distanceSquared(anchor.getLocation()) <= nearby * nearby) {
                hasNearby = true;
                break;
            }
        }
        if (config.fieldRequireNearbyPlayer() && !hasNearby) {
            return false;
        }
        Location spot = findSpot(world, anchor.getLocation());
        if (spot == null) {
            return false;
        }
        String biomeKey = biomeKeyAt(spot);
        BossType type = pickBossForBiome(biomeKey, world);
        if (type == null) {
            return false;
        }
        return spawnFieldBoss(type, spot, biomeKey);
    }

    /** 지정 좌표에 필드 보스 1마리를 소환하고 알림을 보냅니다 — field-boss.true-boss-chance 확률로 진(眞) 보스 승격. */
    public boolean spawnFieldBoss(BossType type, Location spot, String biomeKey) {
        return spawnFieldBoss(type, spot, biomeKey, rollTrueBoss() ? BossManager.TIER_TRUE : BossManager.TIER_NORMAL);
    }

    /** 0.3.0: 등급 지정 필드 보스 소환(자동 검증 · 확률 고정용) — 진(眞) 보스는 서버 전체 특별 경고 알림을 보냅니다. */
    public boolean spawnFieldBoss(BossType type, Location spot, String biomeKey, String tier) {
        if (type == null || spot == null || spot.getWorld() == null) {
            return false;
        }
        World world = spot.getWorld();
        if (!isWorldAllowed(world)) {
            return false; // 이중 방어선 — Homestead 등 금지 월드에서는 절대 소환하지 않음
        }
        String safeTier = BossManager.normalizeTier(tier);
        boolean trueBoss = BossManager.TIER_TRUE.equals(safeTier);
        java.util.UUID uuid = bossManager.spawnBoss(type, spot, config.fieldMultiplier(), BossManager.SOURCE_FIELD, true, safeTier);
        if (uuid == null) {
            return false;
        }
        plugin.getLogger().info(Msg.template(plugin, "field-boss-spawn-log",
                        "필드 보스 스폰: {boss} world={world} x={x} y={y} z={z} biome={biome}")
                .replace("{boss}", type.id() + (trueBoss ? " (tier=true)" : ""))
                .replace("{world}", world.getName())
                .replace("{x}", String.valueOf(spot.getBlockX()))
                .replace("{y}", String.valueOf(spot.getBlockY()))
                .replace("{z}", String.valueOf(spot.getBlockZ()))
                .replace("{biome}", biomeKey == null ? "?" : biomeKey));
        if (config.fieldAnnounce()) {
            String bossPlain = Msg.plain(config.bossName(type, trueBoss), Map.of());
            String tpl;
            if (trueBoss) {
                // 0.3.0: 진(眞) 보스 승격 — 서버 전체 특별 경고 알림
                if (config.fieldAnnounceCoordinates()) {
                    tpl = Msg.template(plugin, "field-true-boss-spawn",
                            "<gradient:#c084fc:#7c3aed><bold>💜 [진] 진(眞) 보스 출현!!</bold></gradient> <white>{boss}</white> <gray>— {world} {x}, {z} 부근</gray> <newline><dark_purple>강력한 보스입니다. 각오하고 도전하세요!</dark_purple>");
                } else {
                    tpl = Msg.template(plugin, "field-true-boss-spawn-hint",
                            "<gradient:#c084fc:#7c3aed><bold>💜 [진] 진(眞) 보스 출현!!</bold></gradient> <white>{boss}</white> <gray>— {world} 어딘가 (좌표 힌트: {hint})</gray>");
                }
            } else if (config.fieldAnnounceCoordinates()) {
                tpl = Msg.template(plugin, "field-boss-spawn",
                        "<gradient:#ef4444:#f59e0b><bold>👹 필드 보스 출현!</bold></gradient> <white>{boss}</white> <gray>— {world} {x}, {z} 부근</gray>");
            } else {
                tpl = Msg.template(plugin, "field-boss-spawn-hint",
                        "<gradient:#ef4444:#f59e0b><bold>👹 필드 보스 출현!</bold></gradient> <white>{boss}</white> <gray>— {world} 어딘가 (좌표 힌트: {hint})</gray>");
            }
            String hint = (spot.getBlockX() / 100 * 100) + "~" + ((spot.getBlockX() / 100 + 1) * 100)
                    + ", " + (spot.getBlockZ() / 100 * 100) + "~" + ((spot.getBlockZ() / 100 + 1) * 100);
            Component msg = Msg.parse(tpl, Map.of(
                    "boss", bossPlain,
                    "world", world.getName(),
                    "x", String.valueOf(spot.getBlockX()),
                    "z", String.valueOf(spot.getBlockZ()),
                    "hint", hint));
            for (Player p : Bukkit.getOnlinePlayers()) {
                try {
                    p.sendMessage(msg);
                    if (trueBoss) {
                        p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_WITHER_SPAWN, 0.9f, 0.8f);
                    }
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        return true;
    }

    /** 플레이어 주변 min~max 거리에서 바닥 위 스폰 좌표를 찾습니다. 실패하면 null. */
    public Location findSpot(World world, Location center) {
        if (world == null || center == null) {
            return null;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double min = config.fieldMinDistance();
        double max = config.fieldMaxDistance();
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = rng.nextDouble() * Math.PI * 2;
            double dist = min + rng.nextDouble() * Math.max(0.0, max - min);
            int x = center.getBlockX() + (int) Math.round(Math.cos(angle) * dist);
            int z = center.getBlockZ() + (int) Math.round(Math.sin(angle) * dist);
            int y = world.getHighestBlockYAt(x, z);
            Block ground = world.getBlockAt(x, y, z);
            Material type = ground.getType();
            if (type.isAir() || type == Material.WATER || type == Material.LAVA || type == Material.POWDER_SNOW) {
                continue;
            }
            if (!ground.isSolid()) {
                continue;
            }
            Block feet = world.getBlockAt(x, y + 1, z);
            Block head = world.getBlockAt(x, y + 2, z);
            if (!feet.isPassable() || !head.isPassable()) {
                continue;
            }
            return new Location(world, x + 0.5, y + 1.0, z + 0.5);
        }
        return null;
    }

    public String biomeKeyAt(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return "?";
        }
        try {
            Biome biome = loc.getWorld().getBiome(loc.getBlockX(), loc.getBlockZ());
            if (biome == null) {
                return "?";
            }
            return biome.getKey().getKey().toLowerCase(Locale.ROOT);
        } catch (RuntimeException ex) {
            return "?";
        }
    }

}
