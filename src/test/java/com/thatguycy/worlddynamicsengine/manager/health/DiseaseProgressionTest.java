package com.thatguycy.worlddynamicsengine.manager.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.api.health.DiseaseContext;
import com.thatguycy.worlddynamicsengine.model.DiseaseStatus;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
    void foodSaturationAndArmorApplyUncappedAdditivePercentagePoints() {
        assertEquals(150.0D, DiseaseProgression.treatmentEfficiency(
                20.0D, 20.0D, 50.0D, 20.0D, 20.0D, 0.0D, 2.5D, 2.5D, 2.5D));
        assertEquals(100.0D, DiseaseProgression.treatmentEfficiency(
                20.0D, 20.0D, 50.0D, 20.0D, 20.0D, 20.0D, 2.5D, 2.5D, 2.5D));
        assertEquals(100.0D, DiseaseProgression.treatmentEfficiency(
                1.0D, 20.0D, 50.0D, 20.0D, 20.0D, 0.0D, 2.5D, 2.5D, 2.5D));
        assertEquals(0.0D, DiseaseProgression.treatmentEfficiency(
                1.0D, 20.0D, 50.0D, 0.0D, 0.0D, 20.0D, 2.5D, 2.5D, 2.5D));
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
        DiseaseStatus aboveOneHundred = DiseaseProgression.advance(start, 0.14D, 0.1D, 150.0D);
        assertEquals(0.25D, aboveOneHundred.immunity());
        assertEquals(150.0D, aboveOneHundred.treatmentEfficiency());

        DiseaseStatus accumulated = start;
        for (int minute = 0; minute < 10; minute++) {
            accumulated = DiseaseProgression.advance(accumulated, 0.14D, 0.1D, 50.0D);
        }
        assertEquals(2.4D, accumulated.severity());
        assertEquals(1.5D, accumulated.immunity());
    }

    @Test
    void fullImmunityStartsTwoPercentPerMinuteRecovery() {
        DiseaseStatus almostImmune = new DiseaseStatus(10.0D, 99.9D, 0.0D);
        DiseaseStatus becameImmune = DiseaseProgression.advance(almostImmune,
                0.14D, 0.1D, 0.0D, 2.0D);
        DiseaseStatus recovering = DiseaseProgression.advance(becameImmune,
                0.14D, 0.1D, 0.0D, 2.0D);
        DiseaseStatus cured = DiseaseProgression.advance(new DiseaseStatus(1.0D, 100.0D),
                0.14D, 0.1D, 0.0D, 2.0D);

        assertEquals(100.0D, becameImmune.immunity());
        assertEquals(8.0D, becameImmune.severity());
        assertEquals(6.0D, recovering.severity());
        assertEquals(0.0D, cured.severity());
    }

    @Test
    void publicDiseaseContextSupportsImmuneRecoveryAndUncappedEfficiency() {
        DiseaseContext context = new DiseaseContext(
                UUID.randomUUID(), null, "malaria", 0.0D, 100.0D, 150.0D, "cured");

        assertTrue(context.hasImmunity());
        assertEquals(150.0D, context.treatmentEfficiency());
        assertEquals("cured", context.stageId());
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
                2.0D,
                50.0D,
                2.5D,
                2.5D,
                2.5D,
                true,
                List.of(
                        new DiseaseDefinition.Stage("mild",
                                Map.of("zh_cn", "轻度", "en", "Mild"), 0.0D, 24.9D,
                                List.of(new DiseaseDefinition.StageEffect("WEAKNESS", 0))),
                        new DiseaseDefinition.Stage("moderate",
                                Map.of("zh_cn", "中度", "en", "Moderate"), 25.0D, 49.9D,
                                List.of(new DiseaseDefinition.StageEffect("WEAKNESS", 1))),
                        new DiseaseDefinition.Stage("severe",
                                Map.of("zh_cn", "重度", "en", "Severe"), 50.0D, 74.9D,
                                List.of(new DiseaseDefinition.StageEffect("SLOWNESS", 0))),
                        new DiseaseDefinition.Stage("critical",
                                Map.of("zh_cn", "危重", "en", "Critical"), 75.0D, 100.0D,
                                List.of(new DiseaseDefinition.StageEffect("NAUSEA", 0),
                                        new DiseaseDefinition.StageEffect("POISON", 0)))));

        assertEquals("疟疾", definition.displayName("zh_cn"));
        assertEquals("Moderate", definition.stageName(25.0D, "en_us"));
        Map<String, Integer> effects = definition.effectsAt(80.0D).stream()
                .collect(java.util.stream.Collectors.toMap(
                        DiseaseDefinition.StageEffect::type,
                        DiseaseDefinition.StageEffect::amplifier));
        assertEquals(Map.of("weakness", 1, "slowness", 0, "nausea", 0, "poison", 0), effects);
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
            assertEquals(2.0D, config.getDouble("progression.severityRecoveryPerMinute"));
            assertEquals(2.5D, config.getDouble("treatment.foodBonusPerHungerPoint"));
            assertEquals(2.5D, config.getDouble("treatment.saturationBonusPerPoint"));
            assertEquals(2.5D, config.getDouble("treatment.armorPenaltyPerPoint"));
            assertEquals(4, config.getConfigurationSection("stages").getKeys(false).size());
            assertEquals(2, config.getMapList("stages.critical.effects").size());
        }
    }

    @Test
    void scarDoesNotProgressNaturallyAndScalesMaximumHealthPenalty() throws Exception {
        InputStream resource = getClass().getClassLoader()
                .getResourceAsStream("config/health/diseases/scar.yml");
        assertNotNull(resource);
        try (InputStream input = resource;
             InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            YamlConfiguration config = YamlConfiguration.loadConfiguration(reader);
            assertEquals(5.0D, config.getDouble("initial.severity"));
            assertEquals(0.0D, config.getDouble("initial.immunity"));
            assertEquals(0.0D, config.getDouble("progression.severityPerMinute"));
            assertEquals(0.0D, config.getDouble("progression.immunityPerMinute"));
            assertEquals(0.0D, config.getDouble("progression.severityRecoveryPerMinute"));
            assertEquals(25.0D,
                    config.getDouble("healthEffects.maximumHealthReductionPercentAt100Severity"));
        }

        DiseaseDefinition scar = new DiseaseDefinition(
                "scar", Map.of("zh_cn", "疤痕", "en", "Scar"),
                100.0D, 0.0D, 0.0D, 0.0D, 0.0D,
                0.0D, 0.0D, 0.0D, 0.0D, 25.0D, true,
                List.of(new DiseaseDefinition.Stage("scar",
                        Map.of("zh_cn", "严重度", "en", "Severity"), 0.0D, 100.0D)));
        assertEquals(25.0D, scar.maximumHealthReductionPercent(100.0D));
        assertEquals(12.5D, scar.maximumHealthReductionPercent(50.0D));
        assertEquals(0.0D, scar.maximumHealthReductionPercent(0.0D));

        DiseaseStatus unchanged = DiseaseProgression.advance(
                new DiseaseStatus(5.0D, 0.0D), 0.0D, 0.0D, 0.0D, 0.0D);
        assertEquals(5.0D, unchanged.severity());
        assertEquals(0.0D, unchanged.immunity());
        assertEquals(5.0D, DiseaseProgression.increaseSeverity(0.0D, 5.0D));
        assertEquals(15.0D, DiseaseProgression.increaseSeverity(10.0D, 5.0D));
        assertEquals(100.0D, DiseaseProgression.increaseSeverity(98.0D, 5.0D));
    }

    @Test
    void bundledHealthSettingsDefineDefaultNutritionAndArmorWeights() throws Exception {
        InputStream resource = getClass().getClassLoader()
                .getResourceAsStream("config/health/settings.yml");
        assertNotNull(resource);
        try (InputStream input = resource;
             InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            YamlConfiguration config = YamlConfiguration.loadConfiguration(reader);

            assertEquals(2.5D,
                    config.getDouble("treatmentEfficiency.foodBonusPerHungerPoint"));
            assertEquals(2.5D,
                    config.getDouble("treatmentEfficiency.saturationBonusPerPoint"));
            assertEquals(2.5D,
                    config.getDouble("treatmentEfficiency.armorPenaltyPerPoint"));
        }
    }
}
