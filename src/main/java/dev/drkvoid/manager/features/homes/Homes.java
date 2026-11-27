package dev.drkvoid.manager.features.homes;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.MessageUtil;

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
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Core homes feature — commands, events, and admin search flow.
 * Manages /home, /homes, /delhome, /adminhome commands and
 * the teleport warmup + movement cancellation logic.
 */
public class Homes implements CommandExecutor, TabCompleter, Listener {

    final ReTeleport plugin;
    final HomeManager homeManager;

    // admin search state — tracks which admins are typing a player name in chat
    final Set<UUID> adminsInSearch = ConcurrentHashMap.newKeySet();

    // warmup countdown tracking (shared with HomeManager for teleport logic)
    final Map<UUID, BukkitTask> activeTeleports = new ConcurrentHashMap<>();
    final Map<UUID, Location> teleportStartLocations = new ConcurrentHashMap<>();


    public Homes(ReTeleport plugin) {
        this.plugin = plugin;
        this.homeManager = new HomeManager(this);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public HomeManager getHomeManager() {
        return homeManager;
    }


    // ========================================================================
    //  Command routing
    // ========================================================================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used by players.");
            return true;
        }

        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "homes" -> {
                handleHomesCommand(player);
                return true;
            }
            case "home" -> {
                handleHomeCommand(player, args);
                return true;
            }
            case "delhome" -> {
                handleDelHome(player, args);
                return true;
            }
            case "adminhome" -> {
                handleAdminHome(player);
                return true;
            }
            default -> {
                return false;
            }
        }
    }


    // ========================================================================
    //  Tab completion — suggest home names for /home and /delhome
    // ========================================================================

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player)) {
            return Collections.emptyList();
        }

        String cmd = command.getName().toLowerCase(Locale.ROOT);

        if ((cmd.equals("home") || cmd.equals("delhome")) && args.length == 1) {
            String typed = args[0].toLowerCase(Locale.ROOT);
            return homeManager.getHomes(player).stream()
                    .map(HomeData::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed))
                    .collect(Collectors.toList());
        }

        return Collections.emptyList();
    }


    // ========================================================================
    //  Individual command handlers
    // ========================================================================

    /** Opens the homes GUI, or shows a message if the GUI is disabled in config. */
    private void handleHomesCommand(Player player) {
        if (!plugin.getConfig().getBoolean("homes.use-gui", true)) {
            MessageUtil.sendMessage(player, "gui.disabled", "homes.");
            return;
        }

        new MainHomeGUI(player, this).open();
    }

    /** Teleports to a named home, or opens the GUI if no name given. */
    private void handleHomeCommand(Player player, String[] args) {
        if (args.length > 0) {
            homeManager.teleportToHome(player, args[0]);
        } else {
            new MainHomeGUI(player, this).open();
        }
    }

    /** Deletes a home by name. */
    private void handleDelHome(Player player, String[] args) {
        if (args.length == 0) {
            MessageUtil.sendMessage(player, "delete.usage", "homes.");
        } else {
            homeManager.deleteHome(player, args[0]);
        }
    }

    /** Opens the admin player list GUI for browsing other players' homes. */
    private void handleAdminHome(Player player) {
        if (!player.hasPermission("drteleport.homes.admin")) {
            MessageUtil.sendMessage(player, "no-permission", "homes.");
            return;
        }

        List<String> identifiers = new ArrayList<>(homeManager.getAllPlayerIdentifiers());
        new AllPlayersGUI(this, player, identifiers, 0).open();
    }


    // ========================================================================
    //  Event listeners
    // ========================================================================

    /**
     * Handles the admin search flow — when an admin types a player name in chat
     * after clicking the search button in the admin GUI.
     */
    @EventHandler
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();

        if (!adminsInSearch.remove(playerId)) {
            return; // not searching, let normal chat through
        }

        // swallow this chat message — it's a search query, not actual chat
        event.setCancelled(true);
        String searchName = event.getMessage();

        // switch back to main thread for Bukkit API calls
        new BukkitRunnable() {
            @Override
            public void run() {
                if (searchName.equalsIgnoreCase("cancel")) {
                    String msg = plugin.getConfigManager().getGuiHomesConfig()
                            .getString("admin-search.cancelled", "&cSearch cancelled.");
                    player.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + msg));
                    return;
                }

                // try to find the player
                Optional<String> foundId = homeManager.findPlayerIdentifierByName(searchName);
                if (foundId.isPresent()) {
                    String id = foundId.get();
                    List<HomeData> homes = homeManager.getHomes(id);
                    new AdminHomesListGUI(Homes.this, player, id, searchName, homes, 0).open();
                } else {
                    String msg = plugin.getConfigManager().getGuiHomesConfig()
                            .getString("admin-search.not-found", "&cPlayer %name% not found.");
                    player.sendMessage(MessageUtil.color(
                            MessageUtil.getPrefix() + msg.replace("%name%", searchName)));
                }
            }
        }.runTask(plugin);
    }

    /** Cancel warmup if the player moves (block-level, not just head rotation). */
    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();

        if (!activeTeleports.containsKey(playerId)) {
            return; // not mid-countdown
        }

        Location startLoc = teleportStartLocations.get(playerId);
        Location to = event.getTo();

        // shouldn't be null, but just in case
        if (startLoc == null || to == null) {
            return;
        }

        // only cancel if they moved to a different block (ignore head rotation)
        boolean movedBlock = startLoc.getBlockX() != to.getBlockX()
                || startLoc.getBlockY() != to.getBlockY()
                || startLoc.getBlockZ() != to.getBlockZ();

        if (movedBlock) {
            BukkitTask task = activeTeleports.remove(playerId);
            if (task != null) {
                task.cancel();
            }
            cleanupWarmup(player);
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
            MessageUtil.sendMessage(player, "teleport.cancelled-move", "homes.");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0F, 1.0F);
        }
    }

    /** Clean up state and running warmup tasks when a player logs off. */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();

        adminsInSearch.remove(playerId);

        BukkitTask warmup = activeTeleports.remove(playerId);
        if (warmup != null) {
            warmup.cancel();
        }
        teleportStartLocations.remove(playerId);
    }


    // ========================================================================
    //  Warmup cleanup helper (used by HomeManager and event handler)
    // ========================================================================

    /** Removes warmup tracking data for a player (after tp or cancel). */
    void cleanupWarmup(Player player) {
        activeTeleports.remove(player.getUniqueId());
        teleportStartLocations.remove(player.getUniqueId());
    }
}
