package dev.drkvoid.manager.features.warps;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.List;

/**
 * Paginated GUI showing all public and player warps on the server.
 * Left-Click teleports (prompting for password if needed for non-owners);
 * admins can also Shift + Right-Click to delete any warp.
 */
class AllWarpsGUI extends BaseWarpListGUI {

    AllWarpsGUI(Warps warps, Player player, List<WarpData> warpList, int page) {
        super(warps, player,
                Warps.getFormattedTitle(warps.plugin, "all-warps-list.title", page, warpList.size()),
                warpList, page);
    }

    @Override
    protected String getWarpItemConfigPath() {
        return "all-warps-list.warp-item";
    }


    // ========================================================================
    //  Click handling
    // ========================================================================

    @Override
    protected void onitemClick(Player clicker, Object item, ClickType clickType) {
        WarpData warp = (WarpData) item;
        String configPath = resolveItemConfigPath(warp);

        String leftClickAction = guiConfig.getString(configPath + ".left-click-action", "teleport");
        String shiftRightClickAction = guiConfig.getString(configPath + ".shift-right-click-action", "delete");

        if (clickType.isShiftClick()
                && clickType.isRightClick()
                && "delete".equalsIgnoreCase(shiftRightClickAction)
                && clicker.hasPermission("drteleport.warps.*")) {
            handleDelete(clicker, warp);
        } else if (clickType.isLeftClick() && "teleport".equalsIgnoreCase(leftClickAction)) {
            handleTeleport(clicker, warp);
        }
    }

    private void handleDelete(Player clicker, WarpData warp) {
        warps.warpManager.deleteWarp(clicker, warp.getName());
        List<WarpData> updatedWarps = warps.warpManager.getAllWarps();
        int targetPage = Warps.clampPage(page, updatedWarps.size());
        new AllWarpsGUI(warps, clicker, updatedWarps, targetPage).open();
    }

    private void handleTeleport(Player clicker, WarpData warp) {
        clicker.closeInventory();
        // Delegate through teleportToWarp so owners bypass passwords and non-owners get prompted
        warps.warpManager.teleportToWarp(clicker, warp.getName(), null);
    }


    // ========================================================================
    //  Open the GUI
    // ========================================================================

    void open() {
        player.openInventory(getInventory());
    }
}