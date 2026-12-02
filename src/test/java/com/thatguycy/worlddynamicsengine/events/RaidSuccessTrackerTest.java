package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code RaidSuccessTracker} 的预期行为及关键边界条件。
 */
class RaidSuccessTrackerTest {
    @Test
    void succeedsOnlyAfterEveryParticipantHasDied() {
        RaidSuccessTracker tracker = new RaidSuccessTracker();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        tracker.addParticipant(first);
        tracker.addParticipant(second);

        tracker.recordDeath(first);
        tracker.recordDeath(first);
        assertFalse(tracker.wasSuccessful());

        tracker.recordDeath(second);
        assertTrue(tracker.wasSuccessful());
    }

    @Test
    void ignoresDeathsFromPlayersOutsideTheParticipantSet() {
        RaidSuccessTracker tracker = new RaidSuccessTracker();
        UUID participant = UUID.randomUUID();
        tracker.addParticipant(participant);

        tracker.recordDeath(UUID.randomUUID());

        assertFalse(tracker.wasSuccessful());
    }

    @Test
    void succeedsWhenTheTownHasNoOnlineResidents() {
        RaidSuccessTracker tracker = new RaidSuccessTracker();
        tracker.addParticipant(UUID.randomUUID());

        assertFalse(tracker.wasSuccessfulOrTownEmpty(false));
        assertTrue(tracker.wasSuccessfulOrTownEmpty(true));
    }

    @Test
    void succeedsWhenTheOnlyParticipantWhoHasNotDiedQuits() {
        RaidSuccessTracker tracker = new RaidSuccessTracker();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        tracker.addParticipant(first);
        tracker.addParticipant(second);
        tracker.addParticipant(third);

        tracker.recordDeath(first);
        tracker.recordDeath(second);
        assertFalse(tracker.wasSuccessful());

        tracker.recordQuit(third);

        assertTrue(tracker.wasSuccessful());
    }

    @Test
    void quittingOneUnresolvedParticipantDoesNotResolveOthers() {
        RaidSuccessTracker tracker = new RaidSuccessTracker();
        UUID deadParticipant = UUID.randomUUID();
        UUID firstUnresolved = UUID.randomUUID();
        UUID secondUnresolved = UUID.randomUUID();
        tracker.addParticipant(deadParticipant);
        tracker.addParticipant(firstUnresolved);
        tracker.addParticipant(secondUnresolved);

        tracker.recordDeath(deadParticipant);
        tracker.recordQuit(firstUnresolved);

        assertFalse(tracker.wasSuccessful());
        tracker.recordQuit(secondUnresolved);
        assertTrue(tracker.wasSuccessful());
    }
}
