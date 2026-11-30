package com.thatguycy.worlddynamicsengine.manager.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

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
}
