package com.roy.royrpg.tower;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;

/**
 * 0.9.0 무한의 탑 아레나 자동 생성기 — 테마별 <b>16×16×8</b> 방 1개.
 *
 * <p>{@code origin}은 방 바닥 중심 블록의 좌표입니다. 방의 범위는 다음과 같습니다.</p>
 * <ul>
 *   <li>x: origin.x - 8 ~ origin.x + 7 (16블록) · z: origin.z - 8 ~ origin.z + 7 (16블록)</li>
 *   <li>바닥: origin.y - 1 · 내부 공간: origin.y ~ origin.y + 5 (6블록 높이) · 천장: origin.y + 6</li>
 *   <li>세로 총 8층(origin.y - 1 ~ origin.y + 6) — 16×16×8 이하</li>
 * </ul>
 *
 * <p>쉼터({@code rest}) 방에는 모닥불(origin.x - 4)과 쉼터 독서대(origin.x + 4)를 배치합니다.
 * 자동 생성 후 {@code tower.rooms.<theme>.auto-generate}를 false로 바꿔 OP가 꾸민 방을
 * 다음 입장 때 덮어쓰지 않습니다.</p>
 */
public final class TowerRoomBuilder {
    /** 전투 테마 4종 (1세트 5층 중 4개 전투 층이 이 순서로 한 바퀴 돕니다). */
    public static final List<String> COMBAT_THEMES = List.of("stone", "nether", "ice", "end");
    /** 테마 5종 (쉼터 포함). */
    public static final List<String> ALL_THEMES = List.of("stone", "nether", "ice", "end", "rest");

    public static final int HALF = 8;
    public static final int HEIGHT = 8;

    private TowerRoomBuilder() {
    }

    /** 방 1개의 범위·스폰 좌표. */
    public record RoomBounds(
            int minX, int maxX, int minZ, int maxZ,
            int floorY, int minY, int maxY,
            double spawnX, double spawnY, double spawnZ
    ) {
        /** 방 내부(플레이어가 도는 공간: 벽 안쪽·바닥 위·천장 아래)인지. */
        public boolean containsInterior(Location loc) {
            if (loc == null || loc.getWorld() == null) {
                return false;
            }
            int x = loc.getBlockX();
            int y = loc.getBlockY();
            int z = loc.getBlockZ();
            return x >= minX + 1 && x <= maxX - 1 && z >= minZ + 1 && z <= maxZ - 1
                    && y >= minY && y <= maxY;
        }

        /** 관전자 이탈 방지용 여유 범위 (벽 바깥 2블록까지 포함). */
        public boolean containsLoose(Location loc) {
            if (loc == null || loc.getWorld() == null) {
                return false;
            }
            int x = loc.getBlockX();
            int y = loc.getBlockY();
            int z = loc.getBlockZ();
            return x >= minX - 2 && x <= maxX + 2 && z >= minZ - 2 && z <= maxZ + 2
                    && y >= minY - 2 && y <= maxY + 1;
        }

        public Location spawnLocation(World world) {
            return new Location(world, spawnX, spawnY, spawnZ);
        }

        public Location centerLocation(World world) {
            return new Location(world, (minX + maxX + 1) / 2.0, minY, (minZ + maxZ + 1) / 2.0);
        }
    }

    public static RoomBounds boundsFor(Location origin) {
        int ox = origin.getBlockX();
        int oy = origin.getBlockY();
        int oz = origin.getBlockZ();
        return new RoomBounds(ox - HALF, ox + HALF - 1, oz - HALF, oz + HALF - 1,
                oy - 1, oy, oy + HEIGHT - 3,
                ox + 0.5, oy, oz + 0.5);
    }

    /** 쉼터 독서대 블록 좌표 (origin.x + 4, origin.y, origin.z). */
    public static Location restLectern(Location origin) {
        return new Location(origin.getWorld(), origin.getBlockX() + 4, origin.getBlockY(), origin.getBlockZ());
    }

    /** 모닥불 블록 좌표 (origin.x - 4, origin.y, origin.z). */
    public static Location restCampfire(Location origin) {
        return new Location(origin.getWorld(), origin.getBlockX() - 4, origin.getBlockY(), origin.getBlockZ());
    }

    public static boolean isValidTheme(String theme) {
        return theme != null && ALL_THEMES.contains(theme.toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * 16×16×8 아레나를 만듭니다. 기존 블록(OP 꾸미기)은 덮어쓰므로 관리자 명령/최초 자동 생성에서만 호출합니다.
     */
    public static void build(World world, Location origin, String themeRaw) {
        if (world == null || origin == null) {
            return;
        }
        String theme = themeRaw == null ? "stone" : themeRaw.toLowerCase(java.util.Locale.ROOT);
        Material floor;
        Material wall;
        Material roof;
        switch (theme) {
            case "nether" -> {
                floor = Material.NETHER_BRICKS;
                wall = Material.POLISHED_BLACKSTONE_BRICKS;
                roof = Material.NETHER_BRICKS;
            }
            case "ice" -> {
                floor = Material.PACKED_ICE;
                wall = Material.SNOW_BLOCK;
                roof = Material.BLUE_ICE;
            }
            case "end" -> {
                floor = Material.END_STONE_BRICKS;
                wall = Material.PURPUR_BLOCK;
                roof = Material.END_STONE_BRICKS;
            }
            case "rest" -> {
                floor = Material.OAK_PLANKS;
                wall = Material.COBBLESTONE;
                roof = Material.COBBLESTONE;
            }
            default -> {
                theme = "stone";
                floor = Material.STONE_BRICKS;
                wall = Material.MOSSY_STONE_BRICKS;
                roof = Material.STONE_BRICKS;
            }
        }
        RoomBounds b = boundsFor(origin);
        int roofY = b.maxY() + 1; // origin.y + 6
        for (int x = b.minX(); x <= b.maxX(); x++) {
            for (int z = b.minZ(); z <= b.maxZ(); z++) {
                set(world, x, b.floorY(), z, floor);
                set(world, x, roofY, z, roof);
                boolean border = x == b.minX() || x == b.maxX() || z == b.minZ() || z == b.maxZ();
                if (border) {
                    for (int y = b.minY(); y <= b.maxY(); y++) {
                        set(world, x, y, z, wall);
                    }
                } else {
                    for (int y = b.minY(); y <= b.maxY(); y++) {
                        set(world, x, y, z, Material.AIR);
                    }
                }
            }
        }
        // 조명: 천장 중앙 + 바닥 네 모서리
        set(world, origin.getBlockX(), roofY, origin.getBlockZ(), Material.SEA_LANTERN);
        set(world, b.minX() + 1, b.floorY(), b.minZ() + 1, Material.SEA_LANTERN);
        set(world, b.maxX() - 1, b.floorY(), b.minZ() + 1, Material.SEA_LANTERN);
        set(world, b.minX() + 1, b.floorY(), b.maxZ() - 1, Material.SEA_LANTERN);
        set(world, b.maxX() - 1, b.floorY(), b.maxZ() - 1, Material.SEA_LANTERN);

        if (theme.equals("rest")) {
            // 모닥불 (스폰 지점에서 4블록 떨어져 있어 밟을 일이 없음)
            Location camp = restCampfire(origin);
            Block campBlock = world.getBlockAt(camp.getBlockX(), camp.getBlockY(), camp.getBlockZ());
            campBlock.setBlockData(Material.CAMPFIRE.createBlockData(), false);
            // 쉼터 독서대
            Location lectern = restLectern(origin);
            Block lecternBlock = world.getBlockAt(lectern.getBlockX(), lectern.getBlockY(), lectern.getBlockZ());
            lecternBlock.setBlockData(Material.LECTERN.createBlockData(), false);
            if (lecternBlock.getBlockData() instanceof Directional directional) {
                directional.setFacing(BlockFace.WEST);
                lecternBlock.setBlockData(directional, false);
            }
        }
    }

    private static void set(World world, int x, int y, int z, Material material) {
        Block block = world.getBlockAt(x, y, z);
        if (block.getType() != material) {
            block.setType(material, false);
        }
    }
}
