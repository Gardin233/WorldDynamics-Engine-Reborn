package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import java.util.Locale;

/** 判断配置的戒律态度是否认可野战。 */
public final class FieldBattleDoctrineCalculator {
    private FieldBattleDoctrineCalculator() {}

    public static boolean earnsWildernessBonus(String attitudeId, boolean wilderness) {
        if (!wilderness || attitudeId == null || attitudeId.isBlank()) return false;
        String normalized = attitudeId.trim().toLowerCase(Locale.ROOT);
        int separator = Math.max(normalized.lastIndexOf('/'), normalized.lastIndexOf(':'));
        String localId = separator < 0 ? normalized : normalized.substring(separator + 1);
        return localId.equals("enjoy");
    }
}
