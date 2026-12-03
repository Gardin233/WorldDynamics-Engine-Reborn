package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WildernessPlotsTest {
    @Test
    void distanceUsesOnlyHorizontalCoordinatesAndRoundsUp() {
        assertEquals(5, WildernessPlots.roundedHorizontalDistance(0D, 0D, 3D, 4D));
        assertEquals(6, WildernessPlots.roundedHorizontalDistance(0D, 0D, 3.1D, 4D));
    }

    @Test
    void nearerPlotsReceiveHigherInverseRoundedDistanceWeight() {
        double nearWeight = WildernessPlots.weightForDistance(10);
        double farWeight = WildernessPlots.weightForDistance(20);

        assertEquals(0.1D, nearWeight, 0.000001D);
        assertTrue(nearWeight > farWeight);
        assertEquals(1D, WildernessPlots.weightForDistance(0), 0D);
    }
}
