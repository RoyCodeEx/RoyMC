package com.roy.roycore.command;

import com.roy.roycore.RoyCorePlugin;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** /portal back — auxiliary return to the last portal origin. */
public final class PortalCommand implements TabExecutor {
    private final RoyCorePlugin plugin;

    public PortalCommand(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.configManager().send(sender, "no-player", Map.of());
            return true;
        }
        if (!player.hasPermission("roycore.portal.use")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return true;
        }
        if (args.length == 0 || !args[0].equalsIgnoreCase("back")) {
            plugin.configManager().send(player, "portal-command-usage", Map.of());
            return true;
        }
        plugin.getPortalService().teleportBack(player);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1 && sender.hasPermission("roycore.portal.use")) {
            return RoyCoreCommand.filter(List.of("back"), args[0]);
        }
        return List.of();
    }
}
