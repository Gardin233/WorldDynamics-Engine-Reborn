package com.thatguycy.worlddynamicsengine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class CultureConfigRepairOvereatingTest {
    @Test
    void addsOvereatingDefaultsAndLoyaltyOutcomeWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.loyalty.moodEffects.collapse", List.of("custom_effect"));

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.collapse.effects.overeating.enabled"));
        assertEquals(60, config.getInt("mood.collapse.effects.overeating.durationSeconds"));
        assertEquals(List.of("custom_effect", "overeating"),
                config.getStringList("memes.registry.loyalty.moodEffects.collapse"));
    }

    @Test
    void updatesLegacyDefaultInspirationIntervalButPreservesCustomIntervals() {
        YamlConfiguration legacyDefault = new YamlConfiguration();
        legacyDefault.set("mood.inspiration.intervalMinutes", 2);
        new CultureConfigRepair(legacyDefault, "default").apply();
        assertEquals(5, legacyDefault.getInt("mood.inspiration.intervalMinutes"));

        YamlConfiguration customInterval = new YamlConfiguration();
        customInterval.set("mood.inspiration.intervalMinutes", 9);
        new CultureConfigRepair(customInterval, "default").apply();
        assertEquals(9, customInterval.getInt("mood.inspiration.intervalMinutes"));
    }

    @Test
    void addsCollectivistCollapseWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.collectivist.moodEffects.collapse", List.of("custom_effect"));

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.collapse.effects.insultingPleasure.enabled"));
        assertEquals(15, config.getInt("mood.collapse.effects.insultingPleasure.intervalSeconds"));
        assertEquals(List.of("custom_effect", "insulting_pleasure"),
                config.getStringList("memes.registry.collectivist.moodEffects.collapse"));
    }

    @Test
    void addsRaiderCollapseWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.raider.moodEffects.collapse", List.of("custom_effect"));

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.collapse.effects.arson.enabled"));
        assertEquals(5, config.getInt("mood.collapse.effects.arson.fireIntervalSeconds"));
        assertEquals(List.of("custom_effect", "arson"),
                config.getStringList("memes.registry.raider.moodEffects.collapse"));
    }

    @Test
    void addsIndividualistCollapseWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.individualist.moodEffects.collapse", List.of("custom_effect"));

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.collapse.effects.coldIndifference.enabled"));
        assertEquals(600, config.getInt("mood.collapse.effects.coldIndifference.durationSeconds"));
        assertTrue(config.getStringList("mood.collapse.effects.coldIndifference.commandBlacklist")
                .contains("msg"));
        assertEquals(List.of("custom_effect", "cold_indifference"),
                config.getStringList("memes.registry.individualist.moodEffects.collapse"));
    }

    @Test
    void addsHummingWhispersToNonhumanAlienationWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.nonhuman_alienation.moodEffects.collapse",
                List.of("custom_effect"));

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.collapse.effects.hummingWhispers.enabled"));
        assertEquals(60, config.getInt("mood.collapse.effects.hummingWhispers.durationSeconds"));
        assertTrue(config.getStringList("mood.collapse.effects.hummingWhispers.titleMessages")
                .stream().anyMatch(message -> message.contains("SHA-256")));
        assertEquals(List.of("custom_effect", "humming_whispers"),
                config.getStringList("memes.registry.nonhuman_alienation.moodEffects.collapse"));
    }

    @Test
    void addsPhotophobiaToBloodfeederWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.bloodfeeder.moodEffects.collapse", List.of("custom_effect"));

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.collapse.effects.photophobia.enabled"));
        assertEquals(300, config.getInt("mood.collapse.effects.photophobia.durationSeconds"));
        assertEquals(List.of("custom_effect", "photophobia"),
                config.getStringList("memes.registry.bloodfeeder.moodEffects.collapse"));
    }

    @Test
    void addsSelfDoubtToSupremacistWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.supremacist.moodEffects.collapse", List.of("custom_effect"));

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.collapse.effects.selfDoubt.enabled"));
        assertEquals(300, config.getInt("mood.collapse.effects.selfDoubt.durationSeconds"));
        assertEquals(List.of("custom_effect", "self_doubt"),
                config.getStringList("memes.registry.supremacist.moodEffects.collapse"));
    }

    @Test
    void movesFaithCrisisIntoProselytizerWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.proselytizer.moodEffects.collapse", List.of("custom_effect"));

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.collapse.effects.faithCrisis.enabled"));
        assertEquals(120, config.getInt("mood.collapse.effects.faithCrisis.durationSeconds"));
        assertEquals(List.of("custom_effect", "faith_crisis"),
                config.getStringList("memes.registry.proselytizer.moodEffects.collapse"));
    }
}
