package dev.drkvoid.manager.features.homes;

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
 * Confirmation dialog for deleting a home.
 * Requires a two-step confirmation (double-click mechanism) to prevent
 * accidental deletion of player homes. The first click switches the confirm button
 * to a glowing "Confirm Again" state, and the second click executes the deletion.
 */
class DeleteConfirmGUI extends GUIHolder {

    // Config path prefix
    private static final String MENU = "confirm-delete.";

    private final Player player;
    private final String homeName;
    private final int homeNum;
    private final Homes main;
    private final FileConfiguration guiConfig;
    private boolean clickedOnce = false;

    DeleteConfirmGUI(Player player, String homeName, int homeNum, Homes main) {
        this.player = player;
        this.homeName = homeName;
        this.homeNum = homeNum;
        this.main = main;
        this.guiConfig = main.plugin.getConfigManager().getGuiHomesConfig();
    }


    // ========================================================================
    //  Build the inventory
    // ========================================================================

    @Override
    public @NotNull Inventory getInventory() {
        String title = MessageUtil.color(guiConfig.getString(MENU + "title", "&8Confirm Delete"));
        Inventory inv = Bukkit.createInventory(this, 27, title);

        int cancelSlot = guiConfig.getInt(MENU + "cancel.slot", 11);
        int iconSlot = guiConfig.getInt(MENU + "icon.slot", 13);
        int confirmSlot = guiConfig.getInt(MENU + "confirm.slot", 15);

        inv.setItem(cancelSlot, createButton("cancel"));
        inv.setItem(iconSlot, createButton("icon", "%number%", String.valueOf(homeNum)));

        // Show confirm-again if the player already clicked once, otherwise initial confirm
        String confirmKey = clickedOnce ? "confirm-again" : "confirm";
        inv.setItem(confirmSlot, createButton(confirmKey));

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

        String clicked = stripName(item);
        String confirmLabel = getButtonLabel("confirm");
        String confirmAgainLabel = getButtonLabel("confirm-again");
        String cancelLabel = getButtonLabel("cancel");

        if (clicked.equals(confirmLabel)) {
            onConfirm(clicker);
        } else if (clicked.equals(confirmAgainLabel)) {
            onConfirmAgain(clicker);
        } else if (clicked.equals(cancelLabel)) {
            onCancel(clicker);
        }
    }

    /** First click on the confirm button: prompt for second confirmation. */
    private void onConfirm(Player clicker) {
        clickedOnce = true;
        SoundUtil.playSound(clicker, "gui_click");
        clicker.openInventory(getInventory());
    }

    /** Second click on the confirm button: delete the home and return to homes menu. */
    private void onConfirmAgain(Player clicker) {
        main.homeManager.deleteHome(clicker, homeName);
        new MainHomeGUI(clicker, main).open();
    }

    /** Cancel button clicked: return to homes menu without making changes. */
    private void onCancel(Player clicker) {
        new MainHomeGUI(clicker, main).open();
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

    /** Creates a button ItemStack from the confirm-delete config section. */
    private ItemStack createButton(String buttonKey, String... placeholders) {
        return main.plugin.getGuiButtonTemplate()
                .createButton("homes", MENU + buttonKey, player, placeholders);
    }

    /** Strips color codes from an item's display name for reliable comparison. */
    private String stripName(ItemStack item) {
        if (item == null || !item.hasItemMeta() || !item.getItemMeta().hasDisplayName()) {
            return "";
        }
        String name = item.getItemMeta().getDisplayName();
        return name != null ? ChatColor.stripColor(name) : "";
    }

    /** Gets the stripped display name of a button from the GUI config. */
    private String getButtonLabel(String buttonKey) {
        String raw = guiConfig.getString(MENU + buttonKey + ".name", "");
        return ChatColor.stripColor(MessageUtil.color(raw));
    }
}