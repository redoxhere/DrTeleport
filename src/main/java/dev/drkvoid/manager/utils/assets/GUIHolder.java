package dev.drkvoid.manager.utils.assets;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

public abstract class GUIHolder implements InventoryHolder {
   public abstract @NotNull Inventory getInventory();

   public abstract void onClick(Player var1, int var2, ItemStack var3, ClickType var4);
}
