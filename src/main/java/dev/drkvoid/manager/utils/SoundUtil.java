package dev.drkvoid.manager.utils;

import dev.drkvoid.manager.ReTeleport;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.Locale;

/**
 * Plays configured sound effects from {@code sounds.yml} ({@code SOUND:volume:pitch}).
 */
public class SoundUtil {

    /** Plays a sound category for the target player at their current location. */
    public static void playSound(Player player, String soundCategory) {
        if (player == null) {
            return;
        }
        playSound(player.getLocation(), soundCategory, player);
    }

    /** Plays a sound category at a world location for nearby players. */
    public static void playSound(Location location, String soundCategory) {
        playSound(location, soundCategory, null);
    }

    private static void playSound(Location location, String soundCategory, Player player) {
        if (location == null || soundCategory == null) {
            return;
        }

        // Fetch dynamically so /drteleport reload updates immediately take effect
        FileConfiguration soundsConfig = ReTeleport.getInstance().getConfigManager().getSoundsConfig();
        if (soundsConfig == null) {
            ConsoleUtil.warn("sounds.yml is not loaded. Cannot play sound: " + soundCategory);
            return;
        }

        String soundSpec = soundsConfig.getString(soundCategory);
        if (soundSpec == null || soundSpec.isBlank()) {
            return;
        }

        String[] parts = soundSpec.split(":");
        float volume = 1.0F;
        float pitch = 1.0F;
        Sound sound;

        try {
            sound = Sound.valueOf(parts[0].trim().toUpperCase(Locale.ROOT));
            if (parts.length > 1) {
                volume = Float.parseFloat(parts[1].trim());
            }
            if (parts.length > 2) {
                pitch = Float.parseFloat(parts[2].trim());
            }
        } catch (IllegalArgumentException ignored) {
            ConsoleUtil.warn("Invalid sound in sounds.yml: " + soundSpec);
            return;
        }

        if (player != null) {
            player.playSound(location, sound, volume, pitch);
        } else if (location.getWorld() != null) {
            location.getWorld().playSound(location, sound, volume, pitch);
        }
    }
}
