package dev.drkvoid.manager.utils;

import com.earth2me.essentials.Essentials;
import com.earth2me.essentials.User;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.features.homes.Homes;
import dev.drkvoid.manager.features.warps.Warps;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;

import java.util.UUID;
import java.util.logging.Level;

/**
 * One-way importer that copies saved homes and warps from EssentialsX without overwriting existing entries.
 */
public class EssentialsImporter {

    private static final String SERVER_ADMIN_UUID = "00000000-0000-0000-0000-000000000000";


    // ========================================================================
    //  Homes import
    // ========================================================================

    /** Imports all missing player homes from EssentialsX and saves homes.yml. */
    public static int importHomes(ReTeleport plugin) {
        Essentials ess = resolveEssentials();
        if (ess == null) {
            ConsoleUtil.warn("EssentialsX is not loaded! Cannot import homes via API.");
            return 0;
        }

        Homes homesFeature = plugin.getHomesFeature();
        if (homesFeature == null) {
            ConsoleUtil.warn("Homes feature is disabled in DrTeleport. Cannot import.");
            return 0;
        }

        int imported = 0;

        for (UUID uuid : ess.getUserMap().getAllUniqueUsers()) {
            User user = ess.getUser(uuid);
            if (user == null) {
                continue;
            }

            String uuidStr = uuid.toString();
            for (String homeName : user.getHomes()) {
                try {
                    Location loc = user.getHome(homeName);
                    if (loc != null && homesFeature.getHomeManager().getHome(uuidStr, homeName).isEmpty()) {
                        homesFeature.getHomeManager().addHomeExternal(uuidStr, homeName, loc);
                        imported++;
                    }
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING,
                            "Failed to import home '" + homeName + "' for user " + uuidStr, e);
                }
            }
        }

        homesFeature.getHomeManager().saveHomes();
        return imported;
    }


    // ========================================================================
    //  Warps import
    // ========================================================================

    /** Imports all missing warps from EssentialsX as server warps and saves warps.yml. */
    public static int importWarps(ReTeleport plugin) {
        Essentials ess = resolveEssentials();
        if (ess == null) {
            ConsoleUtil.warn("EssentialsX is not loaded! Cannot import warps via API.");
            return 0;
        }

        Warps warpsFeature = plugin.getWarpsFeature();
        if (warpsFeature == null) {
            ConsoleUtil.warn("Warps feature is disabled in DrTeleport. Cannot import.");
            return 0;
        }

        int imported = 0;

        for (String warpName : ess.getWarps().getList()) {
            try {
                Location loc = ess.getWarps().getWarp(warpName);
                if (loc != null && warpsFeature.getWarpManager().getWarp(warpName).isEmpty()) {
                    warpsFeature.getWarpManager().addWarpExternal(warpName, SERVER_ADMIN_UUID, "Server", loc);
                    imported++;
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to import warp " + warpName, e);
            }
        }

        warpsFeature.getWarpManager().saveWarps();
        return imported;
    }

    private static Essentials resolveEssentials() {
        Plugin essPlugin = Bukkit.getPluginManager().getPlugin("Essentials");
        return (essPlugin instanceof Essentials ess) ? ess : null;
    }
}
