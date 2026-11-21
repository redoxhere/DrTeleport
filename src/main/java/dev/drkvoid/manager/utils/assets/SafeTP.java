package dev.drkvoid.manager.utils.assets;

import dev.drkvoid.manager.utils.MessageUtil;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

public class SafeTP {
   private static final Map<UUID, Map<Location, Long>> unsafeTeleportAttempts = new ConcurrentHashMap<>();

   public static boolean isSafe(Location loc) {
      if (loc != null && loc.getWorld() != null) {
         Location feet = loc.clone();
         Location head = loc.clone().add((double)0.0F, (double)1.0F, (double)0.0F);
         Location ground = loc.clone().subtract((double)0.0F, (double)1.0F, (double)0.0F);
         Block groundBlock = ground.getBlock();
         Block feetBlock = feet.getBlock();
         Block headBlock = head.getBlock();
         if (!groundBlock.getType().isSolid()) {
            return groundBlock.getType() == Material.AIR && ground.getY() < (double)ground.getWorld().getMinHeight() ? false : false;
         } else if (isHazardous(feetBlock)) {
            return false;
         } else if (feetBlock.isPassable() && headBlock.isPassable()) {
            return !isHazardous(headBlock);
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean safeTeleport(Player player, Location location) {
      if (isSafe(location)) {
         return true;
      } else {
         long now = System.currentTimeMillis();
         Map<Location, Long> attempts = (Map)unsafeTeleportAttempts.get(player.getUniqueId());
         if (attempts != null && attempts.containsKey(location)) {
            long lastAttemptTime = (Long)attempts.get(location);
            if (now - lastAttemptTime < 60000L) {
               MessageUtil.sendMessage(player, "teleport.unsafe-bypassed", "");
               return true;
            }
         }

         MessageUtil.sendMessage(player, "teleport.unsafe-location", "");
         ((Map)unsafeTeleportAttempts.computeIfAbsent(player.getUniqueId(), (k) -> new HashMap())).put(location, now);
         return false;
      }
   }

   private static boolean isHazardous(Block block) {
      Material type = block.getType();
      return type == Material.LAVA || type == Material.FIRE || type == Material.CACTUS || type == Material.MAGMA_BLOCK || type == Material.CAMPFIRE || Tag.CAMPFIRES.isTagged(type) || type == Material.SWEET_BERRY_BUSH || type == Material.POWDER_SNOW;
   }
}
