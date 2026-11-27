package dev.drkvoid.manager.features.warps;

import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.assets.ListGUI;

import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared paginated list GUI base for warp menus (AllWarpsGUI and MyWarpsGUI).
 * Handles dynamic lore substitution for descriptions, password warnings, and delete hints.
 */
abstract class BaseWarpListGUI extends ListGUI {

    private static final int DESCRIPTION_WRAP_WIDTH = 30;
    private static final String DESC_LINE_PREFIX = "&#FFEB5F&l| &f";

    protected final FileConfiguration guiConfig;
    protected final Warps warps;

    BaseWarpListGUI(Warps warps, Player player, String title, List<WarpData> warpsList, int page) {
        super(warps.plugin, player, title, warpsList, page,
                backPlayer -> new MainWarpGUI(warps, backPlayer).open());
        this.warps = warps;
        this.guiConfig = plugin.getConfigManager().getGuiWarpsConfig();
    }

    protected abstract String getWarpItemConfigPath();


    // ========================================================================
    //  Item rendering & lore expansion
    // ========================================================================

    @Override
    protected ItemStack getItemStack(Object item) {
        WarpData warp = (WarpData) item;
        String configPath = resolveItemConfigPath(warp);

        String ownerName = warp.getOwnerName() != null ? warp.getOwnerName() : "Unknown";
        ItemStack icon = plugin.getGuiButtonTemplate().createButton(
                "warps",
                configPath,
                player,
                "%name%", warp.getName(),
                "%owner%", ownerName,
                "%date%", warp.getFormattedCreationDate()
        );

        if (icon == null || !icon.hasItemMeta()) {
            return icon;
        }

        ItemMeta meta = icon.getItemMeta();
        if (meta == null) {
            return icon;
        }

        boolean isAdmin = player.hasPermission("drteleport.warps.*");
        boolean isOwner = warps.warpManager.isOwner(player, warp);

        List<String> templateLore = meta.getLore() != null ? meta.getLore() : List.of();
        meta.setLore(expandLore(templateLore, warp, configPath, isAdmin || isOwner));
        icon.setItemMeta(meta);
        return icon;
    }

    /** Admin warps in the global list can use a dedicated highlight template if configured. */
    protected String resolveItemConfigPath(WarpData warp) {
        String basePath = getWarpItemConfigPath();
        if (this instanceof AllWarpsGUI
                && warp.isAdminWarp()
                && guiConfig.isConfigurationSection("all-warps-list.admin-warp-item")) {
            return "all-warps-list.admin-warp-item";
        }
        return basePath;
    }

    private List<String> expandLore(List<String> templateLore, WarpData warp, String configPath, boolean canDelete) {
        List<String> expanded = new ArrayList<>();

        for (String line : templateLore) {
            if (line.contains("%password_lore%")) {
                if (warp.hasPassword()) {
                    String msg = MessageUtil.color(
                            guiConfig.getString(configPath + ".password-required-lore", "&eThis warp requires a password."));
                    appendMultiline(expanded, line, "%password_lore%", msg);
                }
            } else if (line.contains("%delete_lore%")) {
                if (canDelete) {
                    String msg = MessageUtil.color(
                            guiConfig.getString(configPath + ".delete-lore", "&cShift + Right-Click to Delete"));
                    appendMultiline(expanded, line, "%delete_lore%", msg);
                }
            } else if (line.contains("%description_lore%")) {
                appendWrappedDescription(expanded, line, warp.getDescription());
            } else {
                expanded.add(line);
            }
        }

        return expanded;
    }

    private void appendMultiline(List<String> out, String templateLine, String placeholder, String rawText) {
        for (String part : rawText.split("\\\\n|\n")) {
            out.add(templateLine.replace(placeholder, part));
        }
    }

    /** Word-wraps a warp's custom description across multiple lore lines cleanly. */
    private void appendWrappedDescription(List<String> out, String templateLine, String description) {
        if (description == null || description.trim().isEmpty()) {
            out.add(templateLine.replace("%description_lore%", MessageUtil.color(DESC_LINE_PREFIX + "Server public warp")));
            return;
        }

        StringBuilder currentLine = new StringBuilder(DESC_LINE_PREFIX);
        for (String word : description.trim().split("\\s+")) {
            int currentVisibleLen = ChatColor.stripColor(MessageUtil.color(currentLine.toString())).length();
            int wordVisibleLen = ChatColor.stripColor(MessageUtil.color(word)).length();

            if (currentVisibleLen + wordVisibleLen > DESCRIPTION_WRAP_WIDTH && !currentLine.toString().equals(DESC_LINE_PREFIX)) {
                out.add(templateLine.replace("%description_lore%", MessageUtil.color(currentLine.toString().trim())));
                currentLine = new StringBuilder(DESC_LINE_PREFIX);
            }

            currentLine.append(word).append(' ');
        }

        if (!currentLine.toString().equals(DESC_LINE_PREFIX)) {
            out.add(templateLine.replace("%description_lore%", MessageUtil.color(currentLine.toString().trim())));
        }
    }
}