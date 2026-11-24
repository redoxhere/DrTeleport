package dev.drkvoid.manager.features.warps;

import org.bukkit.Location;

import java.text.SimpleDateFormat;
import java.util.Date;

class WarpData {
    private final String name;
    private final String ownerIdentifier;
    private final String ownerName;
    private final String password;
    private final Location location;
    private final long creationTimestamp;
    private final boolean isAdminWarp;
    private final String description;
    private final String aliasCommand;

    public WarpData(String name, String ownerId, String ownerName, Location loc, String pass, long time, boolean isAdmin, String desc, String aliasCommand) {
        this.name = name;
        this.ownerIdentifier = ownerId;
        this.ownerName = ownerName;
        this.location = loc;
        this.password = pass;
        this.creationTimestamp = time;
        this.isAdminWarp = isAdmin;
        this.description = desc;
        this.aliasCommand = aliasCommand;
    }

    public WarpData(String name, String ownerId, String ownerName, Location loc, String pass, long time) {
        this(name, ownerId, ownerName, loc, pass, time, false, (String)null, (String)null);
    }

    public String getName() {
        return this.name;
    }

    public String getOwnerIdentifier() {
        return this.ownerIdentifier;
    }

    public String getOwnerName() {
        return this.ownerName;
    }

    public Location getLocation() {
        return this.location;
    }

    public String getPassword() {
        return this.password;
    }

    public long getCreationTimestamp() {
        return this.creationTimestamp;
    }

    public boolean isAdminWarp() {
        return this.isAdminWarp;
    }

    public boolean hasPassword() {
        return this.password != null && !this.password.isEmpty();
    }

    public String getFormattedCreationDate() {
        return (new SimpleDateFormat("yyyy-MM-dd")).format(new Date(this.creationTimestamp));
    }

    public String getDescription() {
        return this.description;
    }

    public String getAliasCommand() {
        return this.aliasCommand;
    }
}
