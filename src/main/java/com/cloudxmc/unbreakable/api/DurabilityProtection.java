package com.cloudxmc.unbreakable.api;

import org.bukkit.entity.Player;

/** 只能在目标玩家所属 Region/Entity 上下文调用，不缓存判断结果。 */
public interface DurabilityProtection {
    boolean shouldProtect(Player player);
}
