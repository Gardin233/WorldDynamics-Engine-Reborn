package com.thatguycy.worlddynamicsengine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class CultureConfigRepairOvereatingTest {
    @Test
    void addsCultureActionDefaultsWithoutReplacingCustomCosts() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("actions.bless.cost", "777.00");

        new CultureConfigRepair(config, "default").apply();

        assertEquals("250.00", config.getString("actions.consecrate.cost"));
        assertEquals("777.00", config.getString("actions.bless.cost"));
        assertEquals("500.00", config.getString("actions.excommunicate.cost"));
        assertEquals(8, config.getInt("actions.consecrate.heldMoodBonus"));
        assertEquals(8, config.getInt("actions.bless.moodBonus"));
        assertEquals(60, config.getInt("actions.bless.durationMinutes"));
        assertEquals(List.of("collectivist", "loyalty", "proselytizer"),
                config.getStringList("actions.excommunicate.affectedMemes"));
        assertEquals(-8, config.getInt("actions.excommunicate.memberMoodPenalty"));
    }

    @Test
    void addsDimensionTravelDefaultsWithoutReplacingCustomGracePeriods() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("mood.doctrineActions.dimensionTravel.gracePeriodDays", 14);

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.doctrineActions.dimensionTravel.enabled"));
        assertEquals(14, config.getInt("mood.doctrineActions.dimensionTravel.gracePeriodDays"));
        assertEquals(1, config.getInt("mood.doctrineActions.dimensionTravel.checkIntervalMinutes"));
    }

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
    void addsWildOutburstToNaturePrimacyWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.nature_primacy.moodEffects.inspiration",
                List.of("custom_inspiration"));
        config.set("memes.registry.nature_primacy.moodEffects.collapse",
                List.of("custom_collapse"));

        new CultureConfigRepair(config, "default").apply();

        assertEquals(List.of("custom_collapse", "wild_outburst"),
                config.getStringList("memes.registry.nature_primacy.moodEffects.collapse"));
        assertEquals(List.of("custom_inspiration", "animal_taming"),
                config.getStringList("memes.registry.nature_primacy.moodEffects.inspiration"));
    }

    @Test
    void addsNoLightLongingToTunnelerWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.tunneler.moodEffects.collapse", List.of("custom_collapse"));

        new CultureConfigRepair(config, "default").apply();

        assertEquals(List.of("custom_collapse", "no_light_longing"),
                config.getStringList("memes.registry.tunneler.moodEffects.collapse"));
    }

    @Test
    void addsHumanPrimacyEffectsWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.human_primacy.moodEffects.inspiration", List.of("custom_effect"));
        config.set("memes.registry.human_primacy.moodEffects.collapse", List.of("custom_collapse"));

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.inspiration.effects.nonhumanSlayer.enabled"));
        assertEquals(1D, config.getDouble("mood.inspiration.effects.nonhumanSlayer.weight"), 0D);
        assertEquals(List.of("custom_effect", "nonhuman_slayer"),
                config.getStringList("memes.registry.human_primacy.moodEffects.inspiration"));
        assertTrue(config.getBoolean("mood.collapse.effects.nonhumanFear.enabled"));
        assertEquals(600, config.getInt("mood.collapse.effects.nonhumanFear.durationSeconds"));
        assertEquals(List.of("custom_collapse", "nonhuman_fear"),
                config.getStringList("memes.registry.human_primacy.moodEffects.collapse"));
    }

    @Test
    void addsRitualImmersionToRitualistWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.ritualist.moodEffects.inspiration", List.of("custom_inspiration"));
        config.set("memes.registry.ritualist.moodEffects.collapse", List.of("dark_vision"));

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.inspiration.effects.ritualImmersion.enabled"));
        assertEquals(1D, config.getDouble("mood.inspiration.effects.ritualImmersion.weight"), 0D);
        assertEquals(List.of("custom_inspiration", "ritual_immersion"),
                config.getStringList("memes.registry.ritualist.moodEffects.inspiration"));
        assertEquals(List.of("dark_vision"),
                config.getStringList("memes.registry.ritualist.moodEffects.collapse"));
    }

    @Test
    void addsNervousVomitingToCannibalWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.cannibal.moodEffects.collapse", List.of("custom_collapse"));

        new CultureConfigRepair(config, "default").apply();

        assertTrue(config.getBoolean("mood.collapse.effects.nervousVomiting.enabled"));
        assertEquals(300, config.getInt("mood.collapse.effects.nervousVomiting.durationSeconds"));
        assertEquals(List.of("custom_collapse", "nervous_vomiting"),
                config.getStringList("memes.registry.cannibal.moodEffects.collapse"));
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
    void addsWildOutburstToNudistWithoutReplacingCustomEffects() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("memes.registry.nudist.moodEffects.collapse", List.of("custom_effect"));

        new CultureConfigRepair(config, "default").apply();

        assertEquals(List.of("custom_effect", "wild_outburst"),
                config.getStringList("memes.registry.nudist.moodEffects.collapse"));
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
