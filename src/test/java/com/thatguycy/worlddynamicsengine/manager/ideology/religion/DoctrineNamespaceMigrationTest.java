package com.thatguycy.worlddynamicsengine.manager.ideology.religion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.model.WDEreligion;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code DoctrineNamespaceMigration} 的预期行为及关键边界条件。
 */
class DoctrineNamespaceMigrationTest {
    private static final String CURRENT_ID = "gardin233:wder/killing_innocent_animals";

    @Test
    void migratesPreviousWderNamespaceAndAttitudeId() {
        WDEreligion religion = newReligion();
        String oldId = "namespace:wder/killing_innocent_animals";
        religion.setDoctrineAttitude(oldId, oldId + "/abhor");

        assertTrue(ReligionManager.migrateDoctrineAttitudeNamespace(religion, oldId, CURRENT_ID));

        assertEquals(CURRENT_ID + "/abhor", religion.getDoctrineAttitude(CURRENT_ID));
        assertNull(religion.getDoctrineAttitude(oldId));
    }

    @Test
    void migratesOlderWdeNamespaceButKeepsAnExistingCurrentChoice() {
        WDEreligion religion = newReligion();
        String oldId = "namespace:wde/killing_innocent_animals";
        religion.setDoctrineAttitude(oldId, oldId + "/fear");
        religion.setDoctrineAttitude(CURRENT_ID, CURRENT_ID + "/neutral");

        assertTrue(ReligionManager.migrateDoctrineAttitudeNamespace(religion, oldId, CURRENT_ID));

        assertEquals(CURRENT_ID + "/neutral", religion.getDoctrineAttitude(CURRENT_ID));
        assertNull(religion.getDoctrineAttitude(oldId));
    }

    private static WDEreligion newReligion() {
        return new WDEreligion("test", UUID.randomUUID(), "founder", 1L);
    }
}
