package dev.drkvoid.manager.utils.assets;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.MessageUtil;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Shared 54-slot paginated chest GUI base class with a 1-slot border, 28 content slots per page,
 * previous/next pagination heads, and an optional back action.
 */
public abstract class ListGUI extends GUIHolder {

    protected static final int ITEMS_PER_PAGE = 28;
    private static final int INVENTORY_SIZE = 54;

    protected final ReTeleport plugin;
    protected final Player player;
    protected final String title;
    protected int page;
    protected final List<?> items;
    private final Consumer<Player> onBack;

    public ListGUI(ReTeleport plugin, Player player, String title,
                   List<?> items, int page, Consumer<Player> onBack) {
        this.plugin = plugin;
        this.player = player;
        this.title = title;
        this.items = items;
        this.page = page;
        this.onBack = onBack;
    }

    protected abstract ItemStack getItemStack(Object item);

    protected abstract void onitemClick(Player player, Object item, ClickType click);


    // ========================================================================
    //  Build inventory
    // ========================================================================

    @Override
    public @NotNull Inventory getInventory() {
        Inventory inv = Bukkit.createInventory(this, INVENTORY_SIZE, title);
        fillBorder(inv);
        populateItems(inv);
        placeNavButtons(inv);
        return inv;
    }

    private void fillBorder(Inventory inv) {
        ItemStack border = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = border.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(" ");
            border.setItemMeta(meta);
        }

        for (int i = 0; i < INVENTORY_SIZE; i++) {
            if (i < 9 || i > 44 || i % 9 == 0 || i % 9 == 8) {
                inv.setItem(i, border);
            }
        }
    }

    private void populateItems(Inventory inv) {
        int startIndex = page * ITEMS_PER_PAGE;

        for (int i = 0; i < ITEMS_PER_PAGE; i++) {
            int itemIndex = startIndex + i;
            if (itemIndex >= items.size()) {
                break;
            }

            int row = i / 7;
            int col = i % 7;
            int slot = (row + 1) * 9 + col + 1;
            inv.setItem(slot, getItemStack(items.get(itemIndex)));
        }
    }

    private void placeNavButtons(Inventory inv) {
        if (page > 0) {
            inv.setItem(48, createNavButton("&x&9&3&9&1&9&1Previous Page", "PREVIOUS_PAGE"));
        }

        if ((page + 1) * ITEMS_PER_PAGE < items.size()) {
            inv.setItem(50, createNavButton("&x&9&3&9&1&9&1Next Page", "NEXT_PAGE"));
        }

        if (onBack != null) {
            inv.setItem(49, createNavButton("&x&F&B&5&8&5&8Go Back", "BACK"));
        }
    }

    private ItemStack createNavButton(String name, String headKey) {
        ItemStack item = plugin.getHeadManager().getHead(headKey);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(MessageUtil.color(name));
            meta.setLore(Collections.emptyList());
            item.setItemMeta(meta);
        }
        return item;
    }


    // ========================================================================
    //  Click handling
    // ========================================================================

    @Override
    public void onClick(Player clicker, int slot, ItemStack item, ClickType click) {
        if (item == null) {
            return;
        }

        String displayName = stripDisplayName(item);

        if (displayName.contains("Next Page")) {
            page++;
            clicker.openInventory(getInventory());
            return;
        }

        if (displayName.contains("Previous Page")) {
            page = Math.max(0, page - 1);
            clicker.openInventory(getInventory());
            return;
        }

        if (displayName.contains("Back")) {
            if (onBack != null) {
                onBack.accept(clicker);
            } else {
                clicker.closeInventory();
            }
            return;
        }

        // Map interior 7x4 grid slot back to item list index
        if (slot > 8 && slot < 45 && slot % 9 != 0 && slot % 9 != 8) {
            int row = slot / 9 - 1;
            int col = slot % 9 - 1;
            int index = page * ITEMS_PER_PAGE + row * 7 + col;
            if (index >= 0 && index < items.size()) {
                onitemClick(clicker, items.get(index), click);
            }
        }
    }

    private String stripDisplayName(ItemStack item) {
        if (!item.hasItemMeta()) {
            return "";
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) {
            return "";
        }
        String name = meta.getDisplayName();
        return name != null ? ChatColor.stripColor(name) : "";
    }
}
