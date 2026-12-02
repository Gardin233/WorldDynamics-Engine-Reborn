package com.thatguycy.worlddynamicsengine.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/**
 * 为仍使用旧式字符串的现有 Bukkit API 提供基于 Adventure 的颜色工具。
 */
public final class TextColors {
    private static final LegacyComponentSerializer SECTION_SERIALIZER =
            LegacyComponentSerializer.legacySection();
    private static final LegacyComponentSerializer AMPERSAND_SERIALIZER =
            LegacyComponentSerializer.legacyAmpersand();

    public static final char COLOR_CHAR = '\u00A7';
    public static final String AQUA = color(NamedTextColor.AQUA);
    public static final String BLUE = color(NamedTextColor.BLUE);
    public static final String DARK_BLUE = color(NamedTextColor.DARK_BLUE);
    public static final String DARK_GRAY = color(NamedTextColor.DARK_GRAY);
    public static final String GOLD = color(NamedTextColor.GOLD);
    public static final String GRAY = color(NamedTextColor.GRAY);
    public static final String GREEN = color(NamedTextColor.GREEN);
    public static final String LIGHT_PURPLE = color(NamedTextColor.LIGHT_PURPLE);
    public static final String RED = color(NamedTextColor.RED);
    public static final String RESET = "\u00A7r";
    public static final String WHITE = color(NamedTextColor.WHITE);
    public static final String YELLOW = color(NamedTextColor.YELLOW);

    private TextColors() {}

    /**
     * 转换有效的旧版颜色代码，并通过 Adventure 序列化文本。
     */
    public static String translateAlternateColorCodes(char alternateColorChar, String text) {
        if (text == null || text.isEmpty()) return text;
        String ampersandText = alternateColorChar == '&'
                ? text : replaceAlternateCodes(alternateColorChar, text);
        return SECTION_SERIALIZER.serialize(AMPERSAND_SERIALIZER.deserialize(ampersandText));
    }

    /**
     * 返回最后使用的颜色及格式代码，使换行后的旧式文本保持原有样式。
     */
    public static String getLastColors(String text) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder result = new StringBuilder();
        for (int index = text.length() - 1; index > 0; index--) {
            if (text.charAt(index - 1) != COLOR_CHAR) continue;
            char code = Character.toLowerCase(text.charAt(index));
            if (isLegacyColorCode(code) || code == 'r') {
                result.insert(0, COLOR_CHAR).insert(1, code);
                break;
            }
            if (isLegacyFormatCode(code)) {
                result.insert(0, COLOR_CHAR).insert(1, code);
            }
            index--;
        }
        return result.toString();
    }

    private static String color(NamedTextColor color) {
        String rendered = SECTION_SERIALIZER.serialize(Component.text("x", color));
        return rendered.substring(0, rendered.length() - 1);
    }

    private static String replaceAlternateCodes(char alternateColorChar, String text) {
        StringBuilder translated = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (current == alternateColorChar && i + 1 < text.length()
                    && isLegacyCode(text.charAt(i + 1))) {
                translated.append('&').append(text.charAt(++i));
            } else {
                translated.append(current);
            }
        }
        return translated.toString();
    }

    private static boolean isLegacyFormatCode(char code) {
        return code >= 'k' && code <= 'o';
    }

    private static boolean isLegacyColorCode(char code) {
        return (code >= '0' && code <= '9') || (code >= 'a' && code <= 'f');
    }

    private static boolean isLegacyCode(char code) {
        char normalized = Character.toLowerCase(code);
        return isLegacyColorCode(normalized) || isLegacyFormatCode(normalized) || normalized == 'r';
    }
}
