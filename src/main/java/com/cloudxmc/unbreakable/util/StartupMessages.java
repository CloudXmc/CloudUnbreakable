package com.cloudxmc.unbreakable.util;

import java.util.Locale;
import java.util.ResourceBundle;

/** 文本库和 YAML 尚未可用时，启动错误只能使用不依赖它们的内置消息资源。 */
public final class StartupMessages {
    private final ResourceBundle messages = ResourceBundle.getBundle("startup", Locale.ROOT,
            StartupMessages.class.getClassLoader());

    public String error(String key, Throwable failure) {
        return messages.getString(key).replace("{error}", failure.toString());
    }

    public void clearCache() {
        ResourceBundle.clearCache(StartupMessages.class.getClassLoader());
    }
}
