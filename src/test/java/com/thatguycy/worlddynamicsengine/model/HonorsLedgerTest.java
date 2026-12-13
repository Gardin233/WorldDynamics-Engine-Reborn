package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HonorsLedgerTest {
    @Test
    void recordsWarParticipationAndHolyWarOncePerWar() {
        HonorsLedger ledger = new HonorsLedger();
        UUID attacker = UUID.randomUUID();
        UUID defender = UUID.randomUUID();
        List<UUID> participants = List.of(attacker, defender, attacker);

        assertTrue(ledger.recordWarStarted("war-1", participants, attacker, true));
        assertFalse(ledger.recordWarStarted("war-1", participants, attacker, true));

        assertEquals(1L, ledger.get(attacker, HonorsLedger.WAR_PARTICIPATIONS));
        assertEquals(1L, ledger.get(defender, HonorsLedger.WAR_PARTICIPATIONS));
        assertEquals(1L, ledger.get(attacker, HonorsLedger.HOLY_WARS_INITIATED));
        assertEquals(0L, ledger.get(defender, HonorsLedger.HOLY_WARS_INITIATED));
    }

    @Test
    void recordsDefensiveVictoryOnceAndSurvivesSerialization() {
        UUID defender = UUID.randomUUID();
        HonorsLedger ledger = new HonorsLedger();

        assertTrue(ledger.recordDefensiveWin("war-2", List.of(defender)));
        assertFalse(ledger.recordDefensiveWin("war-2", List.of(defender)));

        HonorsLedger restored = new HonorsLedger(ledger.serialize());
        assertEquals(1L, restored.get(defender, HonorsLedger.DEFENSIVE_WAR_WINS));
        assertFalse(restored.recordDefensiveWin("war-2", List.of(defender)));
    }
}
