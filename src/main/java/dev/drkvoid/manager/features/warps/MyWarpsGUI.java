package dev.drkvoid.manager.features.warps;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.List;

/**
 * Paginated GUI listing only the warps owned by the viewing player.
 * Left-Click teleports directly; Shift + Right-Click deletes the warp.
 */
class MyWarpsGUI extends BaseWarpListGUI {

    MyWarpsGUI(Warps warps, Player player, List<WarpData> warpList, int page) {
        super(warps, player,
                Warps.getFormattedTitle(warps.plugin, "my-warps-list.title", page, warpList.size()),
                warpList, page);
    }

    @Override
    protected String getWarpItemConfigPath() {
        return "my-warps-list.warp-item";
    }


    // ========================================================================
    //  Click handling
    // ========================================================================

    @Override
    protected void onitemClick(Player clicker, Object item, ClickType clickType) {
        WarpData warp = (WarpData) item;
        String configPath = getWarpItemConfigPath();

        String leftClickAction = guiConfig.getString(configPath + ".left-click-action", "teleport");
        String shiftRightClickAction = guiConfig.getString(configPath + ".shift-right-click-action", "delete");

        if (clickType.isShiftClick() && clickType.isRightClick() && "delete".equalsIgnoreCase(shiftRightClickAction)) {
            handleDelete(clicker, warp);
        } else if (clickType.isLeftClick() && "teleport".equalsIgnoreCase(leftClickAction)) {
            handleTeleport(clicker, warp);
        }
    }

    private void handleDelete(Player clicker, WarpData warp) {
        warps.warpManager.deleteWarp(clicker, warp.getName());
        List<WarpData> updatedWarps = warps.warpManager.getWarpsByOwner(clicker);
        int targetPage = Warps.clampPage(page, updatedWarps.size());
        new MyWarpsGUI(warps, clicker, updatedWarps, targetPage).open();
    }

    private void handleTeleport(Player clicker, WarpData warp) {
        clicker.closeInventory();
        warps.warpManager.initiateTeleport(clicker, warp.getLocation(), warp.getName());
    }


    // ========================================================================
    //  Open the GUI
    // ========================================================================

    void open() {
        player.openInventory(getInventory());
    }
}