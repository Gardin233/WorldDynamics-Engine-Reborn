package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import java.util.Locale;

/** 根据畜牧戒律态度对繁殖动物的行为进行分类。 */
public final class RanchingDoctrineCalculator {
    private RanchingDoctrineCalculator() {}

    public static Boolean assess(String attitude) {
        String localId = localId(attitude);
        if ("primary".equals(localId) || "none".equals(localId) || "neutral".equals(localId)) {
            return true;
        }
        if ("oppose".equals(localId)) {
            return false;
        }
        return null;
    }

    private static String localId(String id) {
        if (id == null || id.isBlank()) return "";
        int separator = id.lastIndexOf('/');
        return id.substring(separator + 1).trim().toLowerCase(Locale.ROOT);
    }
}
