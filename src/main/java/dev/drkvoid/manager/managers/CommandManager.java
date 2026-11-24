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

public class CommandManager {
   private final ReTeleport plugin;
   private final FileConfiguration config;

   public CommandManager(ReTeleport plugin) {
      this.plugin = plugin;
      this.config = plugin.getConfig();
      this.registerFeatures();
   }

   private void registerFeatures() {
      if (config.getBoolean("homes.enabled", true)) {
         Homes homesFeature = new Homes(this.plugin);
         plugin.setHomesFeature(homesFeature);

         String[] cmds = {"homes", "delhome", "home", "adminhome"};
         for (String cmd: cmds) registerCommand(cmd, homesFeature, homesFeature);

         plugin.getLogger().info("Homes feature has been enabled.");
      }

      if (config.getBoolean("warps.enabled", true)) {
         Warps warpsFeature = new Warps(this.plugin);
         plugin.setWarpsFeature(warpsFeature);

         String[] cmds = {"warp", "warps", "setwarp", "delwarp"};
         for (String cmd: cmds) registerCommand(cmd, warpsFeature, warpsFeature);

         plugin.getLogger().info("Warps feature has been enabled.");
      }

      if (config.getBoolean("teleport.enabled", true)) {
         Teleport teleportFeature = new Teleport(this.plugin);
         plugin.setTeleportFeature(teleportFeature);

         String[] cmds = {"tpa", "tpahere", "tpahereall", "tpaccept", "tpdeny", "tpacancel", "tpatoggle", "back"};
         for (String cmd: cmds) registerCommand(cmd, teleportFeature, teleportFeature);

         plugin.getLogger().info("Teleport feature has been enabled.");
      }

      if (config.getBoolean("rtp.enabled", true)) {
         RandomTeleport rtpFeature = new RandomTeleport(this.plugin);

         registerCommand("rtp", rtpFeature, rtpFeature);

         plugin.getLogger().info("Random Teleport (RTP) feature has been enabled.");
      }

      ImportCommand importCmd = new ImportCommand(this.plugin);
      registerCommand("import", importCmd, importCmd);

      DrTeleportCommand mainCommand = new DrTeleportCommand(this.plugin);
      registerCommand("drteleport", mainCommand, mainCommand);

   }

   private void registerCommand(String name, CommandExecutor executor, TabCompleter completer) {
      PluginCommand command = plugin.getCommand(name);

      if (command == null) {
         plugin.getLogger().warning("Could not register command '" + name + "'. Make sure it is in plugin.yml!");
         return;
      }

      command.setExecutor(executor);
      command.setTabCompleter(completer);
   }
}
