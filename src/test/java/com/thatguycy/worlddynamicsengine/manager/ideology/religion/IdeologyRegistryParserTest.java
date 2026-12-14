package com.thatguycy.worlddynamicsengine.manager.ideology.religion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.ConfigTestFixtures;
import com.thatguycy.worlddynamicsengine.model.IdeologyDoctrineDefinition;
import com.thatguycy.worlddynamicsengine.model.IdeologyMemeDefinition;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code IdeologyRegistryParser} 的预期行为及关键边界条件。
 */
class IdeologyRegistryParserTest {
    @Test
    void parsesBundledDefinitionsAndPreservesBuiltInAttitudeWeights() throws Exception {
        YamlConfiguration config = loadIdeologyConfig();
        assertEquals(List.of("animal_taming"),
                config.getStringList("memes.registry.nature_primacy.moodEffects.inspiration"),
                String.valueOf(config.get("memes.registry.nature_primacy")));
        assertEquals(List.of("loyalty_trade"),
                config.getStringList("memes.registry.loyalty.moodEffects.inspiration"));
        assertEquals(List.of("nonhuman_slayer"),
                config.getStringList("memes.registry.human_primacy.moodEffects.inspiration"));
        assertEquals(List.of("ritual_immersion"),
                config.getStringList("memes.registry.ritualist.moodEffects.inspiration"));
        assertEquals(List.of("nervous_vomiting"),
                config.getStringList("memes.registry.cannibal.moodEffects.collapse"));
        assertTrue(config.getBoolean("mood.inspiration.effects.ritualImmersion.enabled"));
        assertEquals(1D, config.getDouble("mood.inspiration.effects.ritualImmersion.weight"), 0D);
        assertTrue(config.getBoolean("mood.inspiration.effects.nonhumanSlayer.enabled"));
        assertEquals(1D, config.getDouble("mood.inspiration.effects.nonhumanSlayer.weight"), 0D);
        Map<String, IdeologyMemeDefinition> memes = new LinkedHashMap<>();
        Map<String, IdeologyDoctrineDefinition> doctrines = new LinkedHashMap<>();
        var warnings = new ArrayList<String>();
        var parser = new IdeologyRegistryParser(warnings::add, value -> normalizeMeme(value, memes));

        parser.loadMemes(config, memes);
        parser.loadDoctrines(config, doctrines);

        assertTrue(memes.size() >= 18);
        assertTrue(doctrines.size() >= 28);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertEquals(3, doctrines.get("gardin233:wder/slaughter_animals")
                .getAttitude("gardin233:wder/slaughter_animals/taboo").getMoodWeight());
        assertEquals(4, doctrines.get("gardin233:wder/cannibalism")
                .getAttitude("gardin233:wder/cannibalism/greedy").getMoodWeight());
        assertFalse(doctrines.get("gardin233:wder/armor_wearing")
                .getMemeConstraint("nudist").blocks("gardin233:wder/armor_wearing/naked"));
        assertTrue(doctrines.get("gardin233:wder/armor_wearing")
                .getMemeConstraint("nudist").blocks("gardin233:wder/armor_wearing/fully_covered"));
        assertTrue(memes.get("nature_primacy").getOutcomeEffects("inspiration").contains("animal_taming"));
        assertTrue(memes.get("nature_primacy").getOutcomeEffects("collapse")
                .contains("wild_outburst"));
        assertTrue(memes.get("tunneler").getOutcomeEffects("collapse")
                .contains("no_light_longing"));
        assertTrue(memes.get("loyalty").getOutcomeEffects("inspiration").contains("loyalty_trade"));
        assertTrue(memes.get("human_primacy").getOutcomeEffects("inspiration")
                .contains("nonhuman_slayer"));
        assertTrue(memes.get("ritualist").getOutcomeEffects("inspiration")
                .contains("ritual_immersion"));
        assertTrue(memes.get("ritualist").getOutcomeEffects("collapse").contains("dark_vision"));
        assertTrue(memes.get("cannibal").getOutcomeEffects("collapse")
                .contains("nervous_vomiting"));
        assertEquals("下界热爱", memes.get("nether_love").getTitle());
        assertEquals("末地崇拜", memes.get("end_worship").getTitle());
        var netherDoctrine = doctrines.get("gardin233:wder/visit_nether");
        assertEquals("nether_love", netherDoctrine
                .getAttitude("gardin233:wder/visit_nether/love").getRequiredMemeId());
        assertTrue(netherDoctrine.getMemeConstraint("nether_love")
                .getDefaultAttitudeIds().contains("gardin233:wder/visit_nether/love"));
        assertTrue(doctrines.containsKey("gardin233:wder/visit_end"));
    }

    @Test
    void resolvesMemeNamesAsEarlierDefinitionsAreLoaded() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("""
                memes:
                  registry:
                    first:
                      title: First Meme
                    second:
                      title: Second Meme
                      exclusive_with:
                        - First Meme
                """);
        Map<String, IdeologyMemeDefinition> memes = new LinkedHashMap<>();
        var parser = new IdeologyRegistryParser(value -> {}, value -> normalizeMeme(value, memes));

        parser.loadMemes(config, memes);

        assertNotNull(memes.get("first"));
        assertTrue(memes.get("first").getExclusiveWith().isEmpty());
        assertEquals("first", memes.get("second").getExclusiveWith().iterator().next());
    }

    private static YamlConfiguration loadIdeologyConfig() throws Exception {
        YamlConfiguration config = ConfigTestFixtures.loadCulture();
        assertNotNull(config.getConfigurationSection("doctrines.registry"));
        return config;
    }

    private static String normalizeMeme(String raw, Map<String, IdeologyMemeDefinition> memes) {
        if (raw == null) return null;
        String normalized = IdeologyMemeDefinition.normalizeId(raw);
        if (memes.containsKey(normalized)) return normalized;
        return memes.values().stream()
                .filter(meme -> meme.getTitle().toLowerCase(Locale.ROOT).equals(raw.trim().toLowerCase(Locale.ROOT)))
                .map(IdeologyMemeDefinition::getId)
                .findFirst()
                .orElse(null);
    }
}
