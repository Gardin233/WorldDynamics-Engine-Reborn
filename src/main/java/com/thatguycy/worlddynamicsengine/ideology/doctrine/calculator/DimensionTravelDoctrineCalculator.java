package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import java.util.Locale;

/** Evaluates whether recent Nether or End travel matches a player's doctrine attitude. */
public final class DimensionTravelDoctrineCalculator {
    private DimensionTravelDoctrineCalculator() {}

    public static Boolean assess(String attitudeId, long now, long trackingStartedAt,
                                 long lastVisitedAt, long gracePeriodMillis) {
        if (attitudeId == null || gracePeriodMillis <= 0L) return null;
        int separator = attitudeId.lastIndexOf('/');
        String attitude = (separator < 0 ? attitudeId : attitudeId.substring(separator + 1))
                .trim().toLowerCase(Locale.ROOT);
        boolean withinGracePeriod = isWithinGracePeriod(
                now, lastVisitedAt > 0L ? lastVisitedAt : trackingStartedAt,
                gracePeriodMillis);
        boolean visitedRecently = lastVisitedAt > 0L
                && isWithinGracePeriod(now, lastVisitedAt, gracePeriodMillis);
        return switch (attitude) {
            case "love" -> withinGracePeriod;
            case "hate" -> !visitedRecently;
            default -> null;
        };
    }

    private static boolean isWithinGracePeriod(long now, long referenceAt, long gracePeriodMillis) {
        return referenceAt > 0L && (now < referenceAt || now - referenceAt < gracePeriodMillis);
    }
}
