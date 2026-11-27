package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.assets.GUIHolder;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

/**
 * Routes inventory click events to custom GUIHolder menus and prevents item dragging into plugin GUIs.
 */
public class GUIManager implements Listener {

    public GUIManager(ReTeleport plugin) {
        // Plugin parameter retained for consistent manager construction
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof GUIHolder holder)) {
            return;
        }

        // Block all item movement (shift-clicks, hotbar swaps, etc.) while any plugin GUI is open
        event.setCancelled(true);

        Inventory clicked = event.getClickedInventory();
        if (clicked == null || !clicked.equals(event.getInventory())) {
            return;
        }

        if (!(event.getWhoClicked() instanceof Player player) || event.getCurrentItem() == null) {
            return;
        }

        holder.onClick(player, event.getSlot(), event.getCurrentItem(), event.getClick());
    }

    /** Prevents dragging cursor items across slots of an open plugin GUI. */
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getInventory().getHolder() instanceof GUIHolder)) {
            return;
        }

        int topSize = event.getView().getTopInventory().getSize();
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < topSize) {
                event.setCancelled(true);
                return;
            }
        }
    }
}
