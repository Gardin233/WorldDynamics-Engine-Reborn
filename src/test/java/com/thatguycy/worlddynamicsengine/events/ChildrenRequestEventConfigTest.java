package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.ConfigTestFixtures;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code ChildrenRequestEventConfig} 的预期行为及关键边界条件。
 */
class ChildrenRequestEventConfigTest {
    @Test
    void bundledEventConfigDefinesAllRequestCategories() throws Exception {
        var config = ConfigTestFixtures.loadEvents();

        assertEquals(1.0D, config.getDouble("generation.event-weights.children_request"));
        assertEquals(1.0D, config.getDouble(
                "random-text-events.children-request.request.food.weight"));
        assertEquals(1.0D, config.getDouble(
                "random-text-events.children-request.request.mineral.weight"));
        assertEquals(1.0D, config.getDouble(
                "random-text-events.children-request.request.currency.weight"));
        assertEquals(1.0D, config.getDouble(
                "random-text-events.children-request.strength.minimum-multiplier"));
        assertTrue(config.getStringList(
                "random-text-events.children-request.request.mineral.materials").contains("DIAMOND"));
    }

    @Test
    void caravanHasItsOwnWeightAndTraderSpawnSettings() throws Exception {
        var config = ConfigTestFixtures.loadEvents();

        assertEquals(1.0D, config.getDouble("generation.event-weights.caravan"));
        assertEquals(48_000, config.getInt("caravan.spawn.despawn-delay-ticks"));
        int count = AnimalEventComposition.randomCount(3, 5, new java.util.Random(7L));
        assertTrue(count >= 3 && count <= 5);
    }
}
