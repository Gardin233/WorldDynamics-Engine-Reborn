package com.thatguycy.worlddynamicsengine.manager.ideology;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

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
