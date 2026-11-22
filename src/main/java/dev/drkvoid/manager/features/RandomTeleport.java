package dev.drkvoid.manager.features;


import dev.drkvoid.manager.main;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;
import dev.drkvoid.manager.utils.assets.SafeTP;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.generator.WorldInfo;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

public class RandomTeleport implements CommandExecutor, TabCompleter, Listener {
   private final main plugin;
   private final Map<UUID, Long> cooldowns = new HashMap<>();
   private final Map<UUID, BukkitTask> activeTeleports = new HashMap<>();
   private final Map<UUID, Location> teleportStartLocations = new HashMap<>();
   public RandomTeleport(main plugin) {
      this.plugin = plugin;
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if (!sender.hasPermission("drteleport.rtp")) {
         MessageUtil.sendMessage(sender, "no-permission", "rtp.");
         return true;
      } else {
         Player target;
         World world;
         if (args.length == 0) {
            if (!(sender instanceof Player)) {
               sender.sendMessage("§cUsage: /rtp world <world> [player]");
               return true;
            }

            target = (Player)sender;
            String defaultWorldName = this.plugin.getConfig().getString("rtp.default-world", "world");
            world = Bukkit.getWorld(defaultWorldName);
            if (world == null) {
               world = target.getWorld();
            }
         } else if (args.length == 2 && args[0].equalsIgnoreCase("world")) {
            if (!(sender instanceof Player)) {
               sender.sendMessage("§cUsage: /rtp world <world> [player]");
               return true;
            }

            target = (Player)sender;
            world = Bukkit.getWorld(args[1]);
         } else {
            if (args.length != 4 || !args[0].equalsIgnoreCase("world") || !args[2].equalsIgnoreCase("player")) {
               MessageUtil.sendMessage(sender, "usage", "rtp.");
               return true;
            }

            if (!sender.hasPermission("drteleport.rtp.others")) {
               MessageUtil.sendMessage(sender, "no-permission", "rtp.");
               return true;
            }

            world = Bukkit.getWorld(args[1]);
            target = Bukkit.getPlayer(args[3]);
         }

         if (world == null) {
            MessageUtil.sendMessage(sender, "invalid-world", "rtp.", "%world%", args.length > 1 ? args[1] : "unknown");
            return true;
         } else {


            if (target == null) {
               MessageUtil.sendMessage(sender, "player-not-found", "rtp.", "%player%", args[3]);
               return true;
            } else if (!sender.hasPermission("drteleport.rtp.world." + world.getName()) && !sender.hasPermission("drteleport.rtp.world.*")) {
               MessageUtil.sendMessage(sender, "no-world-permission", "rtp.", "%world%", world.getName());
               return true;
            } else if (this.activeTeleports.containsKey(target.getUniqueId())) {
               MessageUtil.sendMessage(sender, "teleport.already-teleporting", "rtp.");
               return true;
            } else {
               if (sender instanceof Player && target.equals(sender) && !sender.hasPermission("drteleport.rtp.bypasscooldown")) {
                  UUID uuid = target.getUniqueId();
                  if (this.cooldowns.containsKey(uuid)) {
                     long timeLeft = (Long)this.cooldowns.get(uuid) + this.plugin.getConfig().getLong("rtp.cooldown", 60L) * 1000L - System.currentTimeMillis();
                     if (timeLeft > 0L) {
                        MessageUtil.sendMessage(sender, "cooldown", "rtp.", "%time%", String.valueOf(timeLeft / 1000L));
                        return true;
                     }
                  }

                  this.cooldowns.put(uuid, System.currentTimeMillis());
               }

               this.prepareTeleport(target, world);
               return true;
            }
         }
      }
   }

   private void prepareTeleport(Player player, World world) {
      MessageUtil.sendMessage(player, "searching", "rtp.");
      SoundUtil.playSound(player, "gui_click");
      this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
         Location loc = this.findSafeLocation(world);
         this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            if (loc != null) {
               this.initiateTeleportTimer(player, loc, world);
            } else {
               MessageUtil.sendMessage(player, "failed", "rtp.");
               SoundUtil.playSound(player, "error");
               this.cooldowns.remove(player.getUniqueId());
            }

         });
      });
   }

   private void initiateTeleportTimer(final Player player, final Location destination, final World world) {
      final int delay = this.plugin.getConfig().getInt("rtp.delay", 5);
      if (delay > 0 && !player.hasPermission("drteleport.rtp.bypassdelay")) {
         this.teleportStartLocations.put(player.getUniqueId(), player.getLocation());
         SoundUtil.playSound(player, "teleport_initiated");
         BukkitTask task = (new BukkitRunnable() {
            private int timeLeft = delay;

            public void run() {
               if (!player.isOnline()) {
                  RandomTeleport.this.cleanup(player.getUniqueId());
                  this.cancel();
               } else if (this.timeLeft <= 0) {
                  RandomTeleport.this.completeTeleport(player, destination, world);
                  RandomTeleport.this.cleanup(player.getUniqueId());
                  this.cancel();
               } else {
                  String timerMessage = MessageUtil.getMessage("teleport.timer", "rtp.", "%time%", String.valueOf(this.timeLeft));
                  player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(timerMessage));
                  SoundUtil.playSound(player, "tick");
                  --this.timeLeft;
               }
            }
         }).runTaskTimer(this.plugin, 0L, 20L);
         this.activeTeleports.put(player.getUniqueId(), task);
      } else {
         this.completeTeleport(player, destination, world);
      }
   }

   private void completeTeleport(Player player, Location location, World world) {
      player.teleport(location);
      MessageUtil.sendMessage(player, "success", "rtp.", "%x%", String.valueOf(location.getBlockX()), "%z%", String.valueOf(location.getBlockZ()), "%world%", world.getName());
      player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
      SoundUtil.playSound(player, "success");
   }

   private void cleanup(UUID uuid) {
      this.activeTeleports.remove(uuid);
      this.teleportStartLocations.remove(uuid);
   }

   @EventHandler
   public void onPlayerMove(PlayerMoveEvent event) {
      Player player = event.getPlayer();
      UUID uuid = player.getUniqueId();
      if (this.activeTeleports.containsKey(uuid)) {
         Location from = (Location)this.teleportStartLocations.get(uuid);
         if (from == null) {
            return;
         }

         Location to = event.getTo();
         if (from.getBlockX() != to.getBlockX() || from.getBlockY() != to.getBlockY() || from.getBlockZ() != to.getBlockZ()) {
            BukkitTask task = (BukkitTask)this.activeTeleports.get(uuid);
            if (task != null) {
               task.cancel();
            }

            this.cleanup(uuid);
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
            MessageUtil.sendMessage(player, "teleport.cancelled-move", "rtp.");
            SoundUtil.playSound(player, "error");
         }
      }

   }

   @EventHandler
   public void onPlayerQuit(PlayerQuitEvent event) {
      UUID uuid = event.getPlayer().getUniqueId();
      if (this.activeTeleports.containsKey(uuid)) {
         ((BukkitTask)this.activeTeleports.get(uuid)).cancel();
         this.cleanup(uuid);
      }

   }

   private Location findSafeLocation(World world) {
      ConfigurationSection config = this.plugin.getConfig().getConfigurationSection("rtp.worlds." + world.getName());
      int radius = 5000;
      int centerX = 0;
      int centerZ = 0;
      double borderSize = world.getWorldBorder().getSize() / (double)2.0F;
      if (config != null) {
         radius = config.getInt("radius", 5000);
         centerX = config.getInt("center-x", 0);
         centerZ = config.getInt("center-z", 0);
      } else {
         boolean ignoreBorder = this.plugin.getConfig().getBoolean("rtp.ignore-worldborder", false);
         if (!ignoreBorder && (double)radius > borderSize) {
            radius = (int)borderSize;
            centerX = (int)world.getWorldBorder().getCenter().getX();
            centerZ = (int)world.getWorldBorder().getCenter().getZ();
         }
      }

      for(int i = 0; i < 20; ++i) {
         int x = ThreadLocalRandom.current().nextInt(centerX - radius, centerX + radius);
         int z = ThreadLocalRandom.current().nextInt(centerZ - radius, centerZ + radius);
         if (world.getWorldBorder().isInside(new Location(world, (double)x, (double)64.0F, (double)z))) {
            int y = world.getHighestBlockYAt(x, z);
            Location loc = new Location(world, (double)x + (double)0.5F, (double)(y + 1), (double)z + (double)0.5F);
            if (SafeTP.isSafe(loc)) {
               return loc;
            }
         }
      }

      return null;
   }

   public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
      if (args.length == 1) {
         return "world".startsWith(args[0].toLowerCase(Locale.ROOT))
                 ? List.of("world")
                 : Collections.emptyList();
      }

      if (!args[0].equalsIgnoreCase("world")) {
         return Collections.emptyList();
      }

      if (args.length == 2) {
         String input = args[1].toLowerCase(Locale.ROOT);

         return Bukkit.getWorlds().stream()
                 .map(World::getName)
                 .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(input))
                 .sorted(String.CASE_INSENSITIVE_ORDER)
                 .toList();
      }

      if (args.length == 3) {
         return "player".startsWith(args[2].toLowerCase(Locale.ROOT))
                 ? List.of("player")
                 : Collections.emptyList();
      }

      return Collections.emptyList();
   }
}
