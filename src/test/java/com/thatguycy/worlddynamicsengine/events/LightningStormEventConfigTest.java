package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thatguycy.worlddynamicsengine.ConfigTestFixtures;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code LightningStormEventConfig} 的预期行为及关键边界条件。
 */
class LightningStormEventConfigTest {
    @Test
    void bundledConfigEnablesLightningStormWithRequestedDefaults() throws Exception {
        var config = ConfigTestFixtures.loadEvents();

        assertEquals(1.0D, config.getDouble("generation.event-weights.lightning_storm"));
        assertEquals(10, config.getInt("lightning-storm.minimum-strikes-per-plot"));
        assertEquals(15, config.getInt("lightning-storm.maximum-strikes-per-plot"));
        assertEquals(1, config.getInt("lightning-storm.minimum-interval-seconds"));
        assertEquals(3, config.getInt("lightning-storm.maximum-interval-seconds"));
    }
}
