package com.thatguycy.worlddynamicsengine.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.api.government.GovernmentPosition;
import com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry;
import com.thatguycy.worlddynamicsengine.api.government.NationGovernment;
import com.thatguycy.worlddynamicsengine.manager.governance.GovernmentPositionRegistryImpl;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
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
    void governmentPositionRosterAllowsMultipleRolesAndSurvivesSerialization() {
        WDEnation original = new WDEnation("Example");
        original.setGovernmentType("MONARCHIC_PARLIAMENT");
        original.getGovernmentPositionMembers("parliamentarian").addAll(List.of("Ada", "Lin"));
        original.getGovernmentPositionMembers("diplomat").add("Ada");
        original.getGovernmentPositionMembers("treasurer").add("Ada");

        WDEnation loaded = new WDEnation(original.serialize());

        assertEquals(List.of("Ada", "Lin"), loaded.getGovernmentPositionMembers("parliamentarian"));
        assertEquals(List.of("Ada"), loaded.getGovernmentPositionMembers("diplomat"));
        assertEquals(List.of("Ada"), loaded.getGovernmentPositionMembers("treasurer"));
        assertTrue(loaded.getGovernmentPositionMembers().containsKey("parliamentarian"));
    }

    @Test
    void governmentPositionElectionStateSurvivesSerialization() {
        WDEnation original = new WDEnation("Example");
        original.setSetting("governmentPositionElections", Map.of(
                "diplomat", Map.of(
                        "candidate", "Ada",
                        "endAt", 1234L,
                        "votes", Map.of("voter-uuid", true))));

        WDEnation loaded = new WDEnation(original.serialize());

        Map<?, ?> elections = (Map<?, ?>) loaded.getSetting("governmentPositionElections");
        Map<?, ?> election = (Map<?, ?>) elections.get("diplomat");
        assertEquals("Ada", election.get("candidate"));
        assertEquals(1234L, election.get("endAt"));
        assertEquals(Map.of("voter-uuid", true), election.get("votes"));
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
    void permissionNodesRemainCompatibleWithLegacyCapabilityNames() {
        GovernmentPosition position = new GovernmentPosition("envoy", "外交官", 1,
                Set.of(GovernmentPositionRegistry.CAPABILITY_DIPLOMATIC_LETTER));

        assertTrue(position.hasCapability(GovernmentPositionRegistry.CAPABILITY_DIPLOMATIC_LETTER));
        assertEquals(Set.of(GovernmentPositionRegistry.PERMISSION_DIPLOMATIC_LETTER),
                position.permissionNodes());
    }

    @Test
    void builtInPositionPermissionsAreStoredInSeparateResources() throws Exception {
        Map<String, List<String>> expectedPermissions = Map.of(
                "diplomat", List.of(GovernmentPositionRegistry.PERMISSION_DIPLOMATIC_LETTER),
                "parliamentarian", List.of(GovernmentPositionRegistry.PERMISSION_PARLIAMENT_VOTE),
                "marshal", List.of(GovernmentPositionRegistry.PERMISSION_MARSHAL_TELEPORT),
                "regent", List.of(
                        GovernmentPositionRegistry.PERMISSION_NATION_EXECUTIVE,
                        GovernmentPositionRegistry.PERMISSION_DIPLOMATIC_LETTER,
                        GovernmentPositionRegistry.PERMISSION_PARLIAMENT_VOTE,
                        GovernmentPositionRegistry.PERMISSION_MARSHAL_TELEPORT,
                        GovernmentPositionRegistry.PERMISSION_TREASURY_WITHDRAW,
                        GovernmentPositionRegistry.PERMISSION_STATE_RELIGION,
                        GovernmentPositionRegistry.PERMISSION_CUSTOM_HISTORY),
                "treasurer", List.of(GovernmentPositionRegistry.PERMISSION_TREASURY_WITHDRAW),
                "state_minister", List.of(GovernmentPositionRegistry.PERMISSION_STATE_RELIGION),
                "chronicler", List.of(GovernmentPositionRegistry.PERMISSION_CUSTOM_HISTORY));

        for (var entry : expectedPermissions.entrySet()) {
            String resourcePath = "/config/political/positions/" + entry.getKey() + ".yml";
            var resource = GovernmentPositionApiTest.class.getResourceAsStream(resourcePath);
            assertNotNull(resource, resourcePath);
            try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
                YamlConfiguration config = YamlConfiguration.loadConfiguration(reader);
                assertEquals(entry.getKey(), config.getString("id"));
                assertEquals(entry.getValue(), config.getStringList("permissions"));
            }
        }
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
