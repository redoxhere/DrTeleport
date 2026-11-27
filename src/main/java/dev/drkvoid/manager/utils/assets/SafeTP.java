package dev.drkvoid.manager.utils.assets;

import dev.drkvoid.manager.utils.MessageUtil;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Destination safety validation and two-attempt unsafe-teleport confirmation tracking.
 */
public class SafeTP {

    private static final long BYPASS_WINDOW_MS = 60_000L;
    private static final Map<UUID, Map<Location, Long>> unsafeTeleportAttempts = new ConcurrentHashMap<>();

    /**
     * Checks that a destination has solid non-hazardous ground beneath the player
     * and two passable, non-hazardous blocks for feet and head.
     */
    public static boolean isSafe(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return false;
        }

        Block feet = loc.clone().getBlock();
        Block head = loc.clone().add(0.0, 1.0, 0.0).getBlock();
        Block ground = loc.clone().subtract(0.0, 1.0, 0.0).getBlock();

        if (!ground.getType().isSolid() || isHazardous(ground)) {
            return false;
        }

        if (!feet.isPassable() || !head.isPassable()) {
            return false;
        }

        return !isHazardous(feet) && !isHazardous(head);
    }

    /**
     * Returns true if the destination is safe, or if the player confirms by repeating
     * the teleport within 60 seconds of an unsafe-location warning.
     */
    public static boolean safeTeleport(Player player, Location location) {
        if (isSafe(location)) {
            return true;
        }

        long now = System.currentTimeMillis();
        Map<Location, Long> attempts = unsafeTeleportAttempts
                .computeIfAbsent(player.getUniqueId(), id -> new ConcurrentHashMap<>());

        // Prune expired confirmation entries so long-running servers don't leak locations
        attempts.entrySet().removeIf(entry -> now - entry.getValue() >= BYPASS_WINDOW_MS);

        Long previousAttempt = attempts.get(location);
        if (previousAttempt != null) {
            attempts.remove(location);
            MessageUtil.sendMessage(player, "teleport.unsafe-bypassed", "");
            return true;
        }

        MessageUtil.sendMessage(player, "teleport.unsafe-location", "");
        attempts.put(location, now);
        return false;
    }

    private static boolean isHazardous(Block block) {
        Material type = block.getType();
        return type == Material.LAVA
                || type == Material.FIRE
                || type == Material.CACTUS
                || type == Material.MAGMA_BLOCK
                || type == Material.CAMPFIRE
                || Tag.CAMPFIRES.isTagged(type)
                || type == Material.SWEET_BERRY_BUSH
                || type == Material.POWDER_SNOW;
    }
}
