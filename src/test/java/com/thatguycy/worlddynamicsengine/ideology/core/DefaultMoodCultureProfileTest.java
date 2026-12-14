package com.thatguycy.worlddynamicsengine.ideology.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.thatguycy.worlddynamicsengine.model.IdeologyDoctrineAttitudeDefinition;
import com.thatguycy.worlddynamicsengine.model.IdeologyDoctrineDefinition;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code DefaultMoodCultureProfile} 的预期行为及关键边界条件。
 */
class DefaultMoodCultureProfileTest {
    @Test
    void usesNeutralAttitudesByDefaultAndOnlyConfiguredOverrides() {
        var doctrine = doctrine("gardin233:wder/cannibalism", "neutral", "abhor");
        var neutralDoctrine = doctrine("gardin233:wder/meat_eating", "neutral", "abhor_meat");
        var config = config("""
                mood:
                  defaultCulture:
                    enabled: true
                    name: "普世价值"
                    doctrineAttitudes:
                      cannibalism: abhor
                """);

        Map<String, String> attitudes =
                DefaultMoodCultureProfile.doctrineAttitudes(config, List.of(doctrine, neutralDoctrine));

        assertEquals("普世价值", config.getString("mood.defaultCulture.name"));
        assertEquals(Map.of(
                        "gardin233:wder/cannibalism", "gardin233:wder/cannibalism/abhor",
                        "gardin233:wder/meat_eating", "gardin233:wder/meat_eating/neutral"),
                attitudes);
    }

    @Test
    void leavesDoctrinesWithoutNeutralAttitudeUnconfigured() {
        var doctrine = doctrine("gardin233:wder/potions", "forbidden");

        Map<String, String> attitudes = DefaultMoodCultureProfile.doctrineAttitudes(
                config("mood:\n  defaultCulture:\n    enabled: true\n"),
                List.of(doctrine));

        assertFalse(attitudes.containsKey("gardin233:wder/potions"));
    }

    @Test
    void memeGatedTravelDoctrineDefaultsToItsFirstAvailableAttitude() {
        String id = "gardin233:wder/visit_nether";
        var hate = attitude(id, "hate");
        var love = new IdeologyDoctrineAttitudeDefinition(
                id + "/love", "喜爱", "", "", 1, 1, 2, "nether_love");
        var doctrine = new IdeologyDoctrineDefinition(
                id, "前往下界", "", "", List.of(hate, love), List.of(), "test");

        Map<String, String> attitudes = DefaultMoodCultureProfile.doctrineAttitudes(
                config("mood:\n  defaultCulture:\n    enabled: true\n"), List.of(doctrine));

        assertEquals(id + "/hate", attitudes.get(id));
    }

    @Test
    void blankConfiguredAttitudeExplicitlyDisablesThatDoctrine() {
        var doctrine = doctrine("gardin233:wder/slaughter_animals", "neutral", "taboo");
        var config = config("""
                mood:
                  defaultCulture:
                    enabled: true
                    doctrineAttitudes:
                      slaughter_animals: ""
                """);

        Map<String, String> attitudes =
                DefaultMoodCultureProfile.doctrineAttitudes(config, List.of(doctrine));

        assertFalse(attitudes.containsKey("gardin233:wder/slaughter_animals"));
    }

    @Test
    void disabledProfileProvidesNoDoctrineAttitudes() {
        var doctrine = doctrine("gardin233:wder/cannibalism", "neutral");
        var config = config("""
                mood:
                  defaultCulture:
                    enabled: false
                    doctrineAttitudes:
                      cannibalism: neutral
                """);

        assertEquals(Map.of(), DefaultMoodCultureProfile.doctrineAttitudes(config, List.of(doctrine)));
    }

    private static IdeologyDoctrineDefinition doctrine(String id, String... attitudes) {
        List<IdeologyDoctrineAttitudeDefinition> definitions = java.util.Arrays.stream(attitudes)
                .map(attitude -> attitude(id, attitude))
                .toList();
        return new IdeologyDoctrineDefinition(
                id, id, "", "", definitions, List.of(), "test");
    }

    private static IdeologyDoctrineAttitudeDefinition attitude(String doctrineId, String attitudeId) {
        return new IdeologyDoctrineAttitudeDefinition(
                doctrineId + "/" + attitudeId, attitudeId, "", "", 1, 0, 0);
    }

    private static YamlConfiguration config(String yaml) {
        var config = new YamlConfiguration();
        try {
            config.loadFromString(yaml);
        } catch (org.bukkit.configuration.InvalidConfigurationException exception) {
            throw new IllegalArgumentException(exception);
        }
        return config;
    }
}
