package dev.drkvoid.manager.features.homes;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.MessageUtil;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

public class Homes implements CommandExecutor, TabCompleter, Listener {
   final ReTeleport plugin;
   final HomeManager homeManager;

   final Set<UUID> adminsInSearch = new HashSet<>();
   final Map<UUID, BukkitTask> activeTeleports = new HashMap<>();
   final Map<UUID, Location> teleportStartLocations = new HashMap<>();

   public Homes(ReTeleport plugin) {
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

                  else (new MainHomeGUI(player, this)).open();
                  return true;
              }
             case "home" -> {
                if (args.length > 0) {
                   this.homeManager.teleportToHome(player, args[0]);
                } else {
                   new MainHomeGUI(player, this).open();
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
                      (new AllPlayersGUI(this, player, playerIdentifiers, 0)).open();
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
                     (new AdminHomesListGUI(Homes.this, player, (String)foundIdentifier.get(), targetName, homes, 0)).open();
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
