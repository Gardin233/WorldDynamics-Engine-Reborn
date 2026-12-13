package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BannerDesignTest {
    @Test
    void serializesDesignAndRestoresItForNationAndTown() {
        BannerDesign design = design("RED", List.of(pattern("WHITE", "minecraft:cross")));

        WDEnation nation = new WDEnation("North");
        nation.setBannerDesign(design);
        WDEnation restoredNation = new WDEnation(new LinkedHashMap<>(nation.serialize()));

        WDEtown town = new WDEtown("Harbor", "North");
        town.setBannerDesign(design);
        WDEtown restoredTown = new WDEtown(new LinkedHashMap<>(town.serialize()));

        assertEquals(design.toMap(), restoredNation.getBannerDesign().toMap());
        assertEquals(design.toMap(), restoredTown.getBannerDesign().toMap());
    }

    @Test
    void serializesCultureAndChurchBannerAuditData() {
        UUID editor = UUID.randomUUID();
        UUID churchId = UUID.randomUUID();
        UUID ideologyId = UUID.randomUUID();
        BannerDesign design = design("BLACK", List.of(pattern("RED", "minecraft:flower")));

        WDEreligion religion = new WDEreligion("North Faith", editor, "Editor", 10L);
        religion.setBannerDesign(design, editor, 20L);
        WDEreligion restoredReligion = WDEreligion.deserialize(
                new LinkedHashMap<>(religion.serialize()));

        WDEChurch church = new WDEChurch(
                churchId, ideologyId, "North Faith", "North Church", editor, "Editor", 10L);
        UUID proposal = UUID.randomUUID();
        church.setBannerDesign(design, editor, proposal, 30L);
        WDEChurch restoredChurch = WDEChurch.deserialize(new LinkedHashMap<>(church.serialize()));

        assertEquals(design.toMap(), restoredReligion.getBannerDesign().toMap());
        assertEquals(editor, restoredReligion.getBannerChangedBy());
        assertEquals(20L, restoredReligion.getBannerChangedAt());
        assertEquals(design.toMap(), restoredChurch.getBannerDesign().toMap());
        assertEquals(editor, restoredChurch.getBannerChangedBy());
        assertEquals(30L, restoredChurch.getBannerChangedAt());
    }

    @Test
    void persistsNewChurchBannerCouncilProposalTypeAndPayload() {
        UUID proposalId = UUID.randomUUID();
        UUID ideologyId = UUID.randomUUID();
        UUID churchId = UUID.randomUUID();
        UUID proposerId = UUID.randomUUID();
        BannerDesign design = design("WHITE", List.of(pattern("BLUE", "minecraft:cross")));
        IdeologyCouncilProposal proposal = new IdeologyCouncilProposal(
                proposalId, ideologyId, "North Faith", churchId, proposerId, "Editor",
                IdeologyCouncilProposal.Type.SET_CHURCH_BANNER, churchId,
                Map.of("bannerDesign", design.toMap()), "New church banner", 10L, 20L);

        IdeologyCouncilProposal restored = IdeologyCouncilProposal.deserialize(
                new LinkedHashMap<>(proposal.serialize()));

        assertEquals(IdeologyCouncilProposal.Type.SET_CHURCH_BANNER, restored.getType());
        assertEquals(design.toMap(), restored.getPayload().get("bannerDesign"));
    }

    @Test
    void rejectsInvalidOrOverLimitStoredPatterns() {
        Map<String, Object> invalidPattern = pattern("WHITE", "not-a-pattern");
        assertNull(BannerDesign.fromMap(Map.of(
                "baseColor", "RED",
                "patterns", List.of(invalidPattern))));

        List<Map<String, Object>> tooMany = new ArrayList<>();
        for (int i = 0; i <= BannerDesign.MAX_PATTERNS; i++) {
            tooMany.add(pattern("WHITE", "minecraft:cross"));
        }
        assertNull(BannerDesign.fromMap(Map.of("baseColor", "RED", "patterns", tooMany)));
    }

    @Test
    void preservesPatternOrderAndColors() {
        BannerDesign design = design("BLUE", List.of(
                pattern("WHITE", "minecraft:cross"),
                pattern("BLACK", "minecraft:border")));
        BannerDesign restored = BannerDesign.fromMap(design.toMap());

        assertNotNull(restored);
        assertEquals(design.toMap(), restored.toMap());
        assertEquals(2, restored.patternCount());
    }

    private static BannerDesign design(String baseColor, List<Map<String, Object>> patterns) {
        return BannerDesign.fromMap(Map.of("baseColor", baseColor, "patterns", patterns));
    }

    private static Map<String, Object> pattern(String color, String type) {
        return Map.of("color", color, "type", type);
    }
}
