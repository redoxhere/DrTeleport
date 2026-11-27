package dev.drkvoid.manager.features.homes;

import dev.drkvoid.manager.utils.LocationUtil;
import dev.drkvoid.manager.utils.MessageUtil;
import dev.drkvoid.manager.utils.SoundUtil;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/**
 * Persistence and business logic for player homes.
 * Handles CRUD operations, teleportation with warmup, and YAML save/load.
 */
public class HomeManager {

    private final Homes homes;

    // keyed by player identifier (UUID string) → list of their homes
    private final Map<String, List<HomeData>> playerHomes = new HashMap<>();


    public HomeManager(Homes homes) {
        this.homes = homes;
    }


    // ========================================================================
    //  Player identity helpers
    // ========================================================================

    /** We use UUID strings as the identifier — stable across name changes. */
    public String getPlayerIdentifier(Player player) {
        return player.getUniqueId().toString();
    }

    /** All identifiers that have at least one home saved. */
    public Set<String> getAllPlayerIdentifiers() {
        return playerHomes.keySet();
    }

    /**
     * Looks up a player identifier by name. Checks the signatures config first
     * (which maps UUID → last known name), then falls back to checking if the
     * name itself is a key in the homes map (for legacy/imported data).
     */
    public Optional<String> findPlayerIdentifierByName(String name) {
        String lowerName = name.toLowerCase(Locale.ROOT);
        ConfigurationSection signatures = homes.plugin.getConfigManager().getSignaturesConfig();

        // try signatures file (uuid → name mapping)
        if (signatures != null) {
            for (String uuidStr : signatures.getKeys(false)) {
                if (signatures.getString(uuidStr, "").equalsIgnoreCase(lowerName)) {
                    return Optional.of(uuidStr);
                }
            }
        }

        // fallback: maybe the identifier itself is a name (imported data)
        if (playerHomes.containsKey(lowerName)) {
            return Optional.of(lowerName);
        }

        return Optional.empty();
    }


    // ========================================================================
    //  Home CRUD
    // ========================================================================

    /** Creates a home and immediately saves to disk. Notifies the player. */
    public void createHome(Player player, String name) {
        String id = getPlayerIdentifier(player);
        HomeData home = new HomeData(name, id, player.getLocation(), System.currentTimeMillis());

        getOrCreateHomeList(id).add(home);

        MessageUtil.sendMessage(player, "create.success", "homes.", "%name%", name);
        SoundUtil.playSound(player, "success");
        saveHomes();
    }

    /** Adds a home without player notification — used by importers. */
    public void addHomeExternal(String identifier, String homeName, Location location) {
        HomeData home = new HomeData(homeName, identifier, location, System.currentTimeMillis());
        getOrCreateHomeList(identifier).add(home);
    }

    /** Deletes a home by player command. Notifies the player. */
    public void deleteHome(Player player, String name) {
        String id = getPlayerIdentifier(player);
        Optional<HomeData> found = getHome(id, name);

        if (found.isPresent()) {
            playerHomes.get(id).remove(found.get());
            MessageUtil.sendMessage(player, "delete.success", "homes.", "%name%", name);
            SoundUtil.playSound(player, "success");
            saveHomes();
        } else {
            MessageUtil.sendMessage(player, "teleport.not-found", "homes.", "%name%", name);
        }
    }

    /** Deletes a home by identifier — used by admin commands (no player notification). */
    public void deleteHome(String identifier, String homeName) {
        getHome(identifier, homeName).ifPresent(home -> {
            List<HomeData> list = playerHomes.get(identifier);
            if (list != null) {
                list.remove(home);
            }
            saveHomes();
        });
    }


    // ========================================================================
    //  Home lookup
    // ========================================================================

    public List<HomeData> getHomes(Player player) {
        return getHomes(getPlayerIdentifier(player));
    }

    public List<HomeData> getHomes(String identifier) {
        return playerHomes.getOrDefault(identifier, Collections.emptyList());
    }

    public Optional<HomeData> getHome(String identifier, String name) {
        return getHomes(identifier).stream()
                .filter(home -> home.getName().equalsIgnoreCase(name))
                .findFirst();
    }

    /**
     * Figures out how many homes this player is allowed to have.
     * Checks for wildcard perm first, then numbered perms (highest wins),
     * falls back to config default.
     */
    public int getHomeLimit(Player player) {
        if (player.hasPermission("drteleport.homes.create.*")) {
            return 14; // hard max
        }

        // check from highest to lowest so we find the best perm first
        for (int i = 14; i >= 1; i--) {
            if (player.hasPermission("drteleport.homes.create." + i)) {
                return i;
            }
        }

        return homes.plugin.getConfig().getInt("homes.default-limit", 2);
    }


    // ========================================================================
    //  Teleportation with warmup countdown
    // ========================================================================

    /** Teleports a player to a home by name. */
    public void teleportToHome(Player player, String homeName) {
        String id = getPlayerIdentifier(player);
        Optional<HomeData> found = getHome(id, homeName);

        if (found.isPresent()) {
            initiateTeleport(player, found.get().getLocation(), homeName);
        } else {
            MessageUtil.sendMessage(player, "teleport.not-found", "homes.", "%name%", homeName);
        }
    }

    /**
     * Starts a teleport, with an optional warmup countdown.
     * During the countdown, moving cancels it (handled by Homes.onPlayerMove).
     */
    public void initiateTeleport(Player player, Location destination, String homeName) {
        UUID playerId = player.getUniqueId();

        // don't stack teleports
        if (homes.activeTeleports.containsKey(playerId)) {
            return;
        }

        int delay = homes.plugin.getConfig().getInt("homes.teleport-delay", 5);
        boolean canSkipDelay = player.hasPermission("drteleport.homes.bypasscooldown");

        if (delay <= 0 || canSkipDelay) {
            // instant teleport
            performTeleport(player, destination, homeName);
            return;
        }

        // save starting position for movement detection
        homes.teleportStartLocations.put(playerId, player.getLocation());

        // countdown task — ticks once per second
        BukkitTask task = new BukkitRunnable() {
            int secondsLeft = delay;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    homes.cleanupWarmup(player);
                    cancel();
                    return;
                }

                if (secondsLeft <= 0) {
                    // time's up — go!
                    performTeleport(player, destination, homeName);
                    homes.cleanupWarmup(player);
                    cancel();
                    return;
                }

                // show timer on action bar
                String msg = MessageUtil.getMessage("teleport.timer", "homes.",
                        "%time%", String.valueOf(secondsLeft));
                player.spigot().sendMessage(ChatMessageType.ACTION_BAR,
                        TextComponent.fromLegacyText(msg));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1.0F, 1.0F);
                secondsLeft--;
            }
        }.runTaskTimer(homes.plugin, 0L, 20L);

        homes.activeTeleports.put(playerId, task);
    }

    /** Actually moves the player and plays the teleport sound. */
    private void performTeleport(Player player, Location destination, String homeName) {
        player.teleport(destination);
        player.playSound(destination, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
        MessageUtil.sendMessage(player, "teleport.success", "homes.", "%name%", homeName);
        // clear action bar countdown
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
    }


    // ========================================================================
    //  YAML persistence
    // ========================================================================

    /** Loads all homes from playerdata/homes.yml into memory. */
    public void loadHomes() {
        playerHomes.clear();

        ConfigurationSection homesSection = homes.plugin.getConfigManager()
                .getHomesConfig().getConfigurationSection("homes");
        if (homesSection == null) {
            return; // no homes saved yet
        }

        for (String identifier : homesSection.getKeys(false)) {
            ConfigurationSection playerSection = homesSection.getConfigurationSection(identifier);
            if (playerSection == null) {
                continue;
            }

            for (String homeName : playerSection.getKeys(false)) {
                String locationStr = playerSection.getString(homeName + ".location");
                long timestamp = playerSection.getLong(homeName + ".creationTimestamp");
                Location loc = LocationUtil.deserialize(locationStr);

                if (loc != null) {
                    getOrCreateHomeList(identifier).add(
                            new HomeData(homeName, identifier, loc, timestamp)
                    );
                }
            }
        }
    }

    /** Writes all homes from memory to playerdata/homes.yml. */
    public void saveHomes() {
        FileConfiguration config = homes.plugin.getConfigManager().getHomesConfig();

        // wipe the section and rewrite everything
        config.set("homes", null);

        for (Map.Entry<String, List<HomeData>> entry : playerHomes.entrySet()) {
            String identifier = entry.getKey();

            for (HomeData home : entry.getValue()) {
                String basePath = "homes." + identifier + "." + home.getName() + ".";
                config.set(basePath + "location", LocationUtil.serialize(home.getLocation()));
                config.set(basePath + "creationTimestamp", home.getCreationTimestamp());
            }
        }

        homes.plugin.getConfigManager().saveHomesConfig();
    }


    // ========================================================================
    //  Internal helpers
    // ========================================================================

    /** Gets or creates the home list for a player identifier. */
    private List<HomeData> getOrCreateHomeList(String identifier) {
        return playerHomes.computeIfAbsent(identifier, k -> new ArrayList<>());
    }
}