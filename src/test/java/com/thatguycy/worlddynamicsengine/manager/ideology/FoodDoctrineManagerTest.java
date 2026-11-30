package com.thatguycy.worlddynamicsengine.manager.ideology;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class FoodDoctrineManagerTest {
    @Test
    void tierBonusIsAllowedWhenNoDietaryDoctrineApplies() {
        FoodDoctrineManager.Assessment assessment = FoodDoctrineManager.evaluate(
                FoodDoctrineManager.FoodCategory.MEAT, Map.of());

        assertTrue(FoodDoctrineManager.shouldGrantTierMoodBonus(assessment));
    }

    @Test
    void tierBonusIsAllowedForCompliantFood() {
        FoodDoctrineManager.Assessment assessment = FoodDoctrineManager.evaluate(
                FoodDoctrineManager.FoodCategory.MEAT,
                Map.of("namespace:wder/meat_eating", "namespace:wder/meat_eating/anti_vegetarian_hate"));

        assertTrue(FoodDoctrineManager.shouldGrantTierMoodBonus(assessment));
    }

    @Test
    void tierBonusIsSuppressedForFoodThatViolatesDietaryDoctrine() {
        FoodDoctrineManager.Assessment assessment = FoodDoctrineManager.evaluate(
                FoodDoctrineManager.FoodCategory.MEAT,
                Map.of("namespace:wder/meat_eating", "namespace:wder/meat_eating/abhor_meat"));

        assertFalse(FoodDoctrineManager.shouldGrantTierMoodBonus(assessment));
    }
}
