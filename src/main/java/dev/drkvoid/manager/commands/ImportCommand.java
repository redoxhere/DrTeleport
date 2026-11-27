package dev.drkvoid.manager.commands;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.EssentialsImporter;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Handles /import &lt;homes|warps&gt; to migrate saved homes or warps from EssentialsX.
 */
public class ImportCommand implements CommandExecutor, TabCompleter {

    private static final List<String> IMPORT_TYPES = List.of("homes", "warps");

    private final ReTeleport plugin;

    public ImportCommand(ReTeleport plugin) {
        this.plugin = plugin;
    }


    // ========================================================================
    //  Command handling
    // ========================================================================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("drteleport.admin")) {
            sender.sendMessage("§cYou do not have permission to use this command.");
            return true;
        }

        if (args.length != 1) {
            sender.sendMessage("§cUsage: /import <homes|warps>");
            return true;
        }

        String type = args[0].toLowerCase(Locale.ROOT);
        if (!type.equals("homes") && !type.equals("warps")) {
            sender.sendMessage("§cInvalid import type. Use homes or warps.");
            return true;
        }

        if (Bukkit.getPluginManager().getPlugin("Essentials") == null) {
            sender.sendMessage("§cEssentialsX is not loaded. Cannot import " + type + ".");
            return true;
        }

        if (type.equals("homes") && plugin.getHomesFeature() == null) {
            sender.sendMessage("§cHomes feature is disabled. Cannot import homes.");
            return true;
        }

        if (type.equals("warps") && plugin.getWarpsFeature() == null) {
            sender.sendMessage("§cWarps feature is disabled. Cannot import warps.");
            return true;
        }

        sender.sendMessage("§eStarting import process for " + type + "...");

        // Run on main thread because HomeManager/WarpManager maps and YamlConfiguration are not thread-safe
        int importedCount = type.equals("homes")
                ? EssentialsImporter.importHomes(plugin)
                : EssentialsImporter.importWarps(plugin);

        sender.sendMessage("§aSuccessfully imported " + importedCount + " " + type + " from Essentials.");
        return true;
    }


    // ========================================================================
    //  Tab completion
    // ========================================================================

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1 || !sender.hasPermission("drteleport.admin")) {
            return Collections.emptyList();
        }

        String typed = args[0].toLowerCase(Locale.ROOT);
        return IMPORT_TYPES.stream()
                .filter(type -> type.startsWith(typed))
                .toList();
    }
}
