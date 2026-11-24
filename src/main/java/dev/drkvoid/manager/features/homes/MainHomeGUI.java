package dev.drkvoid.manager.features.homes;

import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;
import dev.drkvoid.manager.utils.assets.GUIHolder;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Main GUI menu displaying player homes and available slots.
 * Dynamically adjusts slot layout and inventory size based on the player's home limit.
 */
class MainHomeGUI extends GUIHolder {

    // Config path constants
    private static final String MENU_TITLE = "main.title";
    private static final String ICONS_SET = "icons.set";
    private static final String ICONS_EMPTY = "icons.empty";
    private static final String ICONS_LOCKED = "icons.locked";

    private final Player player;
    private final Homes main;
    private final FileConfiguration guiConfig;
    private final int realLimit;
    private final int layoutLimit;
    private final List<Integer> homeSlots;
    private final List<Integer> actionSlots;

    MainHomeGUI(Player player, Homes main) {
        this.player = player;
        this.main = main;
        this.guiConfig = main.plugin.getConfigManager().getGuiHomesConfig();
        this.realLimit = main.homeManager.getHomeLimit(player);

        // Tier layout size according to player's home limit:
        // Tier 5:  1 row centered (5 slots)   -> 36 slot inventory
        // Tier 7:  1 row full width (7 slots) -> 36 slot inventory
        // Tier 10: 2 rows centered (10 slots) -> 54 slot inventory
        // Tier 14: 2 rows full width (14 slots) -> 54 slot inventory
        if (realLimit <= 5) {
            layoutLimit = 5;
        } else if (realLimit <= 7) {
            layoutLimit = 7;
        } else if (realLimit <= 10) {
            layoutLimit = 10;
        } else {
            layoutLimit = 14;
        }

        this.homeSlots = getHomeSlots(layoutLimit);
        this.actionSlots = new ArrayList<>(homeSlots.size());

        // Action slots (delete/manage buttons) sit directly below each home slot (+9)
        for (int slot : homeSlots) {
            actionSlots.add(slot + 9);
        }
    }


    // ========================================================================
    //  Build the inventory
    // ========================================================================

    @Override
    public @NotNull Inventory getInventory() {
        String title = MessageUtil.color(guiConfig.getString(MENU_TITLE, "&8HOMES"));
        int size = layoutLimit <= 7 ? 36 : 54;
        Inventory inv = Bukkit.createInventory(this, size, title);

        List<HomeData> homes = main.homeManager.getHomes(player);
        int currentHomesCount = homes.size();

        // Index existing homes by numeric name for quick lookup
        Map<String, HomeData> homeMap = new HashMap<>();
        for (HomeData home : homes) {
            homeMap.put(home.getName(), home);
        }

        for (int i = 0; i < layoutLimit; i++) {
            int homeNum = i + 1;
            String homeName = String.valueOf(homeNum);
            int homeSlot = homeSlots.get(i);
            int actionSlot = actionSlots.get(i);

            boolean isSet = homeMap.containsKey(homeName);
            boolean limitReached = currentHomesCount >= realLimit;
            boolean isLocked = !isSet && (homeNum > realLimit || limitReached);

            if (isSet) {
                placeSlotPair(inv, homeSlot, actionSlot, ICONS_SET, homeNum);
            } else if (isLocked) {
                placeSlotPair(inv, homeSlot, actionSlot, ICONS_LOCKED, homeNum);
            } else {
                placeSlotPair(inv, homeSlot, actionSlot, ICONS_EMPTY, homeNum);
            }
        }

        return inv;
    }


    // ========================================================================
    //  Click handling
    // ========================================================================

    @Override
    public void onClick(Player clicker, int slot, ItemStack item, ClickType click) {
        if (item == null || !item.hasItemMeta()) {
            return;
        }

        int homeIndex = -1;
        boolean isActionSlot = false;

        if (homeSlots.contains(slot)) {
            homeIndex = homeSlots.indexOf(slot);
        } else if (actionSlots.contains(slot)) {
            homeIndex = actionSlots.indexOf(slot);
            isActionSlot = true;
        }

        if (homeIndex == -1) {
            return;
        }

        int homeNum = homeIndex + 1;
        String homeName = String.valueOf(homeNum);
        int currentCount = main.homeManager.getHomes(clicker).size();

        Optional<HomeData> homeOpt = main.homeManager.getHome(
                main.homeManager.getPlayerIdentifier(clicker),
                homeName
        );

        if (homeOpt.isPresent()) {
            if (isActionSlot) {
                new DeleteConfirmGUI(clicker, homeName, homeNum, main).open();
            } else {
                clicker.closeInventory();
                main.homeManager.initiateTeleport(clicker, homeOpt.get().getLocation(), "Home " + homeNum);
            }
        } else if (currentCount < realLimit && homeNum <= realLimit) {
            main.homeManager.createHome(clicker, homeName);
            new MainHomeGUI(clicker, main).open();
        } else {
            MessageUtil.sendMessage(clicker, "create.limit-reached", "homes.",
                    "%limit%", String.valueOf(realLimit));
            SoundUtil.playSound(clicker, "error");
        }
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

    /**
     * Determines slot positions for each layout tier:
     * - Tier 5: Row 2, columns 3-7 (slots 11-15)
     * - Tier 7: Row 2, columns 2-8 (slots 10-16)
     * - Tier 10: Row 2, columns 3-7 (slots 11-15) and Row 4, columns 3-7 (slots 29-33)
     * - Tier 14: Row 2, columns 2-8 (slots 10-16) and Row 4, columns 2-8 (slots 28-34)
     */
    private List<Integer> getHomeSlots(int tier) {
        return switch (tier) {
            case 5 -> List.of(11, 12, 13, 14, 15);
            case 7 -> List.of(10, 11, 12, 13, 14, 15, 16);
            case 10 -> List.of(11, 12, 13, 14, 15, 29, 30, 31, 32, 33);
            case 14 -> List.of(10, 11, 12, 13, 14, 15, 16, 28, 29, 30, 31, 32, 33, 34);
            default -> List.of();
        };
    }

    /** Places both the home icon and its corresponding action button. */
    private void placeSlotPair(Inventory inv, int homeSlot, int actionSlot, String iconPrefix, int homeNum) {
        inv.setItem(homeSlot, createHomeButton(iconPrefix + "-icon", homeNum));
        inv.setItem(actionSlot, createHomeButton(iconPrefix + "-action", homeNum));
    }

    /** Creates a button ItemStack with the home number placeholder replaced. */
    private ItemStack createHomeButton(String configPath, int homeNum) {
        return main.plugin.getGuiButtonTemplate()
                .createButton("homes", configPath, player, "%number%", String.valueOf(homeNum));
    }
}