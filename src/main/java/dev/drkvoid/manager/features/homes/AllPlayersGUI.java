package dev.drkvoid.manager.features.homes;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.assets.ListGUI;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.UUID;

class AllPlayersGUI extends ListGUI {
    private final Homes main;
    public AllPlayersGUI(Homes main, Player player, List<String> identifiers, int page) {
        super(main.plugin, player, getFormattedTitle(main.plugin, page, identifiers.size()), identifiers, page, (p) -> p.closeInventory());
        this.main = main;
    }

    private static String getFormattedTitle(ReTeleport plugin, int page, int totalItems) {
        String titleRaw = plugin.getConfigManager().getGuiHomesConfig().getString("admin-players-list.title", "&8Player Homes &8(%page%/%maxpage%)");
        String title = titleRaw.replace("%page%", String.valueOf(page + 1)).replace("%maxpage%", String.valueOf(Math.max(1, (int)Math.ceil((double)totalItems / (double)28.0F))));
        return MessageUtil.color(title);
    }

    protected ItemStack getItemStack(Object item) {
        String identifier = (String)item;

        OfflinePlayer target;
        try {
            target = Bukkit.getOfflinePlayer(UUID.fromString(identifier));
        } catch (IllegalArgumentException var6) {
            target = Bukkit.getOfflinePlayer(identifier);
        }

        String playerName = target.getName() != null ? target.getName() : identifier;
        ItemStack head = this.plugin.getGuiButtonTemplate().createButton("homes", "admin-players-list.player-item", this.player, target, "%player%", playerName);
        return head;
    }

    public @NotNull Inventory getInventory() {
        Inventory inv = super.getInventory();
        FileConfiguration config = this.plugin.getConfigManager().getGuiHomesConfig();
        if (config.isConfigurationSection("admin-search-button")) {
            int slot = config.getInt("admin-search-button.slot", 51);
            ItemStack searchItem = this.plugin.getGuiButtonTemplate().createButton("homes", "admin-search-button", this.player);
            inv.setItem(slot, searchItem);
        }

        return inv;
    }

    public void onClick(Player player, int slot, ItemStack item, ClickType click) {
        if (item != null && item.hasItemMeta()) {
            FileConfiguration config = this.plugin.getConfigManager().getGuiHomesConfig();
            String searchName = ChatColor.stripColor(MessageUtil.color(config.getString("admin-search-button.name", "Search Player")));
            if (ChatColor.stripColor(item.getItemMeta().getDisplayName()).equals(searchName)) {
                player.closeInventory();
                String msg = config.getString("admin-search.prompt", "&eType player name in chat.");
                player.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + msg));
                main.adminsInSearch.add(player.getUniqueId());
                return;
            }
        }

        super.onClick(player, slot, item, click);
    }

    protected void onitemClick(Player player, Object item, ClickType clickType) {
        String identifier = (String)item;

        OfflinePlayer target;
        try {
            target = Bukkit.getOfflinePlayer(UUID.fromString(identifier));
        } catch (IllegalArgumentException var8) {
            target = Bukkit.getOfflinePlayer(identifier);
        }

        String targetName = target.getName() != null ? target.getName() : identifier;
        List<Homes.HomeData> homes = main.getHomeManager().getHomes(identifier);
        (new AdminHomesListGUI(main, player, identifier, targetName, homes, 0)).open();
    }

    public void open() {
        this.player.openInventory(this.getInventory());
    }
}