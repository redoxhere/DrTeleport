package dev.drkvoid.manager.features.warps;

import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.List;

class AllWarpsGUI extends BaseWarpListGUI {
    private final Warps main;
    public AllWarpsGUI(Warps main, Player player, List<WarpData> warps, int page) {
        super(main, player, Warps.getFormattedTitle(main.plugin, "all-warps-list.title", page, warps.size()), warps, page);
        this.main = main;
    }

    protected String getWarpItemConfigPath() {
        return "all-warps-list.warp-item";
    }

    protected void onitemClick(Player player, Object item, ClickType clickType) {
        WarpData warp = (WarpData)item;
        boolean isAdmin = player.hasPermission("drteleport.warps.*");
        String configPath = this.getWarpItemConfigPath();
        if (warp.isAdminWarp() && this.guiConfig.isConfigurationSection("all-warps-list.admin-warp-item")) {
            configPath = "all-warps-list.admin-warp-item";
        }

        String leftClickAction = this.guiConfig.getString(configPath + ".left-click-action", "teleport");
        String shiftRightClickAction = this.guiConfig.getString(configPath + ".shift-right-click-action", "delete");
        if (clickType.isShiftClick() && clickType.isRightClick() && shiftRightClickAction.equalsIgnoreCase("delete") && isAdmin) {
            main.warpManager.deleteWarp(player, warp.getName());
            (new AllWarpsGUI(main, player, main.warpManager.getAllWarps(), this.page)).open();
        } else if (clickType.isLeftClick() && leftClickAction.equalsIgnoreCase("teleport")) {
            player.closeInventory();
            if (warp.hasPassword()) {
                main.playersEnteringPassword.put(player.getUniqueId(), warp);
                MessageUtil.sendMessage(player, "password.prompt", "warps.", "%name%", warp.getName());
                SoundUtil.playSound(player, "gui_click");
            } else {
                main.warpManager.initiateTeleport(player, warp.getLocation(), warp.getName());
            }
        }

    }

    public void open() {
        this.player.openInventory(this.getInventory());
    }
}