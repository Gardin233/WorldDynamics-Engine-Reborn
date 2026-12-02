package com.thatguycy.worlddynamicsengine;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 验证 {@code LocaleMessages} 的预期行为及关键边界条件。
 */
class LocaleMessagesTest {
    @TempDir Path folder;
    private final ArrayList<String> warnings = new ArrayList<>();
    private final Map<String, String> resources = Map.of(
            "lang/es/messages.yml", "hello: bundled-es\nbase: bundled-base",
            "lang/zh_cn/messages.yml", "fallback: bundled-zh",
            "lang/en/messages.yml", "fallback: bundled-en\nonlyEn: '%s: %.2f'\nbad: '%d'");
    private final LocaleMessages messages = new LocaleMessages(
            path -> new ByteArrayInputStream(resources.get(path).getBytes(StandardCharsets.UTF_8)), warnings::add);

    @Test
    void prefersRegionalThenBaseOverridesAndIgnoresShadowedLegacyFile() throws IOException {
        Path lang = Files.createDirectory(folder.resolve("lang"));
        Path regional = Files.createDirectory(lang.resolve("es_mx"));
        Path base = Files.createDirectory(lang.resolve("es"));
        Files.writeString(regional.resolve("messages.yml"), "hello: regional");
        Files.writeString(base.resolve("messages.yml"), "hello: base\nbase: disk");
        Files.writeString(lang.resolve("messages_es.yml"), "flatOnly: legacy-flat");
        Path legacy = folder.resolve("messages_es.yml");
        Files.writeString(legacy, "hello: legacy\nlegacyOnly: legacy-value");
        messages.reload(folder.toFile());
        assertEquals("regional", messages.get(" ES-MX ", "hello"));
        assertEquals("disk", messages.get("es-MX", "base"));
        assertEquals("legacy-value", messages.get("es", "legacyOnly"));
        assertEquals("legacy-flat", messages.get("es", "flatOnly"));
        Files.delete(base.resolve("messages.yml"));
        messages.reload(folder.toFile());
        assertEquals("legacy", messages.get("es", "hello"));
        assertEquals("bundled-base", messages.get("es-MX", "base"));
    }

    @Test
    void fallsBackToChineseThenEnglishThenKey() throws IOException {
        Path zh = Files.createDirectories(folder.resolve("lang/zh_cn"));
        Files.writeString(zh.resolve("messages.yml"), "custom: custom-zh");
        messages.reload(folder.toFile());
        assertEquals("custom-zh", messages.get("ZH-Hans", "custom"));
        assertEquals("bundled-zh", messages.get("fr", "fallback"));
        assertEquals("bundled-en", messages.get(null, "fallback"));
        assertEquals("bundled-es", messages.get("es-MX", "hello"));
        assertEquals("missing", messages.get("es", "missing"));
        assertNull(messages.get("en", null));
    }

    @Test
    void preservesFormatFailuresAndLogsTheKey() {
        messages.reload(folder.toFile());
        assertEquals("cost: 1.50", messages.format("es", "onlyEn", "cost", 1.5));
        assertEquals("%d", messages.format("en", "bad"));
        assertTrue(warnings.isEmpty());
        assertEquals("%d", messages.format("en", "bad", "not a number"));
        assertTrue(warnings.getFirst().contains("bad"));
    }
}
