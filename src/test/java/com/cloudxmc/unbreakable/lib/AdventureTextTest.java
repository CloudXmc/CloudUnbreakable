package com.cloudxmc.unbreakable.lib;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AdventureTextTest {
    @Test void rgbAndGradientMessagesRenderUsingRuntimeLibraries() {
        var text = new AdventureText();
        text.verifyAvailable();
        assertTrue(text.render("<#123456>中文</#123456>").contains("§x§1§2§3§4§5§6"));
        assertTrue(text.cloudGradient("云端").contains("云"));
        assertThrows(IllegalArgumentException.class, () -> text.gradient("test", List.of("red")));
    }
}
