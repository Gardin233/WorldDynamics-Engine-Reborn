package com.thatguycy.worlddynamicsengine.manager.ideology.mood;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.ConfigTestFixtures;
import java.io.IOException;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class MentalCollapseEffectSeverityTest {
    @Test
    void wildOutburstIsOnlyEligibleForSevereCollapses() {
        MentalCollapseManager.Severity wildOutburstSeverity =
                MentalCollapseManager.getEffectSeverity("wild_outburst");

        assertEquals(MentalCollapseManager.Severity.SEVERE, wildOutburstSeverity);
        assertFalse(MentalCollapseManager.isEffectEligibleForSeverity(
                wildOutburstSeverity, MentalCollapseManager.Severity.MILD));
        assertFalse(MentalCollapseManager.isEffectEligibleForSeverity(
                wildOutburstSeverity, MentalCollapseManager.Severity.MODERATE));
        assertTrue(MentalCollapseManager.isEffectEligibleForSeverity(
                wildOutburstSeverity, MentalCollapseManager.Severity.SEVERE));
    }

    @Test
    void severityAndWeightAreLoadedFromEffectModules() throws IOException {
        var config = ConfigTestFixtures.loadCulture();

        assertEquals("moderate", config.getString("mood.collapse.effects.confession.severity"));
        assertEquals(180, config.getInt("mood.collapse.effects.confession.durationSeconds"));
        assertTrue(config.getStringList("mood.collapse.effects.confession.messages").size() >= 2);
        assertTrue(config.getStringList("memes.registry.nudist.moodEffects.collapse")
                .contains("wild_outburst"));
        assertTrue(config.getStringList("memes.registry.animal_personhood.moodEffects.collapse")
                .contains("wild_outburst"));
        assertTrue(config.getStringList("memes.registry.nature_primacy.moodEffects.collapse")
                .contains("wild_outburst"));
        assertEquals("any", config.getString("mood.collapse.effects.noLightLonging.severity"));
        assertEquals(180, config.getInt("mood.collapse.effects.noLightLonging.durationSeconds"));
        assertEquals(1, config.getInt("mood.collapse.effects.noLightLonging.minimumSkyLight"));
        assertEquals(8, config.getInt("mood.collapse.effects.noLightLonging.minimumBlockLight"));
        assertEquals(5, config.getInt("mood.collapse.effects.noLightLonging.weaknessLevel"));
        assertEquals(5, config.getInt("mood.collapse.effects.noLightLonging.miningFatigueLevel"));
        assertTrue(config.getStringList("memes.registry.darkness.moodEffects.collapse")
                .contains("no_light_longing"));
        assertTrue(config.getStringList("memes.registry.tunneler.moodEffects.collapse")
                .contains("no_light_longing"));
        assertEquals(MentalCollapseManager.Severity.ANY,
                MentalCollapseManager.getEffectSeverity("no_light_longing", config));
        assertEquals(600, config.getInt("mood.collapse.effects.nonhumanFear.durationSeconds"));
        assertEquals("any", config.getString("mood.collapse.effects.nonhumanFear.severity"));
        assertTrue(config.getStringList("memes.registry.human_primacy.moodEffects.collapse")
                .contains("nonhuman_fear"));
        assertEquals(MentalCollapseManager.Severity.ANY,
                MentalCollapseManager.getEffectSeverity("nonhuman_fear", config));
        assertEquals(300, config.getInt("mood.collapse.effects.nervousVomiting.durationSeconds"));
        assertEquals("any", config.getString("mood.collapse.effects.nervousVomiting.severity"));
        assertTrue(config.getStringList("memes.registry.cannibal.moodEffects.collapse")
                .contains("nervous_vomiting"));
        assertEquals(MentalCollapseManager.Severity.ANY,
                MentalCollapseManager.getEffectSeverity("nervous_vomiting", config));
        assertTrue(config.getStringList("memes.registry.original_sin.moodEffects.collapse")
                .contains("confession"));
        assertEquals(MentalCollapseManager.Severity.MODERATE,
                MentalCollapseManager.getEffectSeverity("confession", config));
        assertEquals("any", config.getString("mood.collapse.effects.overeating.severity"));
        assertEquals(60, config.getInt("mood.collapse.effects.overeating.durationSeconds"));
        assertTrue(config.getStringList("memes.registry.loyalty.moodEffects.collapse")
                .contains("overeating"));
        assertEquals("moderate",
                config.getString("mood.collapse.effects.insultingPleasure.severity"));
        assertTrue(config.getStringList("memes.registry.collectivist.moodEffects.collapse")
                .contains("insulting_pleasure"));
        assertEquals("severe", config.getString("mood.collapse.effects.arson.severity"));
        assertTrue(config.getStringList("memes.registry.raider.moodEffects.collapse")
                .contains("arson"));
        assertEquals("moderate",
                config.getString("mood.collapse.effects.coldIndifference.severity"));
        assertEquals(600, config.getInt("mood.collapse.effects.coldIndifference.durationSeconds"));
        assertTrue(config.getStringList("mood.collapse.effects.coldIndifference.commandBlacklist")
                .containsAll(List.of("msg", "tell", "reply")));
        assertTrue(config.getStringList("memes.registry.individualist.moodEffects.collapse")
                .contains("cold_indifference"));
        assertEquals("any", config.getString("mood.collapse.effects.selfDoubt.severity"));
        assertEquals(300, config.getInt("mood.collapse.effects.selfDoubt.durationSeconds"));
        assertTrue(config.getStringList("memes.registry.supremacist.moodEffects.collapse")
                .contains("self_doubt"));
        assertEquals("severe", config.getString("mood.collapse.effects.faithCrisis.severity"));
        assertEquals(120, config.getInt("mood.collapse.effects.faithCrisis.durationSeconds"));
        assertTrue(config.getStringList("memes.registry.proselytizer.moodEffects.collapse")
                .contains("faith_crisis"));
        assertEquals("any", config.getString("mood.collapse.effects.hummingWhispers.severity"));
        assertTrue(config.getInt("mood.collapse.effects.hummingWhispers.durationSeconds") > 0);
        assertTrue(config.getStringList("mood.collapse.effects.hummingWhispers.titleMessages")
                .stream().anyMatch(message -> message.startsWith("&")));
        assertTrue(config.getStringList("memes.registry.nonhuman_alienation.moodEffects.collapse")
                .contains("humming_whispers"));
        assertEquals("any", config.getString("mood.collapse.effects.photophobia.severity"));
        assertEquals(300, config.getInt("mood.collapse.effects.photophobia.durationSeconds"));
        assertTrue(config.getStringList("memes.registry.bloodfeeder.moodEffects.collapse")
                .contains("photophobia"));
        assertEquals(MentalCollapseManager.Severity.SEVERE,
                MentalCollapseManager.getEffectSeverity("arson", config));
        assertEquals("moderate",
                config.getString("mood.collapse.effects.darkVision.severity"));
        assertEquals(1.0D,
                config.getDouble("mood.collapse.effects.darkVision.weight"), 0D);
        assertEquals(1.0D,
                config.getDouble("mood.inspiration.effects.arrowArmorPiercing.weight"), 0D);
        assertEquals(MentalCollapseManager.Severity.MODERATE,
                MentalCollapseManager.getEffectSeverity("dark_vision", config));
        assertEquals(MentalCollapseManager.Severity.SEVERE,
                MentalCollapseManager.getEffectSeverity("wild_outburst", config));
        assertEquals(MentalCollapseManager.Severity.ANY,
                MentalCollapseManager.getEffectSeverity("overeating", config));
        assertEquals(MentalCollapseManager.Severity.MODERATE,
                MentalCollapseManager.getEffectSeverity("insulting_pleasure", config));
        assertEquals(MentalCollapseManager.Severity.MODERATE,
                MentalCollapseManager.getEffectSeverity("cold_indifference", config));
        assertEquals(MentalCollapseManager.Severity.ANY,
                MentalCollapseManager.getEffectSeverity("self_doubt", config));
        assertEquals(MentalCollapseManager.Severity.SEVERE,
                MentalCollapseManager.getEffectSeverity("faith_crisis", config));
        assertEquals(MentalCollapseManager.Severity.ANY,
                MentalCollapseManager.getEffectSeverity("humming_whispers", config));
        assertEquals(MentalCollapseManager.Severity.ANY,
                MentalCollapseManager.getEffectSeverity("photophobia", config));
        assertEquals(MentalCollapseManager.Severity.SEVERE,
                MentalCollapseManager.getEffectSeverity("arson", config));
    }

    @Test
    void hummingWhispersRequiresAnExistingDehumanizedState() {
        assertFalse(MentalCollapseManager.isEffectEligibleForDehumanizedState(
                "humming_whispers", false));
        assertTrue(MentalCollapseManager.isEffectEligibleForDehumanizedState(
                "humming_whispers", true));
        assertTrue(MentalCollapseManager.isEffectEligibleForDehumanizedState(
                "dark_vision", false));
    }

    @Test
    void faithCrisisRequiresAnExplicitMemeAssociation() {
        assertTrue(MentalCollapseManager.requiresMemeConfiguration("faith_crisis"));
        assertTrue(MentalCollapseManager.requiresMemeConfiguration("confession"));
        assertTrue(MentalCollapseManager.requiresMemeConfiguration("no_light_longing"));
        assertTrue(MentalCollapseManager.requiresMemeConfiguration("nonhuman_fear"));
        assertTrue(MentalCollapseManager.requiresMemeConfiguration("nervous_vomiting"));
        assertFalse(MentalCollapseManager.requiresMemeConfiguration("dark_vision"));
    }

    @Test
    void noLightLongingTriggersForAnySkyLightOrBlockLightAboveSeven() {
        assertFalse(MentalCollapseManager.isExposedToLight(0, 7, 1, 8));
        assertTrue(MentalCollapseManager.isExposedToLight(1, 0, 1, 8));
        assertTrue(MentalCollapseManager.isExposedToLight(0, 8, 1, 8));
    }

    @Test
    void nonhumanFearOnlyDoublesDamageFromNonPlayerSourcesToPlayers() {
        assertTrue(MentalCollapseManager.isEligibleNonhumanFearDamage(false, 4D));
        assertFalse(MentalCollapseManager.isEligibleNonhumanFearDamage(true, 4D));
        assertFalse(MentalCollapseManager.isEligibleNonhumanFearDamage(false, 0D));
        assertEquals(8D, MentalCollapseManager.doubleNonhumanFearDamage(4D), 0D);
    }

    @Test
    void faithCrisisNeverSelectsTheDefaultFaith() {
        assertEquals(List.of("Other Faith"),
                MentalCollapseManager.faithChangeCandidates(
                        List.of("普世价值", "Custom Default", "Current Faith", "Other Faith"),
                        "Current Faith", "custom default"));
        assertEquals(List.of(),
                MentalCollapseManager.faithChangeCandidates(
                        List.of("普世价值", "Current Faith"), "Current Faith", "custom default"));
        assertTrue(MentalCollapseManager.isDefaultFaithName("普世价值", "Different Label"));
        assertTrue(MentalCollapseManager.isDefaultFaithName("custom default", "Custom Default"));
        assertFalse(MentalCollapseManager.isDefaultFaithName("Other Faith", "Custom Default"));
    }

    @Test
    void photophobiaOnlyIgnitesInDirectOverworldDaylight() {
        assertTrue(MentalCollapseManager.isSunlightExposure(true, true, 15));
        assertFalse(MentalCollapseManager.isSunlightExposure(false, true, 15));
        assertFalse(MentalCollapseManager.isSunlightExposure(true, false, 15));
        assertFalse(MentalCollapseManager.isSunlightExposure(true, true, 14));
    }

    @Test
    void selfDoubtCanIdentifyMilkBucketsForConsumptionBlocking() {
        assertTrue(MentalCollapseManager.isMilkBucket(new ItemStack(Material.MILK_BUCKET)));
        assertFalse(MentalCollapseManager.isMilkBucket(new ItemStack(Material.WATER_BUCKET)));
        assertFalse(MentalCollapseManager.isMilkBucket(null));
    }

    @Test
    void coldIndifferenceBlocksOnlyConfiguredCommandLabels() {
        List<String> blacklist = List.of("msg", "/tell", "essentials:reply");

        assertTrue(MentalCollapseManager.isCommandBlacklisted("/msg Alex hello", blacklist));
        assertTrue(MentalCollapseManager.isCommandBlacklisted(
                "/minecraft:tell Alex hello", blacklist));
        assertTrue(MentalCollapseManager.isCommandBlacklisted("/reply hello", blacklist));
        assertFalse(MentalCollapseManager.isCommandBlacklisted("/tellraw Alex hello", blacklist));
        assertFalse(MentalCollapseManager.isCommandBlacklisted("/spawn", blacklist));
    }

    @Test
    void regularCollapseSeverityCanBeOverriddenInItsModule() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("mood.collapse.effects.sadWander.severity", "severe");
        config.set("mood.collapse.effects.wildOutburst.severity", "mild");

        assertEquals(MentalCollapseManager.Severity.SEVERE,
                MentalCollapseManager.getEffectSeverity("sad_wander", config));
        assertEquals(MentalCollapseManager.Severity.SEVERE,
                MentalCollapseManager.getEffectSeverity("wild_outburst", config));
    }
}
