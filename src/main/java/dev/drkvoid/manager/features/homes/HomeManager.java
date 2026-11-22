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

public class HomeManager {
    private final Homes main;
    private final Map<String, List<Homes.HomeData>> playerHomes = new HashMap<>();

    public HomeManager(Homes main) {
        this.main = main;
    }

    public String getPlayerIdentifier(Player player) {
        return player.getUniqueId().toString();
    }

    public Set<String> getAllPlayerIdentifiers() {
        return this.playerHomes.keySet();
    }

    public Optional<String> findPlayerIdentifierByName(String name) {
        String lowerName = name.toLowerCase();
        ConfigurationSection signatures = main.plugin.getConfigManager().getSignaturesConfig();

        if (signatures != null) {
            for (String uuidStr : signatures.getKeys(false)) {
                if (signatures.getString(uuidStr, "").equalsIgnoreCase(lowerName)) {
                    return Optional.of(uuidStr);
                }
            }
        }

        if (this.playerHomes.containsKey(lowerName)) {
            return Optional.of(lowerName);
        }
        return Optional.empty();
    }

    public void addHomeExternal(String identifier, String homeName, Location loc) {
        ((List)this.playerHomes.computeIfAbsent(identifier, (k) -> new ArrayList<>())).add(new Homes.HomeData(homeName, identifier, loc, System.currentTimeMillis()));
    }

    public void createHome(Player player, String name) {
        String identifier = this.getPlayerIdentifier(player);
        Homes.HomeData newHome = new Homes.HomeData(name, identifier, player.getLocation(), System.currentTimeMillis());
        ((List)this.playerHomes.computeIfAbsent(identifier, (k) -> new ArrayList<>())).add(newHome);
        MessageUtil.sendMessage(player, "create.success", "homes.", "%name%", name);
        SoundUtil.playSound(player, "success");
        this.saveHomes();
    }

    public void deleteHome(Player player, String name) {
        String identifier = this.getPlayerIdentifier(player);

        this.getHome(identifier, name).ifPresentOrElse(home -> {
            playerHomes.get(identifier).remove(home);
            MessageUtil.sendMessage(player, "delete.success", "homes.", "%name%", name);
            SoundUtil.playSound(player, "success");
            this.saveHomes();
        }, () -> MessageUtil.sendMessage(player, "teleport.not-found", "homes.", "%name%", name));
    }

    public void deleteHome(String identifier, String homeName) {
        this.getHome(identifier, homeName).ifPresent((home) -> {
            ((List)this.playerHomes.get(identifier)).remove(home);
            this.saveHomes();
        });
    }

    public void teleportToHome(Player player, String homeName) {
        String identifier = this.getPlayerIdentifier(player);
        Optional<Homes.HomeData> homeOpt = this.getHome(identifier, homeName);
        if (homeOpt.isPresent()) {
            this.initiateTeleport(player, ((Homes.HomeData)homeOpt.get()).getLocation(), homeName);
        } else {
            MessageUtil.sendMessage(player, "teleport.not-found", "homes.", "%name%", homeName);
        }

    }

    public List<Homes.HomeData> getHomes(Player player) {
        return this.getHomes(this.getPlayerIdentifier(player));
    }

    public List<Homes.HomeData> getHomes(String identifier) {
        return (List)this.playerHomes.getOrDefault(identifier, Collections.emptyList());
    }

    public Optional<Homes.HomeData> getHome(String identifier, String name) {
        return this.getHomes(identifier).stream().filter((home) -> home.getName().equalsIgnoreCase(name)).findFirst();
    }

    public int getHomeLimit(Player player) {
        if (player.hasPermission("drteleport.homes.create.*")) {
            return 14;
        } else {
            for(int i = 14; i >= 1; --i) {
                if (player.hasPermission("drteleport.homes.create." + i)) {
                    return i;
                }
            }

            return main.plugin.getConfig().getInt("homes.default-limit", 2);
        }
    }

    public void initiateTeleport(Player player, Location location, String homeName) {
        if (!main.activeTeleports.containsKey(player.getUniqueId())) {
            int delay = main.plugin.getConfig().getInt("homes.teleport-delay", 5);
            if (delay > 0 && !player.hasPermission("drteleport.homes.bypasscooldown")) {
                main.teleportStartLocations.put(player.getUniqueId(), player.getLocation());
                BukkitTask task = (new BukkitRunnable() {
                    private int timeLeft = delay;

                    public void run() {
                        if (this.timeLeft <= 0) {
                            player.teleport(location);
                            MessageUtil.sendMessage(player, "teleport.success", "homes.", "%name%", homeName);
                            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(""));
                            player.playSound(location, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
                            main.activeTeleports.remove(player.getUniqueId());
                            main.teleportStartLocations.remove(player.getUniqueId());
                            this.cancel();
                        } else {
                            String timerMessage = MessageUtil.getMessage("teleport.timer", "homes.", "%time%", String.valueOf(this.timeLeft));
                            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(timerMessage));
                            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1.0F, 1.0F);
                            --this.timeLeft;
                        }
                    }
                }).runTaskTimer(main.plugin, 0L, 20L);
                main.activeTeleports.put(player.getUniqueId(), task);
            } else {
                player.teleport(location);
                MessageUtil.sendMessage(player, "teleport.success", "homes.", "%name%", homeName);
                player.playSound(location, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
            }
        }
    }

    public void loadHomes() {
        this.playerHomes.clear();
        ConfigurationSection homesDataSection = main.plugin.getConfigManager().getHomesConfig().getConfigurationSection("homes");
        if (homesDataSection != null) {
            for(String identifier : homesDataSection.getKeys(false)) {
                ConfigurationSection playerHomesSection = homesDataSection.getConfigurationSection(identifier);
                if (playerHomesSection != null) {
                    for(String homeName : playerHomesSection.getKeys(false)) {
                        String locationString = playerHomesSection.getString(homeName + ".location");
                        long timestamp = playerHomesSection.getLong(homeName + ".creationTimestamp");
                        Location loc = LocationUtil.deserialize(locationString);
                        if (loc != null) {
                            ((List)this.playerHomes.computeIfAbsent(identifier, (k) -> new ArrayList<>())).add(new Homes.HomeData(homeName, identifier, loc, timestamp));
                        }
                    }
                }
            }

        }
    }

    public void saveHomes() {
        FileConfiguration homesConfig = main.plugin.getConfigManager().getHomesConfig();
        homesConfig.set("homes", (Object)null);

        for(Map.Entry<String, List<Homes.HomeData>> entry : this.playerHomes.entrySet()) {
            String identifier = (String)entry.getKey();

            for(Homes.HomeData home : entry.getValue()) {
                String path = "homes." + identifier + "." + home.getName() + ".";
                homesConfig.set(path + "location", LocationUtil.serialize(home.getLocation()));
                homesConfig.set(path + "creationTimestamp", home.getCreationTimestamp());
            }
        }

        main.plugin.getConfigManager().saveHomesConfig();
    }
}