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

import java.util.*;

class MainHomeGUI extends GUIHolder {
    private final Player player;
    private final FileConfiguration guiConfig;
    private final int realLimit;
    private final int layoutLimit;
    private final List<Integer> homeSlots;
    private final List<Integer> actionSlots;
    private final Homes main;
    public MainHomeGUI(Player player, Homes main) {
        this.player = player;
        this.main = main;
        this.guiConfig = main.plugin.getConfigManager().getGuiHomesConfig();
        this.realLimit = main.homeManager.getHomeLimit(player);

        if (this.realLimit <= 5) {
            this.layoutLimit = 5;
        } else if (this.realLimit <= 7) {
            this.layoutLimit = 7;
        } else if (this.realLimit <= 10) {
            this.layoutLimit = 10;
        } else {
            this.layoutLimit = 14;
        }

        this.homeSlots = this.getHomeSlots(this.layoutLimit);
        this.actionSlots = new ArrayList<>();

        for (int slot : this.homeSlots) {
            this.actionSlots.add(slot + 9);
        }
    }

    @Override
    public @NotNull Inventory getInventory() {
        String title = MessageUtil.color(
                this.guiConfig.getString("main.title", "&8HOMES")
        );

        int size = this.layoutLimit <= 7 ? 36 : 54;
        Inventory inv = Bukkit.createInventory(this, size, title);

        List<Homes.HomeData> homes = main.homeManager.getHomes(this.player);
        int currentHomesCount = homes.size();

        Map<String, Homes.HomeData> homeMap = new HashMap<>();

        for (Homes.HomeData home : homes) {
            homeMap.put(home.getName().toLowerCase(), home);
        }

        for (int i = 0; i < this.layoutLimit; i++) {
            int homeNum = i + 1;

            // Internal name is numeric
            String homeName = String.valueOf(homeNum);

            int hSlot = this.homeSlots.get(i);
            int aSlot = this.actionSlots.get(i);

            boolean isSet = homeMap.containsKey(homeName);
            boolean limitReached = currentHomesCount >= this.realLimit;
            boolean isLocked = !isSet &&
                    (homeNum > this.realLimit || limitReached);

            // Display remains Home 1, Home 2, etc.
            String displayNumber = String.valueOf(homeNum);

            if (isSet) {
                inv.setItem(hSlot,
                        main.plugin.getGuiButtonTemplate().createButton(
                                "homes", "icons.set-icon", this.player,
                                "%number%", displayNumber
                        )
                );

                inv.setItem(aSlot,
                        main.plugin.getGuiButtonTemplate().createButton(
                                "homes", "icons.set-action", this.player,
                                "%number%", displayNumber
                        )
                );

            } else if (isLocked) {
                inv.setItem(hSlot,
                        main.plugin.getGuiButtonTemplate().createButton(
                                "homes", "icons.locked-icon", this.player,
                                "%number%", displayNumber
                        )
                );

                inv.setItem(aSlot,
                        main.plugin.getGuiButtonTemplate().createButton(
                                "homes", "icons.locked-action", this.player,
                                "%number%", displayNumber
                        )
                );

            } else {
                inv.setItem(hSlot,
                        main.plugin.getGuiButtonTemplate().createButton(
                                "homes", "icons.empty-icon", this.player,
                                "%number%", displayNumber
                        )
                );

                inv.setItem(aSlot,
                        main.plugin.getGuiButtonTemplate().createButton(
                                "homes", "icons.empty-action", this.player,
                                "%number%", displayNumber
                        )
                );
            }
        }

        return inv;
    }

    private List<Integer> getHomeSlots(int tier) {
        List<Integer> slots = new ArrayList<>();

        switch (tier) {
            case 5:
                Collections.addAll(slots, 11, 12, 13, 14, 15);
                break;

            case 7:
                Collections.addAll(slots, 10, 11, 12, 13, 14, 15, 16);
                break;

            case 10:
                Collections.addAll(slots, 11, 12, 13, 14, 15, 29, 30, 31, 32, 33);
                break;

            case 14:
                Collections.addAll(slots, 10, 11, 12, 13, 14, 15, 16,
                        28, 29, 30, 31, 32, 33, 34);
                break;
        }

        return slots;
    }

    @Override
    public void onClick(Player clicker, int slot, ItemStack item, ClickType click) {
        if (item == null || !item.hasItemMeta()) {
            return;
        }

        int homeIndex = -1;
        boolean isActionSlot = false;

        if (this.homeSlots.contains(slot)) {
            homeIndex = this.homeSlots.indexOf(slot);
        } else if (this.actionSlots.contains(slot)) {
            homeIndex = this.actionSlots.indexOf(slot);
            isActionSlot = true;
        }

        if (homeIndex == -1) {
            return;
        }

        int homeNum = homeIndex + 1;

        // Internal name is numeric
        String homeName = String.valueOf(homeNum);

        int currentCount = main.homeManager.getHomes(clicker).size();

        Optional<Homes.HomeData> homeOpt = main.homeManager.getHome(
                main.homeManager.getPlayerIdentifier(clicker),
                homeName
        );

        if (homeOpt.isPresent()) {
            if (isActionSlot) {
                new DeleteConfirmGUI(clicker, homeName, homeNum, main).open();
            } else {
                clicker.closeInventory();

                main.homeManager.initiateTeleport(
                        clicker,
                        homeOpt.get().getLocation(),
                        "Home " + homeNum
                );
            }

        } else if (currentCount < this.realLimit && homeNum <= this.realLimit) {
            main.homeManager.createHome(clicker, homeName);
            new MainHomeGUI(clicker, main).open();

        } else {
            MessageUtil.sendMessage(
                    clicker,
                    "create.limit-reached",
                    "homes.",
                    "%limit%",
                    String.valueOf(this.realLimit)
            );

            SoundUtil.playSound(clicker, "error");
        }
    }

    public void open() {
        this.player.openInventory(this.getInventory());
    }
}