package dev.drkvoid.manager.features.others;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;
import dev.drkvoid.manager.utils.assets.SafeTP;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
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
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Handles random teleportation (/rtp): argument parsing, cooldowns,
 * staggered safe-location searching, warmup countdowns, and move cancellation.
 */
public class RandomTeleport implements CommandExecutor, TabCompleter, Listener {

    private static final int DEFAULT_RADIUS = 5000;
    private static final int MAX_SEARCH_ATTEMPTS = 20;
    private static final int ATTEMPTS_PER_TICK = 2;

    private final ReTeleport plugin;

    // --- cooldown & active-state tracking ---
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();
    private final Set<UUID> searchingPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, BukkitTask> activeTeleports = new ConcurrentHashMap<>();
    private final Map<UUID, Location> teleportStartLocations = new ConcurrentHashMap<>();

    /** Parsed search bounds for a target world. */
    private record SearchBounds(int centerX, int centerZ, int radius, boolean ignoreBorder) {}


    public RandomTeleport(ReTeleport plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }


    // ========================================================================
    //  Command routing
    // ========================================================================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("drteleport.rtp")) {
            MessageUtil.sendMessage(sender, "no-permission", "rtp.");
            return true;
        }

        // Parse /rtp, /rtp world <world>, or /rtp world <world> player <player>
        World world;
        Player target;

        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§cUsage: /rtp world <world> [player]");
                return true;
            }
            target = player;
            world = resolveDefaultWorld(player);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("world")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§cUsage: /rtp world <world> [player]");
                return true;
            }
            target = player;
            world = Bukkit.getWorld(args[1]);
        } else if (args.length == 4
                && args[0].equalsIgnoreCase("world")
                && args[2].equalsIgnoreCase("player")) {
            if (!sender.hasPermission("drteleport.rtp.others")) {
                MessageUtil.sendMessage(sender, "no-permission", "rtp.");
                return true;
            }
            world = Bukkit.getWorld(args[1]);
            target = Bukkit.getPlayer(args[3]);
            if (target == null) {
                MessageUtil.sendMessage(sender, "player-not-found", "rtp.", "%player%", args[3]);
                return true;
            }
        } else {
            MessageUtil.sendMessage(sender, "usage", "rtp.");
            return true;
        }

        if (world == null) {
            String worldName = args.length > 1 ? args[1] : "unknown";
            MessageUtil.sendMessage(sender, "invalid-world", "rtp.", "%world%", worldName);
            return true;
        }

        if (!hasWorldPermission(sender, world)) {
            MessageUtil.sendMessage(sender, "no-world-permission", "rtp.", "%world%", world.getName());
            return true;
        }

        UUID targetId = target.getUniqueId();
        if (searchingPlayers.contains(targetId) || activeTeleports.containsKey(targetId)) {
            MessageUtil.sendMessage(sender, "teleport.already-teleporting", "rtp.");
            return true;
        }

        // Only charge cooldown when a player RTPs themselves without bypass permission
        boolean applyCooldown = sender instanceof Player
                && target.equals(sender)
                && !sender.hasPermission("drteleport.rtp.bypasscooldown");

        if (applyCooldown && isOnCooldown(sender, targetId)) {
            return true;
        }

        if (applyCooldown) {
            cooldowns.put(targetId, System.currentTimeMillis());
        }

        startSafeLocationSearch(target, world, applyCooldown);
        return true;
    }

    private World resolveDefaultWorld(Player player) {
        String defaultWorldName = plugin.getConfig().getString("rtp.default-world", "world");
        World world = Bukkit.getWorld(defaultWorldName);
        return world != null ? world : player.getWorld();
    }

    private boolean hasWorldPermission(CommandSender sender, World world) {
        return sender.hasPermission("drteleport.rtp.world.*")
                || sender.hasPermission("drteleport.rtp.world." + world.getName());
    }

    /**
     * Checks whether the player still has an active RTP cooldown and notifies them if so.
     *
     * @return true if the player is blocked by cooldown
     */
    private boolean isOnCooldown(CommandSender sender, UUID playerId) {
        Long lastUsed = cooldowns.get(playerId);
        if (lastUsed == null) {
            return false;
        }

        long cooldownMs = plugin.getConfig().getLong("rtp.cooldown", 60L) * 1000L;
        long remainingMs = (lastUsed + cooldownMs) - System.currentTimeMillis();
        if (remainingMs <= 0L) {
            return false;
        }

        // +1 so the final second displays "1s" instead of "0s"
        String secondsLeft = String.valueOf(remainingMs / 1000L + 1L);
        MessageUtil.sendMessage(sender, "cooldown", "rtp.", "%time%", secondsLeft);
        return true;
    }


    // ========================================================================
    //  Tab completion
    // ========================================================================

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("drteleport.rtp")) {
            return Collections.emptyList();
        }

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
                    .filter(world -> hasWorldPermission(sender, world))
                    .map(World::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(input))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        }

        if (args.length == 3 && sender.hasPermission("drteleport.rtp.others")) {
            return "player".startsWith(args[2].toLowerCase(Locale.ROOT))
                    ? List.of("player")
                    : Collections.emptyList();
        }

        if (args.length == 4
                && args[2].equalsIgnoreCase("player")
                && sender.hasPermission("drteleport.rtp.others")) {
            String input = args[3].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(input))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        }

        return Collections.emptyList();
    }


    // ========================================================================
    //  Safe-location search (staggered on main thread for Bukkit API safety)
    // ========================================================================

    /**
     * Searches up to MAX_SEARCH_ATTEMPTS candidate coordinates spread across ticks.
     * Running chunk/block lookups in small main-thread batches avoids both TPS spikes
     * and Spigot/Paper async chunk-access exceptions.
     */
    private void startSafeLocationSearch(Player player, World world, boolean refundCooldownOnFail) {
        UUID playerId = player.getUniqueId();
        searchingPlayers.add(playerId);

        MessageUtil.sendMessage(player, "searching", "rtp.");
        SoundUtil.playSound(player, "gui_click");

        SearchBounds bounds = resolveSearchBounds(world);

        new BukkitRunnable() {
            int attemptsUsed = 0;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    searchingPlayers.remove(playerId);
                    if (refundCooldownOnFail) {
                        cooldowns.remove(playerId);
                    }
                    cancel();
                    return;
                }

                for (int i = 0; i < ATTEMPTS_PER_TICK && attemptsUsed < MAX_SEARCH_ATTEMPTS; i++) {
                    attemptsUsed++;
                    Location candidate = sampleCandidateLocation(world, bounds);
                    if (candidate != null) {
                        searchingPlayers.remove(playerId);
                        cancel();
                        initiateTeleportTimer(player, candidate, world);
                        return;
                    }
                }

                if (attemptsUsed >= MAX_SEARCH_ATTEMPTS) {
                    searchingPlayers.remove(playerId);
                    if (refundCooldownOnFail) {
                        cooldowns.remove(playerId);
                    }
                    MessageUtil.sendMessage(player, "failed", "rtp.");
                    SoundUtil.playSound(player, "error");
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** Resolves center and radius from world config while respecting the world border when enabled. */
    private SearchBounds resolveSearchBounds(World world) {
        ConfigurationSection worldConfig = plugin.getConfig()
                .getConfigurationSection("rtp.worlds." + world.getName());

        int radius = DEFAULT_RADIUS;
        int centerX = 0;
        int centerZ = 0;

        if (worldConfig != null) {
            radius = worldConfig.getInt("radius", DEFAULT_RADIUS);
            centerX = worldConfig.getInt("center-x", 0);
            centerZ = worldConfig.getInt("center-z", 0);
        }

        boolean ignoreBorder = plugin.getConfig().getBoolean("rtp.ignore-worldborder", false);
        int borderRadius = (int) (world.getWorldBorder().getSize() / 2.0);

        if (!ignoreBorder && borderRadius > 0 && radius > borderRadius) {
            radius = borderRadius;
            // Re-center on the border if no custom center was provided or the custom center lies outside it
            if (worldConfig == null || !world.getWorldBorder().isInside(new Location(world, centerX, 64.0, centerZ))) {
                Location borderCenter = world.getWorldBorder().getCenter();
                centerX = (int) borderCenter.getX();
                centerZ = (int) borderCenter.getZ();
            }
        }

        return new SearchBounds(centerX, centerZ, Math.max(1, radius), ignoreBorder);
    }

    /** Picks a random (x, z) within bounds and finds a safe standing position there, if any. */
    private Location sampleCandidateLocation(World world, SearchBounds bounds) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int x = rng.nextInt(bounds.centerX() - bounds.radius(), bounds.centerX() + bounds.radius() + 1);
        int z = rng.nextInt(bounds.centerZ() - bounds.radius(), bounds.centerZ() + bounds.radius() + 1);

        if (!bounds.ignoreBorder() && !world.getWorldBorder().isInside(new Location(world, x, 64.0, z))) {
            return null;
        }

        if (world.getEnvironment() == World.Environment.NETHER) {
            return findNetherStandingLocation(world, x, z);
        }

        int surfaceY = world.getHighestBlockYAt(x, z);
        Location candidate = new Location(world, x + 0.5, surfaceY + 1.0, z + 0.5);
        return isRtpSafe(candidate) ? candidate : null;
    }

    /**
     * Scans below the Nether bedrock roof (y = 120 down to 32) instead of using
     * getHighestBlockYAt, which would always land on top of the Nether ceiling.
     */
    private Location findNetherStandingLocation(World world, int x, int z) {
        for (int y = 120; y >= 32; y--) {
            Location candidate = new Location(world, x + 0.5, y, z + 0.5);
            if (isRtpSafe(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /** Checks SafeTP rules and also rejects dangerous floor blocks like magma or cacti. */
    private boolean isRtpSafe(Location location) {
        if (!SafeTP.isSafe(location)) {
            return false;
        }

        Block floor = location.clone().subtract(0.0, 1.0, 0.0).getBlock();
        Material floorType = floor.getType();

        return floorType != Material.MAGMA_BLOCK
                && floorType != Material.CACTUS
                && floorType != Material.CAMPFIRE
                && !Tag.CAMPFIRES.isTagged(floorType)
                && floorType != Material.POWDER_SNOW;
    }


    // ========================================================================
    //  Warmup countdown & teleport execution
    // ========================================================================

    private void initiateTeleportTimer(Player player, Location destination, World world) {
        int delay = plugin.getConfig().getInt("rtp.delay", 5);
        if (delay <= 0 || player.hasPermission("drteleport.rtp.bypassdelay")) {
            completeTeleport(player, destination, world);
            return;
        }

        UUID playerId = player.getUniqueId();
        teleportStartLocations.put(playerId, player.getLocation());
        SoundUtil.playSound(player, "teleport_initiated");

        BukkitTask task = new BukkitRunnable() {
            int secondsLeft = delay;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    cleanupWarmup(playerId);
                    cancel();
                    return;
                }

                if (secondsLeft <= 0) {
                    completeTeleport(player, destination, world);
                    cleanupWarmup(playerId);
                    cancel();
                    return;
                }

                String timerMsg = MessageUtil.getMessage("teleport.timer", "rtp.",
                        "%time%", String.valueOf(secondsLeft));
                player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(timerMsg));
                SoundUtil.playSound(player, "tick");
                secondsLeft--;
            }
        }.runTaskTimer(plugin, 0L, 20L);

        activeTeleports.put(playerId, task);
    }

    private void completeTeleport(Player player, Location location, World world) {
        player.teleport(location);
        MessageUtil.sendMessage(player, "success", "rtp.",
                "%x%", String.valueOf(location.getBlockX()),
                "%z%", String.valueOf(location.getBlockZ()),
                "%world%", world.getName());
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
        SoundUtil.playSound(player, "success");
    }

    private void cleanupWarmup(UUID playerId) {
        activeTeleports.remove(playerId);
        teleportStartLocations.remove(playerId);
    }


    // ========================================================================
    //  Event listeners
    // ========================================================================

    /** Cancel warmup if the player steps onto a different block (ignores head rotation). */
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
            cleanupWarmup(playerId);
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
            MessageUtil.sendMessage(player, "teleport.cancelled-move", "rtp.");
            SoundUtil.playSound(player, "error");
        }
    }

    /** Clean up searching and warmup state when a player logs off. */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        searchingPlayers.remove(playerId);

        BukkitTask warmup = activeTeleports.remove(playerId);
        if (warmup != null) {
            warmup.cancel();
        }
        teleportStartLocations.remove(playerId);
    }
}
