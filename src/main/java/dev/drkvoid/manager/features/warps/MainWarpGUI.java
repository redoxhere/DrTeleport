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

class MainWarpGUI extends GUIHolder {
    private final Player player;
    private final FileConfiguration guiConfig;
    private final Warps main;

    public MainWarpGUI(Warps main, Player player) {
        this.player = player;
        this.main = main;
        this.guiConfig = main.plugin.getConfigManager().getGuiWarpsConfig();
    }

    public @NotNull Inventory getInventory() {
        int size = this.guiConfig.getInt("main.size", 27);
        String title = MessageUtil.color(this.guiConfig.getString("main.title", "&#ff6600&lWarps Menu"));
        if (size % 9 != 0 || size < 9 || size > 54) {
            size = 27;
        }

        Inventory inv = Bukkit.createInventory(this, size, title);
        ItemStack createItem = main.plugin.getGuiButtonTemplate().createButton("warps", "main.items.create-button", this.player);
        if (createItem != null) {
            inv.setItem(this.guiConfig.getInt("main.items.create-button.slot", 11), createItem);
        }

        ItemStack listItem = main.plugin.getGuiButtonTemplate().createButton("warps", "main.items.all-warps-button", this.player);
        if (listItem != null) {
            inv.setItem(this.guiConfig.getInt("main.items.all-warps-button.slot", 13), listItem);
        }

        ItemStack myListItem = main.plugin.getGuiButtonTemplate().createButton("warps", "main.items.my-warps-button", this.player);
        if (myListItem != null) {
            inv.setItem(this.guiConfig.getInt("main.items.my-warps-button.slot", 15), myListItem);
        }

        return inv;
    }

    public void onClick(Player clicker, int slot, ItemStack item, ClickType click) {
        if (item != null && item.hasItemMeta()) {
            String displayName = ChatColor.stripColor(item.getItemMeta().getDisplayName());
            this.handleConfigurableClick(displayName);
        }
    }

    private void handleConfigurableClick(String displayName) {
        String createTitle = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("main.items.create-button.name", "Create Warp")));
        String listTitle = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("main.items.all-warps-button.name", "All Warps")));
        String myListTitle = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("main.items.my-warps-button.name", "My Warps")));
        if (displayName.equals(createTitle)) {
            SoundUtil.playSound(this.player, "gui_click");
            this.handleCreateClick();
        } else if (displayName.equals(listTitle)) {
            SoundUtil.playSound(this.player, "gui_click");
            (new AllWarpsGUI(main, this.player, main.warpManager.getAllWarps(), 0)).open();
        } else if (displayName.equals(myListTitle)) {
            SoundUtil.playSound(this.player, "gui_click");
            (new MyWarpsGUI(main, this.player, main.warpManager.getWarpsByOwner(this.player), 0)).open();
        }

    }

    private void handleCreateClick() {
        if (this.player.hasPermission("drteleport.warps.create")) {
            this.player.closeInventory();
            MessageUtil.sendMessage(this.player, "create.enter-name", "warps.");
            main.playersInSetup.add(this.player.getUniqueId());
        } else {
            MessageUtil.sendMessage(this.player, "no-permission", "warps.");
            this.player.closeInventory();
            SoundUtil.playSound(this.player, "error");
        }

    }

    public void open() {
        this.player.openInventory(this.getInventory());
    }
}