package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.ConfigTestFixtures;
import java.io.IOException;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;

class RoadEventManagerTest {
    @Test
    void loadsRoadEventControlsAndBlockingVindicatorDefaults() throws IOException {
        var config = ConfigTestFixtures.loadEvents();

        assertTrue(config.getBoolean("road-events.enabled"));
        assertEquals(10, config.getInt("road-events.attempt-cooldown-minutes"));
        assertEquals(0.1D, config.getDouble("road-events.chance-per-attempt"), 0D);
        assertEquals(48, config.getInt("road-events.search.minimum-player-distance-blocks"));
        assertEquals(128, config.getInt("road-events.search.maximum-player-distance-blocks"));
        assertEquals(32, config.getInt("road-events.search.minimum-owned-plot-distance-blocks"));
        assertTrue(config.getStringList("road-events.detection-blocks").contains("DIRT_PATH"));
        assertTrue(config.getBoolean("road-events.speed-boost.enabled"));
        assertEquals(2, config.getInt("road-events.speed-boost.level"));
        assertEquals(40, config.getInt("road-events.speed-boost.duration-ticks"));
        assertTrue(config.getBoolean("road-events.events.blocking-vindicator.enabled"));
        assertEquals(3, config.getInt("road-events.events.blocking-vindicator.spawn-count"));
    }

    @Test
    void chanceRollIsClampedAndUsesAnExclusiveUpperBound() {
        assertTrue(RoadEventManager.shouldAttempt(0.09D, 0.1D));
        assertFalse(RoadEventManager.shouldAttempt(0.1D, 0.1D));
        assertTrue(RoadEventManager.shouldAttempt(0.99D, 2.0D));
        assertFalse(RoadEventManager.shouldAttempt(0.0D, -1.0D));
        assertFalse(RoadEventManager.shouldAttempt(Double.NaN, 0.5D));
    }

    @Test
    void roadSpeedPotionLevelIsClampedToBukkitAmplifierRange() {
        assertEquals(2, RoadEventManager.normalizePotionLevel(2));
        assertEquals(1, RoadEventManager.normalizePotionLevel(0));
        assertEquals(255, RoadEventManager.normalizePotionLevel(300));
        assertEquals(1, RoadEventManager.potionAmplifierForLevel(2));
    }

    @Test
    void spawnDistanceMustStayInsideConfiguredAnnulus() {
        assertTrue(RoadEventManager.isDistanceWithinRange(48.0D, 48.0D, 128.0D));
        assertTrue(RoadEventManager.isDistanceWithinRange(100.0D, 48.0D, 128.0D));
        assertFalse(RoadEventManager.isDistanceWithinRange(47.9D, 48.0D, 128.0D));
        assertFalse(RoadEventManager.isDistanceWithinRange(128.1D, 48.0D, 128.0D));
        assertFalse(RoadEventManager.isDistanceWithinRange(50.0D, 100.0D, 48.0D));
    }

    @Test
    void distanceToOwnedPlotBoundsUsesHorizontalGap() {
        BoundingBox plot = new BoundingBox(0.0D, 0.0D, 0.0D, 16.0D, 256.0D, 16.0D);

        assertEquals(0.0D, RoadEventManager.distanceToBounds(8.0D, 8.0D, plot), 0D);
        assertEquals(8.0D, RoadEventManager.distanceToBounds(24.0D, 8.0D, plot), 0D);
        assertEquals(Math.sqrt(32.0D),
                RoadEventManager.distanceToBounds(20.0D, 20.0D, plot), 0.000001D);
    }
}
