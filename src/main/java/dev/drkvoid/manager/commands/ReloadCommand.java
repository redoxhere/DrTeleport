package dev.drkvoid.manager.commands;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.ConsoleUtil;

import org.bukkit.command.CommandSender;

import java.util.logging.Level;

/**
 * Handles /drteleport reload — reloads configuration files, clears GUI template caches,
 * and refreshes saved homes/warps from disk.
 */
class ReloadCommand {

    private final ReTeleport plugin;

    ReloadCommand(ReTeleport plugin) {
        this.plugin = plugin;
    }

    /** Executes the config & feature data reload and prints any validation issues to the sender. */
    void execute(CommandSender sender) {
        if (!sender.hasPermission("drteleport.reload")) {
            sender.sendMessage("§cYou don't have permission to use this command!");
            return;
        }

        try {
            plugin.getConfigManager().reloadAllConfigs();
            plugin.getHeadManager().reload();
            plugin.getGuiButtonTemplate().clearCache();

            if (plugin.getHomesFeature() != null) {
                plugin.getHomesFeature().getHomeManager().loadHomes();
            }

            if (plugin.getWarpsFeature() != null) {
                plugin.getWarpsFeature().getWarpManager().loadWarps();
            }

            ConsoleUtil.printValidationLog(sender);
        } catch (Exception e) {
            ConsoleUtil.severe("Error while reloading configuration files!");
            plugin.getLogger().log(Level.SEVERE, "Failed to reload DrTeleport configurations", e);
            sender.sendMessage("§c❌ An error occurred while reloading configuration files.");
            sender.sendMessage("§cPlease check the console for details.");
        }
    }
}