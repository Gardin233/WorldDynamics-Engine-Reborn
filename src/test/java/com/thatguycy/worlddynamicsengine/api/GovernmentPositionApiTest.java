package com.thatguycy.worlddynamicsengine.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.api.government.GovernmentPosition;
import com.thatguycy.worlddynamicsengine.api.government.NationGovernment;
import com.thatguycy.worlddynamicsengine.manager.governance.GovernmentPositionRegistryImpl;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GovernmentPositionApiTest {
    @Test
    void parliamentSeatLimitUsesPopulationRatioAndMinimum() {
        assertEquals(3, GovernmentPositionRegistryImpl.calculateParliamentSeatLimit(10, 3, 0.2D));
        assertEquals(3, GovernmentPositionRegistryImpl.calculateParliamentSeatLimit(11, 3, 0.2D));
        assertEquals(20, GovernmentPositionRegistryImpl.calculateParliamentSeatLimit(100, 3, 0.2D));
        assertEquals(3, GovernmentPositionRegistryImpl.calculateParliamentSeatLimit(100, 3, 0D));
        assertEquals(1, GovernmentPositionRegistryImpl.calculateParliamentSeatLimit(-10, 0, -0.5D));
        assertEquals(3, GovernmentPositionRegistryImpl.calculateParliamentSeatLimit(100, 3, Double.NaN));
    }

    @Test
    void governmentPositionRosterSurvivesSerialization() {
        WDEnation original = new WDEnation("Example");
        original.setGovernmentType("MONARCHIC_PARLIAMENT");
        original.getGovernmentPositionMembers("parliamentarian").addAll(List.of("Ada", "Lin"));

        WDEnation loaded = new WDEnation(original.serialize());

        assertEquals(List.of("Ada", "Lin"), loaded.getGovernmentPositionMembers("parliamentarian"));
        assertTrue(loaded.getGovernmentPositionMembers().containsKey("parliamentarian"));
    }

    @Test
    void positionDefinitionNormalizesCapabilitiesAndRejectsInvalidDefinitions() {
        GovernmentPosition position = new GovernmentPosition("court_scribe", "宫廷史官", 1,
                Set.of("CUSTOM_HISTORY"));

        assertEquals("court_scribe", position.id());
        assertTrue(position.hasCapability("custom_history"));
        assertFalse(position.hasCapability("treasury_withdraw"));
        assertThrows(IllegalArgumentException.class,
                () -> new GovernmentPosition("not valid", "职位", 1, Set.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new GovernmentPosition("valid_id", "职位", 0, Set.of()));
    }

    @Test
    void externalNationGovernmentDeclaresLeaderAndElectorateRules() {
        NationGovernment government = new NationGovernment("trade_republic", "贸易共和国",
                NationGovernment.LeaderSelection.APPROVAL_VOTE,
                NationGovernment.VoterEligibility.POSITION_HOLDERS, "trade_councilor");

        assertEquals("TRADE_REPUBLIC", government.id());
        assertEquals(NationGovernment.LeaderSelection.APPROVAL_VOTE, government.leaderSelection());
        assertEquals("trade_councilor", government.voterPositionId());
        assertThrows(IllegalArgumentException.class, () -> new NationGovernment("bad id", "无效政体",
                NationGovernment.LeaderSelection.LIFELONG,
                NationGovernment.VoterEligibility.ALL_NATION_RESIDENTS, ""));
        assertThrows(IllegalArgumentException.class, () -> new NationGovernment("POSITION_COUNCIL",
                "无效议会", NationGovernment.LeaderSelection.APPROVAL_VOTE,
                NationGovernment.VoterEligibility.POSITION_HOLDERS, ""));
    }
}
