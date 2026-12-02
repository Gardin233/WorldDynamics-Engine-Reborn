package com.thatguycy.worlddynamicsengine.manager.ideology.mood;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 验证 {@code MoodManagerExpectation} 的预期行为及关键边界条件。
 */
class MoodManagerExpectationTest {
    @Test
    void kingAdjustmentReplacesMayorAdjustmentWhenBothRolesAreHeld() {
        assertEquals(-12, MoodManager.selectRoleExpectationAdjustment(true, -20, true, -12));
    }

    @Test
    void mayorAdjustmentAppliesWhenPlayerIsNotKing() {
        assertEquals(-8, MoodManager.selectRoleExpectationAdjustment(true, -8, false, -12));
    }

    @Test
    void noRoleAdjustmentAppliesWithoutEitherRole() {
        assertEquals(0, MoodManager.selectRoleExpectationAdjustment(false, -8, false, -12));
    }
}
