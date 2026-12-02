package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code RaidDefenseTracker} 的预期行为及关键边界条件。
 */
class RaidDefenseTrackerTest {
    @Test
    void succeedsAfterConfiguredShareOfRaidMobsDies() {
        RaidDefenseTracker tracker = new RaidDefenseTracker(8, 75);

        for (int i = 0; i < 5; i++) {
            assertFalse(tracker.recordDeath(UUID.randomUUID()));
        }
        assertTrue(tracker.recordDeath(UUID.randomUUID()));
    }

    @Test
    void roundsRequiredDeathsDownForSmallRaids() {
        RaidDefenseTracker tracker = new RaidDefenseTracker(3, 75);

        assertFalse(tracker.recordDeath(UUID.randomUUID()));
        assertTrue(tracker.recordDeath(UUID.randomUUID()));
    }

    @Test
    void requiresAtLeastOneKillForSmallRaids() {
        RaidDefenseTracker tracker = new RaidDefenseTracker(1, 75);

        assertTrue(tracker.recordDeath(UUID.randomUUID()));
    }

    @Test
    void duplicateDeathsDoNotAdvanceDefenseProgress() {
        RaidDefenseTracker tracker = new RaidDefenseTracker(2, 50);
        UUID mobId = UUID.randomUUID();

        assertTrue(tracker.recordDeath(mobId));
        assertFalse(tracker.recordDeath(mobId));
        assertEquals(1, tracker.deaths());
    }

    @Test
    void elapsedRaidTimeLowersTheDefensePercentageByOnePointPerInterval() {
        long intervalTicks = 10L * 60L * 20L;

        assertEquals(75, RaidDefenseTracker.decayedSuccessPercentage(75, 0L, intervalTicks));
        assertEquals(74, RaidDefenseTracker.decayedSuccessPercentage(75, intervalTicks, intervalTicks));
        assertEquals(73, RaidDefenseTracker.decayedSuccessPercentage(75, intervalTicks * 2L, intervalTicks));
    }

    @Test
    void decayedDefensePercentageNeverFallsBelowOnePercent() {
        assertEquals(1, RaidDefenseTracker.decayedSuccessPercentage(2, 60_000L, 1L));
    }

    @Test
    void lowerThresholdCanCompleteDefenseWithoutAnotherMobDeath() {
        RaidDefenseTracker tracker = new RaidDefenseTracker(8, 75);
        for (int i = 0; i < 5; i++) {
            tracker.recordDeath(UUID.randomUUID(), 75);
        }

        assertFalse(tracker.isDefenseSuccessful(75));
        assertTrue(tracker.isDefenseSuccessful(74));
    }
}
