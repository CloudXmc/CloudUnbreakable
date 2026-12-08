package com.cloudxmc.unbreakable.util;

import com.cloudxmc.unbreakable.config.Settings;
import com.cloudxmc.unbreakable.lib.AdventureText;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MessageServiceTest {
    @Test void replacementValuesAreEscapedAndNeverExpandedAsOtherPlaceholders() {
        var service = new MessageService(() -> new Settings(true,
                Map.of("test", "{error} {version}")), new AdventureText());
        var values = new LinkedHashMap<String, String>();
        values.put("error", "{version}<red>$1\\literal");
        values.put("version", "1.0.2");
        assertEquals("{version}<red>$1\\literal 1.0.2", service.render("test", values));
    }

    @Test void missingReplacementIsPreserved() {
        var service = new MessageService(() -> new Settings(true,
                Map.of("test", "{unknown}")), new AdventureText());
        assertEquals("{unknown}", service.render("test", Map.of()));
    }

    @Test void startupFallbackMessagesDoNotNeedConfigurationSnapshot() {
        var startup = new StartupMessages();
        var message = startup.error("dependency-error", new NoClassDefFoundError("missing"));
        assertTrue(message.contains("插件依赖链接失败"));
        assertTrue(message.contains("missing"));
        startup.clearCache();
    }
}
