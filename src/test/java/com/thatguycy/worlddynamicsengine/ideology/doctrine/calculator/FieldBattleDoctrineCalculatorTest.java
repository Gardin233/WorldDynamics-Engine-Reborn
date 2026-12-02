package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 验证 {@code FieldBattleDoctrineCalculator} 的预期行为及关键边界条件。
 */
class FieldBattleDoctrineCalculatorTest {
    @Test
    void rewardsEnjoyAttitudeOnlyInWilderness() {
        assertTrue(FieldBattleDoctrineCalculator.earnsWildernessBonus("enjoy", true));
        assertFalse(FieldBattleDoctrineCalculator.earnsWildernessBonus("enjoy", false));
        assertFalse(FieldBattleDoctrineCalculator.earnsWildernessBonus("neutral", true));
    }

    @Test
    void acceptsNamespacedAttitudeIds() {
        assertTrue(FieldBattleDoctrineCalculator.earnsWildernessBonus(
                "gardin233:wder/field_battle/enjoy", true));
    }

    @Test
    void ignoresMissingAttitudes() {
        assertFalse(FieldBattleDoctrineCalculator.earnsWildernessBonus(null, true));
        assertFalse(FieldBattleDoctrineCalculator.earnsWildernessBonus("", true));
    }
}
