package com.thatguycy.worlddynamicsengine.manager.ideology.inspiration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NonhumanSlayerInspirationTest {
    @Test
    void onlyConsumesOnPositiveDamageToNonPlayerTargets() {
        assertTrue(InspirationManager.shouldConsumeNonhumanSlayer(false, 4D));
        assertFalse(InspirationManager.shouldConsumeNonhumanSlayer(true, 4D));
        assertFalse(InspirationManager.shouldConsumeNonhumanSlayer(false, 0D));
    }

    @Test
    void doublesDamageForOneHundredPercentBonus() {
        assertEquals(8D, InspirationManager.applyNonhumanSlayerBonus(4D), 0D);
    }
}
