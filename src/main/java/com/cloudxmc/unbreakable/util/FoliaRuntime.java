package com.cloudxmc.unbreakable.util;

/** 只允许 onEnable 执行一次平台检测，业务代码仅读取缓存。 */
public final class FoliaRuntime {
    private static volatile Boolean folia;

    private FoliaRuntime() { }

    public static synchronized void detectOnce() {
        if (folia != null) {
            return;
        }
        try {
            // 现代 Paper 也暴露调度 API，不能只通过方法存在性识别 Folia。
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer", false,
                    FoliaRuntime.class.getClassLoader());
            folia = true;
        } catch (ClassNotFoundException ignored) {
            folia = false;
        }
    }

    public static boolean isFolia() {
        Boolean cached = folia;
        if (cached == null) {
            throw new IllegalStateException("Platform detection must run during onEnable");
        }
        return cached;
    }
}
