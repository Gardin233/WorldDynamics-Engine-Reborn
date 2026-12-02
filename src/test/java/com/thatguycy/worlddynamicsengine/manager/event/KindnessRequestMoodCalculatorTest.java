package com.thatguycy.worlddynamicsengine.manager.event;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class KindnessRequestMoodCalculatorTest {
    @Test
    void helpingProducesCultureWeightedPositiveMood() {
        assertEquals(6, KindnessRequestMoodCalculator.delta(3, 2, true));
    }

    @Test
    void refusingProducesCultureWeightedNegativeMood() {
        assertEquals(-6, KindnessRequestMoodCalculator.delta(3, 2, false));
    }

    @Test
    void neutralAndInvalidValuesDoNotChangeMood() {
        assertEquals(0, KindnessRequestMoodCalculator.delta(0, 2, true));
        assertEquals(0, KindnessRequestMoodCalculator.delta(2, 0, false));
        assertEquals(0, KindnessRequestMoodCalculator.delta(-3, 2, false));
    }

    @Test
    void moodChangesAreBounded() {
        assertEquals(100, KindnessRequestMoodCalculator.delta(50, 10, true));
        assertEquals(-100, KindnessRequestMoodCalculator.delta(50, 10, false));
    }
}
