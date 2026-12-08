package com.cloudxmc.unbreakable.manager;

import com.cloudxmc.unbreakable.config.ConfigurationManager;
import com.cloudxmc.unbreakable.util.MessageService;
import com.cloudxmc.unbreakable.util.SchedulerUtil;
import org.bukkit.command.CommandSender;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.Callable;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Logger;

/** 同时只允许一个配置 IO 任务，禁止 Region 线程等待外部结果。 */
public final class ReloadManager implements AutoCloseable {
    private final Callable<Boolean> reloadConfiguration;
    private final Function<Runnable, Boolean> submitAsync;
    private final BiConsumer<CommandSender, Runnable> reply;
    private final BiConsumer<CommandSender, String> send;
    private final Consumer<Exception> reportFailure;
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile boolean closed;

    public ReloadManager(ConfigurationManager configuration, SchedulerUtil scheduler,
                         MessageService messages, Logger logger) {
        this(configuration::reload, scheduler::tryRunAsync, scheduler::reply, messages::send,
                failure -> logger.warning(messages.render("configuration-error",
                        Map.of("error", String.valueOf(failure.getMessage())))));
    }

    // 注入外部操作，便于确定性验证调度拒绝、IO 失败及停用竞态，不依赖真实服务器。
    ReloadManager(Callable<Boolean> reloadConfiguration, Function<Runnable, Boolean> submitAsync,
                  BiConsumer<CommandSender, Runnable> reply, BiConsumer<CommandSender, String> send,
                  Consumer<Exception> reportFailure) {
        this.reloadConfiguration = reloadConfiguration;
        this.submitAsync = submitAsync;
        this.reply = reply;
        this.send = send;
        this.reportFailure = reportFailure;
    }

    public void reload(CommandSender sender) {
        if (closed) {
            return;
        }
        if (!busy.compareAndSet(false, true)) {
            send.accept(sender, "reload-busy");
            return;
        }
        boolean accepted = false;
        try {
            accepted = submitAsync.apply(() -> performReload(sender));
            if (!accepted && !closed) {
                send.accept(sender, "reload-failed");
            }
        } catch (RuntimeException failure) {
            if (!closed) {
                reportFailure.accept(failure);
                send.accept(sender, "reload-failed");
            }
        } finally {
            // 提交异常/拒绝时异步任务根本不会执行，必须由提交方释放忙状态。
            if (!accepted) {
                busy.set(false);
            }
        }
    }

    private void performReload(CommandSender sender) {
        String result = "reloaded";
        try {
            if (closed || !reloadConfiguration.call()) {
                return;
            }
        } catch (Exception failure) {
            result = "reload-failed";
            if (!closed) {
                reportFailure.accept(failure);
            }
        } finally {
            busy.set(false);
        }
        String replyKey = result;
        if (!closed) {
            // 异步线程只转交调度句柄，不读取玩家在线状态、位置或背包。
            reply.accept(sender, () -> {
                if (!closed) {
                    send.accept(sender, replyKey);
                }
            });
        }
    }

    @Override
    public void close() {
        closed = true;
        busy.set(false);
    }
}
