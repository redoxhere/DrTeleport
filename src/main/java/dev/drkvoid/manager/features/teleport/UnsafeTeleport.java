package dev.drkvoid.manager.features.teleport;

import org.bukkit.Location;

import java.util.UUID;

/**
 * Holds info about a teleport to a potentially dangerous location
 * (e.g. lava, void, mid-air) that needs player confirmation before executing.
 *
 * Not currently used — kept around for future "unsafe location warning" feature.
 */
class UnsafeTeleport {

    private final UUID playerId;       // who would be teleported
    private final Location destination; // where they'd land
    private final long timestamp;       // when this was created

    UnsafeTeleport(UUID playerId, Location destination) {
        this.playerId = playerId;
        this.destination = destination;
        this.timestamp = System.currentTimeMillis();
    }

    UUID getPlayerId() {
        return playerId;
    }

    Location getDestination() {
        return destination;
    }

    long getTimestamp() {
        return timestamp;
    }

    /**
     * Check if this pending unsafe teleport has gone stale.
     */
    boolean isExpired(long maxAgeMs) {
        return (System.currentTimeMillis() - timestamp) > maxAgeMs;
    }
}