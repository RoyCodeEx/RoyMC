package com.roy.royrpg.cache;

import com.roy.royrpg.RoyRPGPlugin;
import java.util.EnumSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;

/**
 * 008-1 확정안 2번(X 선택): DB 영구 저장 없이 청크 단위 인메모리 TTL 캐시로
 * 플레이어가 직접 설치한 원목·광석·발굴류 블록을 기억합니다.
 * TTL이 지나면 자동으로 만료되어 이전 건축물은 보호하지 않습니다(문서에 한계 명시).
 */
public final class PlacedBlockCache {
    private record ChunkKey(String world, int cx, int cz) {
    }

    private final RoyRPGPlugin plugin;
    private final Map<ChunkKey, Map<Integer, Long>> chunks = new ConcurrentHashMap<>();

    private static final EnumSet<Material> EXCAVATION = EnumSet.of(
            Material.DIRT, Material.COARSE_DIRT, Material.ROOTED_DIRT, Material.GRASS_BLOCK,
            Material.SAND, Material.RED_SAND, Material.GRAVEL, Material.CLAY,
            Material.SOUL_SAND, Material.SOUL_SOIL, Material.MUD, Material.MUDDY_MANGROVE_ROOTS
    );

    public PlacedBlockCache(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public static boolean isTracked(Material material) {
        if (material == null || material.isAir()) {
            return false;
        }
        if (Tag.LOGS.isTagged(material)) {
            return true;
        }
        String name = material.name();
        if (name.endsWith("_ORE") || material == Material.ANCIENT_DEBRIS) {
            return true;
        }
        return EXCAVATION.contains(material);
    }

    public static boolean isExcavationMaterial(Material material) {
        return material != null && EXCAVATION.contains(material);
    }

    private static ChunkKey key(Block block) {
        return new ChunkKey(block.getWorld().getName(), block.getX() >> 4, block.getZ() >> 4);
    }

    private static int posKey(Block block) {
        return ((block.getY() & 0xFFFF) << 8) | ((block.getZ() & 0xF) << 4) | (block.getX() & 0xF);
    }

    public void record(Block block) {
        if (block == null || !isTracked(block.getType())) {
            return;
        }
        ChunkKey ck = key(block);
        long expireAt = System.currentTimeMillis() + plugin.rpgConfig().placedCacheTtlMillis();
        chunks.computeIfAbsent(ck, k -> new ConcurrentHashMap<>()).put(posKey(block), expireAt);
    }

    public void remove(Block block) {
        if (block == null) {
            return;
        }
        ChunkKey ck = key(block);
        Map<Integer, Long> map = chunks.get(ck);
        if (map == null) {
            return;
        }
        map.remove(posKey(block));
        if (map.isEmpty()) {
            chunks.remove(ck, map);
        }
    }

    public boolean isPlaced(Block block) {
        if (block == null) {
            return false;
        }
        ChunkKey ck = key(block);
        Map<Integer, Long> map = chunks.get(ck);
        if (map == null) {
            return false;
        }
        int pos = posKey(block);
        Long expireAt = map.get(pos);
        if (expireAt == null) {
            return false;
        }
        if (expireAt <= System.currentTimeMillis()) {
            map.remove(pos, expireAt);
            return false;
        }
        return true;
    }

    public void move(Block from, Block to) {
        if (from == null || to == null) {
            return;
        }
        if (isPlaced(from)) {
            remove(from);
            record(to);
        }
    }

    public int cleanup() {
        long now = System.currentTimeMillis();
        int removed = 0;
        for (Map.Entry<ChunkKey, Map<Integer, Long>> chunkEntry : chunks.entrySet()) {
            Map<Integer, Long> map = chunkEntry.getValue();
            int before = map.size();
            map.entrySet().removeIf(e -> e.getValue() <= now);
            removed += before - map.size();
            if (map.isEmpty()) {
                chunks.remove(chunkEntry.getKey(), map);
            }
        }
        return removed;
    }

    public void clear() {
        chunks.clear();
    }

    public int chunkCount() {
        return chunks.size();
    }
}
