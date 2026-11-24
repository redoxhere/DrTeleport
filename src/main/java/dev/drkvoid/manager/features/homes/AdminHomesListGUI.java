package dev.drkvoid.manager.features.homes;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.assets.ListGUI;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Admin GUI displaying a paginated list of homes belonging to a specific target player.
 * Allows administrators to teleport to any home (Left-Click) or delete it (Shift + Right-Click).
 */
class AdminHomesListGUI extends ListGUI {

    private static final int ITEMS_PER_PAGE = 28;
    private static final String LIST_TITLE = "admin-homes-list.title";
    private static final String HOME_ITEM = "admin-homes-list.home-item";

    private final String targetIdentifier;
    private final FileConfiguration guiConfig;
    private final Homes main;

    AdminHomesListGUI(Homes main, Player player, String targetIdentifier,
                      String targetName, List<HomeData> homes, int page) {
        super(main.plugin, player,
                getFormattedTitle(main.plugin, targetName, page, homes.size()),
                homes, page, backPlayer -> {
                    List<String> identifiers = new ArrayList<>(main.getHomeManager().getAllPlayerIdentifiers());
                    new AllPlayersGUI(main, backPlayer, identifiers, 0).open();
                });
        this.main = main;
        this.targetIdentifier = targetIdentifier;
        this.guiConfig = plugin.getConfigManager().getGuiHomesConfig();
    }


    // ========================================================================
    //  Build item representation
    // ========================================================================

    @Override
    protected ItemStack getItemStack(Object item) {
        HomeData home = (HomeData) item;
        Location loc = home.getLocation();
        String worldName = loc.getWorld() != null ? loc.getWorld().getName() : "unknown";

        return plugin.getGuiButtonTemplate().createButton(
                "homes",
                HOME_ITEM,
                player,
                "%name%", home.getName(),
                "%world%", worldName,
                "%x%", String.format(Locale.ROOT, "%.1f", loc.getX()),
                "%y%", String.format(Locale.ROOT, "%.1f", loc.getY()),
                "%z%", String.format(Locale.ROOT, "%.1f", loc.getZ()),
                "%date%", home.getFormattedCreationDate()
        );
    }


    // ========================================================================
    //  Click handling
    // ========================================================================

    @Override
    protected void onitemClick(Player clicker, Object item, ClickType clickType) {
        HomeData home = (HomeData) item;
        String leftClickAction = guiConfig.getString(HOME_ITEM + ".left-click-action", "teleport");
        String shiftRightClickAction = guiConfig.getString(HOME_ITEM + ".shift-right-click-action", "delete");

        if (clickType.isLeftClick() && "teleport".equalsIgnoreCase(leftClickAction)) {
            handleTeleport(clicker, home);
        } else if (clickType.isShiftClick() && clickType.isRightClick() && "delete".equalsIgnoreCase(shiftRightClickAction)) {
            handleDelete(clicker, home);
        }
    }

    /** Teleports the administrator to the selected home location. */
    private void handleTeleport(Player clicker, HomeData home) {
        clicker.closeInventory();
        main.homeManager.initiateTeleport(clicker, home.getLocation(), home.getName());
    }

    /** Deletes the target player's home and refreshes the current list view. */
    private void handleDelete(Player clicker, HomeData home) {
        main.homeManager.deleteHome(targetIdentifier, home.getName());

        OfflinePlayer target = resolveOfflinePlayer(targetIdentifier);
        String targetPlayerName = target.getName() != null ? target.getName() : targetIdentifier;

        MessageUtil.sendMessage(clicker, "delete.success-other", "homes.",
                "%name%", home.getName(),
                "%player%", targetPlayerName);

        List<HomeData> updatedHomes = main.getHomeManager().getHomes(targetIdentifier);
        new AdminHomesListGUI(main, clicker, targetIdentifier, targetPlayerName, updatedHomes, page).open();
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

    /** Formats the paginated title string with the target player's name and page counts. */
    private static String getFormattedTitle(ReTeleport plugin, String playerName, int page, int totalItems) {
        String titleRaw = plugin.getConfigManager().getGuiHomesConfig()
                .getString(LIST_TITLE, "&8Homes of %player% &8(%page%/%maxpage%)");
        int maxPage = Math.max(1, (int) Math.ceil((double) totalItems / ITEMS_PER_PAGE));

        String title = titleRaw
                .replace("%player%", playerName)
                .replace("%page%", String.valueOf(page + 1))
                .replace("%maxpage%", String.valueOf(maxPage));

        return MessageUtil.color(title);
    }

    /** Resolves an OfflinePlayer from either a UUID string or legacy player name. */
    private static OfflinePlayer resolveOfflinePlayer(String identifier) {
        try {
            return Bukkit.getOfflinePlayer(UUID.fromString(identifier));
        } catch (IllegalArgumentException ignored) {
            return Bukkit.getOfflinePlayer(identifier);
        }
    }
}