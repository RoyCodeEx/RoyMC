package com.roy.roycore.zone;

import java.util.UUID;

/**
 * 1.7.0 개인 구역(Personal Zone / Claim) 1개.
 *
 * <p>Y 좌표는 무시하고 X·Z 사각형 기둥으로 저장합니다. 크기는 {@code unlockedSize}×{@code unlockedSize}
 * 정사각형이며 출석 코인으로 확장할 때마다 커집니다. 입구({@link Entrance})는 구역 바깥의 안전한 위치이며
 * 아직 지정하지 않았으면 {@code null}입니다.</p>
 *
 * <p>불변(immutable) 레코드라서 확장·이전 시에는 새 {@code Zone} 인스턴스를 만들어 캐시와
 * 청크 인덱스를 교체합니다.</p>
 */
public record Zone(
        int id,
        UUID ownerUuid,
        String ownerName,
        String world,
        int slot,
        int minX,
        int minZ,
        int maxX,
        int maxZ,
        int unlockedSize,
        Entrance entrance,
        long createdAt,
        long updatedAt
) {
    /** 구역 입구(자동 텔포 목적지). 구역 바깥 + 다른 구역 바깥 + 안전지대여야 저장됩니다. */
    public record Entrance(String world, double x, double y, double z, float yaw, float pitch) {
    }

    /** 블록 좌표 (x, z)가 이 구역 안인지 (같은 월드 + X·Z 사각형 포함). */
    public boolean contains(String worldName, int x, int z) {
        if (worldName == null || !world.equalsIgnoreCase(worldName)) {
            return false;
        }
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    /** 다른 X·Z 사각형과 겹치는지 (같은 월드일 때만). */
    public boolean intersects(String worldName, int oMinX, int oMinZ, int oMaxX, int oMaxZ) {
        if (worldName == null || !world.equalsIgnoreCase(worldName)) {
            return false;
        }
        return minX <= oMaxX && maxX >= oMinX && minZ <= oMaxZ && maxZ >= oMinZ;
    }

    public boolean isOwner(UUID uuid) {
        return uuid != null && ownerUuid.equals(uuid);
    }

    public int width() {
        return maxX - minX + 1;
    }

    public int depth() {
        return maxZ - minZ + 1;
    }

    /** 크기 표시용 (예: "16×16"). */
    public String sizeText() {
        return width() + "×" + depth();
    }

    /** 확장·이전으로 경계/입구가 바뀐 새 인스턴스. (id·소유자·슬롯·생성 시각은 유지) */
    public Zone withBounds(int newMinX, int newMinZ, int newMaxX, int newMaxZ, int newUnlockedSize,
                           Entrance newEntrance, long now) {
        return new Zone(id, ownerUuid, ownerName, world, slot, newMinX, newMinZ, newMaxX, newMaxZ,
                newUnlockedSize, newEntrance, createdAt, now);
    }

    public Zone withEntrance(Entrance newEntrance, long now) {
        return new Zone(id, ownerUuid, ownerName, world, slot, minX, minZ, maxX, maxZ,
                unlockedSize, newEntrance, createdAt, now);
    }
}
