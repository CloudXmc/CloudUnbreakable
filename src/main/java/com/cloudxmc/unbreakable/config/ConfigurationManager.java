package com.cloudxmc.unbreakable.config;

import com.cloudxmc.unbreakable.lib.AdventureText;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** 负责默认文件生成、读取、校验、重载；不在 Region 回调执行磁盘 IO。 */
public final class ConfigurationManager implements AutoCloseable {
    private final File file;
    private final Supplier<InputStream> defaultResource;
    private final Runnable writeDefaultResource;
    private volatile Settings current;
    private volatile boolean closed;

    public ConfigurationManager(JavaPlugin plugin) {
        this(new File(plugin.getDataFolder(), "config.yml"), () -> plugin.getResource("config.yml"),
                () -> plugin.saveResource("config.yml", false));
    }

    ConfigurationManager(File file, Supplier<InputStream> defaultResource, Runnable writeDefaultResource) {
        this.file = file;
        this.defaultResource = defaultResource;
        this.writeDefaultResource = writeDefaultResource;
    }

    public void initialize() throws IOException, InvalidConfigurationException {
        current = readDefaults();
        saveDefault();
        reload();
    }

    public void saveDefault() {
        if (!file.exists()) {
            writeDefaultResource.run();
        }
    }

    public Settings snapshot() {
        return current;
    }

    public boolean reload() throws IOException, InvalidConfigurationException {
        if (closed) {
            return false;
        }
        // 只在启动或异步任务中读取。完整校验通过后才原子替换旧快照。
        YamlConfiguration loaded = new YamlConfiguration();
        loaded.load(file);
        Settings replacement = parse(loaded, readDefaults());
        synchronized (this) {
            if (closed) {
                return false;
            }
            current = replacement;
            return true;
        }
    }

    private Settings readDefaults() throws IOException, InvalidConfigurationException {
        try (InputStream input = defaultResource.get()) {
            if (input == null) {
                throw new IOException("config.yml resource is missing");
            }
            YamlConfiguration defaults = new YamlConfiguration();
            defaults.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            return parse(defaults, null);
        }
    }

    static Settings parse(YamlConfiguration source, Settings defaults) throws InvalidConfigurationException {
        Map<String, String> messages = new HashMap<>();
        if (defaults != null) {
            messages.putAll(defaults.messages());
        }
        var section = source.getConfigurationSection("messages");
        if (source.contains("messages") && section == null) {
            throw new InvalidConfigurationException("messages must be a YAML mapping");
        }
        if (section != null) {
            for (String key : section.getKeys(false)) {
                Object value = section.get(key);
                if (!(value instanceof String text)) {
                    throw new InvalidConfigurationException("messages." + key + " must be a string");
                }
                messages.put(key, text);
            }
        }
        // 在异步读取阶段验证渲染，避免新配置到玩家线程才暴露文本解析错误。
        AdventureText textRenderer = new AdventureText();
        for (var message : messages.entrySet()) {
            try {
                textRenderer.render(message.getValue());
            } catch (RuntimeException invalidText) {
                throw new InvalidConfigurationException("messages." + message.getKey()
                        + ": " + invalidText.getMessage());
            }
        }
        return new Settings(
                readBoolean(source, "enabled", defaults == null || defaults.enabled()),
                messages);
    }

    private static boolean readBoolean(YamlConfiguration source, String key, boolean fallback)
            throws InvalidConfigurationException {
        if (!source.contains(key)) {
            return fallback;
        }
        Object value = source.get(key);
        if (!(value instanceof Boolean result)) {
            throw new InvalidConfigurationException(key + " must be true or false");
        }
        return result;
    }

    @Override
    public synchronized void close() {
        closed = true;
        current = null;
    }
}
