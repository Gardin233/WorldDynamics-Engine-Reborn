package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 验证 {@code PhantomMigrationComposition} 的预期行为及关键边界条件。
 */
class PhantomMigrationCompositionTest {
    @Test
    void phantomCountScalesWithStrengthAndHonorsMinimumAndMaximum() {
        assertEquals(3, PhantomMigrationComposition.phantomCount(1, 0.5D, 3, 40));
        assertEquals(10, PhantomMigrationComposition.phantomCount(20, 0.5D, 3, 40));
        assertEquals(40, PhantomMigrationComposition.phantomCount(100, 0.5D, 3, 40));
    }

    @Test
    void invalidStrengthOrRateDisablesMigration() {
        assertEquals(0, PhantomMigrationComposition.phantomCount(0, 0.5D, 3, 40));
        assertEquals(0, PhantomMigrationComposition.phantomCount(10, 0.0D, 3, 40));
        assertEquals(0, PhantomMigrationComposition.phantomCount(10, Double.NaN, 3, 40));
        assertEquals(0, PhantomMigrationComposition.phantomCount(10, 0.5D, 3, 0));
    }

    @Test
    void phantomMigrationIsEligibleOnlyDuringNight() {
        assertEquals(false, PhantomMigrationEvent.isNight(12_999L));
        assertEquals(true, PhantomMigrationEvent.isNight(13_000L));
        assertEquals(true, PhantomMigrationEvent.isNight(22_999L));
        assertEquals(false, PhantomMigrationEvent.isNight(23_000L));
        assertEquals(false, PhantomMigrationEvent.isNight(24_000L));
    }
}
