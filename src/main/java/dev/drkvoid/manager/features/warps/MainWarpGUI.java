package dev.drkvoid.manager.features.warps;

import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;
import dev.drkvoid.manager.utils.assets.GUIHolder;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Main hub GUI for warps — lets players start warp creation,
 * browse all server warps, or view their personal warps.
 */
class MainWarpGUI extends GUIHolder {

    private static final String MENU = "main.";
    private static final String ITEMS = MENU + "items.";

    private final Player player;
    private final Warps warps;
    private final FileConfiguration guiConfig;

    MainWarpGUI(Warps warps, Player player) {
        this.player = player;
        this.warps = warps;
        this.guiConfig = warps.plugin.getConfigManager().getGuiWarpsConfig();
    }


    // ========================================================================
    //  Build the inventory
    // ========================================================================

    @Override
    public @NotNull Inventory getInventory() {
        int size = guiConfig.getInt(MENU + "size", 27);
        if (size % 9 != 0 || size < 9 || size > 54) {
            size = 27;
        }

        String title = MessageUtil.color(guiConfig.getString(MENU + "title", "&#ff6600&lWarps Menu"));
        Inventory inv = Bukkit.createInventory(this, size, title);

        placeButton(inv, "create-button", 11);
        placeButton(inv, "all-warps-button", 13);
        placeButton(inv, "my-warps-button", 15);

        return inv;
    }


    // ========================================================================
    //  Click handling
    // ========================================================================

    @Override
    public void onClick(Player clicker, int slot, ItemStack item, ClickType click) {
        if (item == null || !item.hasItemMeta()) {
            return;
        }

        String clickedName = stripName(item);
        if (clickedName.isEmpty()) {
            return;
        }

        if (clickedName.equals(getButtonLabel("create-button", "Create Warp"))) {
            SoundUtil.playSound(clicker, "gui_click");
            openCreateSetup(clicker);
        } else if (clickedName.equals(getButtonLabel("all-warps-button", "All Warps"))) {
            SoundUtil.playSound(clicker, "gui_click");
            new AllWarpsGUI(warps, clicker, warps.warpManager.getAllWarps(), 0).open();
        } else if (clickedName.equals(getButtonLabel("my-warps-button", "My Warps"))) {
            SoundUtil.playSound(clicker, "gui_click");
            new MyWarpsGUI(warps, clicker, warps.warpManager.getWarpsByOwner(clicker), 0).open();
        }
    }

    /** Transitions the player into chat-based warp creation setup. */
    private void openCreateSetup(Player clicker) {
        if (!clicker.hasPermission("drteleport.warps.create")) {
            MessageUtil.sendMessage(clicker, "no-permission", "warps.");
            clicker.closeInventory();
            SoundUtil.playSound(clicker, "error");
            return;
        }

        clicker.closeInventory();
        MessageUtil.sendMessage(clicker, "create.enter-name", "warps.");
        warps.playersInSetup.add(clicker.getUniqueId());
    }


    // ========================================================================
    //  Open the GUI
    // ========================================================================

    void open() {
        player.openInventory(getInventory());
    }


    // ========================================================================
    //  Helper methods
    // ========================================================================

    private void placeButton(Inventory inv, String buttonKey, int defaultSlot) {
        String configPath = ITEMS + buttonKey;
        ItemStack btn = warps.plugin.getGuiButtonTemplate().createButton("warps", configPath, player);
        if (btn != null) {
            inv.setItem(guiConfig.getInt(configPath + ".slot", defaultSlot), btn);
        }
    }

    private String stripName(ItemStack item) {
        if (item.getItemMeta() == null || !item.getItemMeta().hasDisplayName()) {
            return "";
        }
        String name = item.getItemMeta().getDisplayName();
        return name != null ? ChatColor.stripColor(name) : "";
    }

    private String getButtonLabel(String buttonKey, String fallback) {
        String raw = guiConfig.getString(ITEMS + buttonKey + ".name", fallback);
        return ChatColor.stripColor(MessageUtil.color(raw));
    }
}