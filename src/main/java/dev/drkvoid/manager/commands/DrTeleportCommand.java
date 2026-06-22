package dev.drkvoid.manager.commands;

import dev.drkvoid.manager.main;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

public class DrTeleportCommand implements CommandExecutor, TabCompleter {
   private final main plugin;
   private final ReloadCommand reloadCommand;

   public DrTeleportCommand(main plugin) {
      this.plugin = plugin;
      this.reloadCommand = new ReloadCommand(plugin);
   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if (!sender.hasPermission("drteleport.admin")) {
         sender.sendMessage("§cYou don't have permission to use this command!");
         return true;
      } else if (args.length == 0) {
         sender.sendMessage("§7Available subcommands:");
         sender.sendMessage("§7- §areload §8- Reload all configuration files");
         return true;
      } else {
         switch (args[0].toLowerCase()) {
            case "reload":
               if (args.length > 1) {
                  sender.sendMessage("§cUsage: /drteleport reload");
                  return true;
               }

               return this.reloadCommand.execute(sender, new String[0]);
            default:
               sender.sendMessage("§cUnknown subcommand. Available: reload");
               return true;
         }
      }
   }

   public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
      List<String> completions = new ArrayList();
      if (args.length == 1 && sender.hasPermission("drteleport.admin")) {
         completions.add("reload");
      }

      return completions;
   }
}
