package com.thatguycy.worlddynamicsengine.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.model.WDEGuild;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GuildConfigurationTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void configDefinesSixGuildsWithDedicatedSkillTreesAndValidAiMaterials() throws Exception {
        var resource = getClass().getClassLoader().getResourceAsStream("config/guilds.yml");
        assertNotNull(resource);
        YamlConfiguration config;
        try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            config = YamlConfiguration.loadConfiguration(reader);
        }

        Set<String> types = Set.of("farmers", "mercenaries", "lumberjacks", "fishers", "miners", "general");
        assertFalse(config.contains("types"));
        assertFalse(config.contains("ai-orders.chance-per-interval"));
        assertEquals(7200L, config.getLong("ai-orders.interval-seconds"));
        assertEquals(5, config.getInt("ai-orders.maximum-active-per-guild"));
        assertEquals(0.10D, config.getDouble(
                "ai-orders.level-scaling.demand-increase-per-level"));
        assertEquals(0.05D, config.getDouble(
                "ai-orders.level-scaling.reward-increase-per-level"));
        assertTrue(config.getBoolean("ai-orders.enabled"));
        assertFalse(config.contains("orders.player-experience-reward"));
        assertEquals(24, config.getInt("orders.maximum-active-per-guild"));
        assertEquals("100", config.getString("progression.construction-offering-cost"));
        assertEquals("1.0", config.getString("progression.experience-min"));
        assertEquals("3.0", config.getString("progression.experience-max"));
        assertEquals("100.0", config.getString("progression.base-experience-per-level"));
        assertEquals("25.0", config.getString("progression.experience-increase-per-level"));
        assertEquals("500", config.getString("employment.fees.nation"));
        assertEquals("150", config.getString("employment.fees.town"));
        assertEquals(30L, config.getLong("employment.contract-days"));
        assertEquals("25", config.getString("mercenary.rally-surcharge"));
        assertEquals(50D, config.getDouble("mercenary.surcharge-kickback-percent"));

        for (String type : types) {
            var typeStream = getClass().getClassLoader().getResourceAsStream("config/guilds/" + type + ".yml");
            assertNotNull(typeStream, type + " config should be an independent resource");
            YamlConfiguration typeConfig;
            try (var reader = new InputStreamReader(typeStream, StandardCharsets.UTF_8)) {
                typeConfig = YamlConfiguration.loadConfiguration(reader);
            }
            assertFalse(typeConfig.getString("name", "").isBlank());
            assertFalse(typeConfig.getStringList("ai-materials").isEmpty());
            var skills = typeConfig.getConfigurationSection("skill-tree.nodes");
            assertEquals("farmers".equals(type) ? 7 : 3, skills.getKeys(false).size());
            assertTrue(new BigDecimal(typeConfig.getString("ai-experience-reward", "0")).signum() > 0);
            assertFalse(typeConfig.contains("technology"));
            for (String skill : skills.getKeys(false)) {
                assertTrue(typeConfig.getInt("skill-tree.nodes." + skill + ".skill-points") > 0);
            }
            if ("farmers".equals(type)) {
                assertEquals(0.20D, typeConfig.getDouble(
                        "skill-tree.nodes.fertilizer_crops.fertilizer-bonus.crop-growth.WHEAT.plus-one"));
                assertEquals(0.05D, typeConfig.getDouble(
                        "skill-tree.nodes.fertilizer_crops.fertilizer-bonus.crop-growth.WHEAT.plus-two"));
                assertEquals(0.15D, typeConfig.getDouble(
                        "skill-tree.nodes.fertilizer_saplings.fertilizer-bonus.sapling-extra-attempt"));
                assertEquals(0.20D, typeConfig.getDouble(
                        "skill-tree.nodes.fertilizer_bamboo.fertilizer-bonus.bamboo-extra-height"));
            }
            for (String materialName : typeConfig.getStringList("ai-materials")) {
                Material material;
                try {
                    material = Material.valueOf(materialName);
                } catch (IllegalArgumentException exception) {
                    material = null;
                }
                assertNotNull(material, type + " has unknown AI material " + materialName);
                assertFalse("AIR".equals(material.name()), materialName + " must be an item");
            }
        }
    }

    @Test
    void loaderAggregatesIndependentFilesAndMigratesLegacyTypeSettings() throws IOException {
        Files.createDirectories(temporaryDirectory.resolve("config"));
        Files.writeString(temporaryDirectory.resolve("config/guilds.yml"), """
                ai-orders:
                  enabled: false
                types:
                  farmers:
                    name: 自定义农民行会
                    ai-amount-min: 22
                    technology:
                      nodes:
                        crop_rotation:
                          name: 旧轮作
                          cost: 20
                          ai-reward-bonus: 0.4
                """);

        var config = loadFromResources(temporaryDirectory);

        assertFalse(config.getBoolean("ai-orders.enabled"));
        assertEquals("自定义农民行会", config.getString("types.farmers.name"));
        assertEquals(22, config.getInt("types.farmers.ai-amount-min"));
        assertEquals("旧轮作", config.getString("types.farmers.skill-tree.nodes.crop_rotation.name"));
        assertEquals(2, config.getInt("types.farmers.skill-tree.nodes.crop_rotation.skill-points"));
        assertEquals(0.4D, config.getDouble(
                "types.farmers.skill-tree.nodes.crop_rotation.ai-reward-bonus"));
        assertTrue(config.isConfigurationSection("types.mercenaries.skill-tree.nodes"));
        assertFalse(config.contains("types.farmers.technology"));
        assertFalse(YamlConfiguration.loadConfiguration(
                temporaryDirectory.resolve("config/guilds.yml").toFile()).contains("types"));
        assertTrue(Files.exists(temporaryDirectory.resolve("config/guilds/farmers.yml")));
        assertTrue(Files.exists(temporaryDirectory.resolve("config/guilds/general.yml")));
    }

    @Test
    void existingTypeFileTakesPrecedenceOverLegacyTypeValues() throws IOException {
        Files.createDirectories(temporaryDirectory.resolve("config/guilds"));
        Files.writeString(temporaryDirectory.resolve("config/guilds.yml"), """
                types:
                  farmers:
                    name: 旧文件名称
                    ai-amount-min: 22
                """);
        Files.writeString(temporaryDirectory.resolve("config/guilds/farmers.yml"), """
                name: 独立文件名称
                ai-materials: [WHEAT]
                """);

        var config = loadFromResources(temporaryDirectory);

        assertEquals("独立文件名称", config.getString("types.farmers.name"));
        assertEquals(22, config.getInt("types.farmers.ai-amount-min"));
        assertEquals(0.20D, config.getDouble(
                "types.farmers.skill-tree.nodes.fertilizer_crops.fertilizer-bonus.crop-growth.WHEAT.plus-one"));
    }

    @Test
    void fertilizerBonusesOnlyApplyAfterTheirFarmerSkillIsUnlocked() {
        var config = loadFromResources(temporaryDirectory);
        var farmerGuild = new WDEGuild(
                UUID.randomUUID(), "farmers", "Farmer", UUID.randomUUID(), 1L);
        assertEquals(0D, GuildManager.fertilizerChance(
                farmerGuild, "crop-growth.WHEAT.plus-one", config));

        farmerGuild.unlockSkill("fertilizer_crops");
        assertEquals(0.20D, GuildManager.fertilizerChance(
                farmerGuild, "crop-growth.WHEAT.plus-one", config));
        assertEquals(0.05D, GuildManager.fertilizerChance(
                farmerGuild, "crop-growth.WHEAT.plus-two", config));
        config.set("types.farmers.skill-tree.nodes.fertilizer_crops.fertilizer-bonus."
                + "crop-growth.my_pack:wheat_crop.plus-one", 0.35D);
        assertEquals(0.35D, GuildManager.fertilizerChance(
                farmerGuild, "crop-growth.my_pack:wheat_crop.plus-one", config));

        var merchantGuild = new WDEGuild(
                UUID.randomUUID(), "mercenaries", "Mercenary", UUID.randomUUID(), 1L);
        merchantGuild.unlockSkill("fertilizer_crops");
        assertEquals(0D, GuildManager.fertilizerChance(
                merchantGuild, "crop-growth.WHEAT.plus-one", config));
    }

    @Test
    void migratesLegacyTechnologyProgressionIntoExperienceAndSkillTreeSettings() {
        YamlConfiguration legacy = new YamlConfiguration();
        legacy.set("ai-orders.interval-seconds", 600);
        legacy.set("ai-orders.chance-per-interval", 0.25D);
        legacy.set("orders.player-technology-points", 3);
        legacy.set("types.farmers.ai-technology-points", 5);
        legacy.set("types.farmers.technology.nodes.crop_rotation.name", "Crop Rotation");
        legacy.set("types.farmers.technology.nodes.crop_rotation.cost", 10);
        legacy.set("types.farmers.technology.nodes.crop_rotation.ai-reward-bonus", 0.10D);

        assertTrue(GuildManager.migrateLegacyProgressionConfiguration(legacy));

        assertEquals(7200, legacy.getInt("ai-orders.interval-seconds"));
        assertFalse(legacy.contains("ai-orders.chance-per-interval"));
        assertFalse(legacy.contains("orders.player-experience-reward"));
        assertEquals("10.0", legacy.getString("types.farmers.ai-experience-reward"));
        assertEquals("Crop Rotation", legacy.getString(
                "types.farmers.skill-tree.nodes.crop_rotation.name"));
        assertEquals(1, legacy.getInt(
                "types.farmers.skill-tree.nodes.crop_rotation.skill-points"));
        assertEquals(0.10D, legacy.getDouble(
                "types.farmers.skill-tree.nodes.crop_rotation.ai-reward-bonus"));
        assertFalse(legacy.contains("orders.player-technology-points"));
        assertFalse(legacy.contains("types.farmers.technology"));
    }

    @Test
    void scalesAiOrderDemandAndRewardLinearlyWithGuildLevel() {
        assertEquals(64, GuildManager.scaleAiOrderAmount(64, 1, new BigDecimal("0.10")));
        assertEquals(122, GuildManager.scaleAiOrderAmount(64, 10, new BigDecimal("0.10")));
        assertEquals(new BigDecimal("1.45"), GuildManager.aiOrderLevelMultiplier(
                10, new BigDecimal("0.05")));
        assertEquals(2304, GuildManager.scaleAiOrderAmount(
                Integer.MAX_VALUE, 2, new BigDecimal("0.10")));
    }

    private YamlConfiguration loadFromResources(Path dataFolder) {
        return (YamlConfiguration) GuildConfigurationLoader.load(dataFolder.toFile(),
                path -> getClass().getClassLoader().getResourceAsStream(path), ignored -> {});
    }
}
