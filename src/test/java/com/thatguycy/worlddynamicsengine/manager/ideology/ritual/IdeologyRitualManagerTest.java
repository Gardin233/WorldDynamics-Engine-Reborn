package com.thatguycy.worlddynamicsengine.manager.ideology.ritual;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class IdeologyRitualManagerTest {
    @Test
    void ritualImmersionDoublesOnlyInspiredParticipantsWeightContribution() {
        assertEquals(0.04D, IdeologyRitualManager.applyRitualImmersionBonus(0.02D, true), 0.000001D);
        assertEquals(0.02D, IdeologyRitualManager.applyRitualImmersionBonus(0.02D, false), 0.000001D);
        assertEquals(0.40D, IdeologyRitualManager.applyRitualImmersionBonus(0.20D, true), 0.000001D);
    }

    @Test
    void ritualRatingWeightRemainsCappedAtOneHundredPercent() {
        assertEquals(1D, IdeologyRitualManager.clampRitualWeight(1.25D), 0D);
        assertEquals(0D, IdeologyRitualManager.clampRitualWeight(-0.25D), 0D);
    }
}
