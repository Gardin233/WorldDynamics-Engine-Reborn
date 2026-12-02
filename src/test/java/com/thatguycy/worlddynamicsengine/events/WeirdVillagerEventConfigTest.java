package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.thatguycy.worlddynamicsengine.ConfigTestFixtures;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code WeirdVillagerEventConfig} 的预期行为及关键边界条件。
 */
class WeirdVillagerEventConfigTest {
    @Test
    void configHasHiddenWeightedOutcomesAndOneToOneIronConversion() throws Exception {
        FileConfiguration config = ConfigTestFixtures.loadEvents();
        String path = "random-text-events.weird-villager";
        ConfigurationSection outcomes = config.getConfigurationSection(path + ".outcomes");

        assertEquals(1.0D, config.getDouble("generation.event-weights.weird_villager"));
        assertEquals(Set.of("leave", "vindicator", "vindicator-and-raid"),
                outcomes.getConfigurationSection("decline").getKeys(false));
        assertEquals(Set.of("stay", "iron-to-gold", "delayed-vindicator", "delayed-zombie-siege"),
                outcomes.getConfigurationSection("accept").getKeys(false));
        assertEquals(1, config.getInt(path + ".iron-to-gold.iron-per-gold"));
        assertEquals(5, config.getInt(path + ".iron-to-gold.lifetime-minecraft-days"));
        assertEquals(300L, config.getLong(path + ".transformation-delay-seconds"));

        String dialogBody = config.getString(path + ".messages.body", "").toLowerCase(java.util.Locale.ROOT);
        assertFalse(dialogBody.contains("vindicator"));
        assertFalse(dialogBody.contains("zombie"));
        assertFalse(dialogBody.contains("raid"));
        assertFalse(dialogBody.contains("gold"));
    }
}
