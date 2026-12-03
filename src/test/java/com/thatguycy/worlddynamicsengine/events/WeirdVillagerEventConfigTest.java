package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.ConfigTestFixtures;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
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
        assertTrue(dialogBody.contains("%story%"));
    }

    @Test
    void generatedStoryRemainsVisibleWithLegacyCustomBody() {
        String story = "A strange light appeared above the town.";
        String body = WeirdVillagerEvent.renderDialogBody(
                "A villager named %name% arrived near %town%.", "Ada", "Stonebridge", story);

        assertTrue(body.contains("Ada"));
        assertTrue(body.contains("Stonebridge"));
        assertTrue(body.contains(story));
    }

    @Test
    void generatedStoryReplacesDefaultBodyPlaceholder() {
        String body = WeirdVillagerEvent.renderDialogBody(
                "Visitor %name% near %town%:\n%story%", "Ada", "Stonebridge",
                "A strange visitor arrived.");

        assertEquals("Visitor Ada near Stonebridge:\nA strange visitor arrived.", body);
    }

    @Test
    void upgradesLegacyBilingualNarrativeAndFarewellRules() {
        FileConfiguration chinese = new YamlConfiguration();
        FileConfiguration english = new YamlConfiguration();
        chinese.set("eventQuests.weird_villager.opening",
                List.of(Map.of("weight", 1.0D, "zh", "旧版中文开场")));
        english.set("eventQuests.weird_villager.opening",
                List.of(Map.of("weight", 2.0D, "en", "Legacy English opening")));
        chinese.set("eventQuests.weird_villager_farewell.phrases",
                List.of(Map.of("weight", 1.0D, "zh", "旧版中文告别")));
        english.set("eventQuests.weird_villager_farewell.phrases",
                List.of(Map.of("weight", 1.0D, "en", "Legacy English farewell")));

        Map<String, Object> rules = EventManager.collectLegacyTextGenerationRules(
                "weird-villager", chinese, english);
        Map<?, ?> quest = (Map<?, ?>) rules.get("quest");
        Map<?, ?> opening = (Map<?, ?>) ((List<?>) quest.get("opening")).getFirst();
        Map<?, ?> phraseGroup = (Map<?, ?>) rules.get("phrases");
        Map<?, ?> farewell = (Map<?, ?>) phraseGroup.get("farewell");
        Map<?, ?> phrase = (Map<?, ?>) ((List<?>) farewell.get("phrases")).getFirst();

        assertEquals(1.0D, opening.get("weight"));
        assertEquals("旧版中文开场", opening.get("zh"));
        assertEquals("Legacy English opening", opening.get("en"));
        assertEquals("旧版中文告别", phrase.get("zh"));
        assertEquals("Legacy English farewell", phrase.get("en"));
    }
}
