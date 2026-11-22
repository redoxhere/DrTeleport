package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.ReTeleport;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

public class HeadManager {
   private final ReTeleport plugin;
   private final Map<String, ItemStack> cachedHeads = new HashMap<>();
   private FileConfiguration headConfig;

   public HeadManager(ReTeleport plugin) {
      this.plugin = plugin;
      this.headConfig = plugin.getConfigManager().getHeadManagerConfig();
      this.preLoadAllHeads();
   }

   public void preLoadAllHeads() {
      if (this.headConfig != null) {
         for (String key : this.headConfig.getKeys(false)) {
            String base64 = this.headConfig.getString(key);
            if (base64 != null && !base64.isEmpty()) {
               try {
                   this.createHeadFromBase64(base64);
               } catch (Exception e) {
                   this.plugin.getLogger().warning("Failed to preload head for key: " + key);
               }
            }
         }
      }
   }

   public ItemStack getHead(String key) {
      if (key == null) {
         this.plugin.getLogger().warning("Tried to get head with null key. Defaulting to PLAYER_HEAD.");
         return new ItemStack(Material.PLAYER_HEAD);
      } else {
         String texture = this.getTextureFromKey(key);
         if (texture == null) {
            this.plugin.getLogger().warning("No texture found for key: " + key + ". Defaulting to PLAYER_HEAD.");
            return new ItemStack(Material.PLAYER_HEAD);
         } else {
            return this.createHeadFromBase64(texture);
         }
      }
   }

   public ItemStack getHeadFromMaterial(String materialString) {
      if (materialString == null) {
         return new ItemStack(Material.PLAYER_HEAD);
      } else if (!materialString.startsWith("HM:") && !materialString.startsWith("Head:")) {
         if (materialString.startsWith("HEAD_MANAGER_")) {
            String headKey = materialString.replace("HEAD_MANAGER_", "");
            return this.getHead(headKey);
         } else {
            Material mat = Material.matchMaterial(materialString);
            return new ItemStack(mat != null ? mat : Material.PLAYER_HEAD);
         }
      } else {
         String headKey = materialString.substring(materialString.indexOf(":") + 1);
         return this.getHead(headKey);
      }
   }

   private String getTextureFromKey(String key) {
      if (this.headConfig == null) {
         this.plugin.getLogger().warning("Head config is not loaded!");
         return null;
      } else {
         String texture = this.headConfig.getString(key.toUpperCase());
         if (texture == null) {
            texture = this.headConfig.getString(key);
         }

         return texture;
      }
   }

   public ItemStack createHeadFromBase64(String base64) {
      if (this.cachedHeads.containsKey(base64)) {
         return ((ItemStack)this.cachedHeads.get(base64)).clone();
      } else {
         ItemStack head = new ItemStack(Material.PLAYER_HEAD);
         SkullMeta meta = (SkullMeta)head.getItemMeta();
         if (meta == null) {
            return head;
         } else {
            try {
               PlayerProfile profile = Bukkit.createPlayerProfile(UUID.randomUUID());
               PlayerTextures textures = profile.getTextures();
               String decodedJson = new String(Base64.getDecoder().decode(base64));
               int urlStartIndex = decodedJson.indexOf("\"url\":\"") + 7;
               int urlEndIndex = decodedJson.indexOf("\"", urlStartIndex);
               String textureUrl = decodedJson.substring(urlStartIndex, urlEndIndex);
               textures.setSkin(new URL(textureUrl));
               profile.setTextures(textures);
               meta.setOwnerProfile(profile);
            } catch (MalformedURLException e) {
               this.plugin.getLogger().log(Level.SEVERE, "Invalid texture URL found while creating skull", e);
               return new ItemStack(Material.BARRIER);
            } catch (Exception e) {
               this.plugin.getLogger().log(Level.SEVERE, "An unexpected error occurred while creating custom skull", e);
               return new ItemStack(Material.BARRIER);
            }

            head.setItemMeta(meta);
            this.cachedHeads.put(base64, head);
            return head.clone();
         }
      }
   }
}
