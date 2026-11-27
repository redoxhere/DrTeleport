package dev.drkvoid.manager.commands;

import dev.drkvoid.manager.ReTeleport;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Dispatcher for the /drteleport administrative command (/drteleport reload, /drteleport reportissue).
 */
public class DrTeleportCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of("reload", "reportissue");

    private final ReloadCommand reloadCommand;
    private final ReportIssues reportIssues;

    public DrTeleportCommand(ReTeleport plugin) {
        this.reloadCommand = new ReloadCommand(plugin);
        this.reportIssues = new ReportIssues();
    }


    // ========================================================================
    //  Command routing
    // ========================================================================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("drteleport.admin")) {
            sender.sendMessage("§cYou don't have permission to use this command!");
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> handleReload(sender, args);
            case "reportissue" -> handleReportIssue(sender, args);
            default -> sender.sendMessage("§cUnknown subcommand. Available: reload, reportissue");
        }
        return true;
    }

    private void handleReload(CommandSender sender, String[] args) {
        if (args.length > 1) {
            sender.sendMessage("§cUsage: /drteleport reload");
            return;
        }

        reloadCommand.execute(sender);
    }

    private void handleReportIssue(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("§cUsage: /drteleport reportissue <message>");
            return;
        }

        String message = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
        if (message.isEmpty()) {
            sender.sendMessage("§cUsage: /drteleport reportissue <message>");
            return;
        }

        reportIssues.execute(sender, message);
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("""
                §7Available subcommands:
                §7- §areload §8- Reload all configuration files
                §7- §areportissue §8- Report an issue to devs
                """);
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
        return SUBCOMMANDS.stream()
                .filter(sub -> sub.startsWith(typed))
                .toList();
    }
}
