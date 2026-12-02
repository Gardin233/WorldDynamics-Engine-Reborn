package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import java.util.Locale;

/** 仅当接受该戒律的信徒在户外睡觉时应用艰苦生活心情效果。 */
public final class RoughingItDoctrineCalculator {
    private RoughingItDoctrineCalculator() {}

    public static Boolean assessOutdoorSleep(String attitude, boolean outdoors) {
        return outdoors && "accept".equals(localId(attitude)) ? Boolean.TRUE : null;
    }

    private static String localId(String attitude) {
        if (attitude == null || attitude.isBlank()) return "";
        int separator = attitude.lastIndexOf('/');
        return (separator < 0 ? attitude : attitude.substring(separator + 1))
                .trim().toLowerCase(Locale.ROOT);
    }
}
