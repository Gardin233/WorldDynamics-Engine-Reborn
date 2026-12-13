package com.thatguycy.worlddynamicsengine.manager.ideology.ritual;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class IdeologyRitualManagerTest {
    @Test
    void ritualImmersionDoublesOnlyInspiredParticipantsWeightContribution() {
        assertEquals(0.04D, IdeologyRitualManager.applyRitualImmersionBonus(0.02D, true), 0.000001D);
        assertEquals(0.02D, IdeologyRitualManager.applyRitualImmersionBonus(0.02D, false), 0.000001D);
        assertEquals(0.40D, IdeologyRitualManager.applyRitualImmersionBonus(0.20D, true), 0.000001D);
    }

    @Test
    void ritualRatingWeightRemainsCappedAtOneHundredPercent() {
        assertEquals(1D, IdeologyRitualManager.clampRitualWeight(1.25D), 0D);
        assertEquals(0D, IdeologyRitualManager.clampRitualWeight(-0.25D), 0D);
    }

    @Test
    void baptismConversionChanceIsClampedAndUsesAnExclusiveUpperBound() {
        assertTrue(IdeologyRitualManager.shouldForceBaptism(0.35D, 0.34D));
        assertFalse(IdeologyRitualManager.shouldForceBaptism(0.35D, 0.35D));
        assertTrue(IdeologyRitualManager.shouldForceBaptism(2D, 0.99D));
        assertFalse(IdeologyRitualManager.shouldForceBaptism(-1D, 0D));
    }

    @Test
    void defaultIndoctrinationTemplateDefinesTargetAudienceAndOutcomes() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        try (var resource = getClass().getClassLoader()
                .getResourceAsStream("config/culture/rituals/indoctrination.yml")) {
            config.loadFromString(new String(resource.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }

        assertEquals("indoctrination", config.getString("id"));
        assertEquals(1, config.getInt("requiredParticipants"));
        assertEquals(2, config.getInt("baptism.minimumAudience"));
        assertEquals(0.35D, config.getDouble("baptism.forcedConversionChance"));
        assertEquals(0.5D, config.getDouble("baptism.conversionCostDiscount"));
    }
}
