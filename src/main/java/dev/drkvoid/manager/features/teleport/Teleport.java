package dev.drkvoid.manager.features.teleport;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;

import org.bukkit.Bukkit;
import org.bukkit.Location;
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
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Core teleport handler — commands, events, countdowns, the whole deal.
 * Manages tpa/tpahere requests, the /back location history,
 * and the warmup-countdown-with-movement-cancel logic.
 */
public class Teleport implements CommandExecutor, TabCompleter, Listener {

    final ReTeleport plugin;

    // --- request & cooldown tracking ---
    final Map<UUID, TeleportRequest> pendingRequests = new ConcurrentHashMap<>();
    private final Map<UUID, Long> tpaCooldowns = new ConcurrentHashMap<>();
    private final Set<UUID> tpaToggledOff = ConcurrentHashMap.newKeySet(); // thread-safe set

    // --- /back location memory ---
    private final Map<UUID, Location> lastLocations = new ConcurrentHashMap<>();

    // --- warmup countdown state ---
    // tracks the running countdown task per player so we can cancel on movement
    private final Map<UUID, BukkitTask> activeTeleports = new ConcurrentHashMap<>();
    // where the player was standing when the countdown started (for movement checks)
    private final Map<UUID, Location> teleportStartLocations = new ConcurrentHashMap<>();


    public Teleport(ReTeleport plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        startRequestExpiryTask();
    }


    // ========================================================================
    //  Command routing
    // ========================================================================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("This command can only be used by players.");
            return true;
        }

        Player player = (Player) sender;

        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "tpa":
                if (args.length == 0) {
                    MessageUtil.sendMessage(player, "tpa.usage", "teleport.");
                } else {
                    handleTpaCommand(player, args[0], RequestType.TPA);
                }
                break;

            case "tpahere":
                if (args.length == 0) {
                    MessageUtil.sendMessage(player, "tpahere.usage", "teleport.");
                } else {
                    handleTpaCommand(player, args[0], RequestType.TPAHERE);
                }
                break;

            case "tpahereall":
                handleTpaHereAll(player);
                break;

            case "tpaccept":
                handleTpaAccept(player);
                break;

            case "tpdeny":
                handleTpaDeny(player);
                break;

            case "tpacancel":
                handleTpaCancel(player);
                break;

            case "tpatoggle":
                handleTpaToggle(player);
                break;

            case "back":
                handleBack(player);
                break;
        }

        return true;
    }


    // ========================================================================
    //  Tab completion — just online player names for tpa / tpahere
    // ========================================================================

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);

        if (args.length == 1 && (cmd.equals("tpa") || cmd.equals("tpahere"))) {
            String typed = args[0].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.toList());
        }

        return Collections.emptyList();
    }


    // ========================================================================
    //  /tpa and /tpahere — shared logic
    // ========================================================================

    private void handleTpaCommand(Player requester, String targetName, RequestType type) {
        // permission check
        String perm = (type == RequestType.TPA) ? "drteleport.tpa" : "drteleport.tpahere";
        if (!requester.hasPermission(perm)) {
            MessageUtil.sendMessage(requester, "no-permission", "teleport.");
            SoundUtil.playSound(requester, "error");
            return;
        }

        // cooldown check (admins can skip it)
        if (!requester.hasPermission("drteleport.tpa.bypasscooldown") && isOnCooldown(requester)) {
            return; // message already sent inside isOnCooldown()
        }

        // find target
        Player target = Bukkit.getPlayer(targetName);
        if (target == null || !target.isOnline()) {
            MessageUtil.sendMessage(requester, "player-not-found", "teleport.", "%player%", targetName);
            SoundUtil.playSound(requester, "error");
            return;
        }

        // can't tp to yourself
        if (requester.equals(target)) {
            MessageUtil.sendMessage(requester, "tpa.self", "teleport.");
            SoundUtil.playSound(requester, "error");
            return;
        }

        // target has tpa turned off
        if (tpaToggledOff.contains(target.getUniqueId())) {
            MessageUtil.sendMessage(requester, "tpa.target-toggled-off", "teleport.", "%player%", target.getName());
            SoundUtil.playSound(requester, "error");
            return;
        }

        // don't send a duplicate request to the same person
        TeleportRequest existing = pendingRequests.get(target.getUniqueId());
        if (existing != null && existing.getRequesterId().equals(requester.getUniqueId())) {
            MessageUtil.sendMessage(requester, "tpa.already-sent", "teleport.");
            return;
        }

        // all good — open the confirmation GUI
        new ConfirmationGUI(this, requester, target, ConfirmationAction.SEND_REQUEST, type).open();
        SoundUtil.playSound(requester, "gui_open");
    }

    /**
     * Checks if the player is still on tpa cooldown.
     * Sends them an error message if they are.
     *
     * @return true if blocked by cooldown
     */
    private boolean isOnCooldown(Player player) {
        long cooldownMs = plugin.getConfig().getInt("teleport.cooldown", 60) * 1000L;
        Long lastUsed = tpaCooldowns.get(player.getUniqueId());
        if (lastUsed == null) {
            return false;
        }

        long remaining = (lastUsed + cooldownMs) - System.currentTimeMillis();
        if (remaining <= 0) {
            return false;
        }

        // +1 so it shows "1s" on the last second instead of "0s"
        String secondsLeft = String.valueOf(remaining / 1000L + 1L);
        MessageUtil.sendMessage(player, "tpa.cooldown", "teleport.", "%time%", secondsLeft);
        SoundUtil.playSound(player, "error");
        return true;
    }


    // ========================================================================
    //  Request creation (called from ConfirmationGUI after player confirms)
    // ========================================================================

    void createRequest(Player requester, Player target, RequestType type) {
        // stamp the cooldown right when the request is created
        tpaCooldowns.put(requester.getUniqueId(), System.currentTimeMillis());

        TeleportRequest request = new TeleportRequest(requester.getUniqueId(), target.getUniqueId(), type);
        pendingRequests.put(target.getUniqueId(), request);

        // notify the sender
        MessageUtil.sendMessage(requester, "tpa.request-sent", "teleport.", "%player%", target.getName());
        String sentBody = (type == RequestType.TPA) ? "tpa.request-sent-body" : "tpahere.request-sent-body";
        MessageUtil.sendRichMessage(requester, sentBody, "teleport.", "%player%", target.getName());
        SoundUtil.playSound(requester, "tpa_sent");

        // notify the target
        String receivedBody = (type == RequestType.TPA) ? "tpa.request-received-body" : "tpahere.request-received-body";
        MessageUtil.sendRichMessage(target, receivedBody, "teleport.", "%player%", requester.getName());
        SoundUtil.playSound(target, "notify");
    }


    // ========================================================================
    //  /tpaccept
    // ========================================================================

    private void handleTpaAccept(Player player) {
        TeleportRequest request = pendingRequests.get(player.getUniqueId());
        if (request == null) {
            MessageUtil.sendMessage(player, "accept.no-request", "teleport.");
            SoundUtil.playSound(player, "error");
            return;
        }

        Player requester = Bukkit.getPlayer(request.getRequesterId());
        if (requester == null || !requester.isOnline()) {
            // requester logged off — clean up and tell them
            MessageUtil.sendMessage(player, "accept.requester-offline", "teleport.");
            SoundUtil.playSound(player, "error");
            pendingRequests.remove(player.getUniqueId());
            return;
        }

        // open the confirmation screen before actually accepting
        new ConfirmationGUI(this, player, requester, ConfirmationAction.ACCEPT_REQUEST, request.getType()).open();
        SoundUtil.playSound(player, "gui_open");
    }


    // ========================================================================
    //  Accept / Deny logic (also called from ConfirmationGUI)
    // ========================================================================

    void acceptRequest(Player target, TeleportRequest request, Player requester) {
        pendingRequests.remove(target.getUniqueId());

        // figure out who moves where
        Player mover;
        Location destination;

        if (request.getType() == RequestType.TPA) {
            // tpa: requester flies to target
            mover = requester;
            destination = target.getLocation();
            MessageUtil.sendMessage(target, "accept.accepted-tpa", "teleport.", "%player%", requester.getName());
            MessageUtil.sendMessage(requester, "accept.request-accepted", "teleport.", "%player%", target.getName());
        } else {
            // tpahere: target flies to requester
            mover = target;
            destination = requester.getLocation();
            MessageUtil.sendMessage(target, "accept.accepted-tpahere", "teleport.", "%player%", requester.getName());
            MessageUtil.sendMessage(requester, "accept.request-accepted-tpahere", "teleport.", "%player%", target.getName());
        }

        SoundUtil.playSound(target, "accept");
        SoundUtil.playSound(requester, "success");
        initiateTeleport(mover, destination);
    }

    void handleTpaDeny(Player player) {
        TeleportRequest request = pendingRequests.get(player.getUniqueId());
        if (request == null) {
            MessageUtil.sendMessage(player, "deny.no-request", "teleport.");
            SoundUtil.playSound(player, "error");
            return;
        }

        pendingRequests.remove(player.getUniqueId());
        MessageUtil.sendMessage(player, "deny.denied-request", "teleport.");
        SoundUtil.playSound(player, "deny");

        // let the original requester know they got denied
        Player requester = Bukkit.getPlayer(request.getRequesterId());
        if (requester != null && requester.isOnline()) {
            MessageUtil.sendMessage(requester, "deny.request-denied", "teleport.", "%player%", player.getName());
            SoundUtil.playSound(requester, "error");
        }
    }


    // ========================================================================
    //  /tpacancel — sender cancels their outgoing request
    // ========================================================================

    private void handleTpaCancel(Player player) {
        // find the request this player sent (they're the requester, not the target)
        Optional<TeleportRequest> found = pendingRequests.values().stream()
                .filter(req -> req.getRequesterId().equals(player.getUniqueId()))
                .findFirst();

        if (!found.isPresent()) {
            MessageUtil.sendMessage(player, "cancel.no-pending-request", "teleport.");
            SoundUtil.playSound(player, "error");
            return;
        }

        TeleportRequest request = found.get();
        pendingRequests.remove(request.getTargetId());
        MessageUtil.sendMessage(player, "cancel.cancelled", "teleport.");
        SoundUtil.playSound(player, "success");

        // give the target a heads-up
        Player target = Bukkit.getPlayer(request.getTargetId());
        if (target != null && target.isOnline()) {
            MessageUtil.sendMessage(target, "cancel.request-cancelled", "teleport.", "%player%", player.getName());
            SoundUtil.playSound(target, "remind");
        }
    }


    // ========================================================================
    //  /tpatoggle — opt in/out of receiving tpa requests
    // ========================================================================

    private void handleTpaToggle(Player player) {
        if (!player.hasPermission("drteleport.tpa")) {
            return; // silently ignore if they can't even use tpa
        }

        FileConfiguration guiConfig = plugin.getConfigManager().getGuiTpaConfig();

        if (tpaToggledOff.remove(player.getUniqueId())) {
            // was off, now on
            String msg = guiConfig.getString("messages.toggle-on", "&aYou are now accepting tpa requests.");
            player.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + msg));
            SoundUtil.playSound(player, "success");
        } else {
            // was on, now off
            tpaToggledOff.add(player.getUniqueId());
            String msg = guiConfig.getString("messages.toggle-off", "&cYou are no longer accepting tpa requests.");
            player.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + msg));
            SoundUtil.playSound(player, "deny");
        }
    }


    // ========================================================================
    //  /tpahereall — pull everyone to you (admin only)
    // ========================================================================

    private void handleTpaHereAll(Player requester) {
        if (!requester.hasPermission("drteleport.tpahere.all")) {
            MessageUtil.sendMessage(requester, "no-permission", "teleport.");
            SoundUtil.playSound(requester, "error");
            return;
        }

        MessageUtil.sendMessage(requester, "tpahereall.request-sent", "teleport.");
        SoundUtil.playSound(requester, "success");

        Location dest = requester.getLocation();
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (!target.equals(requester)) {
                initiateTeleport(target, dest);
            }
        }
    }


    // ========================================================================
    //  /back — go to your last known location (death or tp)
    // ========================================================================

    private void handleBack(Player player) {
        if (!player.hasPermission("drteleport.back.teleport") && !player.hasPermission("drteleport.back.death")) {
            MessageUtil.sendMessage(player, "no-permission", "teleport.");
            return;
        }

        Location backLoc = lastLocations.get(player.getUniqueId());
        if (backLoc == null) {
            MessageUtil.sendMessage(player, "back.no-location", "teleport.");
            SoundUtil.playSound(player, "error");
            return;
        }

        initiateTeleport(player, backLoc);
    }


    // ========================================================================
    //  Teleport warmup — countdown with movement cancellation
    // ========================================================================

    /**
     * Starts a teleport, either instantly or with a configurable countdown.
     * During the countdown the player can't move (block-wise) or it cancels.
     */
    private void initiateTeleport(Player player, Location destination) {
        // already teleporting? don't stack another one
        if (activeTeleports.containsKey(player.getUniqueId())) {
            return;
        }

        int delay = plugin.getConfig().getInt("teleport.delay", 3);
        boolean canSkipDelay = player.hasPermission("drteleport.tpa.bypassdelay");

        if (delay <= 0 || canSkipDelay) {
            // instant tp — no warmup needed
            performTeleport(player, destination);
            return;
        }

        // save where they're standing so we can detect movement
        teleportStartLocations.put(player.getUniqueId(), player.getLocation());
        SoundUtil.playSound(player, "teleport_initiated");

        // start the countdown (runs every second)
        BukkitTask task = new BukkitRunnable() {
            int secondsLeft = delay;

            @Override
            public void run() {
                if (secondsLeft <= 0) {
                    // time's up — go!
                    performTeleport(player, destination);
                    cleanupWarmup(player);
                    cancel();
                    return;
                }

                // show countdown on the action bar
                String msg = MessageUtil.getMessage("delay.starting", "teleport.",
                        "%time%", String.valueOf(secondsLeft));
                player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(msg));
                SoundUtil.playSound(player, "tick");
                secondsLeft--;
            }
        }.runTaskTimer(plugin, 0L, 20L);

        activeTeleports.put(player.getUniqueId(), task);
    }

    /**
     * Actually moves the player. Saves their previous location for /back.
     */
    private void performTeleport(Player player, Location destination) {
        lastLocations.put(player.getUniqueId(), player.getLocation());
        player.teleport(destination);
        player.playSound(destination, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
        MessageUtil.sendMessage(player, "delay.success", "teleport.");
        // clear the action bar in case a countdown message was showing
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
    }

    /**
     * Removes warmup tracking data for a player (after tp or cancel).
     */
    private void cleanupWarmup(Player player) {
        activeTeleports.remove(player.getUniqueId());
        teleportStartLocations.remove(player.getUniqueId());
    }


    // ========================================================================
    //  Event listeners
    // ========================================================================

    /** Save death location so /back works after dying. */
    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (player.hasPermission("drteleport.back.death")) {
            lastLocations.put(player.getUniqueId(), player.getLocation());
            MessageUtil.sendMessage(player, "back.death-location-saved", "teleport.");
        }
    }

    /** Save previous location on plugin/command teleports for /back. */
    @EventHandler
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        PlayerTeleportEvent.TeleportCause cause = event.getCause();

        boolean isTrackable = (cause == PlayerTeleportEvent.TeleportCause.PLUGIN
                || cause == PlayerTeleportEvent.TeleportCause.COMMAND);

        if (isTrackable && player.hasPermission("drteleport.back.teleport")) {
            // delay 1 tick so we don't overwrite the location mid-teleport
            new BukkitRunnable() {
                @Override
                public void run() {
                    lastLocations.put(player.getUniqueId(), event.getFrom());
                }
            }.runTaskLater(plugin, 1L);
        }
    }

    /** Cancel warmup if the player moves (block-level, not just head rotation). */
    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();

        if (!activeTeleports.containsKey(playerId)) {
            return; // not mid-countdown, nothing to do
        }

        Location startLoc = teleportStartLocations.get(playerId);
        Location to = event.getTo();

        // shouldn't be null, but just in case
        if (startLoc == null || to == null) {
            return;
        }

        // only cancel if they actually moved to a different block (ignore head rotation)
        boolean movedBlock = startLoc.getBlockX() != to.getBlockX()
                || startLoc.getBlockY() != to.getBlockY()
                || startLoc.getBlockZ() != to.getBlockZ();

        if (movedBlock) {
            activeTeleports.get(playerId).cancel();
            cleanupWarmup(player);
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
            MessageUtil.sendMessage(player, "delay.cancelled-move", "teleport.");
            SoundUtil.playSound(player, "error");
        }
    }

    /** Clean up everything when a player logs off. */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();

        // remove their incoming request
        pendingRequests.remove(playerId);

        // also remove any requests they *sent* to others
        pendingRequests.values().removeIf(req -> req.getRequesterId().equals(playerId));

        // wipe transient state
        tpaCooldowns.remove(playerId);
        tpaToggledOff.remove(playerId);

        // cancel any active warmup
        BukkitTask warmup = activeTeleports.remove(playerId);
        if (warmup != null) {
            warmup.cancel();
        }
        teleportStartLocations.remove(playerId);
    }


    // ========================================================================
    //  Request expiry — runs periodically to clean up old requests
    // ========================================================================

    private void startRequestExpiryTask() {
        new BukkitRunnable() {
            @Override
            public void run() {
                long expiryMs = plugin.getConfig().getLong("teleport.request-expire-time", 60L) * 1000L;

                pendingRequests.entrySet().removeIf(entry -> {
                    TeleportRequest req = entry.getValue();

                    if (!req.isExpired(expiryMs)) {
                        return false; // not expired yet
                    }

                    // request is stale — notify both sides
                    Player requester = Bukkit.getPlayer(req.getRequesterId());
                    Player target = Bukkit.getPlayer(req.getTargetId());

                    String requesterName = (requester != null) ? requester.getName() : "Offline Player";
                    String targetName = (target != null) ? target.getName() : "Offline Player";

                    if (requester != null) {
                        MessageUtil.sendMessage(requester, "tpa.expired-sender", "teleport.",
                                "%player%", targetName);
                        SoundUtil.playSound(requester, "remind");
                    }

                    if (target != null) {
                        MessageUtil.sendMessage(target, "tpa.expired-target", "teleport.",
                                "%player%", requesterName);
                        SoundUtil.playSound(target, "remind");

                        // close the confirmation GUI if they still have it open
                        // schedule on main thread since we might be async
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (target.getOpenInventory().getTopInventory().getHolder() instanceof ConfirmationGUI) {
                                target.closeInventory();
                            }
                        });
                    }

                    return true;
                });
            }
        }.runTaskTimerAsynchronously(plugin, 100L, 100L); // every 5 seconds
    }
}
