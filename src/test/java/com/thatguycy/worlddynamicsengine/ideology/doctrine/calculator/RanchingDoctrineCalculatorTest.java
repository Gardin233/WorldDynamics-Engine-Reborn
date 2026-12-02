package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 验证 {@code RanchingDoctrineCalculator} 的预期行为及关键边界条件。
 */
class RanchingDoctrineCalculatorTest {
    @Test
    void primaryAndNeutralAttitudesAcceptBreeding() {
        assertTrue(RanchingDoctrineCalculator.assess("gardin233:wder/ranching/primary"));
        assertTrue(RanchingDoctrineCalculator.assess("gardin233:wder/ranching/none"));
        assertTrue(RanchingDoctrineCalculator.assess("neutral"));
    }

    @Test
    void opposingAttitudeTreatsBreedingAsViolation() {
        assertFalse(RanchingDoctrineCalculator.assess("gardin233:wder/ranching/oppose"));
    }

    @Test
    void unknownAttitudesDoNotProduceMoodChanges() {
        assertNull(RanchingDoctrineCalculator.assess(null));
        assertNull(RanchingDoctrineCalculator.assess("gardin233:wder/ranching/custom"));
    }
}
