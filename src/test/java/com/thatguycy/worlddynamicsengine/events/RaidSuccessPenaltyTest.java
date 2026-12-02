package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thatguycy.worlddynamicsengine.ConfigTestFixtures;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code RaidSuccessPenalty} 的预期行为及关键边界条件。
 */
class RaidSuccessPenaltyTest {
    @Test
    void bundledEventsConfigDefaultsToOnePercent() throws Exception {
        var config = ConfigTestFixtures.loadEvents();
        assertEquals(1.0D, config.getDouble("generation.successful-raid-loss-percent"));
    }

    @Test
    void chargesConfiguredPercentRoundedToCurrencyPrecision() {
        assertEquals(new BigDecimal("1.00"),
                EventManager.calculateRaidSuccessLoss(new BigDecimal("99.99"), 1.0D));
        assertEquals(new BigDecimal("1.50"),
                EventManager.calculateRaidSuccessLoss(new BigDecimal("150.00"), 1.0D));
        assertEquals(new BigDecimal("3.00"),
                EventManager.calculateRaidSuccessLoss(new BigDecimal("150.00"), 2.0D));
    }

    @Test
    void doesNotCalculatePenaltiesFromNegativeOrMissingBalances() {
        assertEquals(new BigDecimal("0.00"),
                EventManager.calculateRaidSuccessLoss(new BigDecimal("-25.00"), 1.0D));
        assertEquals(new BigDecimal("0.00"),
                EventManager.calculateRaidSuccessLoss(null, 1.0D));
    }

    @Test
    void clampsConfiguredPercentAndUsesDefaultForNonFiniteValues() {
        assertEquals(new BigDecimal("0.00"),
                EventManager.calculateRaidSuccessLoss(new BigDecimal("100.00"), -2.0D));
        assertEquals(new BigDecimal("100.00"),
                EventManager.calculateRaidSuccessLoss(new BigDecimal("100.00"), 150.0D));
        assertEquals(new BigDecimal("1.00"),
                EventManager.calculateRaidSuccessLoss(new BigDecimal("100.00"), Double.NaN));
    }
}
