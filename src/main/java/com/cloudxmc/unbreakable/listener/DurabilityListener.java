package com.cloudxmc.unbreakable.listener;

import com.cloudxmc.unbreakable.api.DurabilityProtection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemDamageEvent;

import java.util.function.Predicate;

/** 事件在玩家所属上下文同步处理；不保存物品引用，不延迟修复耐久。 */
public final class DurabilityListener implements Listener {
    private final DurabilityProtection protection;
    private final Predicate<Player> ownership;

    public DurabilityListener(DurabilityProtection protection, Predicate<Player> ownership) {
        this.protection = protection;
        this.ownership = ownership;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        if (event.isCancelled() || event.getDamage() <= 0) {
            return;
        }
        // 核心事件本就在所属 Region；额外拒绝其它插件违规跨线程触发的事件。
        if (ownership.test(event.getPlayer()) && protection.shouldProtect(event.getPlayer())) {
            // 正常使用手持物品、护甲受击、盾牌格挡和鞘翅损耗均通过此事件。
            event.setCancelled(true);
        }
    }
}
