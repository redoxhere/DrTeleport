package dev.drkvoid.manager.commands;

import dev.drkvoid.manager.main;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

public class DrTeleportCommand implements CommandExecutor, TabCompleter {
   private final ReloadCommand reloadCommand;
   private final ReportIssues reportIssues;
   public DrTeleportCommand(main plugin) {
      reloadCommand = new ReloadCommand(plugin);
      reportIssues = new ReportIssues();
   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if (!sender.hasPermission("drteleport.admin")) sender.sendMessage("§cYou don't have permission to use this command!");
      else if (args.length == 0) sender.sendMessage("""
                        §7Available subcommands:
                        §7- §areload §8- Reload all configuration files
                        §7- §areportissue §8- Report an issue to devs
                        """);
      else switch (args[0].toLowerCase()) {
            case "reload" -> {

               if (args.length > 1) {
                  sender.sendMessage("§cUsage: /drteleport reload");
                  return true;
               }
               reloadCommand.execute(sender, new String[0]);
            }
            case "reportissue" -> {
               if (args.length < 2){
                  sender.sendMessage("§cUsage: /drteleport reportissue <message>");
                  return true;
               }
               reportIssues.execute(sender, args[1]);
            }
            default -> {
               sender.sendMessage("§cUnknown subcommand. Available: reload");
            }
         }
      return true;
   }

   public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
      if (args.length == 1 && sender.hasPermission("drteleport.admin")) return List.of("reload", "reportissue");
      return null;
   }
}
