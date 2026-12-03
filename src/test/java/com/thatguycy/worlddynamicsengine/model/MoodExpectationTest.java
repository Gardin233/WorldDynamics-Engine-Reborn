package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thatguycy.worlddynamicsengine.manager.ideology.mood.MoodManager;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code MoodExpectation} 的预期行为及关键边界条件。
 */
class MoodExpectationTest {
    @Test
    void newPlayerExpectationStepsDownAtTownWealthThresholds() {
        List<Integer> bonuses = List.of(30, 24, 18, 12, 6, 0);
        List<Double> thresholds = List.of(0D, 10_000D, 25_000D, 50_000D, 100_000D, 250_000D);

        assertEquals(30, MoodManager.getTownWealthExpectationBonus(0D, thresholds, bonuses));
        assertEquals(30, MoodManager.getTownWealthExpectationBonus(9_999D, thresholds, bonuses));
        assertEquals(24, MoodManager.getTownWealthExpectationBonus(10_000D, thresholds, bonuses));
        assertEquals(18, MoodManager.getTownWealthExpectationBonus(25_000D, thresholds, bonuses));
        assertEquals(12, MoodManager.getTownWealthExpectationBonus(50_000D, thresholds, bonuses));
        assertEquals(6, MoodManager.getTownWealthExpectationBonus(100_000D, thresholds, bonuses));
        assertEquals(0, MoodManager.getTownWealthExpectationBonus(250_000D, thresholds, bonuses));
        assertEquals(30, MoodManager.getTownWealthExpectationBonus(Double.NaN, thresholds, bonuses));
    }
}
