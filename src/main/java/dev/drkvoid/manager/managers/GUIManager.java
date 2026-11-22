package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.assets.GUIHolder;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;

public class GUIManager implements Listener {
   private final ReTeleport plugin;

   public GUIManager(ReTeleport plugin) {
      this.plugin = plugin;
   }

   @EventHandler
   public void onInventoryClick(InventoryClickEvent event) {
      if (event.getClickedInventory() != null) {
         if (event.getInventory().getHolder() instanceof GUIHolder) {
            event.setCancelled(true);
            if (event.getClickedInventory().equals(event.getInventory())) {
               GUIHolder holder = (GUIHolder)event.getInventory().getHolder();
               if (event.getCurrentItem() != null) {
                  holder.onClick((Player)event.getWhoClicked(), event.getSlot(), event.getCurrentItem(), event.getClick());
               }
            }
         }

      }
   }
}
