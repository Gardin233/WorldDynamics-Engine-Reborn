package com.thatguycy.worlddynamicsengine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class HonorsManagerTest {
    @Test
    void greatPowerScoreUsesTheConfiguredPopulationTreasuryAndPlotWeights() {
        assertEquals(12_700D, HonorsManager.greatPowerScore(10, 2_500D, 4));
    }

    @Test
    void greatPowerScoreClampsNegativeCountsAndInvalidTreasury() {
        assertEquals(0D, HonorsManager.greatPowerScore(-4, Double.NaN, -10));
    }

    @Test
    void oneManTigerEconomyQualificationIncludesTopTenAndTies() {
        List<Double> wealths = List.of(100D, 90D, 80D, 70D, 60D, 50D, 40D, 30D, 20D, 10D, 10D, 0D);

        assertTrue(HonorsManager.isTownEconomyTopTen(10D, wealths));
        assertFalse(HonorsManager.isTownEconomyTopTen(0D, wealths));
    }
}
