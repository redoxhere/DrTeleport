package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.main;
import dev.drkvoid.manager.commands.DrTeleportCommand;
import dev.drkvoid.manager.commands.ImportCommand;
import dev.drkvoid.manager.features.Homes;
import dev.drkvoid.manager.features.RandomTeleport;
import dev.drkvoid.manager.features.Teleport;
import dev.drkvoid.manager.features.Warps;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;

public class CommandManager {
   private final main plugin;
   private final FileConfiguration config;

   public CommandManager(main plugin) {
      this.plugin = plugin;
      this.config = plugin.getConfig();
      this.registerFeatures();
   }

   private void registerFeatures() {
      if (this.config.getBoolean("homes.enabled", true)) {
         Homes homesFeature = new Homes(this.plugin);
         this.plugin.setHomesFeature(homesFeature);
         this.registerCommand("homes", homesFeature, homesFeature);
         this.registerCommand("delhome", homesFeature, homesFeature);
         this.registerCommand("home", homesFeature, homesFeature);
         this.registerCommand("adminhome", homesFeature, (TabCompleter)null);
         this.plugin.getLogger().info("Homes feature has been enabled.");
      }

      if (this.config.getBoolean("warps.enabled", true)) {
         Warps warpsFeature = new Warps(this.plugin);
         this.plugin.setWarpsFeature(warpsFeature);
         this.registerCommand("warp", warpsFeature, warpsFeature);
         this.registerCommand("warps", warpsFeature, warpsFeature);
         this.registerCommand("setwarp", warpsFeature, warpsFeature);
         this.registerCommand("delwarp", warpsFeature, warpsFeature);
         this.plugin.getLogger().info("Warps feature has been enabled.");
      }

      if (this.config.getBoolean("teleport.enabled", true)) {
         Teleport teleportFeature = new Teleport(this.plugin);
         this.plugin.setTeleportFeature(teleportFeature);
         this.registerCommand("tpa", teleportFeature, teleportFeature);
         this.registerCommand("tpahere", teleportFeature, teleportFeature);
         this.registerCommand("tpahereall", teleportFeature, (TabCompleter)null);
         this.registerCommand("tpaccept", teleportFeature, (TabCompleter)null);
         this.registerCommand("tpdeny", teleportFeature, (TabCompleter)null);
         this.registerCommand("tpacancel", teleportFeature, (TabCompleter)null);
         this.registerCommand("tpatoggle", teleportFeature, (TabCompleter)null);
         this.registerCommand("back", teleportFeature, (TabCompleter)null);
         this.plugin.getLogger().info("Teleport feature has been enabled.");
      }

      if (this.config.getBoolean("rtp.enabled", true)) {
         RandomTeleport rtpFeature = new RandomTeleport(this.plugin);
         this.registerCommand("rtp", rtpFeature, rtpFeature);
         this.plugin.getLogger().info("Random Teleport (RTP) feature has been enabled.");
      }

      ImportCommand importCmd = new ImportCommand(this.plugin);
      this.registerCommand("import", importCmd, importCmd);

      DrTeleportCommand mainCommand = new DrTeleportCommand(this.plugin);
      this.registerCommand("drteleport", mainCommand, mainCommand);

   }

   private void registerCommand(String name, CommandExecutor executor, TabCompleter completer) {
      PluginCommand command = this.plugin.getCommand(name);
      if (command != null) {
         command.setExecutor(executor);
         if (completer != null) {
            command.setTabCompleter(completer);
         }
      } else {
         this.plugin.getLogger().warning("Could not register command '" + name + "'. Make sure it is in plugin.yml!");
      }
   }
}
