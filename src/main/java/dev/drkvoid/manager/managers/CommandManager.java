package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.commands.DrTeleportCommand;
import dev.drkvoid.manager.commands.ImportCommand;
import dev.drkvoid.manager.features.homes.Homes;
import dev.drkvoid.manager.features.others.RandomTeleport;
import dev.drkvoid.manager.features.teleport.Teleport;
import dev.drkvoid.manager.features.warps.Warps;

import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Enables configured plugin features and binds their commands and tab completers.
 */
public class CommandManager {

    private final ReTeleport plugin;
    private final FileConfiguration config;

    public CommandManager(ReTeleport plugin) {
        this.plugin = plugin;
        this.config = plugin.getConfig();
        registerFeatures();
    }


    // ========================================================================
    //  Feature & command registration
    // ========================================================================

    private void registerFeatures() {
        if (config.getBoolean("homes.enabled", true)) {
            Homes homesFeature = new Homes(plugin);
            plugin.setHomesFeature(homesFeature);
            registerCommands(homesFeature, homesFeature, "homes", "delhome", "home", "adminhome");
            plugin.getLogger().info("Homes feature has been enabled.");
        }

        if (config.getBoolean("warps.enabled", true)) {
            Warps warpsFeature = new Warps(plugin);
            plugin.setWarpsFeature(warpsFeature);
            registerCommands(warpsFeature, warpsFeature, "warp", "warps", "setwarp", "delwarp");
            plugin.getLogger().info("Warps feature has been enabled.");
        }

        if (config.getBoolean("teleport.enabled", true)) {
            Teleport teleportFeature = new Teleport(plugin);
            plugin.setTeleportFeature(teleportFeature);
            registerCommands(teleportFeature, teleportFeature,
                    "tpa", "tpahere", "tpahereall", "tpaccept", "tpdeny", "tpacancel", "tpatoggle", "back");
            plugin.getLogger().info("Teleport feature has been enabled.");
        }

        if (config.getBoolean("rtp.enabled", true)) {
            RandomTeleport rtpFeature = new RandomTeleport(plugin);
            registerCommands(rtpFeature, rtpFeature, "rtp");
            plugin.getLogger().info("Random Teleport (RTP) feature has been enabled.");
        }

        ImportCommand importCmd = new ImportCommand(plugin);
        registerCommands(importCmd, importCmd, "import");

        DrTeleportCommand mainCmd = new DrTeleportCommand(plugin);
        registerCommands(mainCmd, mainCmd, "drteleport");
    }

    private void registerCommands(CommandExecutor executor, TabCompleter completer, String... names) {
        for (String name : names) {
            PluginCommand command = plugin.getCommand(name);
            if (command == null) {
                plugin.getLogger().warning("Could not register command '" + name + "'. Make sure it is in plugin.yml!");
                continue;
            }

            command.setExecutor(executor);
            command.setTabCompleter(completer);
        }
    }
}
