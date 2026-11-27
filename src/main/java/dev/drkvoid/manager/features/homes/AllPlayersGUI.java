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

/**
 * Admin GUI displaying a paginated list of all players who have registered homes.
 * Also provides a search button allowing administrators to look up a player by name.
 */
class AllPlayersGUI extends ListGUI {

    private static final int ITEMS_PER_PAGE = 28;
    private static final String LIST_TITLE = "admin-players-list.title";
    private static final String SEARCH_BTN = "admin-search-button";

    private final Homes main;

    AllPlayersGUI(Homes main, Player player, List<String> identifiers, int page) {
        super(main.plugin, player,
                getFormattedTitle(main.plugin, page, identifiers.size()),
                identifiers, page, Player::closeInventory);
        this.main = main;
    }


    // ========================================================================
    //  Build inventory & item representations
    // ========================================================================

    @Override
    public @NotNull Inventory getInventory() {
        Inventory inv = super.getInventory();
        FileConfiguration config = plugin.getConfigManager().getGuiHomesConfig();

        if (config.isConfigurationSection(SEARCH_BTN)) {
            int slot = config.getInt(SEARCH_BTN + ".slot", 51);
            ItemStack searchItem = plugin.getGuiButtonTemplate()
                    .createButton("homes", SEARCH_BTN, player);
            inv.setItem(slot, searchItem);
        }

        return inv;
    }

    @Override
    protected ItemStack getItemStack(Object item) {
        String identifier = (String) item;
        OfflinePlayer target = resolveOfflinePlayer(identifier);
        String playerName = target.getName() != null ? target.getName() : identifier;

        return plugin.getGuiButtonTemplate().createButton(
                "homes",
                "admin-players-list.player-item",
                player,
                target,
                "%player%", playerName
        );
    }


    // ========================================================================
    //  Click handling
    // ========================================================================

    @Override
    public void onClick(Player clicker, int slot, ItemStack item, ClickType click) {
        if (item != null && item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            FileConfiguration config = plugin.getConfigManager().getGuiHomesConfig();
            String searchName = ChatColor.stripColor(
                    MessageUtil.color(config.getString(SEARCH_BTN + ".name", "Search Player"))
            );
            String rawName = item.getItemMeta().getDisplayName();
            String clickedName = rawName != null ? ChatColor.stripColor(rawName) : "";

            if (clickedName.equals(searchName)) {
                clicker.closeInventory();
                String promptMsg = config.getString("admin-search.prompt", "&eType player name in chat.");
                clicker.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + promptMsg));
                main.adminsInSearch.add(clicker.getUniqueId());
                return;
            }
        }

        super.onClick(clicker, slot, item, click);
    }

    @Override
    protected void onitemClick(Player clicker, Object item, ClickType clickType) {
        String identifier = (String) item;
        OfflinePlayer target = resolveOfflinePlayer(identifier);
        String targetName = target.getName() != null ? target.getName() : identifier;

        List<HomeData> homes = main.getHomeManager().getHomes(identifier);
        new AdminHomesListGUI(main, clicker, identifier, targetName, homes, 0).open();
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

    /** Formats the paginated title string with current and max page numbers. */
    private static String getFormattedTitle(ReTeleport plugin, int page, int totalItems) {
        String titleRaw = plugin.getConfigManager().getGuiHomesConfig()
                .getString(LIST_TITLE, "&8Player Homes &8(%page%/%maxpage%)");
        int maxPage = Math.max(1, (int) Math.ceil((double) totalItems / ITEMS_PER_PAGE));

        String title = titleRaw
                .replace("%page%", String.valueOf(page + 1))
                .replace("%maxpage%", String.valueOf(maxPage));

        return MessageUtil.color(title);
    }

    /** Resolves an OfflinePlayer from either a UUID string or legacy player name. */
    static OfflinePlayer resolveOfflinePlayer(String identifier) {
        try {
            return Bukkit.getOfflinePlayer(UUID.fromString(identifier));
        } catch (IllegalArgumentException ignored) {
            return Bukkit.getOfflinePlayer(identifier);
        }
    }
}