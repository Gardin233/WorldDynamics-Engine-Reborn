package com.thatguycy.worlddynamicsengine.manager.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RandomTextTaskDeadlineTest {
    @Test
    void rsDeadlineUsesMinecraftTicks() {
        RandomTextTaskDeadline deadline = RandomTextTaskDeadline.start(
                RandomTextTaskDeadline.Clock.RS, "days", 2L, 100L);

        assertEquals(48_100L, deadline.expiresAt());
        assertFalse(deadline.isExpired(48_099L));
        assertTrue(deadline.isExpired(48_100L));
    }

    @Test
    void realDeadlineUsesWallClockMilliseconds() {
        RandomTextTaskDeadline deadline = RandomTextTaskDeadline.start(
                RandomTextTaskDeadline.Clock.REAL, "hours", 3L, 1_000L);

        assertEquals(10_801_000L, deadline.expiresAt());
        assertEquals(10_800_000L, deadline.remaining(1_000L));
    }

    @Test
    void invalidClockDefaultsToRealTimeAndDurationIsBounded() {
        assertEquals(RandomTextTaskDeadline.Clock.REAL,
                RandomTextTaskDeadline.parseClock("wall-clock"));
        RandomTextTaskDeadline deadline = RandomTextTaskDeadline.start(
                RandomTextTaskDeadline.Clock.REAL, "days", Long.MAX_VALUE, 0L);

        assertEquals(3_650L * 86_400_000L, deadline.expiresAt());
    }
}
