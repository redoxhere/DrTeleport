package dev.drkvoid.manager.commands;

import dev.drkvoid.manager.main;
import dev.drkvoid.manager.utils.ConsoleUtil;
import org.bukkit.command.CommandSender;

public class ReloadCommand {
   private final main plugin;

   public ReloadCommand(main plugin) {
      this.plugin = plugin;
   }

   public boolean execute(CommandSender sender, String[] args) {
      if (!sender.hasPermission("drteleport.reload")) {
         sender.sendMessage("§cYou don't have permission to use this command!");
         return true;
      } else {
         try {
            this.plugin.getConfigManager().reloadAllConfigs();
            this.plugin.getGuiButtonTemplate().clearCache();
            if (this.plugin.getHomesFeature() != null) {
               this.plugin.getHomesFeature().getHomeManager().loadHomes();
            }

            if (this.plugin.getWarpsFeature() != null) {
               this.plugin.getWarpsFeature().getWarpManager().loadWarps();
            }

            ConsoleUtil.printValidationLog(sender);
         } catch (Exception e) {
            ConsoleUtil.severe("Error while reloading configuration files!");
            e.printStackTrace();
            sender.sendMessage("§c❌ An error occurred while reloading configuration files.");
            sender.sendMessage("§cPlease check the console for details.");
         }

         return true;
      }
   }
}
