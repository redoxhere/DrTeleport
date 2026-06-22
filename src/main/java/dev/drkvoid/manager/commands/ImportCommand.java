package dev.drkvoid.manager.commands;

import dev.drkvoid.manager.main;
import dev.drkvoid.manager.utils.EssentialsImporter;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

public class ImportCommand implements CommandExecutor, TabCompleter {
   private final main plugin;

   public ImportCommand(main plugin) {
      this.plugin = plugin;
   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if (!sender.hasPermission("drteleport.admin")) {
         sender.sendMessage("§cYou do not have permission to use this command.");
         return true;
      } else if (args.length == 0) {
         sender.sendMessage("§cUsage: /import <homes|warps>");
         return true;
      } else {
         String type = args[0].toLowerCase();
         sender.sendMessage("§eStarting import process for " + type + "...");
         this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
            int count = 0;
            if (type.equals("homes")) {
               count = EssentialsImporter.importHomes(this.plugin);
            } else {
               if (!type.equals("warps")) {
                  sender.sendMessage("§cInvalid import type. Use homes or warps.");
                  return;
               }

               count = EssentialsImporter.importWarps(this.plugin);
            }

            final int finalCount = count;
            this.plugin.getServer().getScheduler().runTask(this.plugin, () -> sender.sendMessage("§aSuccessfully imported " + finalCount + " " + type + " from Essentials."));
         });
         return true;
      }
   }

   public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
      List<String> completions = new ArrayList();
      if (args.length == 1 && sender.hasPermission("drteleport.admin")) {
         completions.add("homes");
         completions.add("warps");
      }

      return completions;
   }
}
