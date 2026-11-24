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
import java.util.Objects;

abstract class BaseWarpListGUI extends ListGUI {
    protected final FileConfiguration guiConfig;
    private final Warps main;
    public BaseWarpListGUI(Warps main, Player player, String title, List<WarpData> warps, int page) {
        super(main.plugin, player, title, warps, page, (p) -> {
            Objects.requireNonNull(main);
            (new MainWarpGUI(main, p)).open();
        });
        this.main = main;
        this.guiConfig = this.plugin.getConfigManager().getGuiWarpsConfig();
    }

    protected abstract String getWarpItemConfigPath();

    protected ItemStack getItemStack(Object item) {
        WarpData warp = (WarpData)item;
        boolean isAdmin = this.player.hasPermission("drteleport.warps.*");
        boolean isOwner = warp.getOwnerIdentifier().equals(main.warpManager.getPlayerIdentifier(this.player));
        String configPath = this.getWarpItemConfigPath();
        if (this instanceof AllWarpsGUI && warp.isAdminWarp() && this.guiConfig.isConfigurationSection("all-warps-list.admin-warp-item")) {
            configPath = "all-warps-list.admin-warp-item";
        }

        ItemStack head = this.plugin.getGuiButtonTemplate().createButton("warps", configPath, this.player, "%name%", warp.getName(), "%owner%", warp.getOwnerName(), "%date%", warp.getFormattedCreationDate());
        ItemMeta meta = head.getItemMeta();
        List<String> lore = meta.getLore();
        if (lore == null) {
            lore = new ArrayList();
        }

        String passwordReqMsg = MessageUtil.color(this.guiConfig.getString(configPath + ".password-required-lore", "&eThis warp requires a password."));
        List<String> newLore = new ArrayList();

        for(String line : lore) {
            if (line.contains("%password_lore%")) {
                if (warp.hasPassword()) {
                    String[] parts = passwordReqMsg.split("\\\\n|\n");

                    for(String part : parts) {
                        newLore.add(line.replace("%password_lore%", part));
                    }
                }
            } else if (line.contains("%delete_lore%")) {
                String deleteMsg = MessageUtil.color(this.guiConfig.getString(configPath + ".delete-lore", "&cShift + Right-Click to Delete"));
                if (isAdmin || isOwner) {
                    String[] parts = deleteMsg.split("\\\\n|\n");

                    for(String part : parts) {
                        newLore.add(line.replace("%delete_lore%", part));
                    }
                }
            } else if (line.contains("%description_lore%")) {
                String desc = warp.getDescription();
                if (desc == null || desc.trim().isEmpty()) {
                    newLore.add(line.replace("%description_lore%", MessageUtil.color("&#FFEB5F&l| &fServer public warp")));
                } else {
                    String[] words = desc.split(" ");
                    StringBuilder currentLine = new StringBuilder("&#FFEB5F&l| &f");
                    for (String word : words) {
                        if (ChatColor.stripColor(MessageUtil.color(currentLine.toString())).length() + ChatColor.stripColor(MessageUtil.color(word)).length() > 30) {
                            newLore.add(line.replace("%description_lore%", MessageUtil.color(currentLine.toString().trim())));
                            currentLine = new StringBuilder("&#FFEB5F&l| &f").append(word).append(" ");
                        } else {
                            currentLine.append(word).append(" ");
                        }
                    }
                    if (currentLine.length() > 0 && !currentLine.toString().equals("&#FFEB5F&l| &f")) {
                        newLore.add(line.replace("%description_lore%", MessageUtil.color(currentLine.toString().trim())));
                    }
                }
            } else {
                newLore.add(line);
            }
        }

        meta.setLore(newLore);
        head.setItemMeta(meta);
        return head;
    }
}