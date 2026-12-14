package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WDEresidentTownVisitTest {
    @Test
    void townVisitUnlocksAreSavedInTheResidentProfile() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Traveler");
        UUID townId = UUID.randomUUID();

        assertTrue(resident.recordTownVisit(townId));
        assertFalse(resident.recordTownVisit(townId));
        assertTrue(resident.hasVisitedTown(townId));

        WDEresident restored = WDEresident.deserialize(resident.serialize());
        assertTrue(restored.hasVisitedTown(townId));
        assertEquals(Set.of(townId.toString()), restored.getVisitedTownUuids());
        assertFalse(restored.hasVisitedTown(UUID.randomUUID()));
    }
}
