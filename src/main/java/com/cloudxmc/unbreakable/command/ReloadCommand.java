package com.cloudxmc.unbreakable.command;

import com.cloudxmc.unbreakable.manager.ReloadManager;
import com.cloudxmc.unbreakable.util.MessageService;
import com.cloudxmc.unbreakable.util.PermissionService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

public final class ReloadCommand implements CommandExecutor {
    private final ReloadManager reloadManager;
    private final PermissionService permissions;
    private final MessageService messages;

    public ReloadCommand(ReloadManager reloadManager, PermissionService permissions, MessageService messages) {
        this.reloadManager = reloadManager;
        this.permissions = permissions;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!permissions.isSupportedSender(sender)) {
            messages.send(sender, "unsupported-sender");
        } else if (!permissions.canManage(sender)) {
            messages.send(sender, "no-permission");
        } else if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadManager.reload(sender);
        } else {
            messages.send(sender, "usage");
        }
        return true;
    }
}
