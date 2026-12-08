package com.cloudxmc.unbreakable.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ConfigurationTest {
    @TempDir Path directory;
    @Test void packagedDefaultsAndPluginDescriptorAreValid() throws Exception {
        var defaults = new YamlConfiguration();
        try (var input = getClass().getResourceAsStream("/config.yml")) {
            assertNotNull(input);
            defaults.load(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
        Settings settings = ConfigurationManager.parse(defaults, null);
        assertTrue(settings.enabled());
        assertTrue(settings.messages().containsKey("unsupported-sender"));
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

    @Test void failedReloadKeepsPreviousSnapshotAndNextValidReloadSucceeds() throws Exception {
        Path file = directory.resolve("config.yml");
        Files.writeString(file, "enabled: true\nmessages:\n  usage: '<green>旧配置</green>'\n");
        byte[] defaults = "enabled: true\nmessages:\n  usage: '默认'\n".getBytes(StandardCharsets.UTF_8);
        var manager = new ConfigurationManager(file.toFile(), () -> new ByteArrayInputStream(defaults),
                () -> fail("existing file must not be overwritten"));
        manager.initialize();
        Settings previous = manager.snapshot();
        Files.writeString(file, "enabled: maybe\n");
        assertThrows(InvalidConfigurationException.class, manager::reload);
        assertSame(previous, manager.snapshot());
        Files.writeString(file, "enabled: false\n");
        assertTrue(manager.reload());
        assertFalse(manager.snapshot().enabled());
        manager.close();
    }

    @Test void closedManagerRejectsReloadWithoutTouchingDeletedFile() throws Exception {
        Path file = directory.resolve("config.yml");
        Files.writeString(file, "enabled: true\n");
        byte[] defaults = "enabled: true\n".getBytes(StandardCharsets.UTF_8);
        var manager = new ConfigurationManager(file.toFile(), () -> new ByteArrayInputStream(defaults),
                () -> fail("unexpected default write"));
        manager.initialize();
        manager.close();
        Files.delete(file);
        assertFalse(manager.reload());
        assertNull(manager.snapshot());
    }
}
