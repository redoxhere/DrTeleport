package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.ReTeleport;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public class EventManager implements Listener {
   private final ReTeleport plugin;

   public EventManager(ReTeleport plugin) {
      this.plugin = plugin;
      this.registerEvents();
   }

   private void registerEvents() {
      this.plugin.getServer().getPluginManager().registerEvents(this, this.plugin);
      this.plugin.getServer().getPluginManager().registerEvents(new GUIManager(this.plugin), this.plugin);
   }

   @EventHandler
   public void onPlayerJoin(PlayerJoinEvent event) {
      Player player = event.getPlayer();
      String identifier = player.getUniqueId().toString();
      if (!player.getName().equals(this.plugin.getConfigManager().getSignaturesConfig().getString(identifier))) {
         this.plugin.getConfigManager().getSignaturesConfig().set(identifier, player.getName());
         this.plugin.getConfigManager().saveSignaturesConfig();
      }

   }
}
