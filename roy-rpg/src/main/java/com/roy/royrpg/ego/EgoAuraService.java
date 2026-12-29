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
 * 0.10.3 에고 검 강화 단계별 오라 — RoyVisual 없이도 바로 체감되는 가벼운 파티클 스케줄러.
 *
 * <ul>
 *   <li><b>0~2강</b>: 아주 가끔 {@code SMALL_FLAME} 1개 (4펄스마다 1번).</li>
 *   <li><b>3~4강</b>: 매 펄스 {@code FLAME} + 주황 {@code DUST}(#FF8C28) 소량.</li>
 *   <li><b>5강</b>: 매 펄스 {@code FLAME} + 금빛→붉은 {@code DUST_COLOR_TRANSITION}(#FFE6B4→#DC2626),
 *       3펄스마다 {@code LAVA} 불티 1개.</li>
 * </ul>
 *
 * <p>메인핸드에 에고 검을 든 온라인 플레이어만 처리하며, 높이는 발~손/어깨(0.9~1.3)로 낮춰
 * 1인칭 시야를 가리지 않습니다. 간격 기본 10틱(0.5초), config {@code ego.weapons.flame_sword.aura.enabled}
 * (기본 true) · {@code aura.interval-ticks}(기본 10)로 조절합니다.</p>
 */
public final class EgoAuraService {
    /** 0~2강: 이 펄스 주기마다 SMALL_FLAME 1개 (10틱 간격이면 약 2초에 1번). */
    public static final int LOW_TIER_FLAME_INTERVAL = 4;
    /** 5강: 이 펄스 주기마다 LAVA 불티 1개 (10틱 간격이면 약 1.5초에 1번). */
    public static final int MAX_TIER_LAVA_INTERVAL = 3;

    private static final Color DUST_ORANGE = Color.fromRGB(0xFF8C28);
    private static final Color DUST_GOLD = Color.fromRGB(0xFFE6B4);
    private static final Color DUST_RED = Color.fromRGB(0xDC2626);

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

    /** 스케줄러 1펄스 — 메인핸드에 에고 검을 든 온라인 플레이어만 처리합니다. 예외는 로그만 남기고 계속합니다. */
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
     * 메인핸드가 에고 검이 아니거나 오라가 꺼져 있으면 0을 반환합니다.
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
        if (!ego.items().isEgoSword(hand)) {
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
                if (pulseIndex % MAX_TIER_LAVA_INTERVAL == 0) {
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
            } else {
                // 0~2강: 아주 가끔 SMALL_FLAME 1개
                if (pulseIndex % LOW_TIER_FLAME_INTERVAL == 0) {
                    world.spawnParticle(Particle.SMALL_FLAME,
                            base.clone().add(0, 1.00, 0), 1, 0.22, 0.25, 0.22, 0.0);
                    spawned++;
                }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("에고 오라 파티클 오류: " + ex.getMessage());
            return spawned;
        }
        emittedTotal += spawned;
        return spawned;
    }
}
