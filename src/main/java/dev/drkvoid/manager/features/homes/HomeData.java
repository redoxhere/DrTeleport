package dev.drkvoid.manager.features.homes;

import org.bukkit.Location;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * A single saved home — name, location, and when it was created.
 * Immutable once constructed (location object itself is mutable in Bukkit,
 * but we don't expose a setter so it stays stable in practice).
 */
class HomeData {

    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm");

    private final String name;              // display/lookup name (usually a number like "1", "2")
    private final String ownerIdentifier;   // UUID string of the player who owns it
    private final Location location;        // where this home is set
    private final long creationTimestamp;    // epoch millis when it was created

    HomeData(String name, String ownerIdentifier, Location location, long creationTimestamp) {
        this.name = name;
        this.ownerIdentifier = ownerIdentifier;
        this.location = location;
        this.creationTimestamp = creationTimestamp;
    }

    String getName() {
        return name;
    }

    String getOwnerIdentifier() {
        return ownerIdentifier;
    }

    Location getLocation() {
        return location;
    }

    long getCreationTimestamp() {
        return creationTimestamp;
    }

    /**
     * Returns a human-readable date like "2024-03-15 14:30" for GUI lore lines.
     */
    String getFormattedCreationDate() {
        return DATE_FORMAT.format(new Date(creationTimestamp));
    }
}