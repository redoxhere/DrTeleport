package dev.drkvoid.manager.utils;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/**
 * Compact string serialization and deserialization for Bukkit {@link Location} objects.
 * Format: {@code world:x:y:z:yaw:pitch}
 */
public class LocationUtil {

    /** Serializes a Location to {@code world:x:y:z:yaw:pitch}, or null if invalid. */
    public static String serialize(Location location) {
        if (location == null || location.getWorld() == null) {
            return null;
        }

        return location.getWorld().getName()
                + ":" + location.getX()
                + ":" + location.getY()
                + ":" + location.getZ()
                + ":" + location.getYaw()
                + ":" + location.getPitch();
    }

    /** Deserializes a {@code world:x:y:z:yaw:pitch} string, returning null if malformed or world missing. */
    public static Location deserialize(String serialized) {
        if (serialized == null || serialized.isEmpty()) {
            return null;
        }

        String[] parts = serialized.split(":");
        if (parts.length != 6) {
            return null;
        }

        World world = Bukkit.getWorld(parts[0]);
        if (world == null) {
            return null;
        }

        try {
            double x = Double.parseDouble(parts[1]);
            double y = Double.parseDouble(parts[2]);
            double z = Double.parseDouble(parts[3]);
            float yaw = Float.parseFloat(parts[4]);
            float pitch = Float.parseFloat(parts[5]);
            return new Location(world, x, y, z, yaw, pitch);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
