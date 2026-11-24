package dev.drkvoid.manager.utils;

import com.earth2me.essentials.Essentials;
import com.earth2me.essentials.User;
import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.features.homes.Homes;
import dev.drkvoid.manager.features.warps.Warps;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;

public class EssentialsImporter {
   public static int importHomes(ReTeleport plugin) {
      Plugin essPlugin = Bukkit.getPluginManager().getPlugin("Essentials");
      if (!(essPlugin instanceof Essentials ess)) {
         ConsoleUtil.warn("EssentialsX is not loaded! Cannot import homes via API.");
         return 0;
      } else {
         Homes homesFeature = plugin.getHomesFeature();
         if (homesFeature == null) {
            ConsoleUtil.warn("Homes feature is disabled in DrTeleport. Cannot import.");
            return 0;
         } else {
            int count = 0;

            for(UUID uuid : ess.getUserMap().getAllUniqueUsers()) {
               User user = ess.getUser(uuid);
               if (user != null) {
                  for(String homeName : user.getHomes()) {
                     try {
                        Location loc = user.getHome(homeName);
                        if (loc != null) {
                           String uuidStr = uuid.toString();
                           if (homesFeature.getHomeManager().getHome(uuidStr, homeName).isEmpty()) {
                              homesFeature.getHomeManager().addHomeExternal(uuidStr, homeName, loc);
                              ++count;
                           }
                        }
                     } catch (Exception var12) {
                     }
                  }
               }
            }

            homesFeature.getHomeManager().saveHomes();
            return count;
         }
      }
   }

   public static int importWarps(ReTeleport plugin) {
      Plugin essPlugin = Bukkit.getPluginManager().getPlugin("Essentials");
      if (!(essPlugin instanceof Essentials ess)) {
         ConsoleUtil.warn("EssentialsX is not loaded! Cannot import warps via API.");
         return 0;
      } else {
         Warps warpsFeature = plugin.getWarpsFeature();
         if (warpsFeature == null) {
            ConsoleUtil.warn("Warps feature is disabled in DrTeleport. Cannot import.");
            return 0;
         } else {
            int count = 0;

            for(String warpName : ess.getWarps().getList()) {
               try {
                  Location loc = ess.getWarps().getWarp(warpName);
                  if (loc != null && warpsFeature.getWarpManager().getWarp(warpName).isEmpty()) {
                     String adminUuid = "00000000-0000-0000-0000-000000000000";
                     warpsFeature.getWarpManager().addWarpExternal(warpName, adminUuid, "Server", loc);
                     ++count;
                  }
               } catch (Exception e) {
                  plugin.getLogger().log(Level.WARNING, "Failed to import warp " + warpName, e);
               }
            }

            warpsFeature.getWarpManager().saveWarps();
            return count;
         }
      }
   }
}
