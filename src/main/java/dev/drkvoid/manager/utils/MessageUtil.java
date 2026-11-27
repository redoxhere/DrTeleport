package dev.drkvoid.manager.utils;

import dev.drkvoid.manager.ReTeleport;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Formatting, color translation (hex + legacy), placeholder substitution,
 * and clickable/hoverable chat message dispatch backed by messages.yml.
 */
public class MessageUtil {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final Pattern BUTTON_PATTERN = Pattern.compile("<(?<text>.+?)>\\{(?<cmd>.+?)\\}\\((?<hover>.+?)\\)");

    public static String getPrefix() {
        FileConfiguration messages = getMessagesConfig();
        return messages != null ? messages.getString("prefix", "&7[&aManager&7] ") : "&7[&aManager&7] ";
    }


    // ========================================================================
    //  Color & placeholder formatting
    // ========================================================================

    /** Translates {@code &#RRGGBB} hex codes and {@code &} legacy color codes. */
    public static String color(String text) {
        if (text == null) {
            return "";
        }

        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuilder buffer = new StringBuilder(text.length() + 32);

        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder replacement = new StringBuilder("§x");
            for (int i = 0; i < hex.length(); i++) {
                replacement.append('§').append(hex.charAt(i));
            }
            matcher.appendReplacement(buffer, replacement.toString());
        }

        matcher.appendTail(buffer);
        return ChatColor.translateAlternateColorCodes('&', buffer.toString());
    }

    /** Formats a message from messages.yml without sending it. */
    public static String getMessage(String path, String featurePrefix, String... placeholders) {
        String message = getRawMessage(path, featurePrefix);
        if (message == null) {
            return color("&cMessage not found: " + featurePrefix + path);
        }

        return color(applyPlaceholders(message, placeholders));
    }


    // ========================================================================
    //  Message dispatch
    // ========================================================================

    /** Sends a prefixed message from messages.yml to the target sender. */
    public static void sendMessage(CommandSender sender, String path, String featurePrefix, String... placeholders) {
        String message = getMessage(path, featurePrefix, placeholders);
        sender.sendMessage(color(getPrefix() + message));
    }

    /**
     * Sends a message supporting interactive {@code <label>{/cmd}(hover)} segments for players,
     * falling back to plain prefixed text for console/non-player senders.
     */
    public static void sendRichMessage(CommandSender sender, String path, String featurePrefix, String... placeholders) {
        String rawMessage = getRawMessage(path, featurePrefix);
        if (rawMessage == null) {
            sender.sendMessage(color("&cMessage not found: " + featurePrefix + path));
            return;
        }

        String formatted = applyPlaceholders(rawMessage, placeholders);

        if (!(sender instanceof Player player)) {
            String plainText = formatted.replaceAll("<(?<text>.+?)>\\{(?<cmd>.+?)\\}\\((?<hover>.+?)\\)", "$1");
            sender.sendMessage(color(getPrefix() + plainText));
            return;
        }

        player.spigot().sendMessage(buildRichComponents(formatted).create());
    }


    // ========================================================================
    //  Internal helpers
    // ========================================================================

    private static ComponentBuilder buildRichComponents(String rawMessage) {
        ComponentBuilder builder = new ComponentBuilder("");
        Matcher matcher = BUTTON_PATTERN.matcher(rawMessage);
        int lastIndex = 0;

        while (matcher.find()) {
            String preText = rawMessage.substring(lastIndex, matcher.start());
            if (!preText.isEmpty()) {
                builder.append(TextComponent.fromLegacyText(color(preText)));
            }

            builder.append(createButtonComponent(
                    matcher.group("text"),
                    matcher.group("cmd"),
                    matcher.group("hover")));
            lastIndex = matcher.end();
        }

        if (lastIndex < rawMessage.length()) {
            builder.append(TextComponent.fromLegacyText(color(rawMessage.substring(lastIndex))));
        }

        return builder;
    }

    private static TextComponent createButtonComponent(String visibleText, String command, String hoverText) {
        TextComponent button = new TextComponent(TextComponent.fromLegacyText(color(visibleText)));

        if (command != null && !command.isEmpty()) {
            button.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
        }

        if (hoverText != null && !hoverText.isEmpty()) {
            String finalHover = color(hoverText.replace("/n", "\n").replace("\\n", "\n"));
            button.setHoverEvent(new HoverEvent(
                    HoverEvent.Action.SHOW_TEXT,
                    new ComponentBuilder("").append(TextComponent.fromLegacyText(finalHover)).create()));
        }

        return button;
    }

    private static String applyPlaceholders(String text, String... placeholders) {
        if (placeholders == null || placeholders.length == 0) {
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

    private static String getRawMessage(String path, String featurePrefix) {
        FileConfiguration messages = getMessagesConfig();
        if (messages == null) {
            return null;
        }
        String prefixedPath = featurePrefix + path;
        return messages.contains(prefixedPath) ? messages.getString(prefixedPath) : messages.getString(path);
    }

    private static FileConfiguration getMessagesConfig() {
        ReTeleport instance = ReTeleport.getInstance();
        return instance != null && instance.getConfigManager() != null
                ? instance.getConfigManager().getMessagesConfig()
                : null;
    }
}
