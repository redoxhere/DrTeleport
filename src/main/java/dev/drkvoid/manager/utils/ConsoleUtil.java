package dev.drkvoid.manager.utils;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

public class ConsoleUtil {
   private static final String CONSOLE_PREFIX = "&7[&aDrTeleport&7] &r";
   private static List<String> validationLog = new ArrayList();

   public static void send(String message) {
      Bukkit.getConsoleSender().sendMessage(ChatColor.translateAlternateColorCodes('&', message));
   }

   public static void log(String message) {
      send("&7[&aDrTeleport&7] &r" + message);
   }

   public static void info(String message) {
      log("&f" + message);
   }

   public static void warn(String message) {
      log("&e[WARN] " + message);
   }

   public static void error(String message) {
      log("&c[ERROR] " + message);
   }

   public static void severe(String message) {
      log("&4[FATAL] " + message);
   }

   public static void fixed(String message) {
      log("&b[FIXED] " + message);
   }

   public static void sendStartupLogo() {
      send("&r ");
      send("&b ██████╗ ██████╗     ████████╗███████╗██╗     ███████╗██████╗  ██████╗ ██████╗ ████████╗ &r");
      send("&b ██╔══██╗██╔══██╗    ╚══██╔══╝██╔════╝██║     ██╔════╝██╔══██╗██╔═══██╗██╔══██╗╚══██╔══╝ &r");
      send("&b ██║  ██║██████╔╝       ██║   █████╗  ██║     █████╗  ██████╔╝██║   ██║██████╔╝   ██║    &r");
      send("&b ██║  ██║██╔══██╗       ██║   ██╔══╝  ██║     ██╔══╝  ██╔═══╝ ██║   ██║██╔══██╗   ██║    &r");
      send("&b ██████╔╝██║  ██║       ██║   ███████╗███████╗███████╗██║     ╚██████╔╝██║  ██║   ██║    &r");
      send("&b ╚═════╝ ╚═╝  ╚═╝       ╚═╝   ╚══════╝╚══════╝╚══════╝╚═╝      ╚═════╝ ╚═╝  ╚═╝   ╚═╝    &r");
      send("&r ");
   }

   public static void clearValidationLog() {
      validationLog.clear();
   }

   public static void logValidationError(String file, String path, String message) {
      validationLog.add(String.format("&c[ERROR]   &f%s &7(&c%s&7): &e%s", file, path, message));
   }

   public static void logValidationFix(String file, String path, String message) {
      validationLog.add(String.format("&b[FIXED]   &f%s &7(&b%s&7): &a%s", file, path, message));
   }

   public static void logValidationFatal(String file, String message) {
      validationLog.add(String.format("&4[FATAL]   &f%s: &c%s. &eUsing default file as fallback.", file, message));
   }

   public static void printValidationLog(CommandSender sender) {
      if (validationLog.isEmpty()) {
         String successMsg = "&a✅ Successfully reloaded all configuration files. No issues found.";
         log(successMsg);
         sender.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + successMsg));
      } else {
         String header = String.format("&e&lConfiguration Validation Summary &7(&e%d &7issue(s) found):", validationLog.size());
         String footer = "&e&lEnd of summary.";
         log(header);
         validationLog.forEach(ConsoleUtil::send);
         log(footer);
         sender.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + header));
         validationLog.forEach((line) -> sender.sendMessage(MessageUtil.color(" &7- " + line)));
         sender.sendMessage(MessageUtil.color(MessageUtil.getPrefix() + footer));
      }
   }
}
