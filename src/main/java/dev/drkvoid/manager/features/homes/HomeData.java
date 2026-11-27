package dev.drkvoid.manager.features.homes;

import org.bukkit.Location;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * A single saved home — name, location, and when it was created.
 * Immutable once constructed (the Location object itself is mutable in Bukkit,
 * but no setter is exposed so it remains stable in practice).
 */
public class HomeData {

    // Thread-safe formatter for GUI lore lines
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    private final String name;              // display/lookup name (usually a number like "1", "2")
    private final String ownerIdentifier;   // UUID string of the player who owns it
    private final Location location;        // where this home is set
    private final long creationTimestamp;   // epoch millis when it was created

    public HomeData(String name, String ownerIdentifier, Location location, long creationTimestamp) {
        this.name = name;
        this.ownerIdentifier = ownerIdentifier;
        this.location = location;
        this.creationTimestamp = creationTimestamp;
    }

    public String getName() {
        return name;
    }

    public String getOwnerIdentifier() {
        return ownerIdentifier;
    }

    public Location getLocation() {
        return location;
    }

    public long getCreationTimestamp() {
        return creationTimestamp;
    }

    /**
     * Returns a human-readable date like "2024-03-15 14:30" for GUI lore lines.
     */
    public String getFormattedCreationDate() {
        return DATE_FORMAT.format(Instant.ofEpochMilli(creationTimestamp));
    }
}