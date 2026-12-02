package com.thatguycy.worlddynamicsengine.manager.ideology.mood;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import com.thatguycy.worlddynamicsengine.manager.ideology.religion.ReligionManager;

/**
 * 验证 {@code MentalCollapseDehumanization} 的预期行为及关键边界条件。
 */
class MentalCollapseDehumanizationTest {
    @Test
    void onlyRequiredNonhumanizationAttitudeForcesHumanityCollapse() {
        assertTrue(MentalCollapseManager.isRequiredNonhumanizationAttitude(
                "gardin233:wder/nonhumanization", "gardin233:wder/nonhumanization/required"));
        assertFalse(MentalCollapseManager.isRequiredNonhumanizationAttitude(
                "gardin233:wder/nonhumanization", "gardin233:wder/nonhumanization/neutral"));
        assertFalse(MentalCollapseManager.isRequiredNonhumanizationAttitude(
                "gardin233:wder/some_other_doctrine", "gardin233:wder/some_other_doctrine/required"));
        assertFalse(MentalCollapseManager.isRequiredNonhumanizationAttitude(
                "gardin233:wder/nonhumanization", null));
    }

    @Test
    void onlyNonhumanAlienationCanEnableNonhumanization() {
        assertTrue(ReligionManager.canUseNonhumanizationAttitude(
                "gardin233:wder/nonhumanization",
                "gardin233:wder/nonhumanization/required",
                List.of("nonhuman_alienation")));
        assertFalse(ReligionManager.canUseNonhumanizationAttitude(
                "gardin233:wder/nonhumanization",
                "gardin233:wder/nonhumanization/required",
                List.of("individualist")));
        assertTrue(ReligionManager.canUseNonhumanizationAttitude(
                "gardin233:wder/nonhumanization",
                "gardin233:wder/nonhumanization/neutral",
                List.of("individualist")));
    }
}
