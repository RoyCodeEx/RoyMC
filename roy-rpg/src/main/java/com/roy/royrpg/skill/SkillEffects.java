package com.roy.royrpg.skill;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.Vector;

/**
 * 0.2.0 스킬·인챈트 이펙트용 순수 Paper API 파티클 헬퍼.
 * 모든 호출은 RuntimeException을 삼켜 파티클 오류가 스킬 발동이나 서버 스레드를 막지 않게 합니다.
 */
public final class SkillEffects {
    private SkillEffects() {
    }

    public static void safe(World world, Particle particle, Location at, int count,
                            double ox, double oy, double oz, double extra) {
        if (world == null || particle == null || at == null) {
            return;
        }
        try {
            world.spawnParticle(particle, at, Math.max(0, count), ox, oy, oz, extra);
        } catch (RuntimeException ignored) {
            // 파티클 데이터 미지원·월드 언로드 등은 게임플레이에 영향을 주지 않습니다.
        }
    }

    public static void safeData(World world, Particle particle, Location at, int count,
                                double ox, double oy, double oz, double extra, Object data) {
        if (world == null || particle == null || at == null || data == null) {
            return;
        }
        try {
            world.spawnParticle(particle, at, Math.max(0, count), ox, oy, oz, extra, data);
        } catch (RuntimeException ignored) {
            // 위와 동일.
        }
    }

    /** 수평 성분만 남긴 정규화 벡터(0벡터면 +Z). */
    public static Vector horizontal(Vector direction) {
        Vector flat = direction == null ? new Vector(0, 0, 1) : direction.clone().setY(0);
        if (flat.lengthSquared() < 1E-4) {
            return new Vector(0, 0, 1);
        }
        return flat.normalize();
    }

    /** Y축 회전. */
    public static Vector rotateY(Vector v, double radians) {
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new Vector(v.getX() * cos - v.getZ() * sin, 0.0, v.getX() * sin + v.getZ() * cos);
    }

    /** 검기·발도용 부채꼴 호 궤적: CRIT + ELECTRIC_SPARK + 간헐적 SWEEP_ATTACK. */
    public static void arcSweep(World world, Location origin, Vector direction, double radius,
                                double arcDegrees, double yOffset, int points) {
        if (world == null || origin == null) {
            return;
        }
        Vector flat = horizontal(direction);
        double arc = Math.toRadians(Math.max(1.0, arcDegrees));
        double half = arc / 2.0;
        int n = Math.max(3, points);
        for (int i = 0; i < n; i++) {
            double t = (double) i / (n - 1);
            double angle = -half + arc * t;
            Vector dir = rotateY(flat, angle);
            Location at = origin.clone().add(dir.multiply(radius)).add(0, yOffset, 0);
            safe(world, Particle.CRIT, at, 3, 0.05, 0.05, 0.05, 0.01);
            safe(world, Particle.ELECTRIC_SPARK, at, 2, 0.04, 0.04, 0.04, 0.01);
            if (i % 3 == 1) {
                safe(world, Particle.SWEEP_ATTACK, at, 1, 0.05, 0.05, 0.05, 0);
            }
        }
    }

    /** 수평 원형 링 파티클. */
    public static void ring(World world, Location center, double radius, int points, double yOffset,
                            Particle particle, int countPerPoint) {
        if (world == null || center == null) {
            return;
        }
        int n = Math.max(4, points);
        for (int i = 0; i < n; i++) {
            double angle = (Math.PI * 2.0 * i) / n;
            Location at = center.clone().add(Math.cos(angle) * radius, yOffset, Math.sin(angle) * radius);
            safe(world, particle, at, countPerPoint, 0.03, 0.02, 0.03, 0.01);
        }
    }

    /** 색 지정 DUST 링(속박·표식 등). */
    public static void dustRing(World world, Location center, double radius, int points, double yOffset,
                                Color color, float size) {
        if (world == null || center == null || color == null) {
            return;
        }
        Particle.DustOptions options = new Particle.DustOptions(color, Math.max(0.1f, size));
        int n = Math.max(4, points);
        for (int i = 0; i < n; i++) {
            double angle = (Math.PI * 2.0 * i) / n;
            Location at = center.clone().add(Math.cos(angle) * radius, yOffset, Math.sin(angle) * radius);
            safeData(world, Particle.DUST, at, 1, 0.0, 0.0, 0.0, 0.0, options);
        }
    }

    /** 나선형 회오리 파티클. */
    public static void vortex(World world, Location center, double startRadius, double endRadius,
                              double height, int points, int turns, Particle particle, int countPerPoint) {
        if (world == null || center == null) {
            return;
        }
        int n = Math.max(6, points);
        int totalTurns = Math.max(1, turns);
        for (int i = 0; i < n; i++) {
            double t = (double) i / (n - 1);
            double angle = t * Math.PI * 2.0 * totalTurns;
            double r = startRadius + (endRadius - startRadius) * t;
            Location at = center.clone().add(Math.cos(angle) * r, height * t, Math.sin(angle) * r);
            safe(world, particle, at, countPerPoint, 0.03, 0.03, 0.03, 0.01);
        }
    }

    /** 두 지점 사이 직선 궤적 파티클(견인·관통 사격·돌진 잔상). */
    public static void line(World world, Location from, Location to, int points, Particle particle, double spread) {
        if (world == null || from == null || to == null || particle == null) {
            return;
        }
        int n = Math.max(2, points);
        Vector delta = to.toVector().subtract(from.toVector());
        for (int i = 0; i < n; i++) {
            double t = (double) i / (n - 1);
            Location at = from.clone().add(delta.clone().multiply(t));
            safe(world, particle, at, 1, spread, spread, spread, 0.01);
        }
    }

    /** 발밑 블록 재질 파편. 아래로 최대 maxLayers칸까지 내려가며 고체 블록을 찾아 재질을 빌립니다. */
    public static void debris(World world, Location center, double radius, int count, int maxLayers) {
        if (world == null || center == null) {
            return;
        }
        BlockData data = null;
        for (int dy = 0; dy <= Math.max(0, maxLayers); dy++) {
            Block below = world.getBlockAt(center.getBlockX(), center.getBlockY() - 1 - dy, center.getBlockZ());
            if (!below.getType().isAir() && below.getType().isSolid()) {
                data = below.getBlockData();
                break;
            }
        }
        if (data == null) {
            return;
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < Math.max(1, count); i++) {
            double angle = rnd.nextDouble() * Math.PI * 2.0;
            double r = radius * Math.sqrt(rnd.nextDouble());
            Location at = center.clone().add(Math.cos(angle) * r, 0.12 + rnd.nextDouble() * 0.22, Math.sin(angle) * r);
            safeData(world, Particle.BLOCK, at, 1, 0.0, 0.0, 0.0, 0.0, data);
        }
    }

    /** 색 지정 DUST 폭발(번개·냉기 등). */
    public static void dustBurst(World world, Location center, Color color, float size, int count, double spread) {
        if (world == null || center == null || color == null) {
            return;
        }
        safeData(world, Particle.DUST, center, Math.max(1, count), spread, spread, spread, 0.0,
                new Particle.DustOptions(color, Math.max(0.1f, size)));
    }
}
