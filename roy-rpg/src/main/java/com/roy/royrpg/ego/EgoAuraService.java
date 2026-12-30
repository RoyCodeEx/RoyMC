package com.roy.royrpg.ego;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.10.3 → 0.12.0 에고 무기 5종 강화 단계별 오라 — RoyVisual 없이도 바로 체감되는 가벼운 파티클 스케줄러.
 *
 * <ul>
 *   <li><b>적염도(화염)</b> — 0~2강 4펄스마다 {@code SMALL_FLAME} · 3~4강 {@code FLAME}+주황 DUST ·
 *       5강 금빛→붉은 {@code DUST_COLOR_TRANSITION}+{@code FLAME}+3펄스마다 {@code LAVA} [0.10.3 그대로]</li>
 *   <li><b>천뢰부(번개)</b> — 0~2강 잔전기({@code ELECTRIC_SPARK}) · 3~4강 {@code ELECTRIC_SPARK}+파란 DUST ·
 *       5강 밝은 청백 전이({@code #7CE8FF→#FFFFFF}) + 3펄스마다 {@code END_ROD}</li>
 *   <li><b>빙월궁(냉기)</b> — 0~2강 가끔 {@code SNOWFLAKE} · 3~4강 {@code SNOWFLAKE}+하늘 DUST ·
 *       5강 흰→얼음 전이({@code #FFFFFF→#7CC8FF}) + 3펄스마다 {@code END_ROD}</li>
 *   <li><b>진천(강철)</b> — 0~2강 가끔 강철/백금 DUST · 3~4강 금빛 DUST+{@code CRIT} ·
 *       5강 백금→금빛 전이({@code #E5E4E2→#FFD700}) + {@code CRIT} + 3펄스마다 {@code END_ROD}</li>
 *   <li><b>갓이터(어둠)</b> — 0~2강 가끔 {@code SMOKE} · 3~4강 {@code SMOKE}+보라 DUST ·
 *       5강 보라→흑색 전이({@code #7C3AED→#111827}) + {@code SMOKE} + 3펄스마다 {@code SCULK_SOUL}</li>
 * </ul>
 *
 * <p>메인핸드에 에고 무기를 든 온라인 플레이어만 처리하며, 높이는 발~손/어깨(0.9~1.4)로 낮춰
 * 1인칭 시야를 가리지 않습니다. 간격 기본 10틱(0.5초), config {@code ego.weapons.<id>.aura.enabled}
 * (기본 true) · {@code aura.interval-ticks}(기본 10)로 조절합니다. glint는 0~2강 OFF · 3강 이상 ON.</p>
 */
public final class EgoAuraService {
    /** 0~2강: 이 펄스 주기마다 1개 (10틱 간격이면 약 2초에 1번). */
    public static final int LOW_TIER_INTERVAL = 4;
    /** 0.10.3 호환 별칭. */
    public static final int LOW_TIER_FLAME_INTERVAL = LOW_TIER_INTERVAL;
    /** 5강: 이 펄스 주기마다 END_ROD/LAVA 1개 (10틱 간격이면 약 1.5초에 1번). */
    public static final int MAX_TIER_ACCENT_INTERVAL = 3;
    public static final int MAX_TIER_LAVA_INTERVAL = MAX_TIER_ACCENT_INTERVAL;

    private static final Color DUST_ORANGE = Color.fromRGB(0xFF8C28);
    private static final Color DUST_GOLD = Color.fromRGB(0xFFE6B4);
    private static final Color DUST_RED = Color.fromRGB(0xDC2626);

    private static final Color THUNDER_CYAN = Color.fromRGB(0x7CE8FF);
    private static final Color THUNDER_BLUE = Color.fromRGB(0x3B82F6);
    private static final Color THUNDER_WHITE = Color.fromRGB(0xFFFFFF);

    private static final Color FROST_LIGHT = Color.fromRGB(0x9BD9FF);
    private static final Color FROST_ICE = Color.fromRGB(0x7CC8FF);
    private static final Color FROST_WHITE = Color.fromRGB(0xFFFFFF);

    private static final Color STEEL_SILVER = Color.fromRGB(0xC7CCD1);
    private static final Color STEEL_GOLD = Color.fromRGB(0xD4AF37);
    private static final Color STEEL_PLATINUM = Color.fromRGB(0xE5E4E2);
    private static final Color STEEL_BRIGHT_GOLD = Color.fromRGB(0xFFD700);

    private static final Color DARK_VIOLET = Color.fromRGB(0x7C3AED);
    private static final Color DARK_BLACK = Color.fromRGB(0x111827);
    private static final Color DARK_PURPLE = Color.fromRGB(0x5B21B6);

    private final RoyRPGPlugin plugin;
    private final EgoService ego;
    private BukkitTask task;
    private long pulse;
    private long emittedTotal;

    public EgoAuraService(RoyRPGPlugin plugin, EgoService ego) {
        this.plugin = plugin;
        this.ego = ego;
    }

    /** 설정된 간격(기본 10틱)으로 오라 스케줄러를 시작합니다. 이미 실행 중이면 재시작합니다. */
    public void start() {
        stop();
        long interval = plugin.rpgConfig().egoAuraIntervalTicks(RpgConfig.EGO_FLAME_SWORD);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    /** 설정 리로드 후 간격을 다시 읽어 재시작합니다. */
    public void restart() {
        start();
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public boolean isRunning() {
        return task != null;
    }

    public long intervalTicks() {
        return plugin.rpgConfig().egoAuraIntervalTicks(RpgConfig.EGO_FLAME_SWORD);
    }

    /** 지금까지 스폰한 파티클 호출 횟수(테스트·진단용). */
    public long emittedTotal() {
        return emittedTotal;
    }

    /** 스케줄러 1펄스 — 메인핸드에 에고 무기를 든 온라인 플레이어만 처리합니다. 예외는 로그만 남기고 계속합니다. */
    public void tick() {
        pulse++;
        try {
            if (!plugin.rpgConfig().egoEnabled()) {
                return;
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                try {
                    pulseFor(player, pulse);
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("에고 오라 처리 중 오류(" + player.getName() + "): " + ex.getMessage());
                }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("에고 오라 처리 중 오류: " + ex.getMessage());
        }
    }

    /**
     * 플레이어 1명의 오라 1펄스 출력 (테스트에서 직접 호출 가능).
     * 메인핸드가 에고 무기가 아니거나 오라가 꺼져 있으면 0을 반환합니다.
     *
     * @return 이번 펄스에 스폰한 파티클 호출 횟수
     */
    public int pulseFor(Player player, long pulseIndex) {
        if (player == null || player.isDead() || !player.isOnline()) {
            return 0;
        }
        RpgConfig cfg = plugin.rpgConfig();
        if (!cfg.egoEnabled()) {
            return 0;
        }
        ItemStack hand = player.getInventory() == null ? null : player.getInventory().getItemInMainHand();
        if (!ego.items().isEgoWeapon(hand)) {
            return 0;
        }
        String egoId = ego.items().egoId(hand);
        if (egoId == null || !cfg.egoWeaponEnabled(egoId) || !cfg.egoAuraEnabled(egoId)) {
            return 0;
        }
        int level = ego.items().level(hand);
        World world = player.getWorld();
        if (world == null) {
            return 0;
        }
        Location base = player.getLocation();
        int spawned = 0;
        try {
            switch (EgoWeapon.byId(egoId).auraStyle()) {
                case "thunder" -> spawned = thunderAura(world, base, level, pulseIndex);
                case "frost" -> spawned = frostAura(world, base, level, pulseIndex);
                case "steel" -> spawned = steelAura(world, base, level, pulseIndex);
                case "dark" -> spawned = darkAura(world, base, level, pulseIndex);
                default -> spawned = flameAura(world, base, level, pulseIndex);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("에고 오라 파티클 오류: " + ex.getMessage());
            return spawned;
        }
        emittedTotal += spawned;
        return spawned;
    }

    /** 적염도(화염) — 0.10.3 동작 그대로. */
    private int flameAura(World world, Location base, int level, long pulseIndex) {
        int spawned = 0;
        if (level >= 5) {
            // 5강: 짙은 금빛→붉은 먼지 + 불꽃 + 가끔 용암 불티
            world.spawnParticle(Particle.FLAME,
                    base.clone().add(0, 1.05, 0), 2, 0.28, 0.30, 0.28, 0.01);
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                    base.clone().add(0, 0.95, 0), 2, 0.22, 0.25, 0.22, 0.0,
                    new Particle.DustTransition(DUST_GOLD, DUST_RED, 0.85f));
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                    base.clone().add(0, 1.30, 0), 1, 0.18, 0.18, 0.18, 0.0,
                    new Particle.DustTransition(DUST_GOLD, DUST_RED, 0.75f));
            spawned += 3;
            if (pulseIndex % MAX_TIER_ACCENT_INTERVAL == 0) {
                world.spawnParticle(Particle.LAVA,
                        base.clone().add(0, 1.15, 0), 1, 0.15, 0.20, 0.15, 0.0);
                spawned++;
            }
        } else if (level >= 3) {
            // 3~4강: 불꽃 + 주황 먼지 소량
            world.spawnParticle(Particle.FLAME,
                    base.clone().add(0, 1.05, 0), 1, 0.25, 0.28, 0.25, 0.01);
            world.spawnParticle(Particle.DUST,
                    base.clone().add(0, 1.05, 0), 2, 0.22, 0.28, 0.22, 0.0,
                    new Particle.DustOptions(DUST_ORANGE, 0.7f));
            spawned += 2;
        } else if (pulseIndex % LOW_TIER_INTERVAL == 0) {
            // 0~2강: 아주 가끔 SMALL_FLAME 1개
            world.spawnParticle(Particle.SMALL_FLAME,
                    base.clone().add(0, 1.00, 0), 1, 0.22, 0.25, 0.22, 0.0);
            spawned++;
        }
        return spawned;
    }

    /** 천뢰부(번개) — 0~2강 잔전기 · 3~4강 파란 먼지 · 5강 밝은 청백 전이 오라. */
    private int thunderAura(World world, Location base, int level, long pulseIndex) {
        int spawned = 0;
        if (level >= 5) {
            world.spawnParticle(Particle.ELECTRIC_SPARK,
                    base.clone().add(0, 1.05, 0), 2, 0.28, 0.30, 0.28, 0.04);
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                    base.clone().add(0, 0.95, 0), 2, 0.22, 0.25, 0.22, 0.0,
                    new Particle.DustTransition(THUNDER_CYAN, THUNDER_WHITE, 0.85f));
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                    base.clone().add(0, 1.32, 0), 1, 0.18, 0.18, 0.18, 0.0,
                    new Particle.DustTransition(THUNDER_WHITE, THUNDER_CYAN, 0.75f));
            spawned += 3;
            if (pulseIndex % MAX_TIER_ACCENT_INTERVAL == 0) {
                world.spawnParticle(Particle.END_ROD,
                        base.clone().add(0, 1.20, 0), 1, 0.14, 0.20, 0.14, 0.01);
                spawned++;
            }
        } else if (level >= 3) {
            world.spawnParticle(Particle.ELECTRIC_SPARK,
                    base.clone().add(0, 1.05, 0), 1, 0.25, 0.28, 0.25, 0.03);
            world.spawnParticle(Particle.DUST,
                    base.clone().add(0, 1.05, 0), 2, 0.22, 0.28, 0.22, 0.0,
                    new Particle.DustOptions(THUNDER_BLUE, 0.7f));
            spawned += 2;
        } else if (pulseIndex % LOW_TIER_INTERVAL == 0) {
            world.spawnParticle(Particle.ELECTRIC_SPARK,
                    base.clone().add(0, 1.00, 0), 1, 0.22, 0.25, 0.22, 0.02);
            spawned++;
        }
        return spawned;
    }

    /** 빙월궁(냉기) — 얼음/하늘/흰 서리 파티클. */
    private int frostAura(World world, Location base, int level, long pulseIndex) {
        int spawned = 0;
        if (level >= 5) {
            world.spawnParticle(Particle.SNOWFLAKE,
                    base.clone().add(0, 1.05, 0), 2, 0.28, 0.30, 0.28, 0.03);
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                    base.clone().add(0, 0.95, 0), 2, 0.22, 0.25, 0.22, 0.0,
                    new Particle.DustTransition(FROST_WHITE, FROST_ICE, 0.85f));
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                    base.clone().add(0, 1.32, 0), 1, 0.18, 0.18, 0.18, 0.0,
                    new Particle.DustTransition(FROST_ICE, FROST_WHITE, 0.75f));
            spawned += 3;
            if (pulseIndex % MAX_TIER_ACCENT_INTERVAL == 0) {
                world.spawnParticle(Particle.END_ROD,
                        base.clone().add(0, 1.20, 0), 1, 0.14, 0.20, 0.14, 0.01);
                spawned++;
            }
        } else if (level >= 3) {
            world.spawnParticle(Particle.SNOWFLAKE,
                    base.clone().add(0, 1.05, 0), 1, 0.25, 0.28, 0.25, 0.02);
            world.spawnParticle(Particle.DUST,
                    base.clone().add(0, 1.05, 0), 2, 0.22, 0.28, 0.22, 0.0,
                    new Particle.DustOptions(FROST_LIGHT, 0.7f));
            spawned += 2;
        } else if (pulseIndex % LOW_TIER_INTERVAL == 0) {
            world.spawnParticle(Particle.SNOWFLAKE,
                    base.clone().add(0, 1.00, 0), 1, 0.22, 0.25, 0.22, 0.02);
            spawned++;
        }
        return spawned;
    }

    /** 진천(강철) — 무속성 강철/백금/금빛 먼지 (강화 단계별 강화). */
    private int steelAura(World world, Location base, int level, long pulseIndex) {
        int spawned = 0;
        if (level >= 5) {
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                    base.clone().add(0, 1.05, 0), 2, 0.22, 0.25, 0.22, 0.0,
                    new Particle.DustTransition(STEEL_PLATINUM, STEEL_BRIGHT_GOLD, 0.85f));
            world.spawnParticle(Particle.CRIT,
                    base.clone().add(0, 1.10, 0), 2, 0.24, 0.28, 0.24, 0.05);
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                    base.clone().add(0, 1.32, 0), 1, 0.18, 0.18, 0.18, 0.0,
                    new Particle.DustTransition(STEEL_BRIGHT_GOLD, STEEL_PLATINUM, 0.75f));
            spawned += 3;
            if (pulseIndex % MAX_TIER_ACCENT_INTERVAL == 0) {
                world.spawnParticle(Particle.END_ROD,
                        base.clone().add(0, 1.20, 0), 1, 0.14, 0.20, 0.14, 0.01);
                spawned++;
            }
        } else if (level >= 3) {
            world.spawnParticle(Particle.DUST,
                    base.clone().add(0, 1.05, 0), 2, 0.22, 0.28, 0.22, 0.0,
                    new Particle.DustOptions(STEEL_GOLD, 0.7f));
            world.spawnParticle(Particle.CRIT,
                    base.clone().add(0, 1.08, 0), 1, 0.20, 0.25, 0.20, 0.04);
            spawned += 2;
        } else if (pulseIndex % LOW_TIER_INTERVAL == 0) {
            world.spawnParticle(Particle.DUST,
                    base.clone().add(0, 1.00, 0), 1, 0.22, 0.25, 0.22, 0.0,
                    new Particle.DustOptions(STEEL_SILVER, 0.6f));
            spawned++;
        }
        return spawned;
    }

    /** 0.12.0 갓이터(어둠) — 검은 연기 + 보라/흑색 먼지 (강화 단계별 강화). */
    private int darkAura(World world, Location base, int level, long pulseIndex) {
        int spawned = 0;
        if (level >= 5) {
            world.spawnParticle(Particle.SMOKE,
                    base.clone().add(0, 1.05, 0), 2, 0.28, 0.30, 0.28, 0.02);
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                    base.clone().add(0, 0.95, 0), 2, 0.22, 0.25, 0.22, 0.0,
                    new Particle.DustTransition(DARK_VIOLET, DARK_BLACK, 0.85f));
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                    base.clone().add(0, 1.32, 0), 1, 0.18, 0.18, 0.18, 0.0,
                    new Particle.DustTransition(DARK_BLACK, DARK_VIOLET, 0.75f));
            spawned += 3;
            if (pulseIndex % MAX_TIER_ACCENT_INTERVAL == 0) {
                world.spawnParticle(Particle.SCULK_SOUL,
                        base.clone().add(0, 1.20, 0), 1, 0.14, 0.20, 0.14, 0.01);
                spawned++;
            }
        } else if (level >= 3) {
            world.spawnParticle(Particle.SMOKE,
                    base.clone().add(0, 1.05, 0), 1, 0.25, 0.28, 0.25, 0.02);
            world.spawnParticle(Particle.DUST,
                    base.clone().add(0, 1.05, 0), 2, 0.22, 0.28, 0.22, 0.0,
                    new Particle.DustOptions(DARK_PURPLE, 0.7f));
            spawned += 2;
        } else if (pulseIndex % LOW_TIER_INTERVAL == 0) {
            world.spawnParticle(Particle.SMOKE,
                    base.clone().add(0, 1.00, 0), 1, 0.22, 0.25, 0.22, 0.01);
            spawned++;
        }
        return spawned;
    }
}
