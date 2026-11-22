package dev.drkvoid.manager.features;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;
import dev.drkvoid.manager.utils.assets.GUIHolder;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

public class Teleport implements CommandExecutor, TabCompleter, Listener {
   private final ReTeleport plugin;
   private final Map<UUID, TeleportRequest> pendingRequests = new ConcurrentHashMap<>();
   private final Map<UUID, Location> lastLocations = new ConcurrentHashMap<>();
   private final Map<UUID, BukkitTask> activeTeleports = new ConcurrentHashMap<>();
   private final Map<UUID, Location> teleportStartLocations = new ConcurrentHashMap<>();
   private final Map<UUID, UnsafeTeleport> pendingUnsafeTeleports = new ConcurrentHashMap<>();
   private final Set<UUID> tpaToggledOff = new HashSet<>();
   private final Map<UUID, Long> tpaCooldowns = new ConcurrentHashMap<>();

   public Teleport(ReTeleport plugin) {
      this.plugin = plugin;
      plugin.getServer().getPluginManager().registerEvents(this, plugin);
      this.startRequestExpiryTask();
   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if (!(sender instanceof Player)) {
         sender.sendMessage("This command can only be used by players.");
         return true;
      } else {
         Player player = (Player)sender;
         switch (command.getName().toLowerCase()) {
            case "tpa":
               if (args.length == 0) {
                  MessageUtil.sendMessage(player, "tpa.usage", "teleport.");
               } else {
                  this.handleTpaCommand(player, args[0], Teleport.RequestType.TPA);
               }
               break;
            case "tpahere":
               if (args.length == 0) {
                  MessageUtil.sendMessage(player, "tpahere.usage", "teleport.");
               } else {
                  this.handleTpaCommand(player, args[0], Teleport.RequestType.TPAHERE);
               }
               break;
            case "tpahereall":
               if (!player.hasPermission("drteleport.tpahere.all")) {
                  MessageUtil.sendMessage(player, "no-permission", "teleport.");
                  SoundUtil.playSound(player, "error");
                  return true;
               }

               this.handleTpaHereAll(player);
               break;
            case "tpaccept":
               this.handleTpaAcceptCommand(player, args);
               break;
            case "tpdeny":
               this.handleTpaDeny(player);
               break;
            case "tpacancel":
               this.handleTpaCancel(player);
               break;
            case "tpatoggle":
               this.handleTpaToggle(player);
               break;
            case "back":
               this.handleBack(player);
         }

         return true;
      }
   }

   @Override
   public List<String> onTabComplete( CommandSender sender, Command command, String alias, String[] args ) {
      String cmdName = command.getName().toLowerCase(Locale.ROOT);

      if (args.length == 1 && (cmdName.equals("tpa") || cmdName.equals("tpahere"))) {
         String input = args[0].toLowerCase(Locale.ROOT);

         return Bukkit.getOnlinePlayers().stream()
                 .map(Player::getName)
                 .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(input))
                 .sorted(String.CASE_INSENSITIVE_ORDER)
                 .collect(Collectors.toList());
      }
      return Collections.emptyList();
   }

   private void handleTpaCommand(Player requester, String targetName, RequestType type) {
      String permNode = type == Teleport.RequestType.TPA ? "drteleport.tpa" : "drteleport.tpahere";
      if (!requester.hasPermission(permNode)) {
         MessageUtil.sendMessage(requester, "no-permission", "teleport.");
         SoundUtil.playSound(requester, "error");
      } else {
         if (!requester.hasPermission("drteleport.tpa.bypasscooldown")) {
            long cooldownTime = (long)this.plugin.getConfig().getInt("teleport.cooldown", 60) * 1000L;
            if (this.tpaCooldowns.containsKey(requester.getUniqueId())) {
               long timeLeft = (Long)this.tpaCooldowns.get(requester.getUniqueId()) + cooldownTime - System.currentTimeMillis();
               if (timeLeft > 0L) {
                  MessageUtil.sendMessage(requester, "tpa.cooldown", "teleport.", "%time%", String.valueOf(timeLeft / 1000L + 1L));
                  SoundUtil.playSound(requester, "error");
                  return;
               }
            }
         }

         Player target = Bukkit.getPlayer(targetName);
         if (target != null && target.isOnline()) {
            if (requester.equals(target)) {
               MessageUtil.sendMessage(requester, "tpa.self", "teleport.");
               SoundUtil.playSound(requester, "error");
            } else if (this.tpaToggledOff.contains(target.getUniqueId())) {
               MessageUtil.sendMessage(requester, "tpa.target-toggled-off", "teleport.", "%player%", target.getName());
               SoundUtil.playSound(requester, "error");
            } else if (this.pendingRequests.containsKey(target.getUniqueId()) && ((TeleportRequest)this.pendingRequests.get(target.getUniqueId())).getRequesterId().equals(requester.getUniqueId())) {
               MessageUtil.sendMessage(requester, "tpa.already-sent", "teleport.");
            } else {
               (new ConfirmationGUI(requester, target, Teleport.ConfirmationAction.SEND_REQUEST, type)).open();
               SoundUtil.playSound(requester, "gui_open");
            }
         } else {
            MessageUtil.sendMessage(requester, "player-not-found", "teleport.", "%player%", targetName);
            SoundUtil.playSound(requester, "error");
         }
      }
   }

   private void createRequest(Player requester, Player target, RequestType type) {
      this.tpaCooldowns.put(requester.getUniqueId(), System.currentTimeMillis());
      TeleportRequest request = new TeleportRequest(requester.getUniqueId(), target.getUniqueId(), type);
      this.pendingRequests.put(target.getUniqueId(), request);
      MessageUtil.sendMessage(requester, "tpa.request-sent", "teleport.", "%player%", target.getName());
      String sentMsgPath = type == Teleport.RequestType.TPA ? "tpa.request-sent-body" : "tpahere.request-sent-body";
      MessageUtil.sendRichMessage(requester, sentMsgPath, "teleport.", "%player%", target.getName());
      SoundUtil.playSound(requester, "tpa_sent");
      String receivedMsgPath = type == Teleport.RequestType.TPA ? "tpa.request-received-body" : "tpahere.request-received-body";
      MessageUtil.sendRichMessage(target, receivedMsgPath, "teleport.", "%player%", requester.getName());
      SoundUtil.playSound(target, "notify");
   }

   private void handleTpaAcceptCommand(Player player, String[] args) {
      TeleportRequest request = (TeleportRequest)this.pendingRequests.get(player.getUniqueId());
      if (request == null) {
         MessageUtil.sendMessage(player, "accept.no-request", "teleport.");
         SoundUtil.playSound(player, "error");
      } else {
         Player requester = Bukkit.getPlayer(request.getRequesterId());
         if (args.length > 0) {
            String targetName = args[0];
            if (requester != null && !requester.getName().equalsIgnoreCase(targetName)) {
            }
         }

         if (requester != null && requester.isOnline()) {
            (new ConfirmationGUI(player, requester, Teleport.ConfirmationAction.ACCEPT_REQUEST, request.getType())).open();
            SoundUtil.playSound(player, "gui_open");
         } else {
            MessageUtil.sendMessage(player, "accept.requester-offline", "teleport.");
            SoundUtil.playSound(player, "error");
            this.pendingRequests.remove(player.getUniqueId());
         }
      }
   }

   private void acceptRequest(Player target, TeleportRequest request, Player requester) {
      this.pendingRequests.remove(target.getUniqueId());
      Player playerToTeleport;
      Location destination;
      if (request.getType() == Teleport.RequestType.TPA) {
         playerToTeleport = requester;
         destination = target.getLocation();
         MessageUtil.sendMessage(target, "accept.accepted-tpa", "teleport.", "%player%", requester.getName());
         MessageUtil.sendMessage(requester, "accept.request-accepted", "teleport.", "%player%", target.getName());
      } else {
         playerToTeleport = target;
         destination = requester.getLocation();
         MessageUtil.sendMessage(target, "accept.accepted-tpahere", "teleport.", "%player%", requester.getName());
         MessageUtil.sendMessage(requester, "accept.request-accepted-tpahere", "teleport.", "%player%", target.getName());
      }

      SoundUtil.playSound(target, "accept");
      SoundUtil.playSound(requester, "success");
      this.initiateTeleport(playerToTeleport, destination);
   }

   private void handleTpaDeny(Player player) {
      TeleportRequest request = (TeleportRequest)this.pendingRequests.get(player.getUniqueId());
      if (request == null) {
         MessageUtil.sendMessage(player, "deny.no-request", "teleport.");
         SoundUtil.playSound(player, "error");
      } else {
         Player requester = Bukkit.getPlayer(request.getRequesterId());
         this.pendingRequests.remove(player.getUniqueId());
         MessageUtil.sendMessage(player, "deny.denied-request", "teleport.");
         SoundUtil.playSound(player, "deny");
         if (requester != null && requester.isOnline()) {
            MessageUtil.sendMessage(requester, "deny.request-denied", "teleport.", "%player%", player.getName());
            SoundUtil.playSound(requester, "error");
         }

      }
   }

   private void handleTpaCancel(Player player) {
      Optional<TeleportRequest> requestOpt = this.pendingRequests.values().stream().filter((req) -> req.getRequesterId().equals(player.getUniqueId())).findFirst();
      if (requestOpt.isPresent()) {
         TeleportRequest request = (TeleportRequest)requestOpt.get();
         Player target = Bukkit.getPlayer(request.getTargetId());
         this.pendingRequests.remove(request.getTargetId());
         MessageUtil.sendMessage(player, "cancel.cancelled", "teleport.");
         SoundUtil.playSound(player, "success");
         if (target != null && target.isOnline()) {
            MessageUtil.sendMessage(target, "cancel.request-cancelled", "teleport.", "%player%", player.getName());
            SoundUtil.playSound(target, "remind");
         }
      } else {
         MessageUtil.sendMessage(player, "cancel.no-pending-request", "teleport.");
         SoundUtil.playSound(player, "error");
      }

   }

   private void handleTpaToggle(Player player) {
      if (player.hasPermission("drteleport.tpa")) {
         FileConfiguration guiConfig = this.plugin.getConfigManager().getGuiTpaConfig();
         if (this.tpaToggledOff.contains(player.getUniqueId())) {
            this.tpaToggledOff.remove(player.getUniqueId());
            String msg = guiConfig.getString("messages.toggle-on", "&aYou are now accepting tpa requests.");
            player.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + msg));
            SoundUtil.playSound(player, "success");
         } else {
            this.tpaToggledOff.add(player.getUniqueId());
            String msg = guiConfig.getString("messages.toggle-off", "&cYou are no longer accepting tpa requests.");
            player.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + msg));
            SoundUtil.playSound(player, "deny");
         }

      }
   }

   private void handleTpaHereAll(Player requester) {
      MessageUtil.sendMessage(requester, "tpahereall.request-sent", "teleport.");
      SoundUtil.playSound(requester, "success");

      for(Player target : Bukkit.getOnlinePlayers()) {
         if (!target.equals(requester)) {
            this.initiateTeleport(target, requester.getLocation());
         }
      }

   }

   private void initiateTeleport(final Player playerToTeleport, final Location destination) {
      if (!this.activeTeleports.containsKey(playerToTeleport.getUniqueId())) {
         final int delay = this.plugin.getConfig().getInt("teleport.delay", 3);
         if (delay > 0 && !playerToTeleport.hasPermission("drteleport.tpa.bypassdelay")) {
            this.teleportStartLocations.put(playerToTeleport.getUniqueId(), playerToTeleport.getLocation());
            SoundUtil.playSound(playerToTeleport, "teleport_initiated");
            BukkitTask task = (new BukkitRunnable() {
               private int timeLeft = delay;

               public void run() {
                  if (this.timeLeft <= 0) {
                     Teleport.this.lastLocations.put(playerToTeleport.getUniqueId(), playerToTeleport.getLocation());
                     playerToTeleport.teleport(destination);
                     MessageUtil.sendMessage(playerToTeleport, "delay.success", "teleport.");
                     playerToTeleport.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
                     playerToTeleport.playSound(destination, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
                     Teleport.this.activeTeleports.remove(playerToTeleport.getUniqueId());
                     Teleport.this.teleportStartLocations.remove(playerToTeleport.getUniqueId());
                     this.cancel();
                  } else {
                     String timerMessage = MessageUtil.getMessage("delay.starting", "teleport.", "%time%", String.valueOf(this.timeLeft));
                     playerToTeleport.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(timerMessage));
                     SoundUtil.playSound(playerToTeleport, "tick");
                     --this.timeLeft;
                  }
               }
            }).runTaskTimer(this.plugin, 0L, 20L);
            this.activeTeleports.put(playerToTeleport.getUniqueId(), task);
         } else {
            this.lastLocations.put(playerToTeleport.getUniqueId(), playerToTeleport.getLocation());
            playerToTeleport.teleport(destination);
            playerToTeleport.playSound(destination, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
            MessageUtil.sendMessage(playerToTeleport, "delay.success", "teleport.");
         }
      }
   }

   private void handleBack(Player player) {
      if (!player.hasPermission("drteleport.back.teleport") && !player.hasPermission("drteleport.back.death")) {
         MessageUtil.sendMessage(player, "no-permission", "teleport.");
      } else {
         Location backLocation = (Location)this.lastLocations.get(player.getUniqueId());
         if (backLocation == null) {
            MessageUtil.sendMessage(player, "back.no-location", "teleport.");
            SoundUtil.playSound(player, "error");
         } else {
            this.initiateTeleport(player, backLocation);
         }
      }
   }

   @EventHandler
   public void onPlayerDeath(PlayerDeathEvent event) {
      Player player = event.getEntity();
      if (player.hasPermission("drteleport.back.death")) {
         this.lastLocations.put(player.getUniqueId(), player.getLocation());
         MessageUtil.sendMessage(player, "back.death-location-saved", "teleport.");
      }

   }

   @EventHandler
   public void onPlayerTeleport(final PlayerTeleportEvent event) {
      final Player player = event.getPlayer();
      if ((event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN || event.getCause() == PlayerTeleportEvent.TeleportCause.COMMAND) && player.hasPermission("drteleport.back.teleport")) {
         (new BukkitRunnable() {
            public void run() {
               Teleport.this.lastLocations.put(player.getUniqueId(), event.getFrom());
            }
         }).runTaskLater(this.plugin, 1L);
      }

   }

   @EventHandler
   public void onPlayerQuit(PlayerQuitEvent event) {
      UUID playerId = event.getPlayer().getUniqueId();
      this.pendingRequests.remove(playerId);
      this.pendingRequests.values().removeIf((req) -> req.getRequesterId().equals(playerId));
      this.tpaCooldowns.remove(playerId);
      this.tpaToggledOff.remove(playerId);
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
            MessageUtil.sendMessage(player, "delay.cancelled-move", "teleport.");
            SoundUtil.playSound(player, "error");
         }
      }

   }

   private void startRequestExpiryTask() {
      (new BukkitRunnable() {
         public void run() {
            long now = System.currentTimeMillis();
            long expiryTime = Teleport.this.plugin.getConfig().getLong("teleport.request-expire-time", 60L) * 1000L;
            Teleport.this.pendingRequests.entrySet().removeIf((entry) -> {
               if (now - ((TeleportRequest)entry.getValue()).getTimestamp() > expiryTime) {
                  Player requester = Bukkit.getPlayer(((TeleportRequest)entry.getValue()).getRequesterId());
                  Player target = Bukkit.getPlayer(((TeleportRequest)entry.getValue()).getTargetId());
                  if (requester != null) {
                     MessageUtil.sendMessage(requester, "tpa.expired-sender", "teleport.", "%player%", target != null ? target.getName() : "Offline Player");
                     SoundUtil.playSound(requester, "remind");
                  }

                  if (target != null) {
                     MessageUtil.sendMessage(target, "tpa.expired-target", "teleport.", "%player%", requester != null ? requester.getName() : "Offline Player");
                     SoundUtil.playSound(target, "remind");
                     if (target.getOpenInventory().getTopInventory().getHolder() instanceof ConfirmationGUI) {
                        target.closeInventory();
                     }
                  }

                  return true;
               } else {
                  return false;
               }
            });
         }
      }).runTaskTimerAsynchronously(this.plugin, 100L, 100L);
   }

   private static enum RequestType {
      TPA,
      TPAHERE;

      // $FF: synthetic method
      private static RequestType[] $values() {
         return new RequestType[]{TPA, TPAHERE};
      }
   }

   private static enum ConfirmationAction {
      SEND_REQUEST,
      ACCEPT_REQUEST;

      // $FF: synthetic method
      private static ConfirmationAction[] $values() {
         return new ConfirmationAction[]{SEND_REQUEST, ACCEPT_REQUEST};
      }
   }

   private static class TeleportRequest {
      private final UUID requesterId;
      private final UUID targetId;
      private final RequestType type;
      private final long timestamp;

      public TeleportRequest(UUID requesterId, UUID targetId, RequestType type) {
         this.requesterId = requesterId;
         this.targetId = targetId;
         this.type = type;
         this.timestamp = System.currentTimeMillis();
      }

      public UUID getRequesterId() {
         return this.requesterId;
      }

      public UUID getTargetId() {
         return this.targetId;
      }

      public RequestType getType() {
         return this.type;
      }

      public long getTimestamp() {
         return this.timestamp;
      }
   }

   private static class UnsafeTeleport {
      private final UUID targetId;
      private final Location destination;
      private final long timestamp;

      public UnsafeTeleport(UUID targetId, Location destination) {
         this.targetId = targetId;
         this.destination = destination;
         this.timestamp = System.currentTimeMillis();
      }

      public UUID getTargetId() {
         return this.targetId;
      }

      public Location getDestination() {
         return this.destination;
      }

      public long getTimestamp() {
         return this.timestamp;
      }
   }

   private class ConfirmationGUI extends GUIHolder {
      private final Player viewer;
      private final Player target;
      private final ConfirmationAction action;
      private final RequestType type;
      private final FileConfiguration guiConfig;

      public ConfirmationGUI(Player viewer, Player target, ConfirmationAction action, RequestType type) {
         this.viewer = viewer;
         this.target = target;
         this.action = action;
         this.type = type;
         this.guiConfig = Teleport.this.plugin.getConfigManager().getGuiTpaConfig();
      }

      public @NotNull Inventory getInventory() {
         String title = MessageUtil.color(this.guiConfig.getString("confirmation-menu.title", "&8Confirm Request"));
         int size = this.guiConfig.getInt("confirmation-menu.size", 27);
         Inventory inv = Bukkit.createInventory(this, size, title);
         if (this.guiConfig.getBoolean("confirmation-menu.fill-border", true)) {
            ItemStack border = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
            ItemMeta meta = border.getItemMeta();
            meta.setDisplayName(" ");
            border.setItemMeta(meta);

            for(int i = 0; i < size; ++i) {
               inv.setItem(i, border);
            }
         }

         ItemStack cancelBtn = Teleport.this.plugin.getGuiButtonTemplate().createButton("tpa", "confirmation-menu.items.cancel-button", this.viewer);
         if (cancelBtn != null) {
            inv.setItem(this.guiConfig.getInt("confirmation-menu.items.cancel-button.slot", 10), cancelBtn);
         }

         String actionLore = "";
         if (this.action == Teleport.ConfirmationAction.SEND_REQUEST) {
            actionLore = "Click to send " + this.target.getName() + " a request";
         } else {
            actionLore = "Click to accept " + this.target.getName() + "'s request";
         }

         ItemStack confirmBtn = Teleport.this.plugin.getGuiButtonTemplate().createButton("tpa", "confirmation-menu.items.confirm-button", this.viewer, "%action_lore%", actionLore);
         if (confirmBtn != null) {
            inv.setItem(this.guiConfig.getInt("confirmation-menu.items.confirm-button.slot", 16), confirmBtn);
         }

         ItemStack locItem = Teleport.this.plugin.getGuiButtonTemplate().createButton("tpa", "confirmation-menu.items.location-item", this.viewer, "%world%", this.target.getWorld().getName(), "%x%", String.format("%.0f", this.target.getLocation().getX()), "%y%", String.format("%.0f", this.target.getLocation().getY()), "%z%", String.format("%.0f", this.target.getLocation().getZ()));
         if (locItem != null) {
            inv.setItem(this.guiConfig.getInt("confirmation-menu.items.location-item.slot", 12), locItem);
         }

         ItemStack headItem = Teleport.this.plugin.getGuiButtonTemplate().createButton("tpa", "confirmation-menu.items.player-head", this.viewer, this.target, "%player%", this.target.getName());
         if (headItem != null) {
            inv.setItem(this.guiConfig.getInt("confirmation-menu.items.player-head.slot", 13), headItem);
         }

         ItemStack pingItem = Teleport.this.plugin.getGuiButtonTemplate().createButton("tpa", "confirmation-menu.items.ping-item", this.viewer, "%ping%", String.valueOf(this.target.getPing()));
         if (pingItem != null) {
            inv.setItem(this.guiConfig.getInt("confirmation-menu.items.ping-item.slot", 14), pingItem);
         }

         return inv;
      }

      public void onClick(Player clicker, int slot, ItemStack item, ClickType click) {
         if (item != null && item.hasItemMeta()) {
            String displayName = ChatColor.stripColor(item.getItemMeta().getDisplayName());
            String confirmName = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("confirmation-menu.items.confirm-button.name")));
            String cancelName = ChatColor.stripColor(MessageUtil.color(this.guiConfig.getString("confirmation-menu.items.cancel-button.name")));
            if (displayName.equals(confirmName)) {
               clicker.closeInventory();
               if (this.action == Teleport.ConfirmationAction.SEND_REQUEST) {
                  Teleport.this.createRequest(this.viewer, this.target, this.type);
               } else {
                  TeleportRequest req = (TeleportRequest)Teleport.this.pendingRequests.get(this.viewer.getUniqueId());
                  if (req != null && req.getRequesterId().equals(this.target.getUniqueId())) {
                     Teleport.this.acceptRequest(this.viewer, req, this.target);
                  } else {
                     MessageUtil.sendMessage(this.viewer, "accept.no-request", "teleport.");
                  }
               }
            } else if (displayName.equals(cancelName)) {
               clicker.closeInventory();
               if (this.action == Teleport.ConfirmationAction.ACCEPT_REQUEST) {
                  Teleport.this.handleTpaDeny(clicker);
               } else {
                  SoundUtil.playSound(clicker, "gui_click");
               }
            }

         }
      }

      public void open() {
         this.viewer.openInventory(this.getInventory());
      }
   }
}
