package dev.drkvoid.manager.utils.assets;

import dev.drkvoid.manager.ReTeleport;
import dev.drkvoid.manager.managers.ConfigManager;
import dev.drkvoid.manager.managers.HeadManager;
import dev.drkvoid.manager.utils.ConsoleUtil;
import dev.drkvoid.manager.utils.MessageUtil;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds and caches GUI button templates from gui/homes.yml, gui/warps.yml, and gui/tpa.yml,
 * substituting runtime placeholders and custom head textures.
 */
public class GUIButtonTemplate {

    private final ReTeleport plugin;
    private final ConfigManager configManager;
    private final HeadManager headManager;
    private final Map<String, ButtonTemplate> templateCache = new ConcurrentHashMap<>();

    public GUIButtonTemplate(ReTeleport plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.headManager = plugin.getHeadManager();
    }


    // ========================================================================
    //  Button construction
    // ========================================================================

    public ItemStack createButton(String configType, String buttonPath, Player player, String... placeholders) {
        return createButton(configType, buttonPath, player, null, placeholders);
    }

    public ItemStack createButton(String configType, String buttonPath, Player player,
                                  OfflinePlayer target, String... placeholders) {
        ButtonTemplate template = getOrLoadTemplate(configType, buttonPath);
        if (template == null) {
            return new ItemStack(Material.STONE);
        }

        ItemStack item = createBaseItem(template.getMaterial(), player, target);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }

        meta.setDisplayName(MessageUtil.color(applyPlaceholders(template.getName(), placeholders)));

        List<String> templateLore = template.getLore();
        if (!templateLore.isEmpty()) {
            List<String> processedLore = new ArrayList<>(templateLore.size());
            for (String line : templateLore) {
                processedLore.add(MessageUtil.color(applyPlaceholders(line, placeholders)));
            }
            meta.setLore(processedLore);
        }

        if (template.isGlow()) {
            addGlow(meta);
        }

        item.setItemMeta(meta);
        return item;
    }

    /** Clears cached GUI button definitions so /drteleport reload picks up edited layouts. */
    public void clearCache() {
        templateCache.clear();
        ConsoleUtil.info("GUI Button cache cleared.");
    }


    // ========================================================================
    //  Internal helpers
    // ========================================================================

    private ButtonTemplate getOrLoadTemplate(String configType, String buttonPath) {
        String cacheKey = configType + ":" + buttonPath;
        ButtonTemplate cached = templateCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        FileConfiguration guiConfig = resolveGuiConfig(configType);
        ConfigurationSection section = guiConfig != null ? guiConfig.getConfigurationSection(buttonPath) : null;
        if (section == null) {
            ConsoleUtil.warn(String.format("Button path '%s' in %s GUI config is missing.", buttonPath, configType));
            return null;
        }

        ButtonTemplate loaded = new ButtonTemplate(
                section.getString("material", "STONE"),
                section.getString("name", ""),
                List.copyOf(section.getStringList("lore")),
                section.getBoolean("glow", false)
        );
        templateCache.put(cacheKey, loaded);
        return loaded;
    }

    private FileConfiguration resolveGuiConfig(String configType) {
        return switch (configType) {
            case "homes" -> configManager.getGuiHomesConfig();
            case "warps" -> configManager.getGuiWarpsConfig();
            default -> configManager.getGuiTpaConfig();
        };
    }

    private ItemStack createBaseItem(String materialName, Player player, OfflinePlayer target) {
        if (materialName.equalsIgnoreCase("PLAYER")) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            if (head.getItemMeta() instanceof SkullMeta meta) {
                meta.setOwningPlayer(player);
                head.setItemMeta(meta);
            }
            return head;
        }

        if (materialName.equalsIgnoreCase("TARGET")) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            if (target != null && head.getItemMeta() instanceof SkullMeta meta) {
                meta.setOwningPlayer(target);
                head.setItemMeta(meta);
            }
            return head;
        }

        if (materialName.startsWith("HM:") || materialName.startsWith("Head:")) {
            String headKey = materialName.substring(materialName.indexOf(':') + 1);
            return headManager.getHead(headKey);
        }

        if (materialName.startsWith("HEAD_MANAGER_")) {
            String headKey = materialName.substring("HEAD_MANAGER_".length());
            return headManager.getHead(headKey);
        }

        Material material = Material.matchMaterial(materialName);
        if (material == null) {
            plugin.getLogger().warning("Unknown material: " + materialName + ". Defaulting to STONE.");
            return new ItemStack(Material.STONE);
        }

        return new ItemStack(material);
    }

    private void addGlow(ItemMeta meta) {
        List<String> lore = meta.getLore();
        List<String> updated = lore != null ? new ArrayList<>(lore) : new ArrayList<>();
        updated.add(ChatColor.RESET.toString() + ChatColor.WHITE);
        meta.setLore(updated);
    }

    private String applyPlaceholders(String text, String... placeholders) {
        if (text == null || placeholders == null || placeholders.length == 0) {
            return text;
        }

        String result = text;
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            String key = placeholders[i];
            if (key != null) {
                String value = placeholders[i + 1] != null ? placeholders[i + 1] : "";
                result = result.replace(key, value);
            }
        }
        return result;
    }

    /** Immutable cached snapshot of a configured GUI button. */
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
            return material;
        }

        public String getName() {
            return name;
        }

        public List<String> getLore() {
            return lore;
        }

        public boolean isGlow() {
            return glow;
        }
    }
}
