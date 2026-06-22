package dev.drkvoid.manager.utils;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

public class LocationUtil {
   public static String serialize(Location location) {
      if (location != null && location.getWorld() != null) {
         String var10000 = location.getWorld().getName();
         return var10000 + ":" + location.getX() + ":" + location.getY() + ":" + location.getZ() + ":" + location.getYaw() + ":" + location.getPitch();
      } else {
         return null;
      }
   }

   public static Location deserialize(String serialized) {
      if (serialized != null && !serialized.isEmpty()) {
         String[] parts = serialized.split(":");
         if (parts.length != 6) {
            return null;
         } else {
            World world = Bukkit.getWorld(parts[0]);
            if (world == null) {
               return null;
            } else {
               try {
                  double x = Double.parseDouble(parts[1]);
                  double y = Double.parseDouble(parts[2]);
                  double z = Double.parseDouble(parts[3]);
                  float yaw = Float.parseFloat(parts[4]);
                  float pitch = Float.parseFloat(parts[5]);
                  return new Location(world, x, y, z, yaw, pitch);
               } catch (NumberFormatException var11) {
                  return null;
               }
            }
         }
      } else {
         return null;
      }
   }
}
