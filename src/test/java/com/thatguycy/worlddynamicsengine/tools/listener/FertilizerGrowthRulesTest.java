package com.thatguycy.worlddynamicsengine.tools.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FertilizerGrowthRulesTest {
    @Test
    void selectsTwoStageOutcomeBeforeOneStageOutcome() {
        assertEquals(2, FertilizerGrowthRules.bonusStages(0.20, 0.05, 0.049));
        assertEquals(1, FertilizerGrowthRules.bonusStages(0.20, 0.05, 0.051));
        assertEquals(0, FertilizerGrowthRules.bonusStages(0.20, 0.05, 0.25));
    }

    @Test
    void capsCombinedChanceAndRejectsInvalidValues() {
        assertEquals(2, FertilizerGrowthRules.bonusStages(0.80, 0.70, 0.69));
        assertEquals(1, FertilizerGrowthRules.bonusStages(0.80, 0.70, 0.71));
        assertEquals(0, FertilizerGrowthRules.bonusStages(
                Double.NaN, Double.POSITIVE_INFINITY, 0.5));
        assertFalse(FertilizerGrowthRules.succeeds(0.0, 0.0));
        assertTrue(FertilizerGrowthRules.succeeds(1.0, 0.999));
    }
}
