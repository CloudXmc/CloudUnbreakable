package com.cloudxmc.unbreakable.manager;

import com.cloudxmc.unbreakable.config.ConfigurationManager;
import com.cloudxmc.unbreakable.util.MessageService;
import com.cloudxmc.unbreakable.util.SchedulerUtil;
import org.bukkit.command.CommandSender;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

/** 同时只允许一个配置 IO 任务，禁止 Region 线程等待外部结果。 */
public final class ReloadManager implements AutoCloseable {
    private final ConfigurationManager configuration;
    private final SchedulerUtil scheduler;
    private final MessageService messages;
    private final Logger logger;
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile boolean closed;

    public ReloadManager(ConfigurationManager configuration, SchedulerUtil scheduler,
                         MessageService messages, Logger logger) {
        this.configuration = configuration;
        this.scheduler = scheduler;
        this.messages = messages;
        this.logger = logger;
    }

    public void reload(CommandSender sender) {
        if (closed) {
            return;
        }
        if (!busy.compareAndSet(false, true)) {
            messages.send(sender, "reload-busy");
            return;
        }
        scheduler.runAsync(() -> {
            String result = "reloaded";
            try {
                if (closed || !configuration.reload()) {
                    return;
                }
            } catch (Exception failure) {
                result = "reload-failed";
                if (!closed) {
                    logger.warning(messages.render("configuration-error",
                            Map.of("error", String.valueOf(failure.getMessage()))));
                }
            } finally {
                busy.set(false);
            }
            String replyKey = result;
            if (!closed) {
                // 异步线程只转交调度句柄，不读取玩家在线状态、位置或背包。
                scheduler.reply(sender, () -> {
                    if (!closed) {
                        messages.send(sender, replyKey);
                    }
                });
            }
        });
    }

    @Override
    public void close() {
        closed = true;
        busy.set(false);
    }
}
