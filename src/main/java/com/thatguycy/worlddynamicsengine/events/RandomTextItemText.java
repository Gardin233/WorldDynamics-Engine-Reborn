package com.thatguycy.worlddynamicsengine.events;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/** 将奖励物品翻译键保留为客户端可本地化的 Adventure 组件。 */
final class RandomTextItemText {
    private static final Pattern ITEM_NAME = Pattern.compile(
            "\\[\\[wde-item:([a-zA-Z0-9_.:-]+)]]");
    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.legacySection();

    private RandomTextItemText() {
    }

    static String translatableName(String translationKey) {
        if (translationKey == null || !translationKey.matches("[a-zA-Z0-9_.:-]+")) {
            return translationKey == null ? "" : translationKey;
        }
        return "[[wde-item:" + translationKey + "]]";
    }

    static Component component(String text) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }
        Matcher matcher = ITEM_NAME.matcher(text);
        Component result = Component.empty();
        int previousEnd = 0;
        while (matcher.find()) {
            result = result.append(LEGACY.deserialize(text.substring(previousEnd, matcher.start())))
                    .append(Component.translatable(matcher.group(1)));
            previousEnd = matcher.end();
        }
        return result.append(LEGACY.deserialize(text.substring(previousEnd)));
    }
}
