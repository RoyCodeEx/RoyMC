package com.roy.roycore.grave;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.zone.Zone;
import com.roy.roycore.zone.ZoneService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * 1.8.2 안전 좌표 탐색 — 실블록을 부수거나 놓지 않고 존재하는 공간 중에서만 고릅니다.
 *
 * <p>기준: {@link ZoneService#isSafeStanding} (발밑 고체·발/머리 통과·높이) + 위험 블록 16종 3위치 검사
 * + 네더 지붕(y &gt; nether-roof-y) 불안전. {@code allow-water: true}이면 마른 자리를 못 찾았을 때만
 * "발밑 고체 + 발 위치 물" 완화를 허용합니다(잠수 회수 대비).</p>
 */
public final class SafeSpotFinder {
    /** 결과 좌표 + 폴백 여부 + 메모(checkpoint / world-spawn / fixed / nether-roof / moved-out-of-zone / last-resort). */
    public record Result(int x, int y, int z, boolean fallback, String note) {
    }

    private final RoyCorePlugin plugin;
    private final GraveConfig cfg;

    public SafeSpotFinder(RoyCorePlugin plugin, GraveConfig cfg) {
        this.plugin = plugin;
        this.cfg = cfg;
    }

    // ------------------------------------------------------------------
    // 안전 판정
    // ------------------------------------------------------------------

    public boolean isSafe(World world, int x, int y, int z) {
        return isSafe(world, x, y, z, false);
    }

    public boolean isSafe(World world, int x, int y, int z, boolean waterAllowed) {
        if (world == null) {
            return false;
        }
        if (y <= world.getMinHeight() || y >= world.getMaxHeight() - 1) {
            return false;
        }
        if (world.getEnvironment() == World.Environment.NETHER && y > cfg.netherRoofY()) {
            return false;
        }
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            return false;
        }
        Block belowBlock = world.getBlockAt(x, y - 1, z);
        Block footBlock = world.getBlockAt(x, y, z);
        Block headBlock = world.getBlockAt(x, y + 1, z);
        Material below = belowBlock.getType();
        Material foot = footBlock.getType();
        Material head = headBlock.getType();
        if (cfg.isHazard(below) || cfg.isHazard(foot) || cfg.isHazard(head)) {
            return false;
        }
        if (isBurn(foot) || isBurn(head)) {
            return false;
        }
        boolean solidBelow = !below.isAir() && below != Material.WATER && below != Material.LAVA && below.isSolid();
        if (!solidBelow) {
            return false;
        }
        if (!waterAllowed) {
            return ZoneService.isSafeStanding(world, x, y, z);
        }
        // 물속 완화: 발 위치만 물(또는 통과 가능 공간), 머리는 통과 가능한 비액체
        boolean footOk = foot.isAir() || foot == Material.WATER || (!foot.isSolid() && foot != Material.LAVA);
        boolean headOk = head.isAir() || (!head.isSolid() && head != Material.WATER && head != Material.LAVA);
        return footOk && headOk;
    }

    private static boolean isBurn(Material m) {
        return m == Material.LAVA || m == Material.FIRE || m == Material.SOUL_FIRE;
    }

    // ------------------------------------------------------------------
    // 탐색
    // ------------------------------------------------------------------

    /** 사망 좌표 기준 최종 결과(폴백 포함)를 찾습니다. 실패해도 사망 좌표를 그대로 반환합니다. */
    public Result find(UUID playerUuid, World world, double deathX, double deathY, double deathZ,
                       DeathCheckpointTracker checkpoints) {
        int bx = (int) Math.floor(deathX);
        int by = (int) Math.floor(deathY);
        int bz = (int) Math.floor(deathZ);

        // ① 타인 구역 안 → 구역 밖 margin 지점부터 (실패하면 제자리 탐색 계속)
        Zone zone = plugin.getZoneService() == null ? null : plugin.getZoneService().zoneAt(world, bx, bz);
        if (zone != null && playerUuid != null && !zone.isOwner(playerUuid) && cfg.moveOutOfZone()) {
            for (int[] p : outsidePoints(zone, bx, bz, cfg.zoneMargin())) {
                if (!world.isChunkLoaded(p[0] >> 4, p[1] >> 4)) {
                    continue;
                }
                Result r = searchFrom(world, p[0], by, p[1], cfg.safeRadius(), false);
                if (r != null) {
                    return new Result(r.x, r.y, r.z, false, "moved-out-of-zone");
                }
                if (cfg.allowWater()) {
                    r = searchFrom(world, p[0], by, p[1], Math.min(4, cfg.safeRadius()), true);
                    if (r != null) {
                        return new Result(r.x, r.y, r.z, false, "moved-out-of-zone-water");
                    }
                }
            }
        }

        // ② 네더 지붕 위 → y ≤ 126 같은 x/z 반경 8 탐색 후 폴백
        if (world.getEnvironment() == World.Environment.NETHER && by > cfg.netherRoofY()) {
            int cappedY = Math.min(cfg.netherRoofY() - 1, 126);
            Result r = searchFrom(world, bx, cappedY, bz, Math.min(8, cfg.safeRadius()), false);
            if (r == null) {
                r = searchRadiusOnly(world, bx, cappedY, bz, Math.min(8, cfg.safeRadius()));
            }
            if (r != null) {
                return new Result(r.x, r.y, r.z, true, "nether-roof");
            }
            return fallback(world, playerUuid, bx, by, bz, checkpoints, "nether-roof");
        }

        // ③ 공허
        if (by < world.getMinHeight() || by < world.getMinHeight() + 1) {
            return fallback(world, playerUuid, bx, by, bz, checkpoints, "void");
        }

        // ④ 일반 탐색: 가까운 순서(같은 y 나선 → y± → 넓은 반경)
        Result r = searchFrom(world, bx, by, bz, cfg.safeRadius(), false);
        if (r == null) {
            r = searchWide(world, bx, by, bz);
        }
        if (r == null && cfg.allowWater()) {
            r = searchFrom(world, bx, by, bz, Math.min(4, cfg.safeRadius()), true);
        }
        if (r != null) {
            return new Result(r.x, r.y, r.z, false, null);
        }
        return fallback(world, playerUuid, bx, by, bz, checkpoints, "no-safe-spot");
    }

    /** ① 사망 좌표 그대로(발 막혔으면 y+1~+3) → ② 같은 y 수평 나선 → ③ 같은 x/z y±1..4 × 반경. */
    private Result searchFrom(World world, int bx, int by, int bz, int radius, boolean water) {
        if (isSafe(world, bx, by, bz, water)) {
            return new Result(bx, by, bz, false, null);
        }
        for (int dy = 1; dy <= 3; dy++) {
            if (isSafe(world, bx, by + dy, bz, water)) {
                return new Result(bx, by + dy, bz, false, null);
            }
        }
        int[] count = {0};
        for (int r = 1; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    if (++count[0] > cfg.maxCandidates()) {
                        return null;
                    }
                    if (isSafe(world, bx + dx, by, bz + dz, water)) {
                        return new Result(bx + dx, by, bz + dz, false, null);
                    }
                }
            }
        }
        int[] dyOrder = {1, -1, 2, -2, 3, -3, 4, -4};
        for (int dy : dyOrder) {
            for (int r = 0; r <= radius; r++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                            continue;
                        }
                        if (++count[0] > cfg.maxCandidates()) {
                            return null;
                        }
                        if (isSafe(world, bx + dx, by + dy, bz + dz, water)) {
                            return new Result(bx + dx, by + dy, bz + dz, false, null);
                        }
                    }
                }
            }
        }
        return null;
    }

    /** ④ 반경 9..maxRadius × y±0..6 (같은 x/z, 위아래) — 실내 천장이 막았을 때. */
    private Result searchWide(World world, int bx, int by, int bz) {
        int[] count = {0};
        for (int r = cfg.safeRadius() + 1; r <= cfg.safeMaxRadius(); r++) {
            for (int dy = -6; dy <= 6; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                            continue;
                        }
                        if (++count[0] > cfg.maxCandidates()) {
                            return null;
                        }
                        if (isSafe(world, bx + dx, by + dy, bz + dz)) {
                            return new Result(bx + dx, by + dy, bz + dz, false, null);
                        }
                    }
                }
            }
        }
        return null;
    }

    /** 지정 좌표 기준 반경 searchFrom, 실패하면 같은 x/z 반경만 위아래로. */
    private Result searchRadiusOnly(World world, int bx, int by, int bz, int radius) {
        int[] dyOrder = {1, -1, 2, -2, 3, -3, 4, -4, 5, -5, 6, -6, 7, -7, 8, -8};
        for (int dy : dyOrder) {
            for (int r = 0; r <= radius; r++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                            continue;
                        }
                        if (isSafe(world, bx + dx, by + dy, bz + dz)) {
                            return new Result(bx + dx, by + dy, bz + dz, false, null);
                        }
                    }
                }
            }
        }
        return null;
    }

    /** 폴백: CHECKPOINT → fixed-fallback → WORLD_SPAWN → 사망 좌표 그대로. */
    private Result fallback(World world, UUID playerUuid, int bx, int by, int bz,
                            DeathCheckpointTracker checkpoints, String reason) {
        if (cfg.fallbackMode().equals("CHECKPOINT") && checkpoints != null && playerUuid != null) {
            Location cp = checkpoints.latest(playerUuid);
            if (cp != null && cp.getWorld() != null && cp.getWorld().getName().equals(world.getName())) {
                Result r = searchFrom(world, cp.getBlockX(), cp.getBlockY(), cp.getBlockZ(), Math.min(8, cfg.safeRadius()), false);
                if (r == null) {
                    r = searchRadiusOnly(world, cp.getBlockX(), cp.getBlockY(), cp.getBlockZ(), Math.min(8, cfg.safeRadius()));
                }
                if (r != null) {
                    return new Result(r.x, r.y, r.z, true, "checkpoint");
                }
            }
        }
        int[] fixed = cfg.fixedFallback().get(world.getName());
        if (fixed != null) {
            Result r = searchFrom(world, fixed[0], fixed[1], fixed[2], Math.min(8, cfg.safeRadius()), false);
            if (r == null) {
                r = searchRadiusOnly(world, fixed[0], fixed[1], fixed[2], Math.min(8, cfg.safeRadius()));
            }
            if (r != null) {
                return new Result(r.x, r.y, r.z, true, "fixed-fallback");
            }
        }
        Location spawn = world.getSpawnLocation();
        Result r = searchFrom(world, spawn.getBlockX(), spawn.getBlockY(), spawn.getBlockZ(), Math.min(16, cfg.safeMaxRadius()), false);
        if (r == null) {
            r = searchRadiusOnly(world, spawn.getBlockX(), spawn.getBlockY(), spawn.getBlockZ(), Math.min(16, cfg.safeMaxRadius()));
        }
        if (r != null) {
            return new Result(r.x, r.y, r.z, true, "world-spawn");
        }
        // 최후: 사망 좌표 그대로라도 저장한다(그래도 회수 가능)
        return new Result(bx, by, bz, true, reason == null ? "last-resort" : reason);
    }

    /**
     * 귀환 주문서 착지 계산 — 묘비 좌표 자체(0)를 제외하고 반경 1..maxRadius 안의 안전한 마른 땅을 찾습니다.
     * 마른 땅이 없으면 allow-water 완화를 한 번 더 시도하고, 없으면 null(이동 실패 · 주문서 미차감).
     */
    public Location findLanding(World world, int gx, int gy, int gz, int preferredRadius, int maxRadius) {
        if (world == null) {
            return null;
        }
        int maxR = Math.max(1, maxRadius);
        int[] dyOrder = {0, 1, -1, 2, -2};
        for (int pass = 0; pass < 2; pass++) {
            boolean water = pass == 1;
            if (water && !cfg.allowWater()) {
                break;
            }
            for (int r = 1; r <= maxR; r++) {
                for (int dy : dyOrder) {
                    for (int dx = -r; dx <= r; dx++) {
                        for (int dz = -r; dz <= r; dz++) {
                            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                                continue;
                            }
                            int x = gx + dx;
                            int y = gy + dy;
                            int z = gz + dz;
                            if (isSafe(world, x, y, z, water)) {
                                return new Location(world, x + 0.5, y, z + 0.5);
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    /** 구역 경계 바깥 margin 지점 8곳(4면 중앙 + 4 모서리), 사망 좌표에 가까운 순. */
    static List<int[]> outsidePoints(Zone zone, int bx, int bz, int margin) {
        int m = Math.max(1, margin);
        List<int[]> pts = new ArrayList<>();
        pts.add(new int[]{zone.minX() - m, clamp(bz, zone.minZ(), zone.maxZ())});
        pts.add(new int[]{zone.maxX() + m, clamp(bz, zone.minZ(), zone.maxZ())});
        pts.add(new int[]{clamp(bx, zone.minX(), zone.maxX()), zone.minZ() - m});
        pts.add(new int[]{clamp(bx, zone.minX(), zone.maxX()), zone.maxZ() + m});
        pts.add(new int[]{zone.minX() - m, zone.minZ() - m});
        pts.add(new int[]{zone.minX() - m, zone.maxZ() + m});
        pts.add(new int[]{zone.maxX() + m, zone.minZ() - m});
        pts.add(new int[]{zone.maxX() + m, zone.maxZ() + m});
        pts.sort(Comparator.comparingDouble(p -> Math.pow(p[0] - bx, 2) + Math.pow(p[1] - bz, 2)));
        return pts;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
