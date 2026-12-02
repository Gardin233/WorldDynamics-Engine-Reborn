package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 验证 {@code IndoorsDoctrineCalculator} 的预期行为及关键边界条件。
 */
class IndoorsDoctrineCalculatorTest {
    @Test
    void skyLightBelowTenIsIndoorForLoveAttitude() {
        assertTrue(IndoorsDoctrineCalculator.assess(0, "love"));
        assertTrue(IndoorsDoctrineCalculator.assess(9, "gardin233:wder/indoors/love"));
    }

    @Test
    void skyLightTenOrHigherIsOutdoorForLoveAttitude() {
        assertFalse(IndoorsDoctrineCalculator.assess(10, "love"));
        assertFalse(IndoorsDoctrineCalculator.assess(15, "love"));
    }

    @Test
    void unsupportedAttitudeDoesNotCreateAMoodOutcome() {
        assertNull(IndoorsDoctrineCalculator.assess(5, "neutral"));
        assertNull(IndoorsDoctrineCalculator.assess(5, null));
    }
}
