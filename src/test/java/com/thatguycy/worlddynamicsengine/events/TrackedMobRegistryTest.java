package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code TrackedMobRegistry} 的预期行为及关键边界条件。
 */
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
