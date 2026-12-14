package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DimensionTravelDoctrineCalculatorTest {
    private static final long GRACE_PERIOD = 7L * 24L * 60L * 60L * 1000L;

    @Test
    void lovingTheDimensionRequiresARecentVisitAfterTheInitialGracePeriod() {
        assertTrue(assess("love", 6L * 24L * 60L * 60L * 1000L, 0L, 0L));
        assertFalse(assess("love", 8L * 24L * 60L * 60L * 1000L, 0L, 0L));
        assertTrue(assess("love", 12L * 24L * 60L * 60L * 1000L,
                0L, 10L * 24L * 60L * 60L * 1000L));
        assertFalse(assess("love", 18L * 24L * 60L * 60L * 1000L,
                0L, 10L * 24L * 60L * 60L * 1000L));
    }

    @Test
    void hatingTheDimensionIsViolatedByRecentVisitsButNotByLongAbsence() {
        assertTrue(assess("hate", 100L, 0L, 0L));
        assertFalse(assess("hate", 2L * 24L * 60L * 60L * 1000L,
                0L, 1L * 24L * 60L * 60L * 1000L));
        assertTrue(assess("hate", 10L * 24L * 60L * 60L * 1000L,
                0L, 1L * 24L * 60L * 60L * 1000L));
        assertNull(DimensionTravelDoctrineCalculator.assess(
                "indifferent", 0L, 0L, 0L, GRACE_PERIOD));
    }

    private static boolean assess(String attitude, long now, long trackingStartedAt,
                                  long lastVisitedAt) {
        return DimensionTravelDoctrineCalculator.assess(
                attitude, now, Math.max(1L, trackingStartedAt), lastVisitedAt, GRACE_PERIOD);
    }
}
