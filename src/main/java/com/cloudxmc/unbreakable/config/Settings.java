package com.cloudxmc.unbreakable.config;

import java.util.Map;

/** 一次发布完整不可变快照，事件线程无需锁，也不共享可变 YamlConfiguration。 */
public record Settings(boolean enabled, Map<String, String> messages) {
    public Settings {
        messages = Map.copyOf(messages);
    }

    public String message(String key) {
        return messages.getOrDefault(key, key);
    }
}
