package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class WDEresidentDimensionVisitTest {
    @Test
    void dimensionVisitsAreValidatedAndPersistAcrossResidentReloads() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Traveler");
        long trackingStartedAt = resident.getDimensionTravelTrackingStartedAt();
        long visitAt = trackingStartedAt + 10_000L;

        assertFalse(resident.recordDimensionVisit("overworld", visitAt));
        assertTrue(resident.recordDimensionVisit("NETHER", visitAt));
        assertFalse(resident.recordDimensionVisit("nether", visitAt - 1L));

        WDEresident restored = WDEresident.deserialize(resident.serialize());
        assertEquals(trackingStartedAt, restored.getDimensionTravelTrackingStartedAt());
        assertEquals(visitAt, restored.getDimensionLastVisitAt("nether"));
        assertEquals(0L, restored.getDimensionLastVisitAt("end"));
    }
}
