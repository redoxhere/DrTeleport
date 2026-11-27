package dev.drkvoid.manager.features.warps;

import org.bukkit.Location;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Immutable data model for a saved warp.
 * Holds ownership, location, optional password/description, and optional alias command.
 */
public class WarpData {

    // Thread-safe formatter for GUI lore lines
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter
            .ofPattern("yyyy-MM-dd")
            .withZone(ZoneId.systemDefault());

    private final String name;
    private final String ownerIdentifier;   // UUID string of creator (or "CONSOLE"/admin id on import)
    private final String ownerName;
    private final Location location;
    private final String password;          // nullable; non-empty means password-protected
    private final long creationTimestamp;
    private final boolean adminWarp;
    private final String description;       // nullable
    private final String aliasCommand;      // nullable; dynamically registered for admin warps

    public WarpData(String name, String ownerIdentifier, String ownerName, Location location,
                    String password, long creationTimestamp, boolean adminWarp,
                    String description, String aliasCommand) {
        this.name = name;
        this.ownerIdentifier = ownerIdentifier;
        this.ownerName = ownerName;
        this.location = location;
        this.password = password;
        this.creationTimestamp = creationTimestamp;
        this.adminWarp = adminWarp;
        this.description = description;
        this.aliasCommand = aliasCommand;
    }

    public WarpData(String name, String ownerIdentifier, String ownerName, Location location,
                    String password, long creationTimestamp) {
        this(name, ownerIdentifier, ownerName, location, password, creationTimestamp, false, null, null);
    }

    public String getName() {
        return name;
    }

    public String getOwnerIdentifier() {
        return ownerIdentifier;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public Location getLocation() {
        return location;
    }

    public String getPassword() {
        return password;
    }

    public long getCreationTimestamp() {
        return creationTimestamp;
    }

    public boolean isAdminWarp() {
        return adminWarp;
    }

    public boolean hasPassword() {
        return password != null && !password.isEmpty();
    }

    public String getDescription() {
        return description;
    }

    public String getAliasCommand() {
        return aliasCommand;
    }

    /** Returns a formatted creation date like "2024-03-15" for GUI lore. */
    public String getFormattedCreationDate() {
        return DATE_FORMAT.format(Instant.ofEpochMilli(creationTimestamp));
    }
}
