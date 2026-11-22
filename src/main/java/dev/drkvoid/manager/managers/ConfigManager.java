package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.ConsoleUtil;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

public class ConfigManager {
   private final ReTeleport plugin;
   private final File dataFolder;
   private FileConfiguration messagesConfig;
   private FileConfiguration headManagerConfig;
   private FileConfiguration soundsConfig;
   private FileConfiguration guiHomesConfig;
   private FileConfiguration guiWarpsConfig;
   private FileConfiguration guiTpaConfig;
   private FileConfiguration guiTeamsConfig;
   private FileConfiguration homesConfig;
   private File homesFile;
   private FileConfiguration warpsConfig;
   private File warpsFile;
   private FileConfiguration signaturesConfig;
   private File signaturesFile;

   public ConfigManager(ReTeleport plugin) {
      this.plugin = plugin;
      this.dataFolder = plugin.getDataFolder();
      this.loadAllConfigs();
   }

   public void loadAllConfigs() {
      ConsoleUtil.clearValidationLog();
      this.plugin.saveDefaultConfig();
      this.plugin.reloadConfig();
      this.messagesConfig = this.loadAndValidateResource("messages.yml");
      this.headManagerConfig = this.loadAndValidateResource("headmanager.yml");
      this.soundsConfig = this.loadAndValidateResource("sounds.yml");
      this.guiHomesConfig = this.loadAndValidateResource("gui/homes.yml");
      this.guiWarpsConfig = this.loadAndValidateResource("gui/warps.yml");
      this.guiTpaConfig = this.loadAndValidateResource("gui/tpa.yml");
      File playerDataFolder = new File(this.dataFolder, "playerdata");
      if (!playerDataFolder.exists()) {
         playerDataFolder.mkdirs();
      }

      this.homesFile = new File(playerDataFolder, "homes.yml");
      this.warpsFile = new File(playerDataFolder, "warps.yml");
      this.signaturesFile = new File(playerDataFolder, "signatures.yml");
      this.homesConfig = this.loadOrCreateDataFile(this.homesFile);
      this.warpsConfig = this.loadOrCreateDataFile(this.warpsFile);
      this.signaturesConfig = this.loadOrCreateDataFile(this.signaturesFile);
   }

   public void reloadAllConfigs() {
      this.loadAllConfigs();

      try {
         this.homesConfig.load(this.homesFile);
         this.warpsConfig.load(this.warpsFile);
         this.signaturesConfig.load(this.signaturesFile);
      } catch (Exception e) {
         ConsoleUtil.logValidationFatal("playerdata", "Failed to reload player data: " + e.getMessage());
      }

   }

   private FileConfiguration loadAndValidateResource(String resourcePath) {
      File file = new File(this.dataFolder, resourcePath);
      if (!file.exists()) {
         this.plugin.saveResource(resourcePath, false);
      }

      FileConfiguration defaultConfig = new YamlConfiguration();

      try {
         InputStream stream;
         label96: {
            stream = this.plugin.getResource(resourcePath);

            YamlConfiguration var6;
            try {
               InputStreamReader reader = new InputStreamReader(stream);

               label79: {
                  try {
                     if (stream == null) {
                        ConsoleUtil.severe("Could not find default resource " + resourcePath + " in JAR. This is a plugin error.");
                        var6 = new YamlConfiguration();
                        break label79;
                     }

                     defaultConfig.load(reader);
                  } catch (Throwable var13) {
                     try {
                        reader.close();
                     } catch (Throwable var9) {
                        var13.addSuppressed(var9);
                     }

                     throw var13;
                  }

                  reader.close();
                  break label96;
               }

               reader.close();
            } catch (Throwable var14) {
               if (stream != null) {
                  try {
                     stream.close();
                  } catch (Throwable var8) {
                     var14.addSuppressed(var8);
                  }
               }

               throw var14;
            }

            if (stream != null) {
               stream.close();
            }

            return var6;
         }

         if (stream != null) {
            stream.close();
         }
      } catch (Exception var15) {
         ConsoleUtil.severe("Could not load default config " + resourcePath + " from JAR. This is a plugin error.");
         return new YamlConfiguration();
      }

      FileConfiguration userConfig = new YamlConfiguration();

      try {
         userConfig.load(file);
      } catch (InvalidConfigurationException e) {
         ConsoleUtil.logValidationFatal(resourcePath, "YAML syntax error. " + e.getMessage());
         return defaultConfig;
      } catch (IOException e) {
         ConsoleUtil.logValidationFatal(resourcePath, "Could not read file. " + e.getMessage());
         return defaultConfig;
      }

      boolean modified = this.validateAndFix(userConfig, defaultConfig, resourcePath, "");
      if (modified) {
         try {
            userConfig.save(file);
            ConsoleUtil.info("Saved auto-fixed configuration to " + resourcePath);
         } catch (IOException var10) {
            ConsoleUtil.error("Failed to save auto-fixed config: " + resourcePath);
         }
      }

      return userConfig;
   }

   private boolean validateAndFix(ConfigurationSection userConfig, ConfigurationSection defaultConfig, String file, String path) {
      boolean modified = false;
      Set<String> defaultKeys = defaultConfig.getKeys(false);
      if (defaultKeys.isEmpty() && path.isEmpty()) {
         return false;
      } else {
         for(String key : defaultKeys) {
            String fullPath = path.isEmpty() ? key : path + "." + key;
            if (!userConfig.contains(key)) {
               userConfig.set(key, defaultConfig.get(key));
               ConsoleUtil.logValidationFix(file, fullPath, "Missing setting, restored from default.");
               modified = true;
            } else if (defaultConfig.isConfigurationSection(key)) {
               if (userConfig.isConfigurationSection(key)) {
                  if (this.validateAndFix(userConfig.getConfigurationSection(key), defaultConfig.getConfigurationSection(key), file, fullPath)) {
                     modified = true;
                  }
               } else {
                  userConfig.set(key, defaultConfig.get(key));
                  ConsoleUtil.logValidationError(file, fullPath, "Invalid type (should be a section), reset to default.");
                  modified = true;
               }
            } else if (userConfig.isConfigurationSection(key)) {
               userConfig.set(key, defaultConfig.get(key));
               ConsoleUtil.logValidationError(file, fullPath, "Invalid type (should be a value), reset to default.");
               modified = true;
            } else if (!this.isSimilarType(userConfig.get(key), defaultConfig.get(key))) {
               userConfig.set(key, defaultConfig.get(key));
               ConsoleUtil.logValidationError(file, fullPath, "Invalid value type, reset to default.");
               modified = true;
            }
         }

         return modified;
      }
   }

   private boolean isSimilarType(Object user, Object def) {
      if (user != null && def != null) {
         if (user.getClass().equals(def.getClass())) {
            return true;
         } else {
            return user instanceof Number && def instanceof Number;
         }
      } else {
         return false;
      }
   }

   private FileConfiguration loadOrCreateDataFile(File file) {
      if (!file.exists()) {
         try {
            file.createNewFile();
         } catch (IOException e) {
            this.plugin.getLogger().severe("Could not create " + file.getName() + "!");
            e.printStackTrace();
         }
      }

      try {
         return YamlConfiguration.loadConfiguration(file);
      } catch (Exception e) {
         Logger var10000 = this.plugin.getLogger();
         String var10001 = file.getName();
         var10000.severe("Could not load " + var10001 + "! Creating a new one. " + e.getMessage());
         return new YamlConfiguration();
      }
   }

   private void saveConfig(FileConfiguration config, File file) {
      try {
         config.save(file);
      } catch (IOException e) {
         this.plugin.getLogger().severe("Could not save " + file.getName() + "!");
         e.printStackTrace();
      }

   }

   public FileConfiguration getMessagesConfig() {
      return this.messagesConfig;
   }

   public FileConfiguration getHeadManagerConfig() {
      return this.headManagerConfig;
   }

   public FileConfiguration getSoundsConfig() {
      return this.soundsConfig;
   }

   public FileConfiguration getGuiHomesConfig() {
      return this.guiHomesConfig;
   }

   public FileConfiguration getGuiWarpsConfig() {
      return this.guiWarpsConfig;
   }

   public FileConfiguration getGuiTpaConfig() {
      return this.guiTpaConfig;
   }

   public FileConfiguration getHomesConfig() {
      return this.homesConfig;
   }

   public void saveHomesConfig() {
      this.saveConfig(this.homesConfig, this.homesFile);
   }

   public FileConfiguration getWarpsConfig() {
      return this.warpsConfig;
   }

   public void saveWarpsConfig() {
      this.saveConfig(this.warpsConfig, this.warpsFile);
   }

   public FileConfiguration getSignaturesConfig() {
      return this.signaturesConfig;
   }

   public void saveSignaturesConfig() {
      this.saveConfig(this.signaturesConfig, this.signaturesFile);
   }
}
