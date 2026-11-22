package dev.drkvoid.manager.features.homes;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.assets.ListGUI;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;



class AdminHomesListGUI extends ListGUI {
    private final String targetIdentifier;
    private final FileConfiguration guiConfig;
    private final Homes main;
    public AdminHomesListGUI(Homes main, Player player, String targetIdentifier, String targetName, List<Homes.HomeData> homes, int page) {
        super(main.plugin, player,
                getFormattedTitle(main.plugin, targetName, page, homes.size()),
                homes, page, (p) -> {
                    List<String> playerIdentifiers =
                            new ArrayList<>(main.getHomeManager().getAllPlayerIdentifiers());

                    new AllPlayersGUI(main, p, playerIdentifiers, 0).open();
                });

        this.main = main;
        this.targetIdentifier = targetIdentifier;
        this.guiConfig = this.plugin.getConfigManager().getGuiHomesConfig();
    }

    private static String getFormattedTitle(ReTeleport plugin, String playerName, int page, int totalItems) {
        String titleRaw = plugin.getConfigManager().getGuiHomesConfig().getString("admin-homes-list.title", "&8Homes of %player% &8(%page%/%maxpage%)");
        String title = titleRaw.replace("%player%", playerName).replace("%page%", String.valueOf(page + 1)).replace("%maxpage%", String.valueOf(Math.max(1, (int)Math.ceil((double)totalItems / (double)28.0F))));
        return MessageUtil.color(title);
    }

    protected ItemStack getItemStack(Object item) {
        Homes.HomeData home = (Homes.HomeData)item;
        return this.plugin.getGuiButtonTemplate().createButton("homes", "admin-homes-list.home-item", this.player, "%name%", home.getName(), "%world%", home.getLocation().getWorld().getName(), "%x%", String.format("%.1f", home.getLocation().getX()), "%y%", String.format("%.1f", home.getLocation().getY()), "%z%", String.format("%.1f", home.getLocation().getZ()), "%date%", home.getFormattedCreationDate());
    }

    protected void onitemClick(Player player, Object item, ClickType clickType) {
        Homes.HomeData home = (Homes.HomeData)item;
        String leftClickAction = this.guiConfig.getString("admin-homes-list.home-item.left-click-action", "teleport");
        String shiftRightClickAction = this.guiConfig.getString("admin-homes-list.home-item.shift-right-click-action", "delete");
        if (clickType.isLeftClick() && leftClickAction.equalsIgnoreCase("teleport")) {
            player.closeInventory();
            main.homeManager.initiateTeleport(player, home.getLocation(), home.getName());
        } else if (clickType.isShiftClick() && clickType.isRightClick() && shiftRightClickAction.equalsIgnoreCase("delete")) {
            main.homeManager.deleteHome(this.targetIdentifier, home.getName());

            OfflinePlayer target;
            try {
                target = Bukkit.getOfflinePlayer(UUID.fromString(this.targetIdentifier));
            } catch (IllegalArgumentException var9) {
                target = Bukkit.getOfflinePlayer(this.targetIdentifier);
            }

            MessageUtil.sendMessage(player, "delete.success-other", "homes.", "%name%", home.getName(), "%player%", target.getName());
            List<Homes.HomeData> updatedHomes = main.getHomeManager().getHomes(this.targetIdentifier);
            (new AdminHomesListGUI(main, player, this.targetIdentifier, target.getName(), updatedHomes, this.page)).open();
        }

    }

    public void open() {
        this.player.openInventory(this.getInventory());
    }
}