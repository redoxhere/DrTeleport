package dev.drkvoid.manager.features.warps;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.List;

class MyWarpsGUI extends BaseWarpListGUI {
    private final Warps main;
    public MyWarpsGUI(Warps main, Player player, List<WarpData> warps, int page) {
        super(main, player, Warps.getFormattedTitle(main.plugin, "my-warps-list.title", page, warps.size()), warps, page);
        this.main = main;
    }

    protected String getWarpItemConfigPath() {
        return "my-warps-list.warp-item";
    }

    protected void onitemClick(Player player, Object item, ClickType clickType) {
        WarpData warp = (WarpData)item;
        String leftClickAction = this.guiConfig.getString(this.getWarpItemConfigPath() + ".left-click-action", "teleport");
        String shiftRightClickAction = this.guiConfig.getString(this.getWarpItemConfigPath() + ".shift-right-click-action", "delete");
        if (clickType.isShiftClick() && clickType.isRightClick() && shiftRightClickAction.equalsIgnoreCase("delete")) {
            main.warpManager.deleteWarp(player, warp.getName());
            (new MyWarpsGUI(main, player, main.warpManager.getWarpsByOwner(player), this.page)).open();
        } else if (clickType.isLeftClick() && leftClickAction.equalsIgnoreCase("teleport")) {
            player.closeInventory();
            main.warpManager.initiateTeleport(player, warp.getLocation(), warp.getName());
        }

    }

    public void open() {
        this.player.openInventory(this.getInventory());
    }
}