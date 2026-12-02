package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 验证 {@code RoughingItDoctrineCalculator} 的预期行为及关键边界条件。
 */
class RoughingItDoctrineCalculatorTest {
    @Test
    void acceptingAttitudeCompliesWhenSleepingOutdoors() {
        assertTrue(RoughingItDoctrineCalculator.assessOutdoorSleep(
                "gardin233:wder/roughing_it/accept", true));
    }

    @Test
    void indoorSleepAndOtherAttitudesDoNotTrigger() {
        assertNull(RoughingItDoctrineCalculator.assessOutdoorSleep("accept", false));
        assertNull(RoughingItDoctrineCalculator.assessOutdoorSleep("neutral", true));
        assertNull(RoughingItDoctrineCalculator.assessOutdoorSleep(null, true));
    }
}
