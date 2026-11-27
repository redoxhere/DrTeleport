package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.ReTeleport;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Registers core plugin listeners and keeps player UUID-to-name signatures synced on join.
 */
public class EventManager implements Listener {

    private final ReTeleport plugin;

    public EventManager(ReTeleport plugin) {
        this.plugin = plugin;
        registerEvents();
    }

    private void registerEvents() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getPluginManager().registerEvents(new GUIManager(plugin), plugin);
    }

    /** Records the player's latest username so offline home admin searches stay accurate. */
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        FileConfiguration signatures = plugin.getConfigManager().getSignaturesConfig();
        if (signatures == null) {
            return;
        }

        Player player = event.getPlayer();
        String identifier = player.getUniqueId().toString();

        if (!player.getName().equals(signatures.getString(identifier))) {
            signatures.set(identifier, player.getName());
            plugin.getConfigManager().saveSignaturesConfig();
        }
    }
}
