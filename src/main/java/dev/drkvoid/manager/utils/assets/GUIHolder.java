package dev.drkvoid.manager.utils.assets;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Base {@link InventoryHolder} for all interactive plugin GUIs,
 * invoked by {@link dev.drkvoid.manager.managers.GUIManager}.
 */
public abstract class GUIHolder implements InventoryHolder {

    @Override
    public abstract @NotNull Inventory getInventory();

    /** Called when a player clicks a slot inside this GUI inventory. */
    public abstract void onClick(Player player, int slot, ItemStack item, ClickType click);
}
