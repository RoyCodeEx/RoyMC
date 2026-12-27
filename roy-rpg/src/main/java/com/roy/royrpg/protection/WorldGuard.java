package com.roy.royrpg.protection;

import com.roy.roycore.RoyCorePlugin;
import com.roy.royrpg.RoyRPGPlugin;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * 0.5.0 공통 월드 가드 — 분리 월드(RoyCore {@code worlds.disabled}: Arcade, Atelier 등)에서는
 * RoyRPG 스킬·보조직업·퀘스트 XP/집계를 수행하지 않도록 합니다.
 */
public final class WorldGuard {
    private WorldGuard() {
    }

    public static boolean isDisabled(RoyRPGPlugin plugin, Player player) {
        if (player == null) {
            return false;
        }
        return isDisabled(plugin, player.getWorld());
    }

    public static boolean isDisabled(RoyRPGPlugin plugin, Location location) {
        if (location == null) {
            return false;
        }
        return isDisabled(plugin, location.getWorld());
    }

    public static boolean isDisabled(RoyRPGPlugin plugin, World world) {
        if (world == null) {
            return false;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        return core != null && core.isDisabledWorld(world);
    }
}
