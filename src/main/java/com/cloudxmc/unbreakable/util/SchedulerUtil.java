package com.cloudxmc.unbreakable.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** 官方调度入口集中封装；旧调度器只用于非 Folia 分支。 */
public final class SchedulerUtil implements AutoCloseable {
    private final Plugin plugin;
    private final boolean folia;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Set<Ticket> tasks = ConcurrentHashMap.newKeySet();

    public SchedulerUtil(Plugin plugin) {
        this.plugin = plugin;
        this.folia = FoliaRuntime.isFolia();
    }

    public boolean owns(Entity entity) {
        return folia ? Bukkit.isOwnedByCurrentRegion(entity) : Bukkit.isPrimaryThread();
    }

    public void runAsync(Runnable action) {
        tryRunAsync(action);
    }

    /** 返回是否已提交，关闭期间拒绝提交时调用方可立即释放自己的忙状态。 */
    public boolean tryRunAsync(Runnable action) {
        return submit(ticket -> {
            if (folia) {
                var task = Bukkit.getAsyncScheduler().runNow(plugin, ignored -> ticket.run(action));
                ticket.bind(task::cancel);
            } else {
                var task = Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> ticket.run(action));
                ticket.bind(task::cancel);
            }
        });
    }

    public void runGlobal(Runnable action) {
        submit(ticket -> {
            if (folia) {
                var task = Bukkit.getGlobalRegionScheduler().run(plugin, ignored -> ticket.run(action));
                ticket.bind(task::cancel);
            } else {
                var task = Bukkit.getScheduler().runTask(plugin, () -> ticket.run(action));
                ticket.bind(task::cancel);
            }
        });
    }

    /** entity 仅作为官方调度句柄；调用前不读取实体位置等 live state。 */
    public void runAtEntity(Entity entity, Runnable action, long ticks) {
        long delay = Math.max(1L, ticks);
        submit(ticket -> {
            if (folia) {
                var task = entity.getScheduler().runDelayed(plugin, ignored -> ticket.run(action),
                        ticket::finish, delay);
                if (task == null) {
                    ticket.finish();
                } else {
                    ticket.bind(task::cancel);
                }
            } else {
                var task = Bukkit.getScheduler().runTaskLater(plugin, () -> ticket.run(action), delay);
                ticket.bind(task::cancel);
            }
        });
    }

    /** 位置必须由所属 Region 先生成快照；区块 live state 仅在 action 内使用。 */
    public void runAtRegion(Location location, Runnable action, long ticks) {
        long delay = Math.max(1L, ticks);
        Location snapshot = location.clone();
        submit(ticket -> {
            if (folia) {
                var task = Bukkit.getRegionScheduler().runDelayed(plugin, snapshot,
                        ignored -> ticket.run(action), delay);
                ticket.bind(task::cancel);
            } else {
                var task = Bukkit.getScheduler().runTaskLater(plugin, () -> ticket.run(action), delay);
                ticket.bind(task::cancel);
            }
        });
    }

    public void reply(CommandSender sender, Runnable action) {
        if (sender instanceof Player player) {
            runAtEntity(player, action, 1L);
        } else {
            runGlobal(action);
        }
    }

    private boolean submit(Consumer<Ticket> scheduling) {
        if (closed.get()) {
            return false;
        }
        Ticket ticket = new Ticket();
        tasks.add(ticket);
        if (closed.get()) {
            ticket.finish();
            return false;
        }
        try {
            scheduling.accept(ticket);
            return true;
        } catch (RuntimeException failure) {
            ticket.finish();
            if (!closed.get()) {
                throw failure;
            }
            return false;
        }
    }

    @Override
    public void close() {
        closed.set(true);
        tasks.forEach(Ticket::cancel);
        tasks.clear();
    }

    /** 处理异步任务先完成、句柄后绑定以及停用期间取消的竞态。 */
    private final class Ticket {
        private final AtomicBoolean finished = new AtomicBoolean();
        private final AtomicReference<Runnable> cancellation = new AtomicReference<>();

        void bind(Runnable cancellation) {
            this.cancellation.set(cancellation);
            if (finished.get() || closed.get()) {
                Runnable handle = this.cancellation.getAndSet(null);
                if (handle != null) {
                    handle.run();
                }
                finish();
            }
        }

        void run(Runnable action) {
            try {
                if (!finished.get() && !closed.get()) {
                    action.run();
                }
            } finally {
                finish();
            }
        }

        void finish() {
            finished.set(true);
            cancellation.set(null);
            tasks.remove(this);
        }

        void cancel() {
            finished.set(true);
            Runnable handle = cancellation.getAndSet(null);
            tasks.remove(this);
            if (handle != null) {
                handle.run();
            }
        }
    }
}
