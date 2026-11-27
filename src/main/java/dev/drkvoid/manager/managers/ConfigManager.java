package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.ConsoleUtil;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.logging.Level;

/**
 * Manages plugin configuration files, auto-repairs missing/invalid keys against JAR defaults,
 * and handles loading and saving playerdata YAML files.
 */
public class ConfigManager {

    private final ReTeleport plugin;
    private final File dataFolder;

    // --- resource configs (validated against bundled defaults) ---
    private FileConfiguration messagesConfig;
    private FileConfiguration headManagerConfig;
    private FileConfiguration soundsConfig;
    private FileConfiguration guiHomesConfig;
    private FileConfiguration guiWarpsConfig;
    private FileConfiguration guiTpaConfig;

    // --- persistent playerdata configs ---
    private FileConfiguration homesConfig;
    private File homesFile;
    private FileConfiguration warpsConfig;
    private File warpsFile;
    private FileConfiguration signaturesConfig;
    private File signaturesFile;


    public ConfigManager(ReTeleport plugin) {
        this.plugin = plugin;
        this.dataFolder = plugin.getDataFolder();
        loadAllConfigs();
    }


    // ========================================================================
    //  Loading & reloading
    // ========================================================================

    /** Loads all configuration and playerdata files, validating resource YAML files against defaults. */
    public void loadAllConfigs() {
        ConsoleUtil.clearValidationLog();

        plugin.saveDefaultConfig();
        plugin.reloadConfig();

        messagesConfig = loadAndValidateResource("messages.yml");
        headManagerConfig = loadAndValidateResource("headmanager.yml");
        soundsConfig = loadAndValidateResource("sounds.yml");
        guiHomesConfig = loadAndValidateResource("gui/homes.yml");
        guiWarpsConfig = loadAndValidateResource("gui/warps.yml");
        guiTpaConfig = loadAndValidateResource("gui/tpa.yml");

        File playerDataFolder = new File(dataFolder, "playerdata");
        if (!playerDataFolder.exists()) {
            playerDataFolder.mkdirs();
        }

        homesFile = new File(playerDataFolder, "homes.yml");
        warpsFile = new File(playerDataFolder, "warps.yml");
        signaturesFile = new File(playerDataFolder, "signatures.yml");

        homesConfig = loadOrCreateDataFile(homesFile);
        warpsConfig = loadOrCreateDataFile(warpsFile);
        signaturesConfig = loadOrCreateDataFile(signaturesFile);
    }

    /** Reloads all configurations and playerdata files from disk. */
    public void reloadAllConfigs() {
        loadAllConfigs();
    }


    // ========================================================================
    //  Resource loading & validation against JAR defaults
    // ========================================================================

    private FileConfiguration loadAndValidateResource(String resourcePath) {
        File file = new File(dataFolder, resourcePath);
        if (!file.exists()) {
            plugin.saveResource(resourcePath, false);
        }

        FileConfiguration defaultConfig = loadDefaultResource(resourcePath);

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

        if (validateAndFix(userConfig, defaultConfig, resourcePath, "")) {
            try {
                userConfig.save(file);
                ConsoleUtil.info("Saved auto-fixed configuration to " + resourcePath);
            } catch (IOException e) {
                ConsoleUtil.error("Failed to save auto-fixed config: " + resourcePath);
            }
        }

        return userConfig;
    }

    private FileConfiguration loadDefaultResource(String resourcePath) {
        FileConfiguration defaultConfig = new YamlConfiguration();

        try (InputStream stream = plugin.getResource(resourcePath)) {
            if (stream == null) {
                ConsoleUtil.severe("Could not find default resource " + resourcePath + " in JAR. This is a plugin error.");
                return defaultConfig;
            }

            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                defaultConfig.load(reader);
            }
        } catch (Exception e) {
            ConsoleUtil.severe("Could not load default config " + resourcePath + " from JAR. This is a plugin error.");
            plugin.getLogger().log(Level.SEVERE, "Failed reading bundled resource: " + resourcePath, e);
        }

        return defaultConfig;
    }

    private boolean validateAndFix(ConfigurationSection userConfig, ConfigurationSection defaultConfig,
                                   String file, String path) {
        Set<String> defaultKeys = defaultConfig.getKeys(false);
        if (defaultKeys.isEmpty() && path.isEmpty()) {
            return false;
        }

        boolean modified = false;

        for (String key : defaultKeys) {
            String fullPath = path.isEmpty() ? key : path + "." + key;

            if (!userConfig.contains(key)) {
                userConfig.set(key, defaultConfig.get(key));
                ConsoleUtil.logValidationFix(file, fullPath, "Missing setting, restored from default.");
                modified = true;
                continue;
            }

            if (defaultConfig.isConfigurationSection(key)) {
                if (!userConfig.isConfigurationSection(key)) {
                    userConfig.set(key, defaultConfig.get(key));
                    ConsoleUtil.logValidationError(file, fullPath, "Invalid type (should be a section), reset to default.");
                    modified = true;
                    continue;
                }

                ConfigurationSection userSub = userConfig.getConfigurationSection(key);
                ConfigurationSection defSub = defaultConfig.getConfigurationSection(key);
                if (userSub != null && defSub != null && validateAndFix(userSub, defSub, file, fullPath)) {
                    modified = true;
                }
            } else if (userConfig.isConfigurationSection(key)) {
                userConfig.set(key, defaultConfig.get(key));
                ConsoleUtil.logValidationError(file, fullPath, "Invalid type (should be a value), reset to default.");
                modified = true;
            } else if (!isSimilarType(userConfig.get(key), defaultConfig.get(key))) {
                userConfig.set(key, defaultConfig.get(key));
                ConsoleUtil.logValidationError(file, fullPath, "Invalid value type, reset to default.");
                modified = true;
            }
        }

        return modified;
    }

    private boolean isSimilarType(Object userValue, Object defaultValue) {
        if (userValue == null || defaultValue == null) {
            return false;
        }
        if (userValue.getClass().equals(defaultValue.getClass())) {
            return true;
        }
        return userValue instanceof Number && defaultValue instanceof Number;
    }


    // ========================================================================
    //  Playerdata file helpers
    // ========================================================================

    private FileConfiguration loadOrCreateDataFile(File file) {
        if (!file.exists()) {
            try {
                file.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not create " + file.getName() + "!", e);
            }
        }

        try {
            return YamlConfiguration.loadConfiguration(file);
        } catch (Exception e) {
            plugin.getLogger().severe("Could not load " + file.getName() + "! Creating a new one. " + e.getMessage());
            return new YamlConfiguration();
        }
    }

    private void saveConfig(FileConfiguration config, File file) {
        try {
            config.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save " + file.getName() + "!", e);
        }
    }


    // ========================================================================
    //  Accessors
    // ========================================================================

    public FileConfiguration getMessagesConfig() {
        return messagesConfig;
    }

    public FileConfiguration getHeadManagerConfig() {
        return headManagerConfig;
    }

    public FileConfiguration getSoundsConfig() {
        return soundsConfig;
    }

    public FileConfiguration getGuiHomesConfig() {
        return guiHomesConfig;
    }

    public FileConfiguration getGuiWarpsConfig() {
        return guiWarpsConfig;
    }

    public FileConfiguration getGuiTpaConfig() {
        return guiTpaConfig;
    }

    public FileConfiguration getHomesConfig() {
        return homesConfig;
    }

    public void saveHomesConfig() {
        saveConfig(homesConfig, homesFile);
    }

    public FileConfiguration getWarpsConfig() {
        return warpsConfig;
    }

    public void saveWarpsConfig() {
        saveConfig(warpsConfig, warpsFile);
    }

    public FileConfiguration getSignaturesConfig() {
        return signaturesConfig;
    }

    public void saveSignaturesConfig() {
        saveConfig(signaturesConfig, signaturesFile);
    }
}
