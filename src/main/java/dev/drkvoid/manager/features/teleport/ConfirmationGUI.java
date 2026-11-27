package dev.drkvoid.manager.features.teleport;

import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;
import dev.drkvoid.manager.utils.assets.GUIHolder;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

/**
 * The "are you sure?" popup that shows before sending or accepting a tpa request.
 * Displays the target player's head, location info, ping, and confirm/cancel buttons.
 */
class ConfirmationGUI extends GUIHolder {

    // who's looking at this GUI and who the request involves
    private final Player viewer;
    private final Player target;

    // what happens when they click confirm
    private final ConfirmationAction action;
    private final RequestType type;

    // references we need to build the GUI and handle clicks
    private final Teleport teleport;
    private final FileConfiguration guiConfig;

    // config path prefix — saves some typing
    private static final String MENU = "confirmation-menu.";
    private static final String ITEMS = MENU + "items.";


    ConfirmationGUI(Teleport teleport, Player viewer, Player target,
                    ConfirmationAction action, RequestType type) {
        this.viewer = viewer;
        this.target = target;
        this.action = action;
        this.type = type;
        this.teleport = teleport;
        this.guiConfig = teleport.plugin.getConfigManager().getGuiTpaConfig();
    }


    // ========================================================================
    //  Build the inventory
    // ========================================================================

    @Override
    public @NotNull Inventory getInventory() {
        String title = MessageUtil.color(guiConfig.getString(MENU + "title", "&8Confirm Request"));
        int size = guiConfig.getInt(MENU + "size", 27);
        Inventory inv = Bukkit.createInventory(this, size, title);

        // fill background with glass panes if configured
        fillBorder(inv, size);

        // --- Cancel button ---
        placeButton(inv, "cancel-button", 10);

        // --- Confirm button (with dynamic lore explaining what'll happen) ---
        String actionLore = buildActionLore();
        placeButton(inv, "confirm-button", 16, "%action_lore%", actionLore);

        // --- Location info ---
        Location loc = target.getLocation();
        placeButton(inv, "location-item", 12,
                "%world%", target.getWorld().getName(),
                "%x%", String.format("%.0f", loc.getX()),
                "%y%", String.format("%.0f", loc.getY()),
                "%z%", String.format("%.0f", loc.getZ()));

        // --- Player head ---
        placeHeadButton(inv, "player-head", 13);

        // --- Ping indicator ---
        placeButton(inv, "ping-item", 14,
                "%ping%", String.valueOf(target.getPing()));

        return inv;
    }


    // ========================================================================
    //  Click handling
    // ========================================================================

    @Override
    public void onClick(Player clicker, int slot, ItemStack item, ClickType click) {
        if (item == null || !item.hasItemMeta()) {
            return; // clicked empty slot or border pane
        }

        // strip colors so we can compare display names reliably
        String clicked = stripName(item);
        String confirmLabel = getButtonLabel("confirm-button");
        String cancelLabel = getButtonLabel("cancel-button");

        if (clicked.equals(confirmLabel)) {
            onConfirm(clicker);
        } else if (clicked.equals(cancelLabel)) {
            onCancel(clicker);
        }
        // anything else (info items, border) — just ignore
    }

    /** Player clicked the green confirm button. */
    private void onConfirm(Player clicker) {
        clicker.closeInventory();

        if (action == ConfirmationAction.SEND_REQUEST) {
            // sending a new tpa/tpahere request
            teleport.createRequest(viewer, target, type);
        } else {
            // accepting an existing request — double-check it still exists
            TeleportRequest req = teleport.pendingRequests.get(viewer.getUniqueId());
            if (req != null && req.getRequesterId().equals(target.getUniqueId())) {
                teleport.acceptRequest(viewer, req, target);
            } else {
                // request expired or was cancelled in the meantime
                MessageUtil.sendMessage(viewer, "accept.no-request", "teleport.");
                SoundUtil.playSound(viewer, "error");
            }
        }
    }

    /** Player clicked the red cancel button. */
    private void onCancel(Player clicker) {
        clicker.closeInventory();

        if (action == ConfirmationAction.ACCEPT_REQUEST) {
            // cancelling = denying the incoming request
            teleport.handleTpaDeny(clicker);
        } else {
            // just closing the send-request screen, nothing to deny
            SoundUtil.playSound(clicker, "gui_click");
        }
    }


    // ========================================================================
    //  Open the GUI for the viewer
    // ========================================================================

    void open() {
        viewer.openInventory(getInventory());
    }


    // ========================================================================
    //  Helper methods — keep the main logic clean
    // ========================================================================

    /** Builds the lore text that explains what the confirm button does. */
    private String buildActionLore() {
        if (action == ConfirmationAction.SEND_REQUEST) {
            return "Click to send " + target.getName() + " a request";
        } else {
            return "Click to accept " + target.getName() + "'s request";
        }
    }

    /** Fills the entire inventory with gray glass panes (if enabled in config). */
    private void fillBorder(Inventory inv, int size) {
        if (!guiConfig.getBoolean(MENU + "fill-border", true)) {
            return;
        }

        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(" ");
            pane.setItemMeta(meta);
        }

        for (int i = 0; i < size; i++) {
            inv.setItem(i, pane);
        }
    }

    /** Places a standard button from the gui config into the inventory. */
    private void placeButton(Inventory inv, String buttonKey, int defaultSlot, String... placeholders) {
        String configPath = ITEMS + buttonKey;
        ItemStack btn = teleport.plugin.getGuiButtonTemplate()
                .createButton("tpa", configPath, viewer, placeholders);

        if (btn != null) {
            int slot = guiConfig.getInt(configPath + ".slot", defaultSlot);
            inv.setItem(slot, btn);
        }
    }

    /** Places a player-head button (needs the target player reference). */
    private void placeHeadButton(Inventory inv, String buttonKey, int defaultSlot) {
        String configPath = ITEMS + buttonKey;
        ItemStack head = teleport.plugin.getGuiButtonTemplate()
                .createButton("tpa", configPath, viewer, target, "%player%", target.getName());

        if (head != null) {
            int slot = guiConfig.getInt(configPath + ".slot", defaultSlot);
            inv.setItem(slot, head);
        }
    }

    /** Strips color codes from an item's display name for safe comparison. */
    private String stripName(ItemStack item) {
        if (item == null || !item.hasItemMeta() || !item.getItemMeta().hasDisplayName()) {
            return "";
        }
        String name = item.getItemMeta().getDisplayName();
        return name != null ? ChatColor.stripColor(name) : "";
    }

    /** Gets the stripped display name of a button from the gui config. */
    private String getButtonLabel(String buttonKey) {
        String raw = guiConfig.getString(ITEMS + buttonKey + ".name", "");
        return ChatColor.stripColor(MessageUtil.color(raw));
    }
}