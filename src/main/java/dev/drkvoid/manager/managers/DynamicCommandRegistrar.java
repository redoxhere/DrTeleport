package dev.drkvoid.manager.managers;

import dev.drkvoid.manager.ReTeleport;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class DynamicCommandRegistrar {
    private final ReTeleport plugin;
    private CommandMap commandMap;

    public DynamicCommandRegistrar(ReTeleport plugin) {
        this.plugin = plugin;
        try {
            Field commandMapField = Bukkit.getServer().getClass().getDeclaredField("commandMap");
            commandMapField.setAccessible(true);
            this.commandMap = (CommandMap) commandMapField.get(Bukkit.getServer());
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to access Bukkit CommandMap! Dynamic alias commands will not work.");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Command> getKnownCommands() throws Exception {
        try {
            Method method = this.commandMap.getClass().getMethod("getKnownCommands");
            return (Map<String, Command>) method.invoke(this.commandMap);
        } catch (NoSuchMethodException e) {
            Class<?> clazz = this.commandMap.getClass();
            while (clazz != Object.class) {
                try {
                    Field field = clazz.getDeclaredField("knownCommands");
                    field.setAccessible(true);
                    return (Map<String, Command>) field.get(this.commandMap);
                } catch (NoSuchFieldException ex) {
                    clazz = clazz.getSuperclass();
                }
            }
            throw new Exception("Could not find knownCommands field");
        }
    }

    public void registerAliasCommand(String alias, String warpName) {
        if (this.commandMap == null || alias == null || alias.trim().isEmpty()) return;

        Command warpCommand = new Command(alias.toLowerCase()) {
            @Override
            public boolean execute(CommandSender sender, String commandLabel, String[] args) {
                if (!(sender instanceof Player)) {
                    sender.sendMessage("This command is for players only.");
                    return true;
                }
                if (plugin.getWarpsFeature() != null) {
                    plugin.getWarpsFeature().getWarpManager().teleportToWarp((Player) sender, warpName, null);
                }
                return true;
            }
        };

        try {
            Map<String, Command> knownCommands = getKnownCommands();
            knownCommands.put(alias.toLowerCase(), warpCommand);
            knownCommands.put(plugin.getName().toLowerCase() + ":" + alias.toLowerCase(), warpCommand);
            
            this.commandMap.register(plugin.getName(), warpCommand);
            
            plugin.getLogger().info("Dynamically registered warp alias command: /" + alias);
            
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.updateCommands();
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to forcibly register alias command: " + alias);
        }
    }
    
    public void unregisterAliasCommand(String alias) {
        if (this.commandMap == null || alias == null || alias.trim().isEmpty()) return;
        
        try {
            Map<String, Command> knownCommands = getKnownCommands();
            knownCommands.remove(alias.toLowerCase());
            knownCommands.remove(plugin.getName().toLowerCase() + ":" + alias.toLowerCase());
            
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.updateCommands();
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to unregister alias command: " + alias);
        }
    }
}
