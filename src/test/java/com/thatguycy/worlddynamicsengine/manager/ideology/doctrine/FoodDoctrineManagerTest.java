package com.thatguycy.worlddynamicsengine.manager.ideology.doctrine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code FoodDoctrineManager} 的预期行为及关键边界条件。
 */
class FoodDoctrineManagerTest {
    @Test
    void tierMoodChangeIsAllowedWhenNoDietaryDoctrineApplies() {
        FoodDoctrineManager.Assessment assessment = FoodDoctrineManager.evaluate(
                FoodDoctrineManager.FoodCategory.MEAT, Map.of());

        assertTrue(FoodDoctrineManager.shouldApplyTierMoodChange(assessment));
    }

    @Test
    void tierMoodChangeIsAllowedForCompliantFood() {
        FoodDoctrineManager.Assessment assessment = FoodDoctrineManager.evaluate(
                FoodDoctrineManager.FoodCategory.MEAT,
                Map.of("gardin233:wder/meat_eating", "gardin233:wder/meat_eating/anti_vegetarian_hate"));

        assertTrue(FoodDoctrineManager.shouldApplyTierMoodChange(assessment));
    }

    @Test
    void tierMoodChangeIsSuppressedForFoodThatViolatesDietaryDoctrine() {
        FoodDoctrineManager.Assessment assessment = FoodDoctrineManager.evaluate(
                FoodDoctrineManager.FoodCategory.MEAT,
                Map.of("gardin233:wder/meat_eating", "gardin233:wder/meat_eating/abhor_meat"));

        assertFalse(FoodDoctrineManager.shouldApplyTierMoodChange(assessment));
    }

    @Test
    void disgustingFoodAppliesConfiguredMoodPenalty() {
        assertEquals(-7, FoodDoctrineManager.tierMoodChange(
                FoodDoctrineManager.FoodTier.DISGUSTING, 5, 10, 7));
    }

    @Test
    void foodTierMoodChangesAreBoundedAndPositiveForFineAndLuxury() {
        assertEquals(5, FoodDoctrineManager.tierMoodChange(
                FoodDoctrineManager.FoodTier.FINE, 5, 10, 7));
        assertEquals(10, FoodDoctrineManager.tierMoodChange(
                FoodDoctrineManager.FoodTier.LUXURY, 5, 10, 7));
        assertEquals(-100, FoodDoctrineManager.tierMoodChange(
                FoodDoctrineManager.FoodTier.DISGUSTING, 5, 10, 500));
        assertEquals(0, FoodDoctrineManager.tierMoodChange(
                FoodDoctrineManager.FoodTier.DISGUSTING, 5, 10, -1));
    }
}
