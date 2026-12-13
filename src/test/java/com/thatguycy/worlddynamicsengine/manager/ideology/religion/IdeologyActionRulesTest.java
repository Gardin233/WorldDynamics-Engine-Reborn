package com.thatguycy.worlddynamicsengine.manager.ideology.religion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyActionManager;
import java.io.File;
import java.io.InputStream;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class IdeologyActionRulesTest {
    @Test
    void excommunicationMoodUsesConfiguredFormerCultureMemes() {
        assertTrue(IdeologyActionManager.receivesExcommunicationMood(
                List.of("collectivist")));
        assertTrue(IdeologyActionManager.receivesExcommunicationMood(
                List.of("LOYALTY")));
        assertTrue(IdeologyActionManager.receivesExcommunicationMood(
                List.of("proselytizer")));
        assertFalse(IdeologyActionManager.receivesExcommunicationMood(
                List.of("nature_primacy", "human_primacy")));
    }

    @Test
    void actionCostsAndMoodEffectsAreConfigured() {
        var config = YamlConfiguration.loadConfiguration(
                new File("src/main/resources/config/culture/settings.yml"));

        assertTrue(config.getBoolean("actions.enabled"));
        assertEquals("250.00", config.getString("actions.consecrate.cost"));
        assertEquals("250.00", config.getString("actions.bless.cost"));
        assertEquals("500.00", config.getString("actions.excommunicate.cost"));
        assertEquals(8, config.getInt("actions.consecrate.heldMoodBonus"));
        assertEquals(8, config.getInt("actions.bless.moodBonus"));
        assertEquals(60, config.getInt("actions.bless.durationMinutes"));
        assertEquals(-8, config.getInt("actions.excommunicate.memberMoodPenalty"));
    }

    @Test
    void fixedRelicConfigurationIsNoLongerPackaged() {
        InputStream legacyConfig = getClass().getClassLoader()
                .getResourceAsStream("config/culture/relics.yml");
        assertNull(legacyConfig);
    }
}
