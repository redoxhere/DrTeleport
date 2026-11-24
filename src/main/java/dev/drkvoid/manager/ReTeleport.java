package dev.drkvoid.manager;

import dev.drkvoid.manager.features.homes.Homes;
import dev.drkvoid.manager.features.teleport.Teleport;
import dev.drkvoid.manager.features.warps.Warps;
import dev.drkvoid.manager.managers.CommandManager;
import dev.drkvoid.manager.managers.ConfigManager;
import dev.drkvoid.manager.managers.EventManager;
import dev.drkvoid.manager.managers.HeadManager;
import dev.drkvoid.manager.utils.ConsoleUtil;
import dev.drkvoid.manager.utils.assets.GUIButtonTemplate;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

public final class ReTeleport extends JavaPlugin {
   private static ReTeleport instance;
   private ConfigManager configManager;
   private HeadManager headManager;
   private GUIButtonTemplate guiButtonTemplate;
   private Homes homesFeature;
   private Warps warpsFeature;
   private Teleport teleportFeature;

   public void onEnable() {
      instance = this;
      ConsoleUtil.sendStartupLogo();
      this.registerManagers();
      (new BukkitRunnable() {
         public void run() {
            if (ReTeleport.this.getHomesFeature() != null) {
               ReTeleport.this.getHomesFeature().getHomeManager().loadHomes();
            }

            if (ReTeleport.this.getWarpsFeature() != null) {
               ReTeleport.this.getWarpsFeature().getWarpManager().loadWarps();
            }

         }
      }).runTask(this);
      ConsoleUtil.log("&aDrTeleport Enabled!");
   }

   public void onDisable() {
      if (this.homesFeature != null) {
         this.homesFeature.getHomeManager().saveHomes();
         ConsoleUtil.log("&aSuccessfully saved all player homes.");
      }

      if (this.warpsFeature != null) {
         this.warpsFeature.getWarpManager().saveWarps();
         ConsoleUtil.log("&aSuccessfully saved all warps.");
      }

      ConsoleUtil.log("&cDrTeleport Disabled!");
   }

   private void registerManagers() {
      this.configManager = new ConfigManager(this);
      this.headManager = new HeadManager(this);
      this.guiButtonTemplate = new GUIButtonTemplate(this, this.configManager);
      new EventManager(this);
      new CommandManager(this);
   }

   public static ReTeleport getInstance() {
      return instance;
   }

   public ConfigManager getConfigManager() {
      return this.configManager;
   }

   public HeadManager getHeadManager() {
      return this.headManager;
   }

   public GUIButtonTemplate getGuiButtonTemplate() {
      return this.guiButtonTemplate;
   }

   public Homes getHomesFeature() {
      return this.homesFeature;
   }

   public void setHomesFeature(Homes homesFeature) {
      this.homesFeature = homesFeature;
   }

   public Warps getWarpsFeature() {
      return this.warpsFeature;
   }

   public void setWarpsFeature(Warps warpsFeature) {
      this.warpsFeature = warpsFeature;
   }

   public Teleport getTeleportFeature() {
      return this.teleportFeature;
   }

   public void setTeleportFeature(Teleport teleportFeature) {
      this.teleportFeature = teleportFeature;
   }
}
