package dev.drkvoid.manager.commands;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.ConsoleUtil;
import org.bukkit.command.CommandSender;

public class ReloadCommand {
   private final ReTeleport plugin;

   public ReloadCommand(ReTeleport plugin) {
      this.plugin = plugin;
   }

   public void execute(CommandSender sender, String[] args) {
      if (!sender.hasPermission("drteleport.reload")) {
         sender.sendMessage("§cYou don't have permission to use this command!");
      } else {
         try {
            plugin.getConfigManager().reloadAllConfigs();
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
            e.printStackTrace();
            sender.sendMessage("§c❌ An error occurred while reloading configuration files.");
            sender.sendMessage("§cPlease check the console for details.");
         }
      }
   }
}