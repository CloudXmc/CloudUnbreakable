package com.cloudxmc.unbreakable.command;

import com.cloudxmc.unbreakable.util.PermissionService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;
import java.util.Locale;

public final class ReloadCompleter implements TabCompleter {
    private final PermissionService permissions;

    public ReloadCompleter(PermissionService permissions) {
        this.permissions = permissions;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (permissions.isSupportedSender(sender) && permissions.canManage(sender) && args.length == 1
                && "reload".startsWith(args[0].toLowerCase(Locale.ROOT))) {
            return List.of("reload");
        }
        return List.of();
    }
}
