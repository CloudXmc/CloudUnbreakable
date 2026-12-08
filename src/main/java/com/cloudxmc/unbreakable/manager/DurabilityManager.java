package com.cloudxmc.unbreakable.manager;

import com.cloudxmc.unbreakable.api.DurabilityProtection;
import com.cloudxmc.unbreakable.config.Settings;
import com.cloudxmc.unbreakable.util.PermissionService;
import org.bukkit.entity.Player;

import java.util.function.Supplier;

/** 只负责组合配置与权限，调用方必须已拥有玩家上下文。 */
public final class DurabilityManager implements DurabilityProtection {
    private final Supplier<Settings> settings;
    private final PermissionService permissions;

    public DurabilityManager(Supplier<Settings> settings, PermissionService permissions) {
        this.settings = settings;
        this.permissions = permissions;
    }

    @Override
    public boolean shouldProtect(Player player) {
        Settings current = settings.get();
        return current != null && current.enabled() && permissions.hasProtection(player);
    }
}
