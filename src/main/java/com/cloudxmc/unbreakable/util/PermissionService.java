package com.cloudxmc.unbreakable.util;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** LuckPerms、原生权限及其它权限插件统一走 Bukkit 接口，不缓存权限。 */
public final class PermissionService {
    public boolean hasProtection(Player player) {
        return player.hasPermission("cloud.use");
    }

    public boolean canManage(CommandSender sender) {
        return sender.hasPermission("cloud.admin");
    }
}
