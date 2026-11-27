package dev.drkvoid.manager.features.warps;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.managers.DynamicCommandRegistrar;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;

import org.bukkit.Location;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Core warps feature — commands, chat setup/password flows, and teleport warmups.
 * Manages /warp, /warps, /setwarp, and /delwarp.
 */
public class Warps implements CommandExecutor, TabCompleter, Listener {

    static final int ITEMS_PER_PAGE = 28;

    final ReTeleport plugin;
    final WarpManager warpManager;
    private final DynamicCommandRegistrar commandRegistrar;

    // chat-flow tracking (accessed from async chat event + main thread)
    final Set<UUID> playersInSetup = ConcurrentHashMap.newKeySet();
    final Map<UUID, WarpData> playersEnteringPassword = new ConcurrentHashMap<>();

    // warmup countdown tracking (shared with WarpManager)
    final Map<UUID, BukkitTask> activeTeleports = new ConcurrentHashMap<>();
    final Map<UUID, Location> teleportStartLocations = new ConcurrentHashMap<>();

    /** Optional modifiers parsed from /setwarp or interactive warp setup chat. */
    private record WarpOptions(String password, String description, String aliasCommand) {}


    public Warps(ReTeleport plugin) {
        this.plugin = plugin;
        this.commandRegistrar = new DynamicCommandRegistrar(plugin);
        this.warpManager = new WarpManager(this);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public DynamicCommandRegistrar getCommandRegistrar() {
        return commandRegistrar;
    }

    public WarpManager getWarpManager() {
        return warpManager;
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
            case "warps", "warp" -> {
                handleWarpCommand(player, args);
                return true;
            }
            case "setwarp" -> {
                handleSetWarpCommand(player, args);
                return true;
            }
            case "delwarp" -> {
                handleDelWarpCommand(player, args);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private void handleWarpCommand(Player player, String[] args) {
        if (args.length > 0) {
            warpManager.teleportToWarp(player, args[0], null);
            return;
        }

        if (!plugin.getConfig().getBoolean("warps.use-gui", true)) {
            MessageUtil.sendMessage(player, "gui.disabled", "warps.");
            return;
        }

        new MainWarpGUI(this, player).open();
    }

    private void handleSetWarpCommand(Player player, String[] args) {
        if (args.length == 0) {
            MessageUtil.sendMessage(player, "create.usage", "warps.");
            return;
        }

        String warpName = args[0];
        String rawOptions = args.length > 1
                ? String.join(" ", Arrays.copyOfRange(args, 1, args.length))
                : "";
        WarpOptions options = parseWarpOptions(rawOptions);

        warpManager.createWarp(player, warpName, options.password(), options.description(), options.aliasCommand());
    }

    private void handleDelWarpCommand(Player player, String[] args) {
        if (args.length == 0) {
            MessageUtil.sendMessage(player, "delete.usage", "warps.");
            return;
        }

        warpManager.deleteWarp(player, args[0]);
    }


    // ========================================================================
    //  Tab completion
    // ========================================================================

    @Override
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

                return warpManager.getAllWarps().stream()
                        .filter(warp -> player.hasPermission("drteleport.warps.*")
                                || warpManager.isOwner(player, warp))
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
                if (args.length <= 1) {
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
            default -> {
                return Collections.emptyList();
            }
        }
    }


    // ========================================================================
    //  Event listeners
    // ========================================================================

    /** Routes chat input when a player is naming a new warp or entering a warp password. */
    @EventHandler
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        String message = event.getMessage();

        if (playersInSetup.remove(playerId)) {
            event.setCancelled(true);
            handleSetupChat(player, message);
            return;
        }

        WarpData pendingWarp = playersEnteringPassword.remove(playerId);
        if (pendingWarp != null) {
            event.setCancelled(true);
            handlePasswordChat(player, pendingWarp, message);
        }
    }

    private void handleSetupChat(Player player, String message) {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline()) {
                    return;
                }

                if (message.equalsIgnoreCase("cancel")) {
                    MessageUtil.sendMessage(player, "create.cancelled", "warps.");
                } else {
                    String trimmed = message.trim();
                    int firstSpace = trimmed.indexOf(' ');
                    String warpName = (firstSpace == -1) ? trimmed : trimmed.substring(0, firstSpace);
                    String rawOptions = (firstSpace == -1) ? "" : trimmed.substring(firstSpace + 1).trim();
                    WarpOptions options = parseWarpOptions(rawOptions);

                    warpManager.createWarp(
                            player, warpName, options.password(), options.description(), options.aliasCommand());
                }

                if (plugin.getConfig().getBoolean("warps.use-gui", true)) {
                    new MainWarpGUI(Warps.this, player).open();
                }
            }
        }.runTask(plugin);
    }

    private void handlePasswordChat(Player player, WarpData warp, String message) {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline()) {
                    return;
                }

                if (message.equalsIgnoreCase("cancel")) {
                    MessageUtil.sendMessage(player, "password.cancelled", "warps.");
                    if (plugin.getConfig().getBoolean("warps.use-gui", true)) {
                        new AllWarpsGUI(Warps.this, player, warpManager.getAllWarps(), 0).open();
                    }
                    return;
                }

                warpManager.teleportToWarp(player, warp.getName(), message);
            }
        }.runTask(plugin);
    }

    /** Cancel warmup if the player moves to a different block (ignores head rotation). */
    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();

        if (!activeTeleports.containsKey(playerId)) {
            return;
        }

        Location startLoc = teleportStartLocations.get(playerId);
        Location to = event.getTo();
        if (startLoc == null || to == null) {
            return;
        }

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
            MessageUtil.sendMessage(player, "teleport.cancelled-move", "warps.");
            SoundUtil.playSound(player, "error");
        }
    }

    /** Clean up chat state and running warmup tasks when a player logs off. */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();

        playersInSetup.remove(playerId);
        playersEnteringPassword.remove(playerId);

        BukkitTask warmup = activeTeleports.remove(playerId);
        if (warmup != null) {
            warmup.cancel();
        }
        teleportStartLocations.remove(playerId);
    }


    // ========================================================================
    //  Shared helpers (used across warps package)
    // ========================================================================

    /** Removes warmup tracking data for a player (after teleport or cancel). */
    void cleanupWarmup(Player player) {
        activeTeleports.remove(player.getUniqueId());
        teleportStartLocations.remove(player.getUniqueId());
    }

    /** Formats paginated warp list titles with current/total page numbers. */
    static String getFormattedTitle(ReTeleport plugin, String configKey, int page, int totalItems) {
        String titleRaw = plugin.getConfigManager().getGuiWarpsConfig()
                .getString(configKey, "&8Warps &8(%page%/%maxpage%)");
        int maxPage = Math.max(1, (int) Math.ceil((double) totalItems / ITEMS_PER_PAGE));

        String title = titleRaw
                .replace("%page%", String.valueOf(page + 1))
                .replace("%maxpage%", String.valueOf(maxPage));

        return MessageUtil.color(title);
    }

    /** Keeps page index in valid range after an item deletion refreshes the list. */
    static int clampPage(int page, int totalItems) {
        int maxPageIndex = totalItems <= 0 ? 0 : (totalItems - 1) / ITEMS_PER_PAGE;
        return Math.max(0, Math.min(page, maxPageIndex));
    }

    /**
     * Parses inline warp modifiers: pass:&lt;pw&gt;, alias:&lt;cmd&gt;, and multi-word desc:&lt;text&gt;.
     * Words following desc: belong to the description until another modifier key is encountered.
     */
    private static WarpOptions parseWarpOptions(String rawOptions) {
        if (rawOptions == null || rawOptions.isBlank()) {
            return new WarpOptions(null, null, null);
        }

        String password = null;
        String description = null;
        String aliasCommand = null;
        StringBuilder descBuilder = null;

        for (String part : rawOptions.trim().split("\\s+")) {
            String lower = part.toLowerCase(Locale.ROOT);

            if (lower.startsWith("pass:")) {
                if (descBuilder != null) {
                    description = nonBlankOrNull(descBuilder.toString());
                    descBuilder = null;
                }
                password = nonBlankOrNull(part.substring(5));
            } else if (lower.startsWith("alias:")) {
                if (descBuilder != null) {
                    description = nonBlankOrNull(descBuilder.toString());
                    descBuilder = null;
                }
                aliasCommand = nonBlankOrNull(part.substring(6));
            } else if (lower.startsWith("desc:")) {
                if (descBuilder != null) {
                    description = nonBlankOrNull(descBuilder.toString());
                }
                descBuilder = new StringBuilder(part.substring(5));
            } else if (descBuilder != null) {
                descBuilder.append(' ').append(part);
            }
        }

        if (descBuilder != null) {
            description = nonBlankOrNull(descBuilder.toString());
        }

        return new WarpOptions(password, description, aliasCommand);
    }

    private static String nonBlankOrNull(String value) {
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
