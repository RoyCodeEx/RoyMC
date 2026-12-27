package com.roy.royrpg.protection;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.portal.PortalService;
import com.roy.roycore.town.TownService;
import com.roy.royrpg.RoyRPGPlugin;
import org.bukkit.Location;

/**
 * 007 §1-5 (a) 안: RoyCore 수정 없이 roy-rpg 내부에서 보호 구역을 판정합니다.
 * RoyCore 복귀 영역(return-region) + 마을 중심(townSpot)·목적지(destination) 반경(safe-radius).
 */
public final class ProtectionGuard {
    private ProtectionGuard() {
    }

    public static boolean isProtected(RoyRPGPlugin plugin, Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return false;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null) {
            return false;
        }
        // 0.5.0: 등록된 마을 반경(RoyCore TownService)을 먼저 확인 — 게시판 등록 독서대가 중심입니다.
        TownService towns = core.getTownService();
        if (towns != null && towns.isInTownRadius(loc)) {
            return true;
        }
        PortalService portal = core.getPortalService();
        if (portal == null) {
            return false;
        }
        boolean regionEnabled = core.getConfigManager().getBoolean("portal.return-region.enabled", true);
        PortalService.ReturnRegion region = portal.getReturnRegion();
        if (regionEnabled && region != null
                && region.worldName().equals(loc.getWorld().getName())
                && region.contains(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ())) {
            return true;
        }
        double r = plugin.rpgConfig().safeRadius();
        if (r <= 0) {
            return false;
        }
        double r2 = r * r;
        Location town = portal.getTownSpot();
        Location dest = portal.getDestination();
        if (town != null && town.getWorld() == loc.getWorld() && town.distanceSquared(loc) <= r2) {
            return true;
        }
        return dest != null && dest.getWorld() == loc.getWorld() && dest.distanceSquared(loc) <= r2;
    }

    public static boolean isProtected(RoyRPGPlugin plugin, org.bukkit.block.Block block) {
        return block != null && isProtected(plugin, block.getLocation());
    }
}
