package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 验证 {@code MulticulturalismDoctrineCalculator} 的预期行为及关键边界条件。
 */
class MulticulturalismDoctrineCalculatorTest {
    @Test
    void prejudiceAttitudesAreViolatedOncePerDifferentFaithResident() {
        var assessment = MulticulturalismDoctrineCalculator.assess(
                "gardin233:wder/multiculturalism/strong_prejudice", 4);

        assertEquals(false, assessment.compliant());
        assertEquals(4, assessment.differentFaithResidents());
    }

    @Test
    void approvingAttitudesComplyOncePerDifferentFaithResident() {
        var assessment = MulticulturalismDoctrineCalculator.assess("noble", 3);

        assertEquals(true, assessment.compliant());
        assertEquals(3, assessment.differentFaithResidents());
    }

    @Test
    void neutralAttitudeAndHomogeneousTownHaveNoMoodOutcome() {
        assertEquals(MulticulturalismDoctrineCalculator.Assessment.none(),
                MulticulturalismDoctrineCalculator.assess("neutral", 5));
        assertEquals(MulticulturalismDoctrineCalculator.Assessment.none(),
                MulticulturalismDoctrineCalculator.assess("strong_prejudice", 0));
    }
}
