package com.thatguycy.worlddynamicsengine.manager.ideology.doctrine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code FoodDoctrineManager} 的预期行为及关键边界条件。
 */
class FoodDoctrineManagerTest {
    @Test
    void configuredFoodMaterialsIgnoreSurroundingWhitespace() {
        assertEquals(Material.RABBIT, FoodDoctrineManager.matchConfiguredMaterial(" RABBIT  "));
        assertEquals(Material.GOLDEN_CARROT,
                FoodDoctrineManager.matchConfiguredMaterial("  GOLDEN_CARROT "));
        assertNull(FoodDoctrineManager.matchConfiguredMaterial("   "));
    }

    @Test
    void dehumanizedResidentsAreUnaffectedByFoodMoodRules() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        assertTrue(FoodDoctrineManager.shouldApplyFoodMoodChange(resident));

        resident.setDehumanized(true);

        assertFalse(FoodDoctrineManager.shouldApplyFoodMoodChange(resident));
        assertFalse(FoodDoctrineManager.shouldApplyFoodMoodChange(null));
    }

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
