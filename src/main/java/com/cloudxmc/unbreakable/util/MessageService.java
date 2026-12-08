package com.cloudxmc.unbreakable.util;

import com.cloudxmc.unbreakable.config.ConfigurationManager;
import com.cloudxmc.unbreakable.config.Settings;
import com.cloudxmc.unbreakable.lib.AdventureText;
import org.bukkit.command.CommandSender;

import java.util.Map;

public final class MessageService {
    private final ConfigurationManager configuration;
    private final AdventureText text;

    public MessageService(ConfigurationManager configuration, AdventureText text) {
        this.configuration = configuration;
        this.text = text;
    }

    public void send(CommandSender sender, String key) {
        sender.sendMessage(render(key, Map.of()));
    }

    public String render(String key, Map<String, String> replacements) {
        Settings settings = configuration.snapshot();
        if (settings == null) {
            return key;
        }
        String source = settings.message(key);
        for (var replacement : replacements.entrySet()) {
            source = source.replace("{" + replacement.getKey() + "}", text.escape(replacement.getValue()));
        }
        return text.render(source);
    }
}
