package dev.drkvoid.manager.utils;

import dev.drkvoid.manager.ReTeleport;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.ClickEvent.Action;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

public class MessageUtil {
   public static String getPrefix() {
      return ReTeleport.getInstance().getConfigManager().getMessagesConfig().getString("prefix", "&7[&aManager&7] ");
   }
   
   private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
   private static final Pattern BUTTON_PATTERN = Pattern.compile("<(?<text>.+?)>\\{(?<cmd>.+?)\\}\\((?<hover>.+?)\\)");

   public static String color(String text) {
      if (text == null) {
         return "";
      } else {
         Matcher matcher = HEX_PATTERN.matcher(text);
         StringBuffer buffer = new StringBuffer(text.length() + 32);

         while(matcher.find()) {
            String group = matcher.group(1);
            char var10002 = group.charAt(0);
            matcher.appendReplacement(buffer, "§x§" + var10002 + "§" + group.charAt(1) + "§" + group.charAt(2) + "§" + group.charAt(3) + "§" + group.charAt(4) + "§" + group.charAt(5));
         }

         matcher.appendTail(buffer);
         return ChatColor.translateAlternateColorCodes('&', buffer.toString());
      }
   }

   public static void sendMessage(CommandSender sender, String path, String featurePrefix, String... placeholders) {
      String message = getMessage(path, featurePrefix, placeholders);
      sender.sendMessage(color(getPrefix() + message));
   }

   public static void sendRichMessage(CommandSender sender, String path, String featurePrefix, String... placeholders) {
      String rawMessage = getRawMessage(path, featurePrefix);
      if (rawMessage == null) {
         sender.sendMessage(color("&cMessage not found: " + featurePrefix + path));
      } else {
         for(int i = 0; i < placeholders.length; i += 2) {
            if (i + 1 < placeholders.length) {
               rawMessage = rawMessage.replace(placeholders[i], placeholders[i + 1]);
            }
         }

         if (!(sender instanceof Player)) {
            String textOnly = rawMessage.replaceAll("<(?<text>.+?)>\\{(?<cmd>.+?)\\}\\((?<hover>.+?)\\)", "$1");
            sender.sendMessage(color(getPrefix() + textOnly));
         } else {
            Player player = (Player)sender;
            ComponentBuilder mainBuilder = new ComponentBuilder("");
            Matcher matcher = BUTTON_PATTERN.matcher(rawMessage);

            int lastIndex;
            for(lastIndex = 0; matcher.find(); lastIndex = matcher.end()) {
               String preText = rawMessage.substring(lastIndex, matcher.start());
               if (!preText.isEmpty()) {
                  mainBuilder.append(TextComponent.fromLegacyText(color(preText)));
               }

               String visibleText = matcher.group("text");
               String command = matcher.group("cmd");
               String hoverText = matcher.group("hover");
               TextComponent button = new TextComponent(TextComponent.fromLegacyText(color(visibleText)));
               if (command != null && !command.isEmpty()) {
                  button.setClickEvent(new ClickEvent(Action.RUN_COMMAND, command));
               }

               if (hoverText != null && !hoverText.isEmpty()) {
                  String finalHover = color(hoverText.replace("/n", "\n").replace("\\n", "\n"));
                  button.setHoverEvent(new HoverEvent(net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT, (new ComponentBuilder(finalHover)).create()));
               }

               mainBuilder.append(button);
            }

            if (lastIndex < rawMessage.length()) {
               String postText = rawMessage.substring(lastIndex);
               mainBuilder.append(TextComponent.fromLegacyText(color(postText)));
            }

            player.spigot().sendMessage(mainBuilder.create());
         }
      }
   }

   public static String getMessage(String path, String featurePrefix, String... placeholders) {
      String message = getRawMessage(path, featurePrefix);
      if (message == null) {
         return color("&cMessage not found: " + featurePrefix + path);
      } else {
         for(int i = 0; i < placeholders.length; i += 2) {
            if (i + 1 < placeholders.length) {
               message = message.replace(placeholders[i], placeholders[i + 1]);
            }
         }

         return color(message);
      }
   }

   private static String getRawMessage(String path, String featurePrefix) {
      FileConfiguration messages = ReTeleport.getInstance().getConfigManager().getMessagesConfig();
      String fullPath = messages.contains(featurePrefix + path) ? featurePrefix + path : path;
      return messages.getString(fullPath);
   }
}
