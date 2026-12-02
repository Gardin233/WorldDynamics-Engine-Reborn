package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thatguycy.worlddynamicsengine.manager.ideology.mood.MoodManager;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code MoodChance} 的预期行为及关键边界条件。
 */
class MoodChanceTest {
    @Test
    void collapseChanceIsZeroAtNeutralAndTwoPercentPerPointBelowFifty() {
        assertEquals(0.0, MoodManager.getOutcomeChancePercent(50), 0.0001);
        assertEquals(2.0, MoodManager.getOutcomeChancePercent(49), 0.0001);
        assertEquals(0.0, MoodManager.getOutcomeChancePercent(51), 0.0001);
        assertEquals(100.0, MoodManager.getOutcomeChancePercent(0), 0.0001);
        assertEquals(0.0, MoodManager.getOutcomeChancePercent(100), 0.0001);
    }

    @Test
    void chanceCalculationClampsInvalidMoodValues() {
        assertEquals(100.0, MoodManager.getOutcomeChancePercent(-20), 0.0001);
        assertEquals(0.0, MoodManager.getOutcomeChancePercent(120), 0.0001);
    }
}
