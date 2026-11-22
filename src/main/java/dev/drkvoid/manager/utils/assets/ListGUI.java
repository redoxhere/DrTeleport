package dev.drkvoid.manager.utils.assets;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.MessageUtil;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

public abstract class ListGUI extends GUIHolder {
   protected final ReTeleport plugin;
   protected final Player player;
   protected final String title;
   protected int page;
   protected final List<?> items;
   private final Consumer<Player> onBack;
   private static final int ITEMS_PER_PAGE = 28;

   public ListGUI(ReTeleport plugin, Player player, String title, List<?> items, int page, Consumer<Player> onBack) {
      this.plugin = plugin;
      this.player = player;
      this.title = title;
      this.items = items;
      this.page = page;
      this.onBack = onBack;
   }

   public @NotNull Inventory getInventory() {
      Inventory inv = Bukkit.createInventory(this, 54, this.title);
      ItemStack border = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
      ItemMeta borderMeta = border.getItemMeta();
      if (borderMeta != null) {
         borderMeta.setDisplayName(" ");
         border.setItemMeta(borderMeta);
      }

      for(int i = 0; i < 54; ++i) {
         if (i < 9 || i > 44 || i % 9 == 0 || i % 9 == 8) {
            inv.setItem(i, border);
         }
      }

      int startIndex = this.page * 28;

      for(int i = 0; i < 28; ++i) {
         int itemIndex = startIndex + i;
         if (itemIndex >= this.items.size()) {
            break;
         }

         int row = i / 7;
         int col = i % 7;
         int slot = (row + 1) * 9 + col + 1;
         inv.setItem(slot, this.getItemStack(this.items.get(itemIndex)));
      }

      if (this.page > 0) {
         inv.setItem(48, this.createNavButton("&x&9&3&9&1&9&1Previous Page", "PREVIOUS_PAGE"));
      }

      if ((this.page + 1) * 28 < this.items.size()) {
         inv.setItem(50, this.createNavButton("&x&9&3&9&1&9&1Next Page", "NEXT_PAGE"));
      }

      if (this.onBack != null) {
         inv.setItem(49, this.createNavButton("&x&F&B&5&8&5&8Go Back", "BACK"));
      }

      return inv;
   }

   protected abstract ItemStack getItemStack(Object var1);

   protected abstract void onitemClick(Player var1, Object var2, ClickType var3);

   public void onClick(Player player, int slot, ItemStack item, ClickType click) {
      if (item != null && item.hasItemMeta() && item.getItemMeta().getDisplayName() != null) {
         String displayName = ChatColor.stripColor(item.getItemMeta().getDisplayName());
         if (displayName.contains("Next Page")) {
            ++this.page;
            player.openInventory(this.getInventory());
         } else if (displayName.contains("Previous Page")) {
            --this.page;
            player.openInventory(this.getInventory());
         } else if (displayName.contains("Back")) {
            if (this.onBack != null) {
               this.onBack.accept(player);
            } else {
               player.closeInventory();
            }
         } else if (slot > 8 && slot < 45 && slot % 9 != 0 && slot % 9 != 8) {
            int row = slot / 9 - 1;
            int col = slot % 9 - 1;
            int index = this.page * 28 + row * 7 + col;
            if (index < this.items.size()) {
               this.onitemClick(player, this.items.get(index), click);
            }
         }

      }
   }

   private ItemStack createNavButton(String name, String headKey) {
      ItemStack item = this.plugin.getHeadManager().getHead(headKey);
      ItemMeta meta = item.getItemMeta();
      if (meta != null) {
         meta.setDisplayName(MessageUtil.color(name));
         meta.setLore(Collections.emptyList());
         item.setItemMeta(meta);
      }

      return item;
   }
}
