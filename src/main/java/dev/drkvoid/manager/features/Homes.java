package dev.drkvoid.manager.features;

import dev.drkvoid.manager.main;
import dev.drkvoid.manager.utils.LocationUtil;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;
import dev.drkvoid.manager.utils.assets.GUIHolder;
import dev.drkvoid.manager.utils.assets.ListGUI;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

public class Homes implements CommandExecutor, TabCompleter, Listener {
   private final main plugin;
   private final HomeManager homeManager;
   private final Set<UUID> adminsInSearch = new HashSet<>();
   private final Map<UUID, BukkitTask> activeTeleports = new HashMap<>();
   private final Map<UUID, Location> teleportStartLocations = new HashMap<>();

   public Homes(main plugin) {
      this.plugin = plugin;
      this.homeManager = new HomeManager(this);
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
   }

   public HomeManager getHomeManager() {
      return this.homeManager;
   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if (!(sender instanceof Player player)) {
         sender.sendMessage("This command can only be used by players.");
         return true;
      } else {
         String cmdName = command.getName().toLowerCase();
          switch (cmdName) {
              case "homes" -> {
                  if (!this.plugin.getConfig().getBoolean("homes.use-gui", true)) {
                      MessageUtil.sendMessage(player, "gui.disabled", "homes.");
                  }

                  else (new MainHomeGUI(player)).open();
                  return true;
              }
             case "home" -> {
                if (args.length > 0) {
                   this.homeManager.teleportToHome(player, args[0]);
                } else {
                   new MainHomeGUI(player).open();
                }
                return true;
             }
             case "delhome" -> {
                if (args.length == 0) {
                   MessageUtil.sendMessage(player, "delete.usage", "homes.");
                } else {
                   homeManager.deleteHome(player, args[0]);
                }
                return true;
             }
              case "adminhome" -> {
                  if (!player.hasPermission("drteleport.homes.admin")) {
                      MessageUtil.sendMessage(player, "no-permission", "homes.");
                  } else {
                      List<String> playerIdentifiers = new ArrayList<>(homeManager.getAllPlayerIdentifiers());
                      (new AllPlayersGUI(player, playerIdentifiers, 0)).open();
                  }
                  return true;
              }
              default -> { return false; }
          }
      }
   }

   public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
      if (!(sender instanceof Player player)) {
         return null;
      }

      String cmdName = command.getName().toLowerCase();

      if ((cmdName.equals("home") || cmdName.equals("delhome")) && args.length == 1) {
         return homeManager.getHomes(player)
                 .stream()
                 .map(HomeData::getName)
                 .filter(name -> name.toLowerCase().startsWith(args[0].toLowerCase()))
                 .collect(Collectors.toList());
      }
      return Collections.emptyList();
   }

   @EventHandler
   public void onPlayerChat(AsyncPlayerChatEvent event) {
      final Player player = event.getPlayer();
      final UUID uuid = player.getUniqueId();
      if (this.adminsInSearch.contains(uuid)) {
         event.setCancelled(true);
         final String targetName = event.getMessage();
         (new BukkitRunnable() {
            public void run() {
               Homes.this.adminsInSearch.remove(uuid);
               if (targetName.equalsIgnoreCase("cancel")) {
                  String msg = Homes.this.plugin.getConfigManager().getGuiHomesConfig().getString("admin-search.cancelled", "&cSearch cancelled.");
                  player.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + msg));
               } else {
                  Optional<String> foundIdentifier = Homes.this.homeManager.findPlayerIdentifierByName(targetName);
                  if (foundIdentifier.isPresent()) {
                     List<HomeData> homes = Homes.this.homeManager.getHomes((String)foundIdentifier.get());
                     (Homes.this.new AdminHomesListGUI(player, (String)foundIdentifier.get(), targetName, homes, 0)).open();
                  } else {
                     String msg = Homes.this.plugin.getConfigManager().getGuiHomesConfig().getString("admin-search.not-found", "&cPlayer %name% not found.");
                     String var10001 = MessageUtil.getPrefix();
                     player.sendMessage(MessageUtil.color(var10001 + msg.replace("%name%", targetName)));
                  }

               }
            }
         }).runTask(this.plugin);
      }

   }

   @EventHandler
   public void onPlayerMove(PlayerMoveEvent event) {
      Player player = event.getPlayer();
      if (this.activeTeleports.containsKey(player.getUniqueId())) {
         Location from = (Location)this.teleportStartLocations.get(player.getUniqueId());
         Location to = event.getTo();
         if (from.getBlockX() != to.getBlockX() || from.getBlockY() != to.getBlockY() || from.getBlockZ() != to.getBlockZ()) {
            ((BukkitTask)this.activeTeleports.get(player.getUniqueId())).cancel();
            this.activeTeleports.remove(player.getUniqueId());
            this.teleportStartLocations.remove(player.getUniqueId());
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
            MessageUtil.sendMessage(player, "teleport.cancelled-move", "homes.");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0F, 1.0F);
         }
      }

   }

   private class MainHomeGUI extends GUIHolder {
      private final Player player;
      private final FileConfiguration guiConfig;
      private final int realLimit;
      private final int layoutLimit;
      private final List<Integer> homeSlots;
      private final List<Integer> actionSlots;

      public MainHomeGUI(Player player) {
         this.player = player;
         this.guiConfig = Homes.this.plugin.getConfigManager().getGuiHomesConfig();
         this.realLimit = Homes.this.homeManager.getHomeLimit(player);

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

         List<HomeData> homes = Homes.this.homeManager.getHomes(this.player);
         int currentHomesCount = homes.size();

         Map<String, HomeData> homeMap = new HashMap<>();

         for (HomeData home : homes) {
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
                       Homes.this.plugin.getGuiButtonTemplate().createButton(
                               "homes", "icons.set-icon", this.player,
                               "%number%", displayNumber
                       )
               );

               inv.setItem(aSlot,
                       Homes.this.plugin.getGuiButtonTemplate().createButton(
                               "homes", "icons.set-action", this.player,
                               "%number%", displayNumber
                       )
               );

            } else if (isLocked) {
               inv.setItem(hSlot,
                       Homes.this.plugin.getGuiButtonTemplate().createButton(
                               "homes", "icons.locked-icon", this.player,
                               "%number%", displayNumber
                       )
               );

               inv.setItem(aSlot,
                       Homes.this.plugin.getGuiButtonTemplate().createButton(
                               "homes", "icons.locked-action", this.player,
                               "%number%", displayNumber
                       )
               );

            } else {
               inv.setItem(hSlot,
                       Homes.this.plugin.getGuiButtonTemplate().createButton(
                               "homes", "icons.empty-icon", this.player,
                               "%number%", displayNumber
                       )
               );

               inv.setItem(aSlot,
                       Homes.this.plugin.getGuiButtonTemplate().createButton(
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

         int currentCount = Homes.this.homeManager.getHomes(clicker).size();

         Optional<HomeData> homeOpt = Homes.this.homeManager.getHome(
                 Homes.this.homeManager.getPlayerIdentifier(clicker),
                 homeName
         );

         if (homeOpt.isPresent()) {
            if (isActionSlot) {
               new DeleteConfirmGUI(clicker, homeName, homeNum).open();
            } else {
               clicker.closeInventory();

               Homes.this.homeManager.initiateTeleport(
                       clicker,
                       homeOpt.get().getLocation(),
                       "Home " + homeNum
               );
            }

         } else if (currentCount < this.realLimit && homeNum <= this.realLimit) {
            Homes.this.homeManager.createHome(clicker, homeName);
            new MainHomeGUI(clicker).open();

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

   private class DeleteConfirmGUI extends GUIHolder {
      private final Player player;
      private final String homeName;
      private final int homeNum;
      private final FileConfiguration guiConfig;
      private boolean clickedOnce = false;

      public DeleteConfirmGUI(Player player, String homeName, int homeNum) {
         this.player = player;
         this.homeName = homeName;
         this.homeNum = homeNum;
         this.guiConfig = Homes.this.plugin.getConfigManager().getGuiHomesConfig();
      }

      public @NotNull Inventory getInventory() {
         String title = MessageUtil.color(this.guiConfig.getString("confirm-delete.title", "&8Confirm Delete"));
         Inventory inv = Bukkit.createInventory(this, 27, title);
         inv.setItem(this.guiConfig.getInt("confirm-delete.cancel.slot", 11), Homes.this.plugin.getGuiButtonTemplate().createButton("homes", "confirm-delete.cancel", this.player));
         inv.setItem(this.guiConfig.getInt("confirm-delete.icon.slot", 13), Homes.this.plugin.getGuiButtonTemplate().createButton("homes", "confirm-delete.icon", this.player, "%number%", String.valueOf(this.homeNum)));
         int confirmSlot = this.guiConfig.getInt("confirm-delete.confirm.slot", 15);
         if (this.clickedOnce) {
            inv.setItem(confirmSlot, Homes.this.plugin.getGuiButtonTemplate().createButton("homes", "confirm-delete.confirm-again", this.player));
         } else {
            inv.setItem(confirmSlot, Homes.this.plugin.getGuiButtonTemplate().createButton("homes", "confirm-delete.confirm", this.player));
         }

         return inv;
      }

      public void onClick(Player player, int slot, ItemStack item, ClickType click) {
         if (item != null && item.hasItemMeta()) {
            String displayName = ChatColor.stripColor(Objects.requireNonNull(item.getItemMeta()).getDisplayName());
            String confirmName = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("confirm-delete.confirm.name")));
            String confirmAgainName = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("confirm-delete.confirm-again.name")));
            String cancelName = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("confirm-delete.cancel.name")));
            if (displayName.equals(confirmName)) {
               this.clickedOnce = true;
               SoundUtil.playSound(player, "gui_click");
               player.openInventory(this.getInventory());
            } else if (displayName.equals(confirmAgainName)) {
               Homes.this.homeManager.deleteHome(player, this.homeName);
               (Homes.this.new MainHomeGUI(player)).open();
            } else if (displayName.equals(cancelName)) {
               (Homes.this.new MainHomeGUI(player)).open();
            }

         }
      }

      public void open() {
         this.player.openInventory(this.getInventory());
      }
   }

   private class AllPlayersGUI extends ListGUI {
      public AllPlayersGUI(Player player, List<String> identifiers, int page) {
         super(Homes.this.plugin, player, getFormattedTitle(Homes.this.plugin, page, identifiers.size()), identifiers, page, (p) -> p.closeInventory());
      }

      private static String getFormattedTitle(main plugin, int page, int totalItems) {
         String titleRaw = plugin.getConfigManager().getGuiHomesConfig().getString("admin-players-list.title", "&8Player Homes &8(%page%/%maxpage%)");
         String title = titleRaw.replace("%page%", String.valueOf(page + 1)).replace("%maxpage%", String.valueOf(Math.max(1, (int)Math.ceil((double)totalItems / (double)28.0F))));
         return MessageUtil.color(title);
      }

      protected ItemStack getItemStack(Object item) {
         String identifier = (String)item;

         OfflinePlayer target;
         try {
            target = Bukkit.getOfflinePlayer(UUID.fromString(identifier));
         } catch (IllegalArgumentException var6) {
            target = Bukkit.getOfflinePlayer(identifier);
         }

         String playerName = target.getName() != null ? target.getName() : identifier;
         ItemStack head = this.plugin.getGuiButtonTemplate().createButton("homes", "admin-players-list.player-item", this.player, target, "%player%", playerName);
         return head;
      }

      public @NotNull Inventory getInventory() {
         Inventory inv = super.getInventory();
         FileConfiguration config = this.plugin.getConfigManager().getGuiHomesConfig();
         if (config.isConfigurationSection("admin-search-button")) {
            int slot = config.getInt("admin-search-button.slot", 51);
            ItemStack searchItem = this.plugin.getGuiButtonTemplate().createButton("homes", "admin-search-button", this.player);
            inv.setItem(slot, searchItem);
         }

         return inv;
      }

      public void onClick(Player player, int slot, ItemStack item, ClickType click) {
         if (item != null && item.hasItemMeta()) {
            FileConfiguration config = this.plugin.getConfigManager().getGuiHomesConfig();
            String searchName = ChatColor.stripColor(MessageUtil.color(config.getString("admin-search-button.name", "Search Player")));
            if (ChatColor.stripColor(item.getItemMeta().getDisplayName()).equals(searchName)) {
               player.closeInventory();
               String msg = config.getString("admin-search.prompt", "&eType player name in chat.");
               player.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + msg));
               Homes.this.adminsInSearch.add(player.getUniqueId());
               return;
            }
         }

         super.onClick(player, slot, item, click);
      }

      protected void onitemClick(Player player, Object item, ClickType clickType) {
         String identifier = (String)item;

         OfflinePlayer target;
         try {
            target = Bukkit.getOfflinePlayer(UUID.fromString(identifier));
         } catch (IllegalArgumentException var8) {
            target = Bukkit.getOfflinePlayer(identifier);
         }

         String targetName = target.getName() != null ? target.getName() : identifier;
         List<HomeData> homes = Homes.this.homeManager.getHomes(identifier);
         (Homes.this.new AdminHomesListGUI(player, identifier, targetName, homes, 0)).open();
      }

      public void open() {
         this.player.openInventory(this.getInventory());
      }
   }

   private class AdminHomesListGUI extends ListGUI {
      private final String targetIdentifier;
      private final FileConfiguration guiConfig;

      public AdminHomesListGUI(Player player, String targetIdentifier, String targetName, List<HomeData> homes, int page) {
         super(Homes.this.plugin, player, getFormattedTitle(Homes.this.plugin, targetName, page, homes.size()), homes, page, (p) -> {
            List<String> playerIdentifiers = new ArrayList(Homes.this.homeManager.getAllPlayerIdentifiers());
            Objects.requireNonNull(Homes.this);
            (Homes.this.new AllPlayersGUI(p, playerIdentifiers, 0)).open();
         });
         this.targetIdentifier = targetIdentifier;
         this.guiConfig = this.plugin.getConfigManager().getGuiHomesConfig();
      }

      private static String getFormattedTitle(main plugin, String playerName, int page, int totalItems) {
         String titleRaw = plugin.getConfigManager().getGuiHomesConfig().getString("admin-homes-list.title", "&8Homes of %player% &8(%page%/%maxpage%)");
         String title = titleRaw.replace("%player%", playerName).replace("%page%", String.valueOf(page + 1)).replace("%maxpage%", String.valueOf(Math.max(1, (int)Math.ceil((double)totalItems / (double)28.0F))));
         return MessageUtil.color(title);
      }

      protected ItemStack getItemStack(Object item) {
         HomeData home = (HomeData)item;
         return this.plugin.getGuiButtonTemplate().createButton("homes", "admin-homes-list.home-item", this.player, "%name%", home.getName(), "%world%", home.getLocation().getWorld().getName(), "%x%", String.format("%.1f", home.getLocation().getX()), "%y%", String.format("%.1f", home.getLocation().getY()), "%z%", String.format("%.1f", home.getLocation().getZ()), "%date%", home.getFormattedCreationDate());
      }

      protected void onitemClick(Player player, Object item, ClickType clickType) {
         HomeData home = (HomeData)item;
         String leftClickAction = this.guiConfig.getString("admin-homes-list.home-item.left-click-action", "teleport");
         String shiftRightClickAction = this.guiConfig.getString("admin-homes-list.home-item.shift-right-click-action", "delete");
         if (clickType.isLeftClick() && leftClickAction.equalsIgnoreCase("teleport")) {
            player.closeInventory();
            Homes.this.homeManager.initiateTeleport(player, home.getLocation(), home.getName());
         } else if (clickType.isShiftClick() && clickType.isRightClick() && shiftRightClickAction.equalsIgnoreCase("delete")) {
            Homes.this.homeManager.deleteHome(this.targetIdentifier, home.getName());

            OfflinePlayer target;
            try {
               target = Bukkit.getOfflinePlayer(UUID.fromString(this.targetIdentifier));
            } catch (IllegalArgumentException var9) {
               target = Bukkit.getOfflinePlayer(this.targetIdentifier);
            }

            MessageUtil.sendMessage(player, "delete.success-other", "homes.", "%name%", home.getName(), "%player%", target.getName());
            List<HomeData> updatedHomes = Homes.this.homeManager.getHomes(this.targetIdentifier);
            (Homes.this.new AdminHomesListGUI(player, this.targetIdentifier, target.getName(), updatedHomes, this.page)).open();
         }

      }

      public void open() {
         this.player.openInventory(this.getInventory());
      }
   }

   public class HomeManager {
      private final Homes homesFeature;
      private final Map<String, List<HomeData>> playerHomes = new HashMap();

      public HomeManager(Homes homesFeature) {
         this.homesFeature = homesFeature;
      }

      public String getPlayerIdentifier(Player player) {
         return player.getUniqueId().toString();
      }

      public Set<String> getAllPlayerIdentifiers() {
         return this.playerHomes.keySet();
      }

      public Optional<String> findPlayerIdentifierByName(String name) {
         String lowerName = name.toLowerCase();
         ConfigurationSection signatures = Homes.this.plugin.getConfigManager().getSignaturesConfig();

         for(String uuidStr : signatures.getKeys(false)) {
            if (signatures.getString(uuidStr, "").equalsIgnoreCase(lowerName)) {
               return Optional.of(uuidStr);
            }
         }

         if (this.playerHomes.containsKey(lowerName)) {
            return Optional.of(lowerName);
         } else {
            return Optional.empty();
         }
      }

      public void addHomeExternal(String identifier, String homeName, Location loc) {
         ((List)this.playerHomes.computeIfAbsent(identifier, (k) -> new ArrayList())).add(new HomeData(homeName, identifier, loc, System.currentTimeMillis()));
      }

      public void createHome(Player player, String name) {
         String identifier = this.getPlayerIdentifier(player);
         HomeData newHome = new HomeData(name, identifier, player.getLocation(), System.currentTimeMillis());
         ((List)this.playerHomes.computeIfAbsent(identifier, (k) -> new ArrayList())).add(newHome);
         MessageUtil.sendMessage(player, "create.success", "homes.", "%name%", name);
         SoundUtil.playSound(player, "success");
         this.saveHomes();
      }

      public void deleteHome(Player player, String name) {
         String identifier = this.getPlayerIdentifier(player);

         Bukkit.getLogger().info("Identifier: " + identifier);
         Bukkit.getLogger().info("Requested home: " + name);

         this.getHomes(identifier).forEach(home ->
                 Bukkit.getLogger().info("Stored home: " + home.getName())
         );

         this.getHome(identifier, name).ifPresentOrElse(home -> {
            playerHomes.get(identifier).remove(home);
            MessageUtil.sendMessage(player, "delete.success", "homes.", "%name%", name);
            SoundUtil.playSound(player, "success");
            this.saveHomes();
         }, () -> MessageUtil.sendMessage(player, "teleport.not-found", "homes.", "%name%", name));
      }

      public void deleteHome(String identifier, String homeName) {
         this.getHome(identifier, homeName).ifPresent((home) -> {
            ((List)this.playerHomes.get(identifier)).remove(home);
            this.saveHomes();
         });
      }

      public void teleportToHome(Player player, String homeName) {
         String identifier = this.getPlayerIdentifier(player);
         Optional<HomeData> homeOpt = this.getHome(identifier, homeName);
         if (homeOpt.isPresent()) {
            this.initiateTeleport(player, ((HomeData)homeOpt.get()).getLocation(), homeName);
         } else {
            MessageUtil.sendMessage(player, "teleport.not-found", "homes.", "%name%", homeName);
         }

      }

      public List<HomeData> getHomes(Player player) {
         return this.getHomes(this.getPlayerIdentifier(player));
      }

      public List<HomeData> getHomes(String identifier) {
         return (List)this.playerHomes.getOrDefault(identifier, Collections.emptyList());
      }

      public Optional<HomeData> getHome(String identifier, String name) {
         return this.getHomes(identifier).stream().filter((home) -> home.getName().equalsIgnoreCase(name)).findFirst();
      }

      public int getHomeLimit(Player player) {
         if (player.hasPermission("drteleport.homes.create.*")) {
            return 14;
         } else {
            for(int i = 14; i >= 1; --i) {
               if (player.hasPermission("drteleport.homes.create." + i)) {
                  return i;
               }
            }

            return Homes.this.plugin.getConfig().getInt("homes.default-limit", 2);
         }
      }

      public void initiateTeleport(Player player, Location location, String homeName) {
         if (!Homes.this.activeTeleports.containsKey(player.getUniqueId())) {
            int delay = Homes.this.plugin.getConfig().getInt("homes.teleport-delay", 5);
            if (delay > 0 && !player.hasPermission("drteleport.homes.bypasscooldown")) {
               Homes.this.teleportStartLocations.put(player.getUniqueId(), player.getLocation());
               BukkitTask task = (new BukkitRunnable() {
                  private int timeLeft = delay;

                  public void run() {
                     if (this.timeLeft <= 0) {
                        player.teleport(location);
                        MessageUtil.sendMessage(player, "teleport.success", "homes.", "%name%", homeName);
                        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
                        player.playSound(location, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
                        Homes.this.activeTeleports.remove(player.getUniqueId());
                        Homes.this.teleportStartLocations.remove(player.getUniqueId());
                        this.cancel();
                     } else {
                        String timerMessage = MessageUtil.getMessage("teleport.timer", "homes.", "%time%", String.valueOf(this.timeLeft));
                        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(timerMessage));
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1.0F, 1.0F);
                        --this.timeLeft;
                     }
                  }
               }).runTaskTimer(Homes.this.plugin, 0L, 20L);
               Homes.this.activeTeleports.put(player.getUniqueId(), task);
            } else {
               player.teleport(location);
               MessageUtil.sendMessage(player, "teleport.success", "homes.", "%name%", homeName);
               player.playSound(location, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
            }
         }
      }

      public void loadHomes() {
         this.playerHomes.clear();
         ConfigurationSection homesDataSection = this.homesFeature.plugin.getConfigManager().getHomesConfig().getConfigurationSection("homes");
         if (homesDataSection != null) {
            for(String identifier : homesDataSection.getKeys(false)) {
               ConfigurationSection playerHomesSection = homesDataSection.getConfigurationSection(identifier);
               if (playerHomesSection != null) {
                  for(String homeName : playerHomesSection.getKeys(false)) {
                     String locationString = playerHomesSection.getString(homeName + ".location");
                     long timestamp = playerHomesSection.getLong(homeName + ".creationTimestamp");
                     Location loc = LocationUtil.deserialize(locationString);
                     if (loc != null) {
                        ((List)this.playerHomes.computeIfAbsent(identifier, (k) -> new ArrayList())).add(new HomeData(homeName, identifier, loc, timestamp));
                     }
                  }
               }
            }

         }
      }

      public void saveHomes() {
         FileConfiguration homesConfig = this.homesFeature.plugin.getConfigManager().getHomesConfig();
         homesConfig.set("homes", (Object)null);

         for(Map.Entry<String, List<HomeData>> entry : this.playerHomes.entrySet()) {
            String identifier = (String)entry.getKey();

            for(HomeData home : entry.getValue()) {
               String path = "homes." + identifier + "." + home.getName() + ".";
               homesConfig.set(path + "location", LocationUtil.serialize(home.getLocation()));
               homesConfig.set(path + "creationTimestamp", home.getCreationTimestamp());
            }
         }

         this.homesFeature.plugin.getConfigManager().saveHomesConfig();
      }
   }

   public static class HomeData {
      private final String name;
      private final String ownerIdentifier;
      private final Location location;
      private final long creationTimestamp;

      public HomeData(String n, String o, Location l, long t) {
         this.name = n;
         this.ownerIdentifier = o;
         this.location = l;
         this.creationTimestamp = t;
      }

      public String getName() {
         return this.name;
      }

      public Location getLocation() {
         return this.location;
      }

      public long getCreationTimestamp() {
         return this.creationTimestamp;
      }

      public String getFormattedCreationDate() {
         return (new SimpleDateFormat("yyyy-MM-dd HH:mm")).format(new Date(this.creationTimestamp));
      }
   }
}
