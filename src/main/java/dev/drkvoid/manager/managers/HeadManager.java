package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.ReTeleport;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

import java.net.MalformedURLException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads, caches, and builds custom textured player heads configured in headmanager.yml.
 */
public class HeadManager {

    private static final Pattern TEXTURE_URL_PATTERN = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");

    private final ReTeleport plugin;
    private final Map<String, ItemStack> cachedHeads = new ConcurrentHashMap<>();

    public HeadManager(ReTeleport plugin) {
        this.plugin = plugin;
        preLoadAllHeads();
    }


    // ========================================================================
    //  Loading & cache management
    // ========================================================================

    /** Pre-builds and caches every head texture declared in headmanager.yml. */
    public void preLoadAllHeads() {
        FileConfiguration headConfig = plugin.getConfigManager().getHeadManagerConfig();
        if (headConfig == null) {
            return;
        }

        for (String key : headConfig.getKeys(false)) {
            String base64 = headConfig.getString(key);
            if (base64 == null || base64.isBlank()) {
                continue;
            }

            try {
                createHeadFromBase64(base64);
            } catch (Exception e) {
                plugin.getLogger().warning("Failed to preload head for key: " + key);
            }
        }
    }

    /** Clears cached head textures and re-reads all entries from headmanager.yml. */
    public void reload() {
        cachedHeads.clear();
        preLoadAllHeads();
    }


    // ========================================================================
    //  Head lookup & construction
    // ========================================================================

    /** Returns a cloned head ItemStack for a key in headmanager.yml, or a default PLAYER_HEAD if missing. */
    public ItemStack getHead(String key) {
        if (key == null) {
            plugin.getLogger().warning("Tried to get head with null key. Defaulting to PLAYER_HEAD.");
            return new ItemStack(Material.PLAYER_HEAD);
        }

        String texture = getTextureFromKey(key);
        if (texture == null || texture.isBlank()) {
            plugin.getLogger().warning("No texture found for key: " + key + ". Defaulting to PLAYER_HEAD.");
            return new ItemStack(Material.PLAYER_HEAD);
        }

        return createHeadFromBase64(texture);
    }

    /** Resolves a material string supporting HM:, Head:, HEAD_MANAGER_, or standard Bukkit Materials. */
    public ItemStack getHeadFromMaterial(String materialString) {
        if (materialString == null) {
            return new ItemStack(Material.PLAYER_HEAD);
        }

        if (materialString.startsWith("HM:") || materialString.startsWith("Head:")) {
            String headKey = materialString.substring(materialString.indexOf(':') + 1);
            return getHead(headKey);
        }

        if (materialString.startsWith("HEAD_MANAGER_")) {
            String headKey = materialString.substring("HEAD_MANAGER_".length());
            return getHead(headKey);
        }

        Material mat = Material.matchMaterial(materialString);
        return new ItemStack(mat != null ? mat : Material.PLAYER_HEAD);
    }

    /** Builds (or returns a cached clone of) a textured skull from a base64 Mojang skin payload. */
    public ItemStack createHeadFromBase64(String base64) {
        if (base64 == null || base64.isBlank()) {
            return new ItemStack(Material.PLAYER_HEAD);
        }

        ItemStack cached = cachedHeads.get(base64);
        if (cached != null) {
            return cached.clone();
        }

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (!(head.getItemMeta() instanceof SkullMeta meta)) {
            return head;
        }

        try {
            String textureUrl = extractTextureUrl(base64);
            if (textureUrl == null) {
                plugin.getLogger().warning("Invalid base64 texture JSON (missing skin URL).");
                return new ItemStack(Material.BARRIER);
            }

            PlayerProfile profile = Bukkit.createPlayerProfile(UUID.randomUUID());
            PlayerTextures textures = profile.getTextures();
            textures.setSkin(URI.create(textureUrl).toURL());
            profile.setTextures(textures);
            meta.setOwnerProfile(profile);
        } catch (MalformedURLException | IllegalArgumentException e) {
            plugin.getLogger().log(Level.SEVERE, "Invalid texture URL found while creating skull", e);
            return new ItemStack(Material.BARRIER);
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "An unexpected error occurred while creating custom skull", e);
            return new ItemStack(Material.BARRIER);
        }

        head.setItemMeta(meta);
        cachedHeads.put(base64, head);
        return head.clone();
    }


    // ========================================================================
    //  Internal helpers
    // ========================================================================

    private String getTextureFromKey(String key) {
        // Read fresh from ConfigManager so /drteleport reload updates immediately take effect
        FileConfiguration headConfig = plugin.getConfigManager().getHeadManagerConfig();
        if (headConfig == null) {
            plugin.getLogger().warning("Head config is not loaded!");
            return null;
        }

        String texture = headConfig.getString(key.toUpperCase(Locale.ROOT));
        return texture != null ? texture : headConfig.getString(key);
    }

    private String extractTextureUrl(String base64) {
        String decodedJson = new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
        Matcher matcher = TEXTURE_URL_PATTERN.matcher(decodedJson);
        return matcher.find() ? matcher.group(1) : null;
    }
}
