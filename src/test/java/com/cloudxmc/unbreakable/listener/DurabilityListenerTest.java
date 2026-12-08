package com.cloudxmc.unbreakable.listener;

import com.cloudxmc.unbreakable.config.Settings;
import com.cloudxmc.unbreakable.manager.DurabilityManager;
import com.cloudxmc.unbreakable.util.PermissionService;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class DurabilityListenerTest {
    private final AtomicBoolean permission = new AtomicBoolean();
    private final AtomicInteger permissionChecks = new AtomicInteger();
    private final AtomicReference<Settings> settings = new AtomicReference<>(new Settings(true, Map.of()));
    private final Player player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(),
            new Class<?>[]{Player.class}, (proxy, method, args) -> {
                if (method.getName().equals("hasPermission")) {
                    assertEquals("cloud.use", args[0]);
                    permissionChecks.incrementAndGet();
                    return permission.get();
                }
                throw new AssertionError("Unexpected live-state access: " + method.getName());
            });

    private DurabilityListener listener(boolean owner) {
        return new DurabilityListener(new DurabilityManager(settings::get, new PermissionService()), p -> owner);
    }

    private PlayerItemDamageEvent damage(int amount) {
        // 事件物品不被插件读取；null 可以让测试发现不必要的背包或物品访问。
        return new PlayerItemDamageEvent(player, null, amount, amount);
    }

    @Test void grantedPermissionCancelsAndZerosDamage() {
        permission.set(true);
        var event = damage(7);
        listener(true).onItemDamage(event);
        assertTrue(event.isCancelled());
        assertEquals(0, event.getDamage());
        assertEquals(1, permissionChecks.get());
    }

    @Test void missingPermissionKeepsNormalDurability() {
        var event = damage(3);
        listener(true).onItemDamage(event);
        assertFalse(event.isCancelled());
    }

    @Test void revokingPermissionTakesEffectOnNextEvent() {
        var listener = listener(true);
        permission.set(true);
        var first = damage(1);
        listener.onItemDamage(first);
        permission.set(false);
        var second = damage(1);
        listener.onItemDamage(second);
        assertTrue(first.isCancelled());
        assertFalse(second.isCancelled());
        assertEquals(2, permissionChecks.get());
    }

    @Test void disabledConfigurationDoesNotReadPlayerPermission() {
        permission.set(true);
        settings.set(new Settings(false, Map.of()));
        var event = damage(1);
        listener(true).onItemDamage(event);
        assertFalse(event.isCancelled());
        assertEquals(0, permissionChecks.get());
    }

    @Test void publishedConfigurationTakesEffectWithoutRecreatingListener() {
        permission.set(true);
        var listener = listener(true);
        settings.set(new Settings(false, Map.of()));
        var before = damage(1);
        listener.onItemDamage(before);
        settings.set(new Settings(true, Map.of()));
        var after = damage(1);
        listener.onItemDamage(after);
        assertFalse(before.isCancelled());
        assertTrue(after.isCancelled());
    }

    @Test void wrongOwnerDoesNotAccessPermissionOrModifyEvent() {
        permission.set(true);
        var event = damage(1);
        listener(false).onItemDamage(event);
        assertFalse(event.isCancelled());
        assertEquals(0, permissionChecks.get());
    }

    @Test void alreadyCancelledEventIsPreserved() {
        var event = damage(1);
        event.setCancelled(true);
        listener(true).onItemDamage(event);
        assertTrue(event.isCancelled());
        assertEquals(1, event.getDamage());
        assertEquals(1, permissionChecks.get());
    }

    @Test void protectedAlreadyCancelledEventAlsoClearsPositiveDamage() {
        permission.set(true);
        var event = damage(80);
        event.setCancelled(true);
        listener(true).onItemDamage(event);
        assertTrue(event.isCancelled());
        assertEquals(0, event.getDamage());
    }

    @Test void uncancellingAfterHeavyHitCannotReinstateDurabilityDamage() {
        permission.set(true);
        var event = damage(400);
        listener(true).onItemDamage(event);
        // 模拟后续战斗监听器只解除取消：核心读取到的损耗仍为零。
        event.setCancelled(false);
        assertFalse(event.isCancelled());
        assertEquals(0, event.getDamage());
    }

    @Test void uncancellingPreCancelledHeavyHitAlsoKeepsZeroDamage() {
        permission.set(true);
        var event = damage(400);
        event.setCancelled(true);
        listener(true).onItemDamage(event);
        event.setCancelled(false);
        assertEquals(0, event.getDamage());
    }

    @Test void veryLargePositiveDamageIsZeroedWithoutOverflow() {
        permission.set(true);
        var event = damage(Integer.MAX_VALUE);
        listener(true).onItemDamage(event);
        assertTrue(event.isCancelled());
        assertEquals(0, event.getDamage());
    }

    @Test void unprotectedHeavyHitKeepsDamageAndCancellationUnchanged() {
        var event = damage(400);
        event.setCancelled(true);
        listener(true).onItemDamage(event);
        assertTrue(event.isCancelled());
        assertEquals(400, event.getDamage());
    }

    @Test void zeroAndNegativeDamageRemainUntouched() {
        permission.set(true);
        var zero = damage(0);
        var negative = damage(-1);
        listener(true).onItemDamage(zero);
        listener(true).onItemDamage(negative);
        assertFalse(zero.isCancelled());
        assertFalse(negative.isCancelled());
        assertEquals(0, permissionChecks.get());
    }

    @Test void closedConfigurationDoesNotProtectOrAccessPlayer() {
        settings.set(null);
        var event = damage(1);
        listener(true).onItemDamage(event);
        assertFalse(event.isCancelled());
        assertEquals(0, permissionChecks.get());
    }

    @Test void listenerRunsAtHighestIncludingCancelledPositiveDamage() throws Exception {
        var handler = DurabilityListener.class.getMethod("onItemDamage", PlayerItemDamageEvent.class)
                .getAnnotation(org.bukkit.event.EventHandler.class);
        assertEquals(EventPriority.HIGHEST, handler.priority());
        assertFalse(handler.ignoreCancelled());
    }
}
