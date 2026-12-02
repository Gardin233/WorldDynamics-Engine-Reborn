package com.thatguycy.worlddynamicsengine.manager.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class TrackedMobRegistryTest {
    @Test
    void unloadedMobsRemainCountedUntilTheirDeathIsRecorded() {
        TrackedMobRegistry registry = new TrackedMobRegistry();
        UUID mobId = UUID.randomUUID();
        registry.register(mobId);

        assertEquals(1, registry.livingCount());
        assertTrue(registry.recordDeath(mobId));
        assertEquals(0, registry.livingCount());
    }

    @Test
    void registrationAndRemovalAreIdempotent() {
        TrackedMobRegistry registry = new TrackedMobRegistry();
        UUID mobId = UUID.randomUUID();

        assertTrue(registry.register(mobId));
        assertFalse(registry.register(mobId));
        assertTrue(registry.recordDeath(mobId));
        assertFalse(registry.recordDeath(mobId));
    }
}
