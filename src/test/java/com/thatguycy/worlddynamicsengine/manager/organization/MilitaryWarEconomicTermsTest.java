package com.thatguycy.worlddynamicsengine.manager.organization;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code MilitaryWarEconomicTerms} 的预期行为及关键边界条件。
 */
class MilitaryWarEconomicTermsTest {
    @Test
    void tracksEconomicTermsSeparatelyForEachWarSide() {
        WarManager.MilitaryWarState war = new WarManager.MilitaryWarState(
                "Attacker", "Defender", List.of("Attacker", "Ally"), List.of("Defender"), 1L);

        assertTrue(war.markEconomicTermsDemanded("Ally"));
        assertTrue(war.hasAttackerEconomicTermsDemanded());
        assertFalse(war.hasDefenderEconomicTermsDemanded());

        WarManager.MilitaryWarState restored = WarManager.MilitaryWarState.fromMap(
                war.getWarKey(), war.toMap());
        assertTrue(restored.hasAttackerEconomicTermsDemanded());
        assertFalse(restored.hasDefenderEconomicTermsDemanded());

        assertTrue(restored.markEconomicTermsDemanded("Defender"));
        assertTrue(restored.hasDefenderEconomicTermsDemanded());
        assertFalse(restored.markEconomicTermsDemanded("Not a participant"));
    }
}
