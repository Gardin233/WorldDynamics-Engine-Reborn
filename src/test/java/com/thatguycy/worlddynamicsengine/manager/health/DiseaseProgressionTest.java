package com.thatguycy.worlddynamicsengine.manager.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.thatguycy.worlddynamicsengine.model.DiseaseStatus;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class DiseaseProgressionTest {
    @Test
    void treatmentEfficiencyScalesFromZeroAtOneHealthToConfiguredMaximumAtFullHealth() {
        assertEquals(50.0D, DiseaseProgression.treatmentEfficiency(20.0D, 20.0D, 50.0D));
        assertEquals(0.0D, DiseaseProgression.treatmentEfficiency(1.0D, 20.0D, 50.0D));
        assertEquals(23.7D, DiseaseProgression.treatmentEfficiency(10.0D, 20.0D, 50.0D));
    }

    @Test
    void treatmentEfficiencyIncreasesImmunityGrowthWithoutChangingSeverityGrowth() {
        DiseaseStatus start = new DiseaseStatus(1.0D, 0.0D);

        DiseaseStatus atFullHealth = DiseaseProgression.advance(start, 0.14D, 0.1D, 50.0D);
        DiseaseStatus atOneHealth = DiseaseProgression.advance(start, 0.14D, 0.1D, 0.0D);

        assertEquals(1.14D, atFullHealth.severity());
        assertEquals(1.14D, atOneHealth.severity());
        assertEquals(0.15D, atFullHealth.immunity());
        assertEquals(0.1D, atOneHealth.immunity());
        assertEquals(50.0D, atFullHealth.treatmentEfficiency());
        assertEquals(0.0D, atOneHealth.treatmentEfficiency());

        DiseaseStatus accumulated = start;
        for (int minute = 0; minute < 10; minute++) {
            accumulated = DiseaseProgression.advance(accumulated, 0.14D, 0.1D, 50.0D);
        }
        assertEquals(2.4D, accumulated.severity());
        assertEquals(1.5D, accumulated.immunity());
    }

    @Test
    void diseaseStagesUseConfiguredPercentageRangesAndLocaleNames() {
        DiseaseDefinition definition = new DiseaseDefinition(
                "malaria",
                Map.of("zh_cn", "疟疾", "en", "Malaria"),
                1.0D,
                0.0D,
                0.14D,
                0.1D,
                50.0D,
                true,
                List.of(
                        new DiseaseDefinition.Stage("mild",
                                Map.of("zh_cn", "轻度", "en", "Mild"), 0.0D, 24.9D),
                        new DiseaseDefinition.Stage("moderate",
                                Map.of("zh_cn", "中度", "en", "Moderate"), 25.0D, 49.9D)));

        assertEquals("疟疾", definition.displayName("zh_cn"));
        assertEquals("Moderate", definition.stageName(25.0D, "en_us"));
    }

    @Test
    void bundledMalariaDefinitionContainsInitialValuesGrowthAndStages() throws Exception {
        InputStream resource = getClass().getClassLoader()
                .getResourceAsStream("config/health/diseases/malaria.yml");
        assertNotNull(resource);
        try (InputStream input = resource;
             InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            YamlConfiguration config = YamlConfiguration.loadConfiguration(reader);

            assertEquals("疟疾", config.getString("name.zh_cn"));
            assertEquals(1.0D, config.getDouble("initial.severity"));
            assertEquals(0.0D, config.getDouble("initial.immunity"));
            assertEquals(0.14D, config.getDouble("progression.severityPerMinute"));
            assertEquals(0.1D, config.getDouble("progression.immunityPerMinute"));
            assertEquals(4, config.getConfigurationSection("stages").getKeys(false).size());
        }
    }
}
