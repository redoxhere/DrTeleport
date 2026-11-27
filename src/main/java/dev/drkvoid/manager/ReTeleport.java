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

/**
 * Main plugin entry point for DrTeleport.
 * Coordinates startup initialization, async-deferred world data loading, and shutdown saving.
 */
public final class ReTeleport extends JavaPlugin {

    private static ReTeleport instance;

    private ConfigManager configManager;
    private HeadManager headManager;
    private GUIButtonTemplate guiButtonTemplate;

    private Homes homesFeature;
    private Warps warpsFeature;
    private Teleport teleportFeature;


    // ========================================================================
    //  Plugin lifecycle
    // ========================================================================

    @Override
    public void onEnable() {
        instance = this;
        ConsoleUtil.sendStartupLogo();

        registerManagers();

        // Defer world-dependent deserialization by 1 tick so Multiverse/custom worlds finish loading
        getServer().getScheduler().runTask(this, this::loadFeatureData);
        ConsoleUtil.log("&aDrTeleport Enabled!");
    }

    @Override
    public void onDisable() {
        if (homesFeature != null) {
            homesFeature.getHomeManager().saveHomes();
            ConsoleUtil.log("&aSuccessfully saved all player homes.");
        }

        if (warpsFeature != null) {
            warpsFeature.getWarpManager().saveWarps();
            ConsoleUtil.log("&aSuccessfully saved all warps.");
        }

        ConsoleUtil.log("&cDrTeleport Disabled!");
    }

    private void registerManagers() {
        configManager = new ConfigManager(this);
        headManager = new HeadManager(this);
        guiButtonTemplate = new GUIButtonTemplate(this, configManager);
        new EventManager(this);
        new CommandManager(this);
    }

    private void loadFeatureData() {
        if (homesFeature != null) {
            homesFeature.getHomeManager().loadHomes();
        }
        if (warpsFeature != null) {
            warpsFeature.getWarpManager().loadWarps();
        }
    }


    // ========================================================================
    //  Accessors
    // ========================================================================

    public static ReTeleport getInstance() {
        return instance;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public HeadManager getHeadManager() {
        return headManager;
    }

    public GUIButtonTemplate getGuiButtonTemplate() {
        return guiButtonTemplate;
    }

    public Homes getHomesFeature() {
        return homesFeature;
    }

    public void setHomesFeature(Homes homesFeature) {
        this.homesFeature = homesFeature;
    }

    public Warps getWarpsFeature() {
        return warpsFeature;
    }

    public void setWarpsFeature(Warps warpsFeature) {
        this.warpsFeature = warpsFeature;
    }

    public Teleport getTeleportFeature() {
        return teleportFeature;
    }

    public void setTeleportFeature(Teleport teleportFeature) {
        this.teleportFeature = teleportFeature;
    }
}
