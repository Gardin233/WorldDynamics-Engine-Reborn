package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code LightningStormEvent} 的预期行为及关键边界条件。
 */
class LightningStormEventTest {
    @Test
    void randomCountsStayWithinConfiguredInclusiveBounds() {
        Random random = new Random(23L);

        for (int index = 0; index < 500; index++) {
            int strikeCount = LightningStormEvent.randomBetween(random, 10, 15);
            int intervalSeconds = LightningStormEvent.randomBetween(random, 1, 3);

            assertTrue(strikeCount >= 10 && strikeCount <= 15);
            assertTrue(intervalSeconds >= 1 && intervalSeconds <= 3);
        }
    }

    @Test
    void supportsRangesWithOnlyOnePossibleValue() {
        assertEquals(12, LightningStormEvent.randomBetween(new Random(1L), 12, 12));
    }

    @Test
    void rejectsAnInvertedRandomRange() {
        assertThrows(IllegalArgumentException.class,
                () -> LightningStormEvent.randomBetween(new Random(1L), 5, 3));
    }
}
