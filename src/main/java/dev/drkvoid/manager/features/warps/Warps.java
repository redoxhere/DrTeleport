package dev.drkvoid.manager.features;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.ConsoleUtil;
import dev.drkvoid.manager.utils.LocationUtil;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;
import dev.drkvoid.manager.utils.assets.GUIHolder;
import dev.drkvoid.manager.utils.assets.ListGUI;
import dev.drkvoid.manager.utils.assets.SafeTP;
import dev.drkvoid.manager.managers.DynamicCommandRegistrar;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.stream.Collectors;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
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
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

public class Warps implements CommandExecutor, TabCompleter, Listener {
   private final ReTeleport plugin;
   private final WarpManager warpManager;
   private final Set<UUID> playersInSetup = new HashSet<>();
   private final Map<UUID, WarpData> playersEnteringPassword = new HashMap<>();
   private final Map<UUID, BukkitTask> activeTeleports = new HashMap<>();
   private final Map<UUID, Location> teleportStartLocations = new HashMap<>();
   private final DynamicCommandRegistrar commandRegistrar;

   public Warps(ReTeleport plugin) {
      this.plugin = plugin;
      this.commandRegistrar = new DynamicCommandRegistrar(plugin);
      this.warpManager = new WarpManager(this);
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
   }

   public DynamicCommandRegistrar getCommandRegistrar() {
      return this.commandRegistrar;
   }

   public WarpManager getWarpManager() {
      return this.warpManager;
   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if (!(sender instanceof Player)) {
         sender.sendMessage("This command can only be used by players.");
         return true;
      } else {
         Player player = (Player)sender;
         switch (command.getName().toLowerCase()) {
            case "warps":
            case "warp":
               if (args.length > 0) {
                  this.warpManager.teleportToWarp(player, args[0], (String)null);
               } else {
                  if (!this.plugin.getConfig().getBoolean("warps.use-gui", true)) {
                     MessageUtil.sendMessage(player, "gui.disabled", "warps.");
                     return true;
                  }

                  (new MainWarpGUI(player)).open();
               }

               return true;
            case "setwarp":
               if (args.length == 0) {
                  MessageUtil.sendMessage(player, "create.usage", "warps.");
                  return true;
               }

               String warpName = args[0];
               String input = String.join(" ", args).substring(warpName.length()).trim();
               String password = null;
               String description = null;
               String aliasCommand = null;
               
               String[] partsArg = input.split(" ");
               StringBuilder descBuilderArg = null;
               for (String part : partsArg) {
                   if (part.toLowerCase().startsWith("pass:")) {
                       if (descBuilderArg != null) {
                           description = descBuilderArg.toString();
                           descBuilderArg = null;
                       }
                       password = part.substring(5);
                   } else if (part.toLowerCase().startsWith("alias:")) {
                       if (descBuilderArg != null) {
                           description = descBuilderArg.toString();
                           descBuilderArg = null;
                       }
                       aliasCommand = part.substring(6);
                   } else if (part.toLowerCase().startsWith("desc:")) {
                       if (descBuilderArg != null) {
                           description = descBuilderArg.toString();
                       }
                       descBuilderArg = new StringBuilder(part.substring(5));
                   } else if (descBuilderArg != null) {
                       descBuilderArg.append(" ").append(part);
                   }
               }
               if (descBuilderArg != null) {
                   description = descBuilderArg.toString();
               }

               this.warpManager.createWarp(player, warpName, password, description, aliasCommand);
               return true;
            case "delwarp":
               if (args.length == 0) {
                  MessageUtil.sendMessage(player, "delete.usage", "warps.");
                  return true;
               }

               this.warpManager.deleteWarp(player, args[0]);
               return true;
            default:
               return false;
         }
      }
   }

   public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
      String cmdName = command.getName().toLowerCase(Locale.ROOT);

       switch (cmdName) {
           case "delwarp" -> {
               if (args.length != 1 || !(sender instanceof Player player)) {
                   return Collections.emptyList();
               }

               if (!player.hasPermission("drteleport.warps.delete")) {
                   return Collections.emptyList();
               }

               String input = args[0].toLowerCase(Locale.ROOT);
               String playerIdentifier = warpManager.getPlayerIdentifier(player);

               return warpManager.getAllWarps().stream()
                       .filter(warp -> player.hasPermission("drteleport.warps.*")
                               || warp.getOwnerIdentifier().equals(playerIdentifier))
                       .map(WarpData::getName)
                       .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(input))
                       .sorted(String.CASE_INSENSITIVE_ORDER)
                       .collect(Collectors.toList());
           }
           case "warp", "warps" -> {
               if (args.length != 1) {
                   return Collections.emptyList();
               }

               String input = args[0].toLowerCase(Locale.ROOT);

               return warpManager.getAllWarps().stream()
                       .map(WarpData::getName)
                       .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(input))
                       .sorted(String.CASE_INSENSITIVE_ORDER)
                       .collect(Collectors.toList());
           }
           case "setwarp" -> {
               if (args.length == 1) {
                   return Collections.emptyList();
               }

               String lastArg = args[args.length - 1].toLowerCase(Locale.ROOT);
               String fullArgs = String.join(" ", args).toLowerCase(Locale.ROOT);

               List<String> completions = new ArrayList<>();

               if (!fullArgs.contains("pass:")) {
                   completions.add("pass:");
               }

               if (!fullArgs.contains("desc:")) {
                   completions.add("desc:");
               }

               if (sender.hasPermission("drteleport.admin") && !fullArgs.contains("alias:")) {
                   completions.add("alias:");
               }

               return completions.stream()
                       .filter(completion -> completion.startsWith(lastArg))
                       .collect(Collectors.toList());
           }
       }

       return Collections.emptyList();
   }

   @EventHandler
   public void onPlayerChat(AsyncPlayerChatEvent event) {
      final Player player = event.getPlayer();
      final UUID uuid = player.getUniqueId();
      final String message = event.getMessage();
      if (this.playersInSetup.contains(uuid)) {
         event.setCancelled(true);
         (new BukkitRunnable() {
            public void run() {
               Warps.this.playersInSetup.remove(uuid);
               if (message.equalsIgnoreCase("cancel")) {
                  MessageUtil.sendMessage(player, "create.cancelled", "warps.");
               } else {
                  String input = message.trim();
                  String warpName;
                  int firstSpace = input.indexOf(' ');
                  if (firstSpace == -1) {
                      warpName = input;
                      input = "";
                  } else {
                      warpName = input.substring(0, firstSpace);
                      input = input.substring(firstSpace + 1).trim();
                  }

                  String password = null;
                  String description = null;
                  String aliasCommand = null;
                  
                  String[] partsChat = input.split(" ");
                  StringBuilder descBuilderChat = null;
                  for (String part : partsChat) {
                      if (part.toLowerCase().startsWith("pass:")) {
                          if (descBuilderChat != null) {
                              description = descBuilderChat.toString();
                              descBuilderChat = null;
                          }
                          password = part.substring(5);
                      } else if (part.toLowerCase().startsWith("alias:")) {
                          if (descBuilderChat != null) {
                              description = descBuilderChat.toString();
                              descBuilderChat = null;
                          }
                          aliasCommand = part.substring(6);
                      } else if (part.toLowerCase().startsWith("desc:")) {
                          if (descBuilderChat != null) {
                              description = descBuilderChat.toString();
                          }
                          descBuilderChat = new StringBuilder(part.substring(5));
                      } else if (descBuilderChat != null) {
                          descBuilderChat.append(" ").append(part);
                      }
                  }
                  if (descBuilderChat != null) {
                      description = descBuilderChat.toString();
                  }
                  
                  Warps.this.warpManager.createWarp(player, warpName, password, description, aliasCommand);
               }

               if (Warps.this.plugin.getConfig().getBoolean("warps.use-gui", true)) {
                  (Warps.this.new MainWarpGUI(player)).open();
               }

            }
         }).runTask(this.plugin);
      }

      if (this.playersEnteringPassword.containsKey(uuid)) {
         event.setCancelled(true);
         final WarpData warp = (WarpData)this.playersEnteringPassword.get(uuid);
         (new BukkitRunnable() {
            public void run() {
               Warps.this.playersEnteringPassword.remove(uuid);
               if (message.equalsIgnoreCase("cancel")) {
                  MessageUtil.sendMessage(player, "password.cancelled", "warps.");
                  if (Warps.this.plugin.getConfig().getBoolean("warps.use-gui", true)) {
                     (Warps.this.new AllWarpsGUI(player, Warps.this.warpManager.getAllWarps(), 0)).open();
                  }

               } else {
                  Warps.this.warpManager.teleportToWarp(player, warp.getName(), message);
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
            MessageUtil.sendMessage(player, "teleport.cancelled-move", "warps.");
            SoundUtil.playSound(player, "error");
         }
      }

   }

   private static String getFormattedTitle(ReTeleport plugin, String configKey, int page, int totalItems) {
      String titleRaw = plugin.getConfigManager().getGuiWarpsConfig().getString(configKey, "&8Warps &8(%page%/%maxpage%)");
      String title = titleRaw.replace("%page%", String.valueOf(page + 1)).replace("%maxpage%", String.valueOf(Math.max(1, (int)Math.ceil((double)totalItems / (double)28.0F))));
      return MessageUtil.color(title);
   }

   private class MainWarpGUI extends GUIHolder {
      private final Player player;
      private final FileConfiguration guiConfig;

      public MainWarpGUI(Player player) {
         this.player = player;
         this.guiConfig = Warps.this.plugin.getConfigManager().getGuiWarpsConfig();
      }

      public @NotNull Inventory getInventory() {
         int size = this.guiConfig.getInt("main.size", 27);
         String title = MessageUtil.color(this.guiConfig.getString("main.title", "&#ff6600&lWarps Menu"));
         if (size % 9 != 0 || size < 9 || size > 54) {
            size = 27;
         }

         Inventory inv = Bukkit.createInventory(this, size, title);
         ItemStack createItem = Warps.this.plugin.getGuiButtonTemplate().createButton("warps", "main.items.create-button", this.player);
         if (createItem != null) {
            inv.setItem(this.guiConfig.getInt("main.items.create-button.slot", 11), createItem);
         }

         ItemStack listItem = Warps.this.plugin.getGuiButtonTemplate().createButton("warps", "main.items.all-warps-button", this.player);
         if (listItem != null) {
            inv.setItem(this.guiConfig.getInt("main.items.all-warps-button.slot", 13), listItem);
         }

         ItemStack myListItem = Warps.this.plugin.getGuiButtonTemplate().createButton("warps", "main.items.my-warps-button", this.player);
         if (myListItem != null) {
            inv.setItem(this.guiConfig.getInt("main.items.my-warps-button.slot", 15), myListItem);
         }

         return inv;
      }

      public void onClick(Player clicker, int slot, ItemStack item, ClickType click) {
         if (item != null && item.hasItemMeta()) {
            String displayName = ChatColor.stripColor(item.getItemMeta().getDisplayName());
            this.handleConfigurableClick(displayName);
         }
      }

      private void handleConfigurableClick(String displayName) {
         String createTitle = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("main.items.create-button.name", "Create Warp")));
         String listTitle = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("main.items.all-warps-button.name", "All Warps")));
         String myListTitle = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("main.items.my-warps-button.name", "My Warps")));
         if (displayName.equals(createTitle)) {
            SoundUtil.playSound(this.player, "gui_click");
            this.handleCreateClick();
         } else if (displayName.equals(listTitle)) {
            SoundUtil.playSound(this.player, "gui_click");
            (Warps.this.new AllWarpsGUI(this.player, Warps.this.warpManager.getAllWarps(), 0)).open();
         } else if (displayName.equals(myListTitle)) {
            SoundUtil.playSound(this.player, "gui_click");
            (Warps.this.new MyWarpsGUI(this.player, Warps.this.warpManager.getWarpsByOwner(this.player), 0)).open();
         }

      }

      private void handleCreateClick() {
         if (this.player.hasPermission("drteleport.warps.create")) {
            this.player.closeInventory();
            MessageUtil.sendMessage(this.player, "create.enter-name", "warps.");
            Warps.this.playersInSetup.add(this.player.getUniqueId());
         } else {
            MessageUtil.sendMessage(this.player, "no-permission", "warps.");
            this.player.closeInventory();
            SoundUtil.playSound(this.player, "error");
         }

      }

      public void open() {
         this.player.openInventory(this.getInventory());
      }
   }

   private abstract class BaseWarpListGUI extends ListGUI {
      protected final FileConfiguration guiConfig;

      public BaseWarpListGUI(Player player, String title, List<WarpData> warps, int page) {
         super(Warps.this.plugin, player, title, warps, page, (p) -> {
            Objects.requireNonNull(Warps.this);
            (Warps.this.new MainWarpGUI(p)).open();
         });
         this.guiConfig = this.plugin.getConfigManager().getGuiWarpsConfig();
      }

      protected abstract String getWarpItemConfigPath();

      protected ItemStack getItemStack(Object item) {
         WarpData warp = (WarpData)item;
         boolean isAdmin = this.player.hasPermission("drteleport.warps.*");
         boolean isOwner = warp.getOwnerIdentifier().equals(Warps.this.warpManager.getPlayerIdentifier(this.player));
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

   private class AllWarpsGUI extends BaseWarpListGUI {
      public AllWarpsGUI(Player player, List<WarpData> warps, int page) {
         super(player, Warps.getFormattedTitle(Warps.this.plugin, "all-warps-list.title", page, warps.size()), warps, page);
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
            Warps.this.warpManager.deleteWarp(player, warp.getName());
            (Warps.this.new AllWarpsGUI(player, Warps.this.warpManager.getAllWarps(), this.page)).open();
         } else if (clickType.isLeftClick() && leftClickAction.equalsIgnoreCase("teleport")) {
            player.closeInventory();
            if (warp.hasPassword()) {
               Warps.this.playersEnteringPassword.put(player.getUniqueId(), warp);
               MessageUtil.sendMessage(player, "password.prompt", "warps.", "%name%", warp.getName());
               SoundUtil.playSound(player, "gui_click");
            } else {
               Warps.this.warpManager.initiateTeleport(player, warp.getLocation(), warp.getName());
            }
         }

      }

      public void open() {
         this.player.openInventory(this.getInventory());
      }
   }

   private class MyWarpsGUI extends BaseWarpListGUI {
      public MyWarpsGUI(Player player, List<WarpData> warps, int page) {
         super(player, Warps.getFormattedTitle(Warps.this.plugin, "my-warps-list.title", page, warps.size()), warps, page);
      }

      protected String getWarpItemConfigPath() {
         return "my-warps-list.warp-item";
      }

      protected void onitemClick(Player player, Object item, ClickType clickType) {
         WarpData warp = (WarpData)item;
         String leftClickAction = this.guiConfig.getString(this.getWarpItemConfigPath() + ".left-click-action", "teleport");
         String shiftRightClickAction = this.guiConfig.getString(this.getWarpItemConfigPath() + ".shift-right-click-action", "delete");
         if (clickType.isShiftClick() && clickType.isRightClick() && shiftRightClickAction.equalsIgnoreCase("delete")) {
            Warps.this.warpManager.deleteWarp(player, warp.getName());
            (Warps.this.new MyWarpsGUI(player, Warps.this.warpManager.getWarpsByOwner(player), this.page)).open();
         } else if (clickType.isLeftClick() && leftClickAction.equalsIgnoreCase("teleport")) {
            player.closeInventory();
            Warps.this.warpManager.initiateTeleport(player, warp.getLocation(), warp.getName());
         }

      }

      public void open() {
         this.player.openInventory(this.getInventory());
      }
   }

   public class WarpManager {
      private final Warps warpsFeature;
      private List<WarpData> warps = new ArrayList();

      public WarpManager(Warps warpsFeature) {
         this.warpsFeature = warpsFeature;
      }

      public String getPlayerIdentifier(Player player) {
         return player.getUniqueId().toString();
      }

      public void addWarpExternal(String name, String ownerId, String ownerName, Location loc) {
         this.warps.add(new WarpData(name, ownerId, ownerName, loc, (String)null, System.currentTimeMillis(), true, (String)null, (String)null));
      }

      public void createWarp(Player player, String name, String password, String description, String aliasCommand) {
         if (this.getWarp(name).isPresent()) {
            MessageUtil.sendMessage(player, "create.name-exists", "warps.", "%name%", name);
            SoundUtil.playSound(player, "error");
         } else if (!name.matches("^[a-zA-Z0-9_]+$")) {
            MessageUtil.sendMessage(player, "create.invalid-name", "warps.");
            SoundUtil.playSound(player, "error");
         } else {
            int limit = this.getWarpLimit(player);
            if (this.getWarpsByOwner(player).size() >= limit) {
               MessageUtil.sendMessage(player, "create.limit-reached", "warps.", "%limit%", String.valueOf(limit));
            } else {
               boolean isAdminWarp = player.hasPermission("drteleport.admin");
               WarpData newWarp = new WarpData(name, this.getPlayerIdentifier(player), player.getName(), player.getLocation(), password, System.currentTimeMillis(), isAdminWarp, description, aliasCommand);
               this.warps.add(newWarp);
               
               if (isAdminWarp && aliasCommand != null && !aliasCommand.isEmpty()) {
                   this.warpsFeature.getCommandRegistrar().registerAliasCommand(aliasCommand, name);
                   if (this.warpsFeature.plugin.getConfig().getBoolean("warps.auto-whitelist", true)) {
                       String format = this.warpsFeature.plugin.getConfig().getString("warps.whitelist-command-format", "cw add default %command%");
                       String cmdToRun = format.replace("%command%", aliasCommand);
                       Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmdToRun);
                   }
               }
               
               MessageUtil.sendMessage(player, "create.success", "warps.", "%name%", name);
               SoundUtil.playSound(player, "success");
               this.saveWarps();
            }
         }
      }

      public void deleteWarp(Player player, String name) {
         Optional<WarpData> warpOpt = this.getWarp(name);
         if (warpOpt.isEmpty()) {
            MessageUtil.sendMessage(player, "teleport.not-found", "warps.", "%name%", name);
            SoundUtil.playSound(player, "error");
         } else {
            WarpData warp = (WarpData)warpOpt.get();
            boolean isAdmin = player.hasPermission("drteleport.warps.*");
            boolean isOwner = warp.getOwnerIdentifier().equals(this.getPlayerIdentifier(player));
            if (!isAdmin && !isOwner) {
               MessageUtil.sendMessage(player, "delete.not-owner", "warps.");
               SoundUtil.playSound(player, "error");
            } else {
               if (warp.isAdminWarp() && warp.getAliasCommand() != null && !warp.getAliasCommand().isEmpty()) {
                   this.warpsFeature.getCommandRegistrar().unregisterAliasCommand(warp.getAliasCommand());
               }
               this.warps.remove(warp);
               MessageUtil.sendMessage(player, "delete.success", "warps.", "%name%", name);
               SoundUtil.playSound(player, "success");
               this.saveWarps();
            }

         }
      }

      public void teleportToWarp(Player player, String name, String passwordAttempt) {
         Optional<WarpData> warpOpt = this.getWarp(name);
         if (warpOpt.isEmpty()) {
            MessageUtil.sendMessage(player, "teleport.not-found", "warps.", "%name%", name);
            SoundUtil.playSound(player, "error");
         } else {
            WarpData warp = (WarpData)warpOpt.get();
            boolean isOwner = warp.getOwnerIdentifier().equals(this.getPlayerIdentifier(player));
            if (warp.hasPassword() && !isOwner) {
               if (passwordAttempt == null) {
                  Warps.this.playersEnteringPassword.put(player.getUniqueId(), warp);
                  MessageUtil.sendMessage(player, "password.prompt", "warps.", "%name%", warp.getName());
                  SoundUtil.playSound(player, "gui_click");
                  return;
               }

               if (!warp.getPassword().equals(passwordAttempt)) {
                  MessageUtil.sendMessage(player, "password.incorrect", "warps.");
                  SoundUtil.playSound(player, "error");
                  return;
               }
            }

            this.initiateTeleport(player, warp.getLocation(), warp.getName());
         }
      }

      public List<WarpData> getAllWarps() {
         List<WarpData> sorted = new ArrayList(this.warps);
         sorted.sort((w1, w2) -> {
            if (w1.isAdminWarp() != w2.isAdminWarp()) {
               return w1.isAdminWarp() ? -1 : 1;
            } else {
               return Long.compare(w1.getCreationTimestamp(), w2.getCreationTimestamp());
            }
         });
         return sorted;
      }

      public List<WarpData> getWarpsByOwner(Player player) {
         String identifier = this.getPlayerIdentifier(player);
         return (List)this.warps.stream().filter((w) -> w.getOwnerIdentifier().equals(identifier)).collect(Collectors.toList());
      }

      public Optional<WarpData> getWarp(String name) {
         return this.warps.stream().filter((warp) -> warp.getName().equalsIgnoreCase(name)).findFirst();
      }

      public int getWarpLimit(Player player) {
         return !player.hasPermission("drteleport.warps.create.multiple.*") && !player.hasPermission("drteleport.warps.*") ? player.getEffectivePermissions().stream().map(PermissionAttachmentInfo::getPermission).filter((p) -> p.startsWith("drteleport.warps.create.multiple.")).map((p) -> p.substring("drteleport.warps.create.multiple.".length())).mapToInt((s) -> {
            try {
               return Integer.parseInt(s);
            } catch (NumberFormatException var2) {
               return 0;
            }
         }).max().orElse(player.hasPermission("drteleport.warps.create") ? 1 : 0) : Integer.MAX_VALUE;
      }

      public void initiateTeleport(Player player, Location location, String warpName) {
         if (!Warps.this.activeTeleports.containsKey(player.getUniqueId())) {
            if (SafeTP.safeTeleport(player, location)) {
               int delay = Warps.this.plugin.getConfig().getInt("warps.teleport-delay", 5);
               if (delay > 0 && !player.hasPermission("drteleport.warps.bypasscooldown")) {
                  Warps.this.teleportStartLocations.put(player.getUniqueId(), player.getLocation());
                  SoundUtil.playSound(player, "teleport_initiated");
                  BukkitTask task = (new BukkitRunnable() {
                     private int timeLeft = delay;

                     public void run() {
                        if (this.timeLeft <= 0) {
                           player.teleport(location);
                           MessageUtil.sendMessage(player, "teleport.success", "warps.", "%name%", warpName);
                           player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
                           SoundUtil.playSound(player, "success");
                           Warps.this.activeTeleports.remove(player.getUniqueId());
                           Warps.this.teleportStartLocations.remove(player.getUniqueId());
                           this.cancel();
                        } else {
                           String timerMessage = MessageUtil.getMessage("teleport.timer", "warps.", "%time%", String.valueOf(this.timeLeft));
                           player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(timerMessage));
                           SoundUtil.playSound(player, "tick");
                           --this.timeLeft;
                        }
                     }
                  }).runTaskTimer(Warps.this.plugin, 0L, 20L);
                  Warps.this.activeTeleports.put(player.getUniqueId(), task);
               } else {
                  player.teleport(location);
                  MessageUtil.sendMessage(player, "teleport.success", "warps.", "%name%", warpName);
                  SoundUtil.playSound(player, "success");
               }
            }
         }
      }

      public void loadWarps() {
         this.warps.clear();
         ConfigurationSection warpsSection = this.warpsFeature.plugin.getConfigManager().getWarpsConfig().getConfigurationSection("warps");
         if (warpsSection == null) {
            if (!Warps.this.plugin.getConfig().getBoolean("test-mode", false)) {
               ConsoleUtil.info("No warp data found to load.");
            }

         } else {
            for(String warpName : warpsSection.getKeys(false)) {
               String path = warpName + ".";
               String ownerId = warpsSection.getString(path + "ownerIdentifier");
               String ownerName = warpsSection.getString(path + "ownerName");
               String locStr = warpsSection.getString(path + "location");
               String password = warpsSection.getString(path + "password");
               String description = warpsSection.getString(path + "description");
               String aliasCommand = warpsSection.getString(path + "aliasCommand");
               long timestamp = warpsSection.getLong(path + "creationTimestamp");
               boolean isAdminWarp = warpsSection.getBoolean(path + "isAdminWarp", false);
               Location loc = LocationUtil.deserialize(locStr);
               if (loc != null) {
                  WarpData warpData = new WarpData(warpName, ownerId, ownerName, loc, password, timestamp, isAdminWarp, description, aliasCommand);
                  this.warps.add(warpData);
                  if (isAdminWarp && aliasCommand != null && !aliasCommand.isEmpty()) {
                      this.warpsFeature.getCommandRegistrar().registerAliasCommand(aliasCommand, warpName);
                  }
               } else {
                  ConsoleUtil.warn("Could not load warp '" + warpName + "' due to an invalid location.");
               }
            }

         }
      }

      public void saveWarps() {
         FileConfiguration warpsConfig = this.warpsFeature.plugin.getConfigManager().getWarpsConfig();
         warpsConfig.set("warps", (Object)null);

         for(WarpData warp : this.warps) {
            String path = "warps." + warp.getName() + ".";
            warpsConfig.set(path + "ownerIdentifier", warp.getOwnerIdentifier());
            warpsConfig.set(path + "ownerName", warp.getOwnerName());
            warpsConfig.set(path + "location", LocationUtil.serialize(warp.getLocation()));
            warpsConfig.set(path + "password", warp.getPassword());
            warpsConfig.set(path + "description", warp.getDescription());
            warpsConfig.set(path + "aliasCommand", warp.getAliasCommand());
            warpsConfig.set(path + "creationTimestamp", warp.getCreationTimestamp());
            warpsConfig.set(path + "isAdminWarp", warp.isAdminWarp());
         }

         this.warpsFeature.plugin.getConfigManager().saveWarpsConfig();
      }
   }

   private static class WarpData {
      private final String name;
      private final String ownerIdentifier;
      private final String ownerName;
      private final String password;
      private final Location location;
      private final long creationTimestamp;
      private final boolean isAdminWarp;
      private final String description;
      private final String aliasCommand;

      public WarpData(String name, String ownerId, String ownerName, Location loc, String pass, long time, boolean isAdmin, String desc, String aliasCommand) {
         this.name = name;
         this.ownerIdentifier = ownerId;
         this.ownerName = ownerName;
         this.location = loc;
         this.password = pass;
         this.creationTimestamp = time;
         this.isAdminWarp = isAdmin;
         this.description = desc;
         this.aliasCommand = aliasCommand;
      }

      public WarpData(String name, String ownerId, String ownerName, Location loc, String pass, long time) {
         this(name, ownerId, ownerName, loc, pass, time, false, (String)null, (String)null);
      }

      public String getName() {
         return this.name;
      }

      public String getOwnerIdentifier() {
         return this.ownerIdentifier;
      }

      public String getOwnerName() {
         return this.ownerName;
      }

      public Location getLocation() {
         return this.location;
      }

      public String getPassword() {
         return this.password;
      }

      public long getCreationTimestamp() {
         return this.creationTimestamp;
      }

      public boolean isAdminWarp() {
         return this.isAdminWarp;
      }

      public boolean hasPassword() {
         return this.password != null && !this.password.isEmpty();
      }

      public String getFormattedCreationDate() {
         return (new SimpleDateFormat("yyyy-MM-dd")).format(new Date(this.creationTimestamp));
      }

      public String getDescription() {
         return this.description;
      }
      
      public String getAliasCommand() {
         return this.aliasCommand;
      }
   }
}
