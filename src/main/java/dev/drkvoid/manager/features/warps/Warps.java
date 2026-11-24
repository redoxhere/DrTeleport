package dev.drkvoid.manager.features.warps;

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
   final ReTeleport plugin;
   final WarpManager warpManager;
   final Set<UUID> playersInSetup = new HashSet<>();
   final Map<UUID, WarpData> playersEnteringPassword = new HashMap<>();
   final Map<UUID, BukkitTask> activeTeleports = new HashMap<>();
   final Map<UUID, Location> teleportStartLocations = new HashMap<>();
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

                  (new MainWarpGUI(this, player)).open();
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
                  (new MainWarpGUI(Warps.this, player)).open();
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
                     (new AllWarpsGUI(Warps.this, player, Warps.this.warpManager.getAllWarps(), 0)).open();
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

   static String getFormattedTitle(ReTeleport plugin, String configKey, int page, int totalItems) {
      String titleRaw = plugin.getConfigManager().getGuiWarpsConfig().getString(configKey, "&8Warps &8(%page%/%maxpage%)");
      String title = titleRaw.replace("%page%", String.valueOf(page + 1)).replace("%maxpage%", String.valueOf(Math.max(1, (int)Math.ceil((double)totalItems / (double)28.0F))));
      return MessageUtil.color(title);
   }

}
