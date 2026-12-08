package com.cloudxmc.unbreakable.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ConfigurationTest {
    @Test void packagedDefaultsAndPluginDescriptorAreValid() throws Exception {
        var defaults = new YamlConfiguration();
        try (var input = getClass().getResourceAsStream("/config.yml")) {
            assertNotNull(input);
            defaults.load(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
        Settings settings = ConfigurationManager.parse(defaults, null);
        assertTrue(settings.enabled());
        assertEquals(9, settings.messages().size());
        var descriptor = new YamlConfiguration();
        try (var input = getClass().getResourceAsStream("/plugin.yml")) {
            assertNotNull(input);
            descriptor.load(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
        assertTrue(descriptor.getBoolean("folia-supported"));
        assertEquals("1.21.11", descriptor.getString("api-version"));
        assertEquals("false", descriptor.getString("permissions.cloud.use.default"));
        assertFalse(descriptor.getString("version").contains("${"));
    }

    @Test void invalidBooleanIsRejectedRatherThanSilentlyDisablingProtection() {
        var source = new YamlConfiguration();
        source.set("enabled", "maybe");
        assertThrows(InvalidConfigurationException.class, () -> ConfigurationManager.parse(source, null));
    }

    @Test void invalidMessageTypeIsRejected() {
        var source = new YamlConfiguration();
        source.set("messages.usage", 123);
        assertThrows(InvalidConfigurationException.class, () -> ConfigurationManager.parse(source, null));
    }

    @Test void missingNewKeysUseDefaultsWithoutMutatingSource() throws Exception {
        var source = new YamlConfiguration();
        source.set("enabled", false);
        var defaults = new Settings(true, Map.of("usage", "帮助"));
        var result = ConfigurationManager.parse(source, defaults);
        assertFalse(result.enabled());
        assertEquals("帮助", result.message("usage"));
        assertFalse(source.contains("messages"));
    }

    @Test void snapshotsCannotBeChangedByOriginalMapOrReader() {
        var map = new HashMap<String, String>();
        map.put("usage", "old");
        var settings = new Settings(true, map);
        map.put("usage", "new");
        assertEquals("old", settings.message("usage"));
        assertThrows(UnsupportedOperationException.class, () -> settings.messages().put("usage", "bad"));
    }
}
