package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.ReTeleport;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

/**
 * Registers and unregisters custom warp alias commands (e.g. /hub -> warp hub)
 * directly in Bukkit's runtime CommandMap.
 */
public class DynamicCommandRegistrar {

    private final ReTeleport plugin;
    private CommandMap commandMap;

    public DynamicCommandRegistrar(ReTeleport plugin) {
        this.plugin = plugin;
        this.commandMap = resolveCommandMap();
    }


    // ========================================================================
    //  Registration & unregistration
    // ========================================================================

    /** Dynamically binds an alias command to teleport players to the target warp. */
    public void registerAliasCommand(String alias, String warpName) {
        if (commandMap == null || alias == null || alias.trim().isEmpty()) {
            return;
        }

        String lowerAlias = alias.trim().toLowerCase(Locale.ROOT);
        String pluginPrefix = plugin.getName().toLowerCase(Locale.ROOT);

        Command warpCommand = new Command(lowerAlias) {
            @Override
            public boolean execute(CommandSender sender, String commandLabel, String[] args) {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("This command is for players only.");
                    return true;
                }

                if (plugin.getWarpsFeature() != null) {
                    plugin.getWarpsFeature().getWarpManager().teleportToWarp(player, warpName, null);
                }
                return true;
            }
        };

        try {
            Map<String, Command> knownCommands = getKnownCommands();
            // Unregister any stale binding first so /drteleport reload stays idempotent
            removeCommandEntries(knownCommands, lowerAlias, pluginPrefix);

            knownCommands.put(lowerAlias, warpCommand);
            knownCommands.put(pluginPrefix + ":" + lowerAlias, warpCommand);
            commandMap.register(plugin.getName(), warpCommand);

            plugin.getLogger().info("Dynamically registered warp alias command: /" + lowerAlias);
            syncOnlinePlayerCommands();
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Failed to register alias command: " + alias, e);
        }
    }

    /** Removes a previously registered warp alias command from Bukkit's CommandMap. */
    public void unregisterAliasCommand(String alias) {
        if (commandMap == null || alias == null || alias.trim().isEmpty()) {
            return;
        }

        String lowerAlias = alias.trim().toLowerCase(Locale.ROOT);
        String pluginPrefix = plugin.getName().toLowerCase(Locale.ROOT);

        try {
            Map<String, Command> knownCommands = getKnownCommands();
            removeCommandEntries(knownCommands, lowerAlias, pluginPrefix);
            syncOnlinePlayerCommands();
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Failed to unregister alias command: " + alias, e);
        }
    }


    // ========================================================================
    //  Reflection & client command tree helpers
    // ========================================================================

    private CommandMap resolveCommandMap() {
        try {
            Field commandMapField = Bukkit.getServer().getClass().getDeclaredField("commandMap");
            commandMapField.setAccessible(true);
            return (CommandMap) commandMapField.get(Bukkit.getServer());
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING,
                    "Failed to access Bukkit CommandMap! Dynamic alias commands will not work.", e);
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Command> getKnownCommands() throws Exception {
        try {
            Method method = commandMap.getClass().getMethod("getKnownCommands");
            return (Map<String, Command>) method.invoke(commandMap);
        } catch (NoSuchMethodException ignored) {
            Class<?> clazz = commandMap.getClass();
            while (clazz != Object.class) {
                try {
                    Field field = clazz.getDeclaredField("knownCommands");
                    field.setAccessible(true);
                    return (Map<String, Command>) field.get(commandMap);
                } catch (NoSuchFieldException ex) {
                    clazz = clazz.getSuperclass();
                }
            }
            throw new NoSuchFieldException("Could not find knownCommands field on " + commandMap.getClass().getName());
        }
    }

    private void removeCommandEntries(Map<String, Command> knownCommands, String lowerAlias, String pluginPrefix) {
        Command primary = knownCommands.remove(lowerAlias);
        if (primary != null) {
            primary.unregister(commandMap);
        }

        Command prefixed = knownCommands.remove(pluginPrefix + ":" + lowerAlias);
        if (prefixed != null && prefixed != primary) {
            prefixed.unregister(commandMap);
        }
    }

    private void syncOnlinePlayerCommands() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.updateCommands();
        }
    }
}
