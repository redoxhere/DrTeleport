package dev.drkvoid.manager.utils;

import dev.drkvoid.manager.ReTeleport;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

public class SoundUtil {
   private static FileConfiguration soundsConfig;

   public static void playSound(Player player, String soundCategory) {
      playSound(player.getLocation(), soundCategory, player);
   }

   public static void playSound(Location location, String soundCategory) {
      playSound(location, soundCategory, (Player)null);
   }

   private static void playSound(Location location, String soundCategory, Player player) {
      if (soundsConfig == null) {
         soundsConfig = ReTeleport.getInstance().getConfigManager().getSoundsConfig();
      }

      if (soundsConfig == null) {
         ConsoleUtil.warn("sounds.yml is not loaded. Cannot play sound: " + soundCategory);
      } else {
         String soundString = soundsConfig.getString(soundCategory);
         if (soundString != null && !soundString.isEmpty()) {
            String[] parts = soundString.split(":");
            float volume = 1.0F;
            float pitch = 1.0F;

            Sound sound;
            try {
               sound = Sound.valueOf(parts[0].toUpperCase());
               if (parts.length > 1) {
                  volume = Float.parseFloat(parts[1]);
               }

               if (parts.length > 2) {
                  pitch = Float.parseFloat(parts[2]);
               }
            } catch (IllegalArgumentException var9) {
               ConsoleUtil.warn("Invalid sound in sounds.yml: " + soundString);
               return;
            }

            if (player != null) {
               player.playSound(location, sound, volume, pitch);
            } else {
               location.getWorld().playSound(location, sound, volume, pitch);
            }

         }
      }
   }
}
