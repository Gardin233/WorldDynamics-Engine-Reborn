package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class WDEresidentAlchemyTest {
    @Test
    void dependencyDecaysOnlyDuringObservedMadnessAndSurvivesSerialization() {
        long start = 10_000L;
        WDEresident resident = new WDEresident(UUID.randomUUID(), "AlchemyTester");
        resident.consumeAlchemyPotion(start, 50, 100.0D, 0.0D, 0.0D);

        assertTrue(resident.updateAlchemyDependencyDecay(start + 3_600_000L, true, 1.0D));
        assertEquals(50, resident.getAlchemyDependencyPercent());

        assertFalse(resident.updateAlchemyDependencyDecay(start + 5_400_000L, true, 1.0D));
        WDEresident reloaded = new WDEresident(resident.serialize());
        assertTrue(reloaded.updateAlchemyDependencyDecay(start + 7_200_000L, true, 1.0D));
        assertEquals(49, reloaded.getAlchemyDependencyPercent());

        assertTrue(reloaded.updateAlchemyDependencyDecay(start + 7_200_001L, false, 1.0D));
        assertEquals(49, reloaded.getAlchemyDependencyPercent());
        assertTrue(reloaded.updateAlchemyDependencyDecay(start + 7_200_002L, true, 1.0D));
        assertEquals(49, reloaded.getAlchemyDependencyPercent());
        assertTrue(reloaded.updateAlchemyDependencyDecay(start + 10_800_002L, true, 1.0D));
        assertEquals(48, reloaded.getAlchemyDependencyPercent());
    }

    @Test
    void exhaustedDependencyClearsDecayState() {
        long start = 20_000L;
        WDEresident resident = new WDEresident(UUID.randomUUID(), "AlchemyTester");
        resident.consumeAlchemyPotion(start, 1, 100.0D, 0.0D, 0.0D);
        resident.updateAlchemyDependencyDecay(start + 1L, true, 1.0D);

        assertTrue(resident.updateAlchemyDependencyDecay(start + 3_600_001L, true, 1.0D));
        assertEquals(0, resident.getAlchemyDependencyPercent());
        assertFalse(resident.updateAlchemyDependencyDecay(start + 7_200_001L, true, 1.0D));
        assertEquals(0, resident.getAlchemyDependencyPercent());
    }
}
