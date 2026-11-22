package dev.drkvoid.manager.utils.assets;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.managers.ConfigManager;
import dev.drkvoid.manager.managers.HeadManager;
import dev.drkvoid.manager.utils.ConsoleUtil;
import dev.drkvoid.manager.utils.MessageUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

public class GUIButtonTemplate {
   private final ReTeleport plugin;
   private final ConfigManager configManager;
   private final HeadManager headManager;
   private final Map<String, ButtonTemplate> templateCache;

   public GUIButtonTemplate(ReTeleport plugin, ConfigManager configManager) {
      this.plugin = plugin;
      this.configManager = configManager;
      this.headManager = plugin.getHeadManager();
      this.templateCache = new HashMap<>();
   }

   public ItemStack createButton(String configType, String buttonPath, Player player, String... placeholders) {
      return this.createButton(configType, buttonPath, player, (OfflinePlayer)null, placeholders);
   }

   public ItemStack createButton(String configType, String buttonPath, Player player, OfflinePlayer target, String... placeholders) {
      FileConfiguration guiConfig;
      if (configType.equals("homes")) {
         guiConfig = this.configManager.getGuiHomesConfig();
      } else if (configType.equals("warps")) {
         guiConfig = this.configManager.getGuiWarpsConfig();
      } else {
         guiConfig = this.configManager.getGuiTpaConfig();
      }

      ConfigurationSection config = guiConfig.getConfigurationSection(buttonPath);
      if (config == null) {
         ConsoleUtil.warn(String.format("Button path '%s' in %s GUI config is missing.", buttonPath, configType));
         return new ItemStack(Material.STONE);
      } else {
         String materialName = config.getString("material", "STONE");
         ItemStack item = this.getItemFromMaterial(materialName, player, target);
         if (item == null) {
            return new ItemStack(Material.STONE);
         } else {
            ItemMeta meta = item.getItemMeta();
            String name = config.getString("name", "");
            name = this.processPlaceholders(name, placeholders);
            meta.setDisplayName(MessageUtil.color(name));
            List<String> lore = config.getStringList("lore");
            if (!lore.isEmpty()) {
               List<String> processedLore = new ArrayList();

               for(String loreItem : lore) {
                  String processed = this.processPlaceholders(loreItem, placeholders);
                  processedLore.add(MessageUtil.color(processed));
               }

               meta.setLore(processedLore);
            }

            if (config.getBoolean("glow", false)) {
               this.addGlow(meta);
            }

            item.setItemMeta(meta);
            return item;
         }
      }
   }

   private ItemStack getItemFromMaterial(String materialName, Player player, OfflinePlayer target) {
      if (materialName.equalsIgnoreCase("PLAYER")) {
         ItemStack head = new ItemStack(Material.PLAYER_HEAD);
         SkullMeta meta = (SkullMeta)head.getItemMeta();
         meta.setOwningPlayer(player);
         head.setItemMeta(meta);
         return head;
      } else if (materialName.equalsIgnoreCase("TARGET")) {
         ItemStack head = new ItemStack(Material.PLAYER_HEAD);
         if (target != null) {
            SkullMeta meta = (SkullMeta)head.getItemMeta();
            meta.setOwningPlayer(target);
            head.setItemMeta(meta);
         }

         return head;
      } else if (!materialName.startsWith("HM:") && !materialName.startsWith("Head:")) {
         if (materialName.startsWith("HEAD_MANAGER_")) {
            return this.headManager.getHead(materialName.replace("HEAD_MANAGER_", ""));
         } else {
            Material material = Material.matchMaterial(materialName);
            if (material == null) {
               this.plugin.getLogger().warning("Unknown material: " + materialName + ". Defaulting to STONE.");
               return new ItemStack(Material.STONE);
            } else {
               return new ItemStack(material);
            }
         }
      } else {
         String headKey = materialName.substring(materialName.indexOf(":") + 1);
         return this.headManager.getHead(headKey);
      }
   }

   private void addGlow(ItemMeta meta) {
      List<String> lore = meta.getLore();
      if (lore == null) {
         lore = new ArrayList();
      }

      String var10001 = String.valueOf(ChatColor.RESET);
      lore.add(var10001 + String.valueOf(ChatColor.WHITE));
      meta.setLore(lore);
   }

   private String processPlaceholders(String text, String... placeholders) {
      if (text != null && placeholders.length != 0) {
         for(int i = 0; i < placeholders.length; i += 2) {
            if (i + 1 < placeholders.length) {
               text = text.replace(placeholders[i], placeholders[i + 1]);
            }
         }

         return text;
      } else {
         return text;
      }
   }

   public void clearCache() {
      this.templateCache.clear();
      ConsoleUtil.info("GUI Button cache cleared.");
   }

   public static class ButtonTemplate {
      private final String material;
      private final String name;
      private final List<String> lore;
      private final boolean glow;

      public ButtonTemplate(String material, String name, List<String> lore, boolean glow) {
         this.material = material;
         this.name = name;
         this.lore = lore;
         this.glow = glow;
      }

      public String getMaterial() {
         return this.material;
      }

      public String getName() {
         return this.name;
      }

      public List<String> getLore() {
         return this.lore;
      }

      public boolean isGlow() {
         return this.glow;
      }
   }
}
