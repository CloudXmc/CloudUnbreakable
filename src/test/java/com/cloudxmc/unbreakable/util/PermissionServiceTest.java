package com.cloudxmc.unbreakable.util;

import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.ProxiedCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.CommandMinecart;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

class PermissionServiceTest {
    private CommandSender sender(Class<? extends CommandSender> type) {
        return (CommandSender) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> { throw new AssertionError("Live access: " + method.getName()); });
    }

    @Test void supportedContextsAreRecognizedWithoutAccessingLiveState() {
        var permissions = new PermissionService();
        assertTrue(permissions.isSupportedSender(sender(Player.class)));
        assertTrue(permissions.isSupportedSender(sender(ConsoleCommandSender.class)));
        assertTrue(permissions.isSupportedSender(sender(RemoteConsoleCommandSender.class)));
    }

    @Test void regionalAndProxiedSendersAreRejectedBeforeAsyncReply() {
        var permissions = new PermissionService();
        assertFalse(permissions.isSupportedSender(sender(BlockCommandSender.class)));
        assertFalse(permissions.isSupportedSender(sender(CommandMinecart.class)));
        assertFalse(permissions.isSupportedSender(sender(ProxiedCommandSender.class)));
    }
}
