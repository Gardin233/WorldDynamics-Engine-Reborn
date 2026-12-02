package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.ConfigTestFixtures;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code IdeologyCollapseConfig} 的预期行为及关键边界条件。
 */
class IdeologyCollapseConfigTest {
    @Test
    void defaultConfigDefinesSeverityAndAllRequestedEffects() throws Exception {
        YamlConfiguration config = ConfigTestFixtures.loadCulture();
        assertEquals(34, config.getInt("mood.collapse.severity.mildMinimumMood"));
        assertEquals(17, config.getInt("mood.collapse.severity.moderateMinimumMood"));
        assertEquals(2, config.getInt("mood.inspiration.intervalMinutes"));
        assertTrue(config.getBoolean("mood.inspiration.effects.arrowArmorPiercing.enabled"));
        assertTrue(config.getBoolean("mood.inspiration.effects.meleeArmorPiercing.enabled"));
        assertEquals(300, config.getInt("mood.collapse.effects.sadWander.durationSeconds"));
        assertEquals(180, config.getInt("mood.collapse.effects.darkVision.durationSeconds"));
        assertEquals(180, config.getInt("mood.collapse.effects.crazyTalk.durationSeconds"));
        assertEquals(120, config.getInt("mood.collapse.effects.catatonicStupor.durationSeconds"));
        assertEquals(120, config.getInt("mood.collapse.effects.faithCrisis.durationSeconds"));
        assertTrue(config.getBoolean("mood.collapse.effects.humanityCollapse.enabled"));
        assertEquals(180, config.getInt("mood.collapse.effects.humanityCollapse.durationSeconds"));
        assertEquals(3, config.getMapList("mood.collapse.effects.humanityCollapse.sequence").size());
        assertTrue(config.getStringList("mood.collapse.effects.crazyTalk.messages").size() >= 2);
    }
}
