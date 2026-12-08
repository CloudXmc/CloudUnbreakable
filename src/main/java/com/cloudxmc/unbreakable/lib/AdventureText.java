package com.cloudxmc.unbreakable.lib;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.List;

/** 文本依赖适配集中在 lib；使用 Bukkit 原生 sendMessage(String) 发送。 */
public final class AdventureText {
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.builder()
            .character('§').hexColors().useUnusualXRepeatedCharacterHexFormat().build();

    public String render(String source) {
        return legacy.serialize(miniMessage.deserialize(source));
    }

    public String escape(String text) {
        return miniMessage.escapeTags(text);
    }

    /** 支持至少两种 RGB 颜色的安全纯文本渐变；颜色格式 #RRGGBB。 */
    public String gradient(String text, List<String> colors) {
        if (colors.size() < 2 || colors.stream().anyMatch(color -> !color.matches("#[0-9a-fA-F]{6}"))) {
            throw new IllegalArgumentException("Gradient needs at least two #RRGGBB colors");
        }
        return render("<gradient:" + String.join(":", colors) + ">" + escape(text) + "</gradient>");
    }

    public String cloudGradient(String text) {
        return gradient(text, List.of("#55ffff", "#55ff55"));
    }

    public void verifyAvailable() {
        // 直接链接官方库，不反射检测或组装调用；缺库由主类捕获 LinkageError。
        legacy.serialize(Component.text(""));
        miniMessage.deserialize("");
    }
}
