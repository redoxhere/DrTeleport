package dev.drkvoid.manager.features.warps;

import dev.drkvoid.manager.utils.ConsoleUtil;
import dev.drkvoid.manager.utils.LocationUtil;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;
import dev.drkvoid.manager.utils.assets.SafeTP;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence and business logic for warps.
 * Manages CRUD operations, password verification, teleport warmups, alias registration, and YAML storage.
 */
public class WarpManager {

    private static final String MULTI_LIMIT_PREFIX = "drteleport.warps.create.multiple.";

    private final Warps warps;
    private final List<WarpData> registeredWarps = new ArrayList<>();


    public WarpManager(Warps warps) {
        this.warps = warps;
    }


    // ========================================================================
    //  Player identity helpers
    // ========================================================================

    /** UUID string keeps warp ownership intact across name changes. */
    public String getPlayerIdentifier(Player player) {
        return player.getUniqueId().toString();
    }


    // ========================================================================
    //  Warp CRUD
    // ========================================================================

    /** Adds an admin warp silently — used by EssentialsX importer. */
    public void addWarpExternal(String name, String ownerId, String ownerName, Location location) {
        registeredWarps.add(new WarpData(
                name, ownerId, ownerName, location, null, System.currentTimeMillis(), true, null, null));
    }

    /** Creates a new warp after validating name, uniqueness, and player warp limit. */
    public void createWarp(Player player, String name, String password, String description, String aliasCommand) {
        if (getWarp(name).isPresent()) {
            MessageUtil.sendMessage(player, "create.name-exists", "warps.", "%name%", name);
            SoundUtil.playSound(player, "error");
            return;
        }

        if (!name.matches("^[a-zA-Z0-9_]+$")) {
            MessageUtil.sendMessage(player, "create.invalid-name", "warps.");
            SoundUtil.playSound(player, "error");
            return;
        }

        int limit = getWarpLimit(player);
        if (getWarpsByOwner(player).size() >= limit) {
            MessageUtil.sendMessage(player, "create.limit-reached", "warps.", "%limit%", String.valueOf(limit));
            SoundUtil.playSound(player, "error");
            return;
        }

        boolean isAdminWarp = player.hasPermission("drteleport.admin");
        String cleanAlias = normalizeAlias(aliasCommand);

        WarpData newWarp = new WarpData(
                name,
                getPlayerIdentifier(player),
                player.getName(),
                player.getLocation(),
                password,
                System.currentTimeMillis(),
                isAdminWarp,
                description,
                cleanAlias
        );
        registeredWarps.add(newWarp);

        if (isAdminWarp && cleanAlias != null) {
            registerAliasAndWhitelist(cleanAlias, name);
        }

        MessageUtil.sendMessage(player, "create.success", "warps.", "%name%", name);
        SoundUtil.playSound(player, "success");
        saveWarps();
    }

    /** Deletes a warp if the player owns it or has admin warp permissions. */
    public void deleteWarp(Player player, String name) {
        Optional<WarpData> found = getWarp(name);
        if (found.isEmpty()) {
            MessageUtil.sendMessage(player, "teleport.not-found", "warps.", "%name%", name);
            SoundUtil.playSound(player, "error");
            return;
        }

        WarpData warp = found.get();
        boolean isAdmin = player.hasPermission("drteleport.warps.*");

        if (!isAdmin && !isOwner(player, warp)) {
            MessageUtil.sendMessage(player, "delete.not-owner", "warps.");
            SoundUtil.playSound(player, "error");
            return;
        }

        if (warp.isAdminWarp() && warp.getAliasCommand() != null && !warp.getAliasCommand().isEmpty()) {
            warps.getCommandRegistrar().unregisterAliasCommand(warp.getAliasCommand());
        }

        registeredWarps.remove(warp);
        // Drop any pending chat password prompts referencing the deleted warp
        warps.playersEnteringPassword.values().removeIf(pending -> pending.equals(warp));

        MessageUtil.sendMessage(player, "delete.success", "warps.", "%name%", name);
        SoundUtil.playSound(player, "success");
        saveWarps();
    }


    // ========================================================================
    //  Warp lookup & limits
    // ========================================================================

    /** Returns all warps sorted with admin warps first, then oldest-to-newest. */
    public List<WarpData> getAllWarps() {
        List<WarpData> sorted = new ArrayList<>(registeredWarps);
        sorted.sort(Comparator.comparing(WarpData::isAdminWarp).reversed()
                .thenComparingLong(WarpData::getCreationTimestamp));
        return sorted;
    }

    /** Returns all warps owned by the given player. */
    public List<WarpData> getWarpsByOwner(Player player) {
        String identifier = getPlayerIdentifier(player);
        return registeredWarps.stream()
                .filter(warp -> identifier.equals(warp.getOwnerIdentifier()))
                .toList();
    }

    /** Case-insensitive lookup for a warp by name. */
    public Optional<WarpData> getWarp(String name) {
        return registeredWarps.stream()
                .filter(warp -> warp.getName().equalsIgnoreCase(name))
                .findFirst();
    }

    /**
     * Resolves the maximum number of warps this player may own.
     * Wildcard perms grant unlimited; numbered perms pick the highest value.
     */
    public int getWarpLimit(Player player) {
        if (player.hasPermission("drteleport.warps.create.multiple.*")
                || player.hasPermission("drteleport.warps.*")) {
            return Integer.MAX_VALUE;
        }

        int highest = -1;
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue()) {
                continue;
            }
            String perm = info.getPermission();
            if (!perm.startsWith(MULTI_LIMIT_PREFIX)) {
                continue;
            }
            try {
                highest = Math.max(highest, Integer.parseInt(perm.substring(MULTI_LIMIT_PREFIX.length())));
            } catch (NumberFormatException ignored) {
                // ignore malformed permission nodes
            }
        }

        if (highest >= 0) {
            return highest;
        }
        return player.hasPermission("drteleport.warps.create") ? 1 : 0;
    }


    // ========================================================================
    //  Teleportation with password check & warmup
    // ========================================================================

    /**
     * Teleports a player to a warp, prompting for password in chat if protected
     * and the player is not the owner.
     */
    public void teleportToWarp(Player player, String name, String passwordAttempt) {
        Optional<WarpData> found = getWarp(name);
        if (found.isEmpty()) {
            MessageUtil.sendMessage(player, "teleport.not-found", "warps.", "%name%", name);
            SoundUtil.playSound(player, "error");
            return;
        }

        WarpData warp = found.get();

        if (warp.hasPassword() && !isOwner(player, warp)) {
            if (passwordAttempt == null) {
                warps.playersEnteringPassword.put(player.getUniqueId(), warp);
                MessageUtil.sendMessage(player, "password.prompt", "warps.", "%name%", warp.getName());
                SoundUtil.playSound(player, "gui_click");
                return;
            }

            if (!warp.getPassword().equals(passwordAttempt)) {
                MessageUtil.sendMessage(player, "password.incorrect", "warps.");
                SoundUtil.playSound(player, "error");
                return;
            }
        }

        initiateTeleport(player, warp.getLocation(), warp.getName());
    }

    /**
     * Starts a safe teleport with an optional warmup countdown.
     * Moving to another block during the countdown cancels it (see Warps.onPlayerMove).
     */
    public void initiateTeleport(Player player, Location location, String warpName) {
        UUID playerId = player.getUniqueId();
        if (warps.activeTeleports.containsKey(playerId)) {
            return;
        }

        if (!SafeTP.safeTeleport(player, location)) {
            return;
        }

        int delay = warps.plugin.getConfig().getInt("warps.teleport-delay", 5);
        if (delay <= 0 || player.hasPermission("drteleport.warps.bypasscooldown")) {
            performTeleport(player, location, warpName);
            return;
        }

        warps.teleportStartLocations.put(playerId, player.getLocation());
        SoundUtil.playSound(player, "teleport_initiated");

        BukkitTask task = new BukkitRunnable() {
            int secondsLeft = delay;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    warps.cleanupWarmup(player);
                    cancel();
                    return;
                }

                if (secondsLeft <= 0) {
                    performTeleport(player, location, warpName);
                    warps.cleanupWarmup(player);
                    cancel();
                    return;
                }

                String timerMsg = MessageUtil.getMessage("teleport.timer", "warps.",
                        "%time%", String.valueOf(secondsLeft));
                player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(timerMsg));
                SoundUtil.playSound(player, "tick");
                secondsLeft--;
            }
        }.runTaskTimer(warps.plugin, 0L, 20L);

        warps.activeTeleports.put(playerId, task);
    }

    private void performTeleport(Player player, Location location, String warpName) {
        player.teleport(location);
        MessageUtil.sendMessage(player, "teleport.success", "warps.", "%name%", warpName);
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
        SoundUtil.playSound(player, "success");
    }


    // ========================================================================
    //  YAML persistence
    // ========================================================================

    /** Loads all warps from playerdata/warps.yml and registers admin aliases. */
    public void loadWarps() {
        registeredWarps.clear();

        ConfigurationSection warpsSection = warps.plugin.getConfigManager()
                .getWarpsConfig().getConfigurationSection("warps");
        if (warpsSection == null) {
            if (!warps.plugin.getConfig().getBoolean("test-mode", false)) {
                ConsoleUtil.info("No warp data found to load.");
            }
            return;
        }

        for (String warpName : warpsSection.getKeys(false)) {
            String path = warpName + ".";
            String ownerId = warpsSection.getString(path + "ownerIdentifier", "");
            String ownerName = warpsSection.getString(path + "ownerName", "Unknown");
            String locStr = warpsSection.getString(path + "location");
            String password = warpsSection.getString(path + "password");
            String description = warpsSection.getString(path + "description");
            String aliasCommand = normalizeAlias(warpsSection.getString(path + "aliasCommand"));
            long timestamp = warpsSection.getLong(path + "creationTimestamp");
            boolean isAdminWarp = warpsSection.getBoolean(path + "isAdminWarp", false);

            Location loc = LocationUtil.deserialize(locStr);
            if (loc == null) {
                ConsoleUtil.warn("Could not load warp '" + warpName + "' due to an invalid location.");
                continue;
            }

            registeredWarps.add(new WarpData(
                    warpName, ownerId, ownerName, loc, password, timestamp, isAdminWarp, description, aliasCommand));

            if (isAdminWarp && aliasCommand != null) {
                warps.getCommandRegistrar().registerAliasCommand(aliasCommand, warpName);
            }
        }
    }

    /** Writes all registered warps to playerdata/warps.yml. */
    public void saveWarps() {
        FileConfiguration warpsConfig = warps.plugin.getConfigManager().getWarpsConfig();
        warpsConfig.set("warps", null);

        for (WarpData warp : registeredWarps) {
            String path = "warps." + warp.getName() + ".";
            warpsConfig.set(path + "ownerIdentifier", warp.getOwnerIdentifier());
            warpsConfig.set(path + "ownerName", warp.getOwnerName());
            warpsConfig.set(path + "location", LocationUtil.serialize(warp.getLocation()));
            warpsConfig.set(path + "password", warp.getPassword());
            warpsConfig.set(path + "description", warp.getDescription());
            warpsConfig.set(path + "aliasCommand", warp.getAliasCommand());
            warpsConfig.set(path + "creationTimestamp", warp.getCreationTimestamp());
            warpsConfig.set(path + "isAdminWarp", warp.isAdminWarp());
        }

        warps.plugin.getConfigManager().saveWarpsConfig();
    }


    // ========================================================================
    //  Internal helpers
    // ========================================================================

    boolean isOwner(Player player, WarpData warp) {
        return getPlayerIdentifier(player).equals(warp.getOwnerIdentifier());
    }

    private void registerAliasAndWhitelist(String aliasCommand, String warpName) {
        warps.getCommandRegistrar().registerAliasCommand(aliasCommand, warpName);

        if (warps.plugin.getConfig().getBoolean("warps.auto-whitelist", true)) {
            String format = warps.plugin.getConfig()
                    .getString("warps.whitelist-command-format", "cw add default %command%");
            String cmdToRun = format.replace("%command%", aliasCommand);
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmdToRun);
        }
    }

    /** Strips any leading slash and converts blank aliases to null. */
    private static String normalizeAlias(String alias) {
        if (alias == null) {
            return null;
        }
        String trimmed = alias.trim();
        if (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1).trim();
        }
        return trimmed.isEmpty() ? null : trimmed;
    }
}