package com.cloudxmc.unbreakable.util;

import com.cloudxmc.unbreakable.config.ConfigurationManager;
import com.cloudxmc.unbreakable.config.Settings;
import com.cloudxmc.unbreakable.lib.AdventureText;
import org.bukkit.command.CommandSender;

import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MessageService {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}]+)}");
    private final Supplier<Settings> settingsSupplier;
    private final AdventureText text;

    public MessageService(ConfigurationManager configuration, AdventureText text) {
        this(configuration::snapshot, text);
    }

    public MessageService(Supplier<Settings> settingsSupplier, AdventureText text) {
        this.settingsSupplier = settingsSupplier;
        this.text = text;
    }

    public void send(CommandSender sender, String key) {
        sender.sendMessage(render(key, Map.of()));
    }

    public String render(String key, Map<String, String> replacements) {
        Settings settings = settingsSupplier.get();
        if (settings == null) {
            return key;
        }
        // 单次替换原模板，不把占位值中的 {key} 当作第二轮模板再次处理。
        String source = PLACEHOLDER.matcher(settings.message(key)).replaceAll(match -> {
            String value = replacements.get(match.group(1));
            return Matcher.quoteReplacement(value == null ? match.group() : text.escape(value));
        });
        return text.render(source);
    }
}
