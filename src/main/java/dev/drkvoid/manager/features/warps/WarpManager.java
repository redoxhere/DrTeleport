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
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class WarpManager {
    private final Warps main;
    private List<WarpData> warps = new ArrayList();

    public WarpManager(Warps main) {
        this.main = main;
    }

    public String getPlayerIdentifier(Player player) {
        return player.getUniqueId().toString();
    }

    public void addWarpExternal(String name, String ownerId, String ownerName, Location loc) {
        this.warps.add(new WarpData(name, ownerId, ownerName, loc, (String)null, System.currentTimeMillis(), true, (String)null, (String)null));
    }

    public void createWarp(Player player, String name, String password, String description, String aliasCommand) {
        if (this.getWarp(name).isPresent()) {
            MessageUtil.sendMessage(player, "create.name-exists", "warps.", "%name%", name);
            SoundUtil.playSound(player, "error");
        } else if (!name.matches("^[a-zA-Z0-9_]+$")) {
            MessageUtil.sendMessage(player, "create.invalid-name", "warps.");
            SoundUtil.playSound(player, "error");
        } else {
            int limit = this.getWarpLimit(player);
            if (this.getWarpsByOwner(player).size() >= limit) {
                MessageUtil.sendMessage(player, "create.limit-reached", "warps.", "%limit%", String.valueOf(limit));
            } else {
                boolean isAdminWarp = player.hasPermission("drteleport.admin");
                WarpData newWarp = new WarpData(name, this.getPlayerIdentifier(player), player.getName(), player.getLocation(), password, System.currentTimeMillis(), isAdminWarp, description, aliasCommand);
                this.warps.add(newWarp);

                if (isAdminWarp && aliasCommand != null && !aliasCommand.isEmpty()) {
                    main.getCommandRegistrar().registerAliasCommand(aliasCommand, name);
                    if (main.plugin.getConfig().getBoolean("warps.auto-whitelist", true)) {
                        String format = main.plugin.getConfig().getString("warps.whitelist-command-format", "cw add default %command%");
                        String cmdToRun = format.replace("%command%", aliasCommand);
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmdToRun);
                    }
                }

                MessageUtil.sendMessage(player, "create.success", "warps.", "%name%", name);
                SoundUtil.playSound(player, "success");
                this.saveWarps();
            }
        }
    }

    public void deleteWarp(Player player, String name) {
        Optional<WarpData> warpOpt = this.getWarp(name);
        if (warpOpt.isEmpty()) {
            MessageUtil.sendMessage(player, "teleport.not-found", "warps.", "%name%", name);
            SoundUtil.playSound(player, "error");
        } else {
            WarpData warp = (WarpData)warpOpt.get();
            boolean isAdmin = player.hasPermission("drteleport.warps.*");
            boolean isOwner = warp.getOwnerIdentifier().equals(this.getPlayerIdentifier(player));
            if (!isAdmin && !isOwner) {
                MessageUtil.sendMessage(player, "delete.not-owner", "warps.");
                SoundUtil.playSound(player, "error");
            } else {
                if (warp.isAdminWarp() && warp.getAliasCommand() != null && !warp.getAliasCommand().isEmpty()) {
                    main.getCommandRegistrar().unregisterAliasCommand(warp.getAliasCommand());
                }
                this.warps.remove(warp);
                MessageUtil.sendMessage(player, "delete.success", "warps.", "%name%", name);
                SoundUtil.playSound(player, "success");
                this.saveWarps();
            }

        }
    }

    public void teleportToWarp(Player player, String name, String passwordAttempt) {
        Optional<WarpData> warpOpt = this.getWarp(name);
        if (warpOpt.isEmpty()) {
            MessageUtil.sendMessage(player, "teleport.not-found", "warps.", "%name%", name);
            SoundUtil.playSound(player, "error");
        } else {
            WarpData warp = (WarpData)warpOpt.get();
            boolean isOwner = warp.getOwnerIdentifier().equals(this.getPlayerIdentifier(player));
            if (warp.hasPassword() && !isOwner) {
                if (passwordAttempt == null) {
                    main.playersEnteringPassword.put(player.getUniqueId(), warp);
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

            this.initiateTeleport(player, warp.getLocation(), warp.getName());
        }
    }

    public List<WarpData> getAllWarps() {
        List<WarpData> sorted = new ArrayList(this.warps);
        sorted.sort((w1, w2) -> {
            if (w1.isAdminWarp() != w2.isAdminWarp()) {
                return w1.isAdminWarp() ? -1 : 1;
            } else {
                return Long.compare(w1.getCreationTimestamp(), w2.getCreationTimestamp());
            }
        });
        return sorted;
    }

    public List<WarpData> getWarpsByOwner(Player player) {
        String identifier = this.getPlayerIdentifier(player);
        return (List)this.warps.stream().filter((w) -> w.getOwnerIdentifier().equals(identifier)).collect(Collectors.toList());
    }

    public Optional<WarpData> getWarp(String name) {
        return this.warps.stream().filter((warp) -> warp.getName().equalsIgnoreCase(name)).findFirst();
    }

    public int getWarpLimit(Player player) {
        return !player.hasPermission("drteleport.warps.create.multiple.*") && !player.hasPermission("drteleport.warps.*") ? player.getEffectivePermissions().stream().map(PermissionAttachmentInfo::getPermission).filter((p) -> p.startsWith("drteleport.warps.create.multiple.")).map((p) -> p.substring("drteleport.warps.create.multiple.".length())).mapToInt((s) -> {
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException var2) {
                return 0;
            }
        }).max().orElse(player.hasPermission("drteleport.warps.create") ? 1 : 0) : Integer.MAX_VALUE;
    }

    public void initiateTeleport(Player player, Location location, String warpName) {
        if (!main.activeTeleports.containsKey(player.getUniqueId())) {
            if (SafeTP.safeTeleport(player, location)) {
                int delay = main.plugin.getConfig().getInt("warps.teleport-delay", 5);
                if (delay > 0 && !player.hasPermission("drteleport.warps.bypasscooldown")) {
                    main.teleportStartLocations.put(player.getUniqueId(), player.getLocation());
                    SoundUtil.playSound(player, "teleport_initiated");
                    BukkitTask task = (new BukkitRunnable() {
                        private int timeLeft = delay;

                        public void run() {
                            if (this.timeLeft <= 0) {
                                player.teleport(location);
                                MessageUtil.sendMessage(player, "teleport.success", "warps.", "%name%", warpName);
                                player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
                                SoundUtil.playSound(player, "success");
                                main.activeTeleports.remove(player.getUniqueId());
                                main.teleportStartLocations.remove(player.getUniqueId());
                                this.cancel();
                            } else {
                                String timerMessage = MessageUtil.getMessage("teleport.timer", "warps.", "%time%", String.valueOf(this.timeLeft));
                                player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(timerMessage));
                                SoundUtil.playSound(player, "tick");
                                --this.timeLeft;
                            }
                        }
                    }).runTaskTimer(main.plugin, 0L, 20L);
                    main.activeTeleports.put(player.getUniqueId(), task);
                } else {
                    player.teleport(location);
                    MessageUtil.sendMessage(player, "teleport.success", "warps.", "%name%", warpName);
                    SoundUtil.playSound(player, "success");
                }
            }
        }
    }

    public void loadWarps() {
        this.warps.clear();
        ConfigurationSection warpsSection = main.plugin.getConfigManager().getWarpsConfig().getConfigurationSection("warps");
        if (warpsSection == null) {
            if (!main.plugin.getConfig().getBoolean("test-mode", false)) {
                ConsoleUtil.info("No warp data found to load.");
            }

        } else {
            for(String warpName : warpsSection.getKeys(false)) {
                String path = warpName + ".";
                String ownerId = warpsSection.getString(path + "ownerIdentifier");
                String ownerName = warpsSection.getString(path + "ownerName");
                String locStr = warpsSection.getString(path + "location");
                String password = warpsSection.getString(path + "password");
                String description = warpsSection.getString(path + "description");
                String aliasCommand = warpsSection.getString(path + "aliasCommand");
                long timestamp = warpsSection.getLong(path + "creationTimestamp");
                boolean isAdminWarp = warpsSection.getBoolean(path + "isAdminWarp", false);
                Location loc = LocationUtil.deserialize(locStr);
                if (loc != null) {
                    WarpData warpData = new WarpData(warpName, ownerId, ownerName, loc, password, timestamp, isAdminWarp, description, aliasCommand);
                    this.warps.add(warpData);
                    if (isAdminWarp && aliasCommand != null && !aliasCommand.isEmpty()) {
                        main.getCommandRegistrar().registerAliasCommand(aliasCommand, warpName);
                    }
                } else {
                    ConsoleUtil.warn("Could not load warp '" + warpName + "' due to an invalid location.");
                }
            }

        }
    }

    public void saveWarps() {
        FileConfiguration warpsConfig = main.plugin.getConfigManager().getWarpsConfig();
        warpsConfig.set("warps", (Object)null);

        for(WarpData warp : this.warps) {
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

        main.plugin.getConfigManager().saveWarpsConfig();
    }
}