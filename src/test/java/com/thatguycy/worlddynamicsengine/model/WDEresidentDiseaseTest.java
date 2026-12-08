package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class WDEresidentDiseaseTest {
    @Test
    void diseaseValuesAreRoundedAndPersistAcrossResidentSerialization() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");

        assertTrue(resident.addDiseaseStatus("Malaria", 1.146D, 0.264D, 23.74D));
        assertTrue(resident.addDiseaseStatus("high_efficiency", 0.0D, 0.0D, 150.0D));
        assertFalse(resident.addDiseaseStatus("malaria", 2.0D, 2.0D));

        WDEresident restored = WDEresident.deserialize(resident.serialize());

        assertEquals(new DiseaseStatus(1.146D, 0.264D, 23.74D), restored.getDiseaseStatus("MALARIA"));
        assertTrue(restored.updateDiseaseStatus("malaria", 1.246D, 0.364D));
        assertEquals(new DiseaseStatus(1.246D, 0.364D, 23.74D), restored.getDiseaseStatus("malaria"));
        assertTrue(restored.removeDiseaseStatus("Malaria"));
        assertNull(restored.getDiseaseStatus("malaria"));
        assertEquals(150.0D, restored.getDiseaseStatus("high_efficiency").treatmentEfficiency());
    }
}
