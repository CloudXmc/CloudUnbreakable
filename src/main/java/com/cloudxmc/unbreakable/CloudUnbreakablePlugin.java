package com.cloudxmc.unbreakable;

import com.cloudxmc.unbreakable.command.ReloadCommand;
import com.cloudxmc.unbreakable.command.ReloadCompleter;
import com.cloudxmc.unbreakable.config.ConfigurationManager;
import com.cloudxmc.unbreakable.lib.AdventureText;
import com.cloudxmc.unbreakable.listener.DurabilityListener;
import com.cloudxmc.unbreakable.manager.ReloadManager;
import com.cloudxmc.unbreakable.manager.DurabilityManager;
import com.cloudxmc.unbreakable.util.FoliaRuntime;
import com.cloudxmc.unbreakable.util.MessageService;
import com.cloudxmc.unbreakable.util.PermissionService;
import com.cloudxmc.unbreakable.util.SchedulerUtil;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.Objects;

public final class CloudUnbreakablePlugin extends JavaPlugin {
    private ConfigurationManager configuration;
    private SchedulerUtil scheduler;
    private ReloadManager reloadManager;
    private MessageService messages;

    @Override
    public void onEnable() {
        FoliaRuntime.detectOnce();
        configuration = new ConfigurationManager(this);
        try {
            configuration.initialize();
            AdventureText text = new AdventureText();
            text.verifyAvailable();
            messages = new MessageService(configuration, text);
            scheduler = new SchedulerUtil(this);
            PermissionService permissions = new PermissionService();
            reloadManager = new ReloadManager(configuration, scheduler, messages, getLogger());
            var command = Objects.requireNonNull(getCommand("clouddurability"));
            command.setExecutor(new ReloadCommand(reloadManager, permissions, messages));
            command.setTabCompleter(new ReloadCompleter(permissions));
            getServer().getPluginManager().registerEvents(
                    new DurabilityListener(new DurabilityManager(configuration::snapshot, permissions),
                            scheduler::owns), this);
            getLogger().info(messages.render("enabled", Map.of(
                    "version", getDescription().getVersion(),
                    "platform", FoliaRuntime.isFolia() ? "Folia" : "Bukkit/Paper")));
        } catch (LinkageError missingLibrary) {
            getLogger().severe(configuration.snapshot().message("dependency-missing"));
            getServer().getPluginManager().disablePlugin(this);
        } catch (Exception invalidConfiguration) {
            var snapshot = configuration.snapshot();
            if (snapshot != null) {
                getLogger().severe(snapshot.message("configuration-error")
                        .replace("{error}", String.valueOf(invalidConfiguration.getMessage())));
            }
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        // 先阻断回调，后取消任务，再注销监听器，最后释放配置快照。
        if (reloadManager != null) {
            reloadManager.close();
        }
        if (scheduler != null) {
            scheduler.close();
        }
        HandlerList.unregisterAll(this);
        var command = getCommand("clouddurability");
        if (command != null) {
            command.setExecutor(null);
            command.setTabCompleter(null);
        }
        if (messages != null && configuration.snapshot() != null) {
            getLogger().info(messages.render("disabled", Map.of()));
        }
        if (configuration != null) {
            configuration.close();
        }
        reloadManager = null;
        scheduler = null;
        messages = null;
        configuration = null;
    }
}
