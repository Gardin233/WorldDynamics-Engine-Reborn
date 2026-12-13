package com.thatguycy.worlddynamicsengine.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.command.war.RallyCommand;
import com.thatguycy.worlddynamicsengine.manager.GuildManager;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class RallyMercenaryEconomicsTest {
    @Test
    void onlyAnActiveMercenaryContractAddsTheConfiguredSurcharge() {
        BigDecimal base = new BigDecimal("25.00");
        BigDecimal surcharge = new BigDecimal("12.50");

        assertEquals(base, RallyCommand.addMercenarySurcharge(base, surcharge, false));
        assertEquals(new BigDecimal("37.50"),
                RallyCommand.addMercenarySurcharge(base, surcharge, true));
    }

    @Test
    void nationalMarshalAndTownRallyEligibilityIncludesHiredMercenaries() {
        assertTrue(RallyCommand.eligible(false, false, false, true));
        assertTrue(RallyCommand.eligible(true, false, false, true));
        assertFalse(RallyCommand.eligible(false, false, false, false));
        assertTrue(RallyCommand.eligible(true, false, true, false));
        assertTrue(RallyCommand.eligible(false, true, false, false));
    }

    @Test
    void kickbackIsClampedToTheSurchargeAndRoundedToCurrencyPrecision() {
        BigDecimal surcharge = new BigDecimal("25.00");

        assertEquals(new BigDecimal("12.50"),
                GuildManager.calculateRallyKickback(surcharge, 50D));
        assertEquals(new BigDecimal("25.00"),
                GuildManager.calculateRallyKickback(surcharge, 150D));
        assertEquals(new BigDecimal("0.00"),
                GuildManager.calculateRallyKickback(surcharge, -10D));
        assertEquals(new BigDecimal("0.00"),
                GuildManager.calculateRallyKickback(surcharge, Double.NaN));
    }
}
