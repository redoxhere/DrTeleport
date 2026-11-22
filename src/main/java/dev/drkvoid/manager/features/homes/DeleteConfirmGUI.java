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

import java.util.Objects;

class DeleteConfirmGUI extends GUIHolder {
    private final Player player;
    private final String homeName;
    private final int homeNum;
    private final FileConfiguration guiConfig;
    private boolean clickedOnce = false;
    private final Homes main;

    public DeleteConfirmGUI(Player player, String homeName, int homeNum, Homes main) {
        this.player = player;
        this.homeName = homeName;
        this.homeNum = homeNum;
        this.main = main;
        this.guiConfig = main.plugin.getConfigManager().getGuiHomesConfig();
    }

    public @NotNull Inventory getInventory() {
        String title = MessageUtil.color(this.guiConfig.getString("confirm-delete.title", "&8Confirm Delete"));
        Inventory inv = Bukkit.createInventory(this, 27, title);
        inv.setItem(this.guiConfig.getInt("confirm-delete.cancel.slot", 11), main.plugin.getGuiButtonTemplate().createButton("homes", "confirm-delete.cancel", this.player));
        inv.setItem(this.guiConfig.getInt("confirm-delete.icon.slot", 13), main.plugin.getGuiButtonTemplate().createButton("homes", "confirm-delete.icon", this.player, "%number%", String.valueOf(this.homeNum)));
        int confirmSlot = this.guiConfig.getInt("confirm-delete.confirm.slot", 15);
        if (this.clickedOnce) {
            inv.setItem(confirmSlot, main.plugin.getGuiButtonTemplate().createButton("homes", "confirm-delete.confirm-again", this.player));
        } else {
            inv.setItem(confirmSlot, main.plugin.getGuiButtonTemplate().createButton("homes", "confirm-delete.confirm", this.player));
        }

        return inv;
    }

    public void onClick(Player player, int slot, ItemStack item, ClickType click) {
        if (item != null && item.hasItemMeta()) {
            String displayName = ChatColor.stripColor(Objects.requireNonNull(item.getItemMeta()).getDisplayName());
            String confirmName = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("confirm-delete.confirm.name")));
            String confirmAgainName = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("confirm-delete.confirm-again.name")));
            String cancelName = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("confirm-delete.cancel.name")));
            if (displayName.equals(confirmName)) {
                this.clickedOnce = true;
                SoundUtil.playSound(player, "gui_click");
                player.openInventory(this.getInventory());
            } else if (displayName.equals(confirmAgainName)) {
                main.homeManager.deleteHome(player, this.homeName);
                (new MainHomeGUI(player, main)).open();
            } else if (displayName.equals(cancelName)) {
                (new MainHomeGUI(player, main)).open();
            }

        }
    }

    public void open() {
        this.player.openInventory(this.getInventory());
    }
}