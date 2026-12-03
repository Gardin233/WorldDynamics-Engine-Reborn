package com.thatguycy.worlddynamicsengine.manager.ideology.mood;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.ConfigTestFixtures;
import java.io.IOException;
import org.bukkit.configuration.file.YamlConfiguration;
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
