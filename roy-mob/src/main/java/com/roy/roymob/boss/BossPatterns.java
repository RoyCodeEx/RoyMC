package com.roy.roymob.boss;

import com.roy.roymob.RoyMobPlugin;
import com.roy.roymob.boss.BossManager.ActiveBoss;
import com.roy.roymob.config.MobConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/**
 * 보스 4종 패턴 — 각 보스 핵심 패턴 3개(순환) + 최종 페이즈(HP ≤ 30%) 강화 패턴.
 *
 * <p><b>지형 영구 파괴/변경/화재 금지 원칙</b>: 이 클래스는 블록을 설치/파괴/점화하지 않습니다.
 * 낙뢰는 {@code strikeLightningEffect}(연출 전용 — 불 번짐·블록 피해 없음), 붕괴/빙결은 파티클과
 * 임시 넉백/둔화만 사용합니다. 암석 투척의 FallingBlock 은 착지 시 {@code EntityChangeBlockEvent}를
 * 취소(BossListener)해 블록을 남기지 않습니다.</p>
 */
public final class BossPatterns {
    private final RoyMobPlugin plugin;
    private final MobConfig config;
    private final BossManager manager;

    public BossPatterns(RoyMobPlugin plugin, MobConfig config, BossManager manager) {
        this.plugin = plugin;
        this.config = config;
        this.manager = manager;
    }

    public void run(ActiveBoss b, int index) {
        if (b == null || !manager.isActive(b)) {
            return;
        }
        switch (b.type) {
            case IGNIS -> runIgnis(b, index);
            case GIGANTOS -> runGigantos(b, index);
            case RAGNAR -> runRagnar(b, index);
            case NIVEA -> runNivea(b, index);
        }
        if (b.finalPhase) {
            try {
                runFinalPhase(b);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "최종 페이즈 패턴 오류: " + b.type.id(), ex);
            }
        }
    }

    // ==================================================================
    // 공통 헬퍼
    // ==================================================================

    private double radius(ActiveBoss b, double base) {
        double r = base;
        if (b.finalPhase && b.type == BossType.IGNIS) {
            r *= config.finalRadiusFactor(); // 이그니스 최종 페이즈 "공격 범위 증가"
        }
        return r;
    }

    private void damage(Player p, ActiveBoss b, double base) {
        if (p == null || p.isDead() || !p.isOnline()) {
            return;
        }
        GameMode mode = p.getGameMode();
        if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) {
            return;
        }
        double amount = base * config.damageMultiplier() * b.attackScale(config) * b.patternDamageScale(config);
        try {
            p.damage(amount, b.entity);
        } catch (RuntimeException ex) {
            try {
                p.damage(amount);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    private void slow(Player p, int ticks, int amplifier) {
        if (p == null || p.isDead()) {
            return;
        }
        try {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, amplifier));
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    private void knockback(Location center, Player p, double strength, double vertical) {
        if (p == null || center == null) {
            return;
        }
        try {
            Vector v = p.getLocation().toVector().subtract(center.toVector());
            v.setY(0);
            if (v.lengthSquared() < 0.01) {
                v = new Vector(0.1, 0, 0.1);
            }
            v.normalize().multiply(strength).setY(vertical);
            p.setVelocity(p.getVelocity().add(v));
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    private void play(World world, Location loc, Sound sound, float volume, float pitch) {
        if (world == null || loc == null) {
            return;
        }
        try {
            world.playSound(loc, sound, volume, pitch);
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    /** 원형 링 파티클 (장판 예고/범위 표시용 — 블록 변화 없음). */
    private void ring(Location center, double r, Color color, Particle extra) {
        if (center == null || center.getWorld() == null) {
            return;
        }
        World world = center.getWorld();
        int points = Math.max(12, (int) Math.round(r * 6));
        for (int i = 0; i < points; i++) {
            double a = (Math.PI * 2 * i) / points;
            Location at = center.clone().add(Math.cos(a) * r, 0.15, Math.sin(a) * r);
            try {
                if (color != null) {
                    world.spawnParticle(Particle.DUST, at, 1, 0.0, 0.0, 0.0, 0.0,
                            new Particle.DustOptions(color, 1.2f));
                }
                if (extra != null) {
                    world.spawnParticle(extra, at, 1, 0.05, 0.05, 0.05, 0.0);
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    /** 장판 예고: telegraph-ticks 동안 링을 반복 표시한 뒤 onTrigger 실행. */
    private void telegraph(ActiveBoss b, Location center, double r, Color color, Particle extra, Runnable onTrigger) {
        if (center == null || center.getWorld() == null) {
            return;
        }
        int duration = (int) Math.max(1L, config.telegraphTicks());
        int period = 5;
        int steps = Math.max(1, duration / period);
        final int[] n = {0};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (n[0] >= steps || !manager.isActive(b)) {
                if (task[0] != null) {
                    task[0].cancel();
                }
                return;
            }
            ring(center, r, color, extra);
            n[0]++;
        }, 0L, period);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (task[0] != null) {
                task[0].cancel();
            }
            try {
                onTrigger.run();
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "보스 패턴 발동 오류: " + b.type.id(), ex);
            }
        }, duration);
    }

    private void drawLine(World world, Location from, Location to) {
        if (world == null || from == null || to == null || !world.equals(from.getWorld()) || !world.equals(to.getWorld())) {
            return;
        }
        double dist = from.distance(to);
        if (dist < 0.5) {
            return;
        }
        int steps = Math.min(40, (int) Math.ceil(dist / 0.5));
        Color line = Color.fromRGB(124, 232, 255);
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            Location at = new Location(world,
                    from.getX() + (to.getX() - from.getX()) * t,
                    from.getY() + (to.getY() - from.getY()) * t,
                    from.getZ() + (to.getZ() - from.getZ()) * t);
            try {
                world.spawnParticle(Particle.ELECTRIC_SPARK, at, 2, 0.08, 0.08, 0.08, 0.02);
                world.spawnParticle(Particle.DUST, at, 1, 0.0, 0.0, 0.0, 0.0, new Particle.DustOptions(line, 0.9f));
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    // ==================================================================
    // 1) 염화의 군주 이그니스 (화염)
    //    핵심 패턴: 장판 예고 후 화염 파동 · 용암 분출 · 광역 화염
    //    최종 페이즈: 전신 발화 + 공격 범위 증가
    // ==================================================================

    private void runIgnis(ActiveBoss b, int index) {
        World world = b.entity.getWorld();
        Location bossLoc = b.entity.getLocation();
        Color orange = Color.fromRGB(255, 120, 30);
        Color red = Color.fromRGB(220, 40, 20);
        switch (index) {
            case 0 -> { // 장판 예고 후 화염 파동
                Player t = manager.nearestPlayer(bossLoc, 40.0);
                Location center = t != null ? t.getLocation().clone() : bossLoc.clone();
                double r = radius(b, config.patternRadius("flame-wave", 6.0));
                telegraph(b, center, r, orange, Particle.FLAME, () -> {
                    if (!manager.isActive(b)) {
                        return;
                    }
                    World w = center.getWorld();
                    if (w == null) {
                        return;
                    }
                    for (Player p : manager.playersNear(center, r)) {
                        damage(p, b, config.patternValue("flame-wave-damage", 10.5));
                    }
                    Location c = center.clone().add(0, 0.5, 0);
                    w.spawnParticle(Particle.FLAME, c, 70, r / 2.0, 0.4, r / 2.0, 0.02);
                    w.spawnParticle(Particle.SOUL_FIRE_FLAME, c, 24, r / 2.5, 0.3, r / 2.5, 0.02);
                    w.spawnParticle(Particle.LAVA, center.clone().add(0, 0.4, 0), 12, r / 2.5, 0.1, r / 2.5, 0.0);
                    play(w, center, Sound.ENTITY_BLAZE_SHOOT, 1.0f, 1.0f);
                    play(w, center, Sound.ITEM_FIRECHARGE_USE, 0.9f, 0.9f);
                });
            }
            case 1 -> { // 용암 분출 파티클/화염 장판 — 4곳 예고 후 분출 (블록 설치 없음)
                List<Location> spots = new ArrayList<>();
                for (Player p : manager.playersNear(bossLoc, 20.0)) {
                    if (spots.size() < 3) {
                        spots.add(p.getLocation().clone());
                    }
                }
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                while (spots.size() < 4) {
                    double a = rng.nextDouble() * Math.PI * 2;
                    double d = 3.0 + rng.nextDouble() * 5.0;
                    spots.add(bossLoc.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d));
                }
                double r = radius(b, config.patternRadius("eruption", 3.5));
                for (Location spot : spots) {
                    telegraph(b, spot, r, orange, Particle.SMALL_FLAME, () -> {
                        if (!manager.isActive(b)) {
                            return;
                        }
                        World w = spot.getWorld();
                        if (w == null) {
                            return;
                        }
                        for (Player p : manager.playersNear(spot, r)) {
                            damage(p, b, config.patternValue("eruption-damage", 6.5));
                        }
                        w.spawnParticle(Particle.LAVA, spot.clone().add(0, 0.3, 0), 18, 1.0, 0.2, 1.0, 0.0);
                        w.spawnParticle(Particle.FLAME, spot.clone().add(0, 0.2, 0), 40, 1.0, 1.4, 1.0, 0.03);
                        play(w, spot, Sound.BLOCK_FIRE_AMBIENT, 1.0f, 1.2f);
                    });
                }
            }
            default -> { // 광역 화염 — 보스 중심 큰 원
                double r = radius(b, config.patternRadius("inferno", 8.0));
                telegraph(b, bossLoc, r, red, Particle.FLAME, () -> {
                    if (!manager.isActive(b)) {
                        return;
                    }
                    World w = bossLoc.getWorld();
                    if (w == null) {
                        return;
                    }
                    for (Player p : manager.playersNear(bossLoc, r)) {
                        damage(p, b, config.patternValue("inferno-damage", 13.0));
                        try {
                            p.setFireTicks(Math.max(p.getFireTicks(), 60));
                        } catch (RuntimeException ignored) {
                            // 무시
                        }
                    }
                    Location c = bossLoc.clone().add(0, 1.0, 0);
                    w.spawnParticle(Particle.FLAME, c, 120, r / 2.5, 1.0, r / 2.5, 0.04);
                    w.spawnParticle(Particle.SOUL_FIRE_FLAME, c, 40, r / 3.0, 0.8, r / 3.0, 0.03);
                    play(w, bossLoc, Sound.ENTITY_BLAZE_SHOOT, 1.2f, 0.8f);
                    play(w, bossLoc, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.3f);
                });
            }
        }
    }

    // ==================================================================
    // 2) 대지의 거신 기간토스 (대지)
    //    핵심 패턴: 지면 강타 · 암석 투척 · 지진파 넉백
    //    최종 페이즈: 지형 붕괴 파티클/임시 연출만(영구 블록 파괴 OFF) + 공격 속도 증가(주기 감소)
    // ==================================================================

    private void runGigantos(ActiveBoss b, int index) {
        World world = b.entity.getWorld();
        Location bossLoc = b.entity.getLocation();
        Color amber = Color.fromRGB(210, 170, 90);
        switch (index) {
            case 0 -> { // 지면 강타 — 예고 후 강타 + 넉백
                double r = radius(b, config.patternRadius("ground-slam", 5.0));
                telegraph(b, bossLoc, r, amber, Particle.CRIT, () -> {
                    if (!manager.isActive(b)) {
                        return;
                    }
                    World w = bossLoc.getWorld();
                    if (w == null) {
                        return;
                    }
                    for (Player p : manager.playersNear(bossLoc, r)) {
                        damage(p, b, config.patternValue("ground-slam-damage", 13.0));
                        knockback(bossLoc, p, 1.1, 0.5);
                    }
                    w.spawnParticle(Particle.BLOCK, bossLoc.clone().add(0, 0.3, 0), 60, r / 2.2, 0.2, r / 2.2, 0.0,
                            Material.STONE.createBlockData());
                    w.spawnParticle(Particle.EXPLOSION, bossLoc.clone().add(0, 0.5, 0), 3, 1.5, 0.2, 1.5, 0.0);
                    w.spawnParticle(Particle.LARGE_SMOKE, bossLoc.clone().add(0, 0.3, 0), 14, r / 3.0, 0.2, r / 3.0, 0.01);
                    play(w, bossLoc, Sound.ENTITY_IRON_GOLEM_STEP, 1.2f, 0.5f);
                    play(w, bossLoc, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.7f);
                });
            }
            case 1 -> { // 암석 투척 — 위에서 떨어지는 돌 3개 (착지 블록 설치 취소 · 피해만)
                Player t = manager.nearestPlayer(bossLoc, 40.0);
                Location target = t != null ? t.getLocation().clone() : bossLoc.clone().add(4, 0, 4);
                target.setY(bossLoc.getY());
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                for (int i = 0; i < 3; i++) {
                    double dx = i == 0 ? 0.0 : (rng.nextDouble() * 4.0 - 2.0);
                    double dz = i == 0 ? 0.0 : (rng.nextDouble() * 4.0 - 2.0);
                    Location spawn = target.clone().add(dx, 9.0, dz);
                    try {
                        FallingBlock fb = world.spawnFallingBlock(spawn, Material.STONE.createBlockData());
                        fb.setDropItem(false);
                        fb.setCancelDrop(true);
                        fb.setHurtEntities(false);
                        fb.setGravity(true);
                        fb.getPersistentDataContainer().set(BossKeys.PDC_MOB_FALLING, PersistentDataType.STRING, b.type.id());
                        manager.trackFallingBlock(fb.getUniqueId());
                    } catch (RuntimeException ex) {
                        plugin.getLogger().fine("암석 투척 낙하 블록 실패: " + ex.getMessage());
                    }
                }
                double r = radius(b, config.patternRadius("rock-throw", 3.0));
                ring(target, r, amber, null);
                final Location impact = target.clone();
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!manager.isActive(b)) {
                        return;
                    }
                    World w = impact.getWorld();
                    if (w == null) {
                        return;
                    }
                    for (Player p : manager.playersNear(impact, r)) {
                        damage(p, b, config.patternValue("rock-throw-damage", 9.0));
                    }
                    w.spawnParticle(Particle.BLOCK, impact.clone().add(0, 0.3, 0), 40, 1.2, 0.2, 1.2, 0.0,
                            Material.STONE.createBlockData());
                    w.spawnParticle(Particle.LARGE_SMOKE, impact.clone().add(0, 0.4, 0), 10, 1.0, 0.2, 1.0, 0.01);
                    play(w, impact, Sound.BLOCK_DEEPSLATE_BREAK, 1.2f, 0.6f);
                    play(w, impact, Sound.ENTITY_IRON_GOLEM_HURT, 0.7f, 0.6f);
                }, 24L);
            }
            default -> { // 지진파 넉백 — 예고 후 확장 고리 + 넉백
                double r = radius(b, config.patternRadius("quake", 7.0));
                Location center = bossLoc.clone();
                telegraph(b, center, r, amber, null, () -> {
                    if (!manager.isActive(b)) {
                        return;
                    }
                    World w = center.getWorld();
                    if (w == null) {
                        return;
                    }
                    for (Player p : manager.playersNear(center, r)) {
                        damage(p, b, config.patternValue("quake-damage", 9.0));
                        knockback(center, p, 1.4, 0.55);
                    }
                    w.spawnParticle(Particle.BLOCK, center.clone().add(0, 0.2, 0), 50, r / 2.2, 0.1, r / 2.2, 0.0,
                            Material.STONE.createBlockData());
                    for (int step = 1; step <= 3; step++) {
                        final int s = step;
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (!manager.isActive(b)) {
                                return;
                            }
                            ring(center, r * s / 3.0, amber, Particle.CRIT);
                            play(center.getWorld(), center, Sound.ENTITY_IRON_GOLEM_STEP, 0.9f, 0.4f + 0.1f * s);
                        }, 4L * step);
                    }
                });
            }
        }
    }

    // ==================================================================
    // 3) 뇌신 라그나르 (번개)
    //    핵심 패턴: 연쇄 번개 · 장판 예고 낙뢰 · 폭풍 소환
    //    최종 페이즈: 전장 다중 낙뢰 패턴 (모두 strikeLightningEffect — 지형 화재 OFF)
    // ==================================================================

    private void runRagnar(ActiveBoss b, int index) {
        World world = b.entity.getWorld();
        Location bossLoc = b.entity.getLocation();
        Color sky = Color.fromRGB(124, 232, 255);
        switch (index) {
            case 0 -> { // 연쇄 번개
                List<Player> near = manager.playersNear(bossLoc, 24.0);
                near.sort(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(bossLoc)));
                if (near.isEmpty()) {
                    for (int i = 0; i < 3; i++) {
                        Location at = bossLoc.clone().add((i - 1) * 3.0, 0, (i % 2 == 0 ? 2 : -2));
                        world.strikeLightningEffect(at);
                        world.spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, 1, 0), 20, 0.4, 0.8, 0.4, 0.05);
                    }
                    play(world, bossLoc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f, 1.2f);
                    return;
                }
                int count = Math.min(4, near.size());
                double dmg = config.patternValue("chain-lightning-damage", 9.0);
                Location prev = b.entity.getEyeLocation();
                for (int i = 0; i < count; i++) {
                    Player p = near.get(i);
                    Location loc = p.getLocation().clone();
                    drawLine(world, prev, loc.clone().add(0, 1.0, 0));
                    world.strikeLightningEffect(loc);
                    world.spawnParticle(Particle.ELECTRIC_SPARK, loc.clone().add(0, 1.0, 0), 20, 0.4, 0.8, 0.4, 0.05);
                    damage(p, b, dmg * Math.pow(0.85, i));
                    prev = loc;
                }
                play(world, bossLoc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.8f, 1.2f);
            }
            case 1 -> { // 장판 예고 낙뢰 (지형 화재 OFF · strikeLightningEffect + 파티클)
                Player t = manager.nearestPlayer(bossLoc, 40.0);
                Location center = t != null ? t.getLocation().clone() : bossLoc.clone().add(4, 0, 0);
                double r = radius(b, config.patternRadius("thunder-field", 4.0));
                telegraph(b, center, r, sky, Particle.ELECTRIC_SPARK, () -> {
                    if (!manager.isActive(b)) {
                        return;
                    }
                    World w = center.getWorld();
                    if (w == null) {
                        return;
                    }
                    w.strikeLightningEffect(center);
                    for (Player p : manager.playersNear(center, r)) {
                        damage(p, b, config.patternValue("thunder-field-damage", 12.0));
                    }
                    w.spawnParticle(Particle.ELECTRIC_SPARK, center.clone().add(0, 0.5, 0), 60, r / 2.2, 0.6, r / 2.2, 0.08);
                    play(w, center, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 1.0f, 1.0f);
                });
            }
            default -> { // 폭풍 소환 — 3회 펄스
                double r = radius(b, config.patternRadius("storm", 8.0));
                double dmg = config.patternValue("storm-damage", 5.0);
                Location center = bossLoc.clone();
                for (int i = 0; i < 3; i++) {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!manager.isActive(b)) {
                            return;
                        }
                        World w = center.getWorld();
                        if (w == null) {
                            return;
                        }
                        w.spawnParticle(Particle.CLOUD, center.clone().add(0, 2.0, 0), 40, r / 2.5, 0.5, r / 2.5, 0.02);
                        w.spawnParticle(Particle.ELECTRIC_SPARK, center.clone().add(0, 1.5, 0), 40, r / 2.5, 0.8, r / 2.5, 0.08);
                        w.spawnParticle(Particle.GUST, center.clone().add(0, 1.0, 0), 20, r / 2.5, 0.4, r / 2.5, 0.0);
                        for (Player p : manager.playersNear(center, r)) {
                            damage(p, b, dmg);
                            slow(p, 20, 0);
                        }
                        play(w, center, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.6f, 1.4f);
                    }, 10L * i);
                }
            }
        }
    }

    // ==================================================================
    // 4) 설원의 여왕 니베아 (얼음)
    //    핵심 패턴: 얼음 창 투사체 · 빙결 지대 예고 · 눈보라 슬로우
    //    최종 페이즈: 전장 빙결 임시 연출만(영구 블록 변경 OFF) + 광역 빙결
    // ==================================================================

    private void runNivea(ActiveBoss b, int index) {
        World world = b.entity.getWorld();
        Location bossLoc = b.entity.getLocation();
        Color ice = Color.fromRGB(186, 230, 253);
        switch (index) {
            case 0 -> { // 얼음 창 투사체 — 3발 부채꼴 Snowball
                Player t = manager.nearestPlayer(bossLoc, 40.0);
                Location origin = b.entity.getEyeLocation();
                Location aim = t != null ? t.getLocation().clone().add(0, 1.0, 0)
                        : bossLoc.clone().add(bossLoc.getDirection().clone().multiply(6)).add(0, 1, 0);
                Vector dir = aim.toVector().subtract(origin.toVector());
                if (dir.lengthSquared() < 0.01) {
                    dir = new Vector(0, 0, 1);
                }
                dir.normalize();
                for (int k = -1; k <= 1; k++) {
                    Vector v = dir.clone();
                    if (k != 0) {
                        v.add(new Vector(-dir.getZ(), 0, dir.getX()).multiply(0.12 * k)).normalize();
                    }
                    try {
                        Snowball sb = world.spawn(origin.clone().add(v.clone().multiply(1.2)), Snowball.class);
                        sb.setShooter(b.entity);
                        sb.setVelocity(v.multiply(1.7));
                        sb.getPersistentDataContainer().set(BossKeys.PDC_MOB_PROJECTILE, PersistentDataType.STRING, b.type.id());
                        manager.trackProjectile(sb.getUniqueId());
                    } catch (RuntimeException ex) {
                        plugin.getLogger().fine("얼음 창 투사체 실패: " + ex.getMessage());
                    }
                }
                world.spawnParticle(Particle.SNOWFLAKE, origin, 14, 0.2, 0.2, 0.2, 0.04);
                play(world, bossLoc, Sound.ENTITY_BREEZE_SHOOT, 1.0f, 1.2f);
            }
            case 1 -> { // 빙결 지대 예고
                Player t = manager.nearestPlayer(bossLoc, 40.0);
                Location center = t != null ? t.getLocation().clone() : bossLoc.clone().add(4, 0, 0);
                double r = radius(b, config.patternRadius("freeze-zone", 4.0));
                telegraph(b, center, r, ice, Particle.SNOWFLAKE, () -> {
                    if (!manager.isActive(b)) {
                        return;
                    }
                    World w = center.getWorld();
                    if (w == null) {
                        return;
                    }
                    for (Player p : manager.playersNear(center, r)) {
                        damage(p, b, config.patternValue("freeze-zone-damage", 6.5));
                        slow(p, 80, 2);
                    }
                    w.spawnParticle(Particle.SNOWFLAKE, center.clone().add(0, 0.5, 0), 60, r / 2.2, 0.5, r / 2.2, 0.04);
                    w.spawnParticle(Particle.WHITE_ASH, center.clone().add(0, 0.4, 0), 40, r / 2.2, 0.3, r / 2.2, 0.02);
                    play(w, center, Sound.BLOCK_POWDER_SNOW_PLACE, 1.2f, 0.9f);
                    play(w, center, Sound.ENTITY_PLAYER_HURT_FREEZE, 0.8f, 1.0f);
                });
            }
            default -> { // 눈보라 슬로우 — 3회 펄스
                double r = radius(b, config.patternRadius("blizzard", 7.0));
                double dmg = config.patternValue("blizzard-damage", 4.0);
                Location center = bossLoc.clone();
                for (int i = 0; i < 3; i++) {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!manager.isActive(b)) {
                            return;
                        }
                        World w = center.getWorld();
                        if (w == null) {
                            return;
                        }
                        w.spawnParticle(Particle.SNOWFLAKE, center.clone().add(0, 1.5, 0), 60, r / 2.4, 1.0, r / 2.4, 0.05);
                        w.spawnParticle(Particle.WHITE_ASH, center.clone().add(0, 1.0, 0), 40, r / 2.4, 0.6, r / 2.4, 0.03);
                        for (Player p : manager.playersNear(center, r)) {
                            damage(p, b, dmg);
                            slow(p, 60, 0);
                        }
                        play(w, center, Sound.ENTITY_BREEZE_WHIRL, 1.0f, 1.1f);
                    }, 10L * i);
                }
            }
        }
    }

    // ==================================================================
    // 최종 페이즈 추가 패턴 (HP ≤ 30% · 패턴 순환마다 함께 발동)
    // ==================================================================

    private void runFinalPhase(ActiveBoss b) {
        World world = b.entity.getWorld();
        Location loc = b.entity.getLocation();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        switch (b.type) {
            case IGNIS -> { // 전신 발화 + 화염 오라 (범위 증가는 radius() 에서 처리)
                world.spawnParticle(Particle.FLAME, loc.clone().add(0, 1.2, 0), 30, 1.0, 1.4, 1.0, 0.03);
                for (Player p : manager.playersNear(loc, 4.0)) {
                    damage(p, b, 3.0);
                }
            }
            case GIGANTOS -> { // 지형 붕괴 파티클/임시 연출만 — 영구 블록 파괴 없음
                for (int i = 0; i < 6; i++) {
                    double a = rng.nextDouble() * Math.PI * 2;
                    double d = 2.0 + rng.nextDouble() * 6.0;
                    Location at = loc.clone().add(Math.cos(a) * d, 0.2, Math.sin(a) * d);
                    world.spawnParticle(Particle.BLOCK, at, 16, 0.4, 0.1, 0.4, 0.0, Material.STONE.createBlockData());
                    world.spawnParticle(Particle.LARGE_SMOKE, at, 4, 0.3, 0.2, 0.3, 0.01);
                }
                play(world, loc, Sound.BLOCK_DEEPSLATE_BREAK, 0.8f, 0.5f);
            }
            case RAGNAR -> { // 전장 다중 낙뢰 — strikeLightningEffect 만 사용
                List<Location> strikes = new ArrayList<>();
                for (Player p : manager.playersNear(loc, 24.0)) {
                    Location base = p.getLocation().clone();
                    for (int i = 0; i < 3; i++) {
                        double a = rng.nextDouble() * Math.PI * 2;
                        double d = 2.0 + rng.nextDouble() * 4.0;
                        strikes.add(base.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d));
                    }
                }
                while (strikes.size() < 6) {
                    double a = rng.nextDouble() * Math.PI * 2;
                    double d = 3.0 + rng.nextDouble() * 8.0;
                    strikes.add(loc.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d));
                }
                for (Location s : strikes) {
                    world.strikeLightningEffect(s);
                    world.spawnParticle(Particle.ELECTRIC_SPARK, s.clone().add(0, 1.0, 0), 16, 0.4, 0.8, 0.4, 0.06);
                    for (Player p : manager.playersNear(s, 2.0)) {
                        damage(p, b, 6.0);
                    }
                }
                play(world, loc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.9f, 1.1f);
            }
            case NIVEA -> { // 전장 빙결 임시 연출만 + 광역 빙결 (블록 변경 없음)
                double r = radius(b, 11.0);
                ring(loc, r, Color.fromRGB(186, 230, 253), Particle.SNOWFLAKE);
                world.spawnParticle(Particle.SNOWFLAKE, loc.clone().add(0, 1.5, 0), 80, r / 2.6, 1.2, r / 2.6, 0.05);
                world.spawnParticle(Particle.WHITE_ASH, loc.clone().add(0, 1.0, 0), 40, r / 2.6, 0.8, r / 2.6, 0.03);
                for (Player p : manager.playersNear(loc, r)) {
                    damage(p, b, 4.0);
                    slow(p, 80, 1);
                }
                play(world, loc, Sound.ENTITY_PLAYER_HURT_FREEZE, 0.9f, 1.0f);
            }
        }
    }
}
