package com.roy.roycore.grave;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/**
 * roycore_graves 1행의 메타(BLOB 제외). {@code items_blob}은 {@link GraveRepository#loadBlob(long)}로만 읽습니다.
 */
public record GraveRecord(
        long id,
        UUID ownerUuid,
        String ownerName,
        String world,
        double deathX,
        double deathY,
        double deathZ,
        int x,
        int y,
        int z,
        int chunkX,
        int chunkZ,
        int blobBytes,
        int itemCount,
        int xp,
        GraveState state,
        ClaimPhase claimPhase,
        boolean fallback,
        String cause,
        String note,
        long createdAt,
        long expiresAt,
        long claimedAt,
        String claimedBy,
        long updatedAt
) {
    /** 아이템 없이 경험치만 담은 묘비(ItemDisplay EXPERIENCE_BOTTLE 외형). */
    public boolean xpOnly() {
        return itemCount <= 0 && xp > 0;
    }

    public long remainingMillis(long now) {
        return Math.max(0L, expiresAt - now);
    }

    public String locationText() {
        return world + " " + x + ", " + y + ", " + z;
    }

    public Location bukkitLocation() {
        World w = Bukkit.getWorld(world);
        return w == null ? null : new Location(w, x + 0.5, y, z + 0.5);
    }

    public GraveTarget toTarget() {
        return new GraveTarget(id, world, x, y, z, ownerName, xpOnly(), itemCount, xp, expiresAt);
    }
}
