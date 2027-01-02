package com.roy.roycore.grave;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * 1.8.2 사망 체크포인트 — 온라인 플레이어의 마지막 '안전한 지면' 좌표를 메모리 링(기본 60)에 기록합니다.
 * {@code onGround && fallDistance < 2.0 && isSafe && !(네더 && y > roof)} 일 때만 갱신합니다(공중·낙하 좌표 차단).
 * 메모리 전용이라 재기동 후에는 복구되지 않고 폴백(월드 스폰)을 씁니다.
 */
public final class DeathCheckpointTracker {
    private final GraveConfig cfg;
    private final SafeSpotFinder finder;
    private final Map<UUID, Deque<Location>> rings = new HashMap<>();

    public DeathCheckpointTracker(GraveConfig cfg, SafeSpotFinder finder) {
        this.cfg = cfg;
        this.finder = finder;
    }

    /** 20틱(1초) 주기 — 조건을 만족하는 플레이어만 링에 push. */
    public void tick(Iterable<? extends Player> players) {
        for (Player player : players) {
            if (player == null || !player.isOnline()) {
                continue;
            }
            try {
                record(player);
            } catch (RuntimeException ignored) {
                // 체크포인트 갱신 실패는 사망 처리를 막지 않는다
            }
        }
    }

    public boolean record(Player player) {
        Location loc = player.getLocation();
        World world = loc.getWorld();
        if (world == null) {
            return false;
        }
        if (!player.isOnGround() || player.getFallDistance() >= 2.0F) {
            return false;
        }
        if (world.getEnvironment() == World.Environment.NETHER && loc.getBlockY() > cfg.netherRoofY()) {
            return false;
        }
        if (!finder.isSafe(world, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ())) {
            return false;
        }
        Deque<Location> ring = rings.computeIfAbsent(player.getUniqueId(), k -> new ArrayDeque<>());
        ring.addLast(snapped(loc));
        while (ring.size() > cfg.checkpointHistory()) {
            ring.removeFirst();
        }
        return true;
    }

    private static Location snapped(Location loc) {
        Location copy = loc.clone();
        copy.setX(Math.floor(loc.getX()) + 0.5);
        copy.setY(Math.floor(loc.getY()));
        copy.setZ(Math.floor(loc.getZ()) + 0.5);
        copy.setPitch(0F);
        return copy;
    }

    public Location latest(UUID playerId) {
        Deque<Location> ring = rings.get(playerId);
        if (ring == null || ring.isEmpty()) {
            return null;
        }
        return ring.peekLast();
    }

    public int size(UUID playerId) {
        Deque<Location> ring = rings.get(playerId);
        return ring == null ? 0 : ring.size();
    }

    public void clear(UUID playerId) {
        rings.remove(playerId);
    }

    public void clearAll() {
        rings.clear();
    }
}
