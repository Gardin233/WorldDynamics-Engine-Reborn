package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WDEGuildTest {
    @Test
    void membershipTreasuryLevelAndSkillsSurviveSerialization() {
        UUID leader = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        WDEGuild guild = new WDEGuild(UUID.randomUUID(), "farmers", "Green Fields", leader, 10L);
        guild.addMember(member);
        guild.creditTreasury(new BigDecimal("125.50"));
        guild.addExperience(new BigDecimal("101.5"));
        guild.subtractExperience(new BigDecimal("100.0"));
        guild.levelUp();
        guild.spendSkillPoints(1);
        guild.unlockSkill("crop_rotation");
        guild.setOutlawedByNation("North Realm", true);
        guild.setEmployment("nation:north realm", 20_000L);
        guild.setLeaderUuid(member);

        WDEGuild restored = new WDEGuild(new LinkedHashMap<>(guild.serialize()));

        assertTrue(restored.isMember(leader));
        assertTrue(restored.isMember(member));
        assertTrue(restored.isLeader(member));
        assertEquals(new BigDecimal("125.50"), restored.getTreasury());
        assertEquals(2, restored.getLevel());
        assertEquals(new BigDecimal("1.5"), restored.getExperience());
        assertEquals(0, restored.getSkillPoints());
        assertTrue(restored.hasSkill("crop_rotation"));
        assertTrue(restored.isOutlawedInNation("north realm"));
        assertEquals(20_000L, restored.getEmploymentEnd("nation:north realm"));
        assertTrue(restored.isEmployedBy("nation:north realm", 19_999L));
        assertFalse(restored.isEmployedBy("nation:north realm", 20_000L));
    }

    @Test
    void treasuryCannotBeOverdrawnAndLeaderMustRemainAMember() {
        WDEGuild guild = new WDEGuild(UUID.randomUUID(), "miners", "Deep Delvers",
                UUID.randomUUID(), 10L);
        assertThrows(IllegalArgumentException.class,
                () -> guild.debitTreasury(BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> guild.setLeaderUuid(UUID.randomUUID()));
        assertFalse(guild.hasSkill("deep_mining"));
    }

    @Test
    void migratesLegacyTechnologyPointsIntoSkillPointsAndOldResearchIntoUnlockedSkills() {
        UUID leader = UUID.randomUUID();
        WDEGuild original = new WDEGuild(UUID.randomUUID(), "miners", "Deep Delvers", leader, 10L);
        Map<String, Object> legacy = new LinkedHashMap<>(original.serialize());
        legacy.remove("skillPoints");
        legacy.put("technologyPoints", 7);
        legacy.remove("unlockedSkills");
        legacy.put("researchedTechnologies", java.util.List.of("ore_sorting"));

        WDEGuild restored = new WDEGuild(legacy);

        assertEquals(7, restored.getSkillPoints());
        assertTrue(restored.hasSkill("ore_sorting"));
        assertEquals(1, restored.getLevel());
        assertEquals(BigDecimal.ZERO, restored.getExperience());
    }
}
