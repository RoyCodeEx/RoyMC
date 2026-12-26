package com.roy.roycore.portal;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** Player return location saved per source world. */
public record ReturnPoint(String worldName, double x, double y, double z, float yaw, float pitch) {
    public static ReturnPoint fromLocation(Location location) {
        return new ReturnPoint(
                location.getWorld().getName(),
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch()
        );
    }

    public Location toLocation() {
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return null;
        }
        return new Location(world, x, y, z, yaw, pitch);
    }
}
