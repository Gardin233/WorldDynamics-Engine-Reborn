package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code VillagerExchangeLedger} 的预期行为及关键边界条件。
 */
class VillagerExchangeLedgerTest {
    @Test
    void allowsOnlyOneSuccessfulExchangePerResidentAndVillagerPair() {
        VillagerExchangeLedger ledger = new VillagerExchangeLedger();
        UUID firstVillager = UUID.randomUUID();
        UUID secondVillager = UUID.randomUUID();
        UUID firstResident = UUID.randomUUID();
        UUID secondResident = UUID.randomUUID();

        assertFalse(ledger.hasUsed(firstVillager, firstResident));
        assertTrue(ledger.recordUse(firstVillager, firstResident));
        assertTrue(ledger.hasUsed(firstVillager, firstResident));
        assertFalse(ledger.recordUse(firstVillager, firstResident));
        assertTrue(ledger.recordUse(firstVillager, secondResident));
        assertTrue(ledger.recordUse(secondVillager, firstResident));
    }
}
