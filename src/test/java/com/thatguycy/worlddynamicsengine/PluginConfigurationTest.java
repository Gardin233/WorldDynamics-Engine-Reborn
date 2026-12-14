package com.thatguycy.worlddynamicsengine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 验证 {@code PluginConfiguration} 的预期行为及关键边界条件。
 */
class PluginConfigurationTest {
    @TempDir Path folder;
    private final YamlConfiguration root = new YamlConfiguration();

    @Test
    void removesObsoleteFrameworkSettingFromLegacyRootConfig() {
        root.set("framework", "towny");
        var configs = configurationWithoutResources(folder);

        configs.loadAndMigrate();

        assertFalse(root.contains("framework"));
    }

    @Test
    void migratesFlatEventConfigsIntoTownAndRoadFolders() throws Exception {
        writeConfig("config/events/generation.yml", """
                generation:
                  check-interval-ticks: 2400
                """);
        writeConfig("config/events/raiding.yml", """
                raiding:
                  duration-minutes: 75
                """);
        writeConfig("config/events/caravan.yml", """
                caravan:
                  enabled: true
                  legacy-setting: 7
                """);
        writeConfig("config/events/road-events.yml", """
                road-events:
                  enabled: false
                """);
        writeConfig("config/events/town-events/caravan.yml", """
                caravan:
                  enabled: false
                """);

        configurationWithoutResources(folder).ensureResources();

        assertFalse(Files.exists(folder.resolve("config/events/generation.yml")));
        assertFalse(Files.exists(folder.resolve("config/events/raiding.yml")));
        assertFalse(Files.exists(folder.resolve("config/events/caravan.yml")));
        assertFalse(Files.exists(folder.resolve("config/events/road-events.yml")));
        assertEquals(2400, YamlConfiguration.loadConfiguration(
                folder.resolve("config/events/town-events/generation.yml").toFile())
                .getInt("generation.check-interval-ticks"));
        assertEquals(75, YamlConfiguration.loadConfiguration(
                folder.resolve("config/events/town-events/raiding.yml").toFile())
                .getInt("raiding.duration-minutes"));
        assertFalse(YamlConfiguration.loadConfiguration(
                folder.resolve("config/events/road-events/settings.yml").toFile())
                .getBoolean("road-events.enabled"));
        var caravan = YamlConfiguration.loadConfiguration(
                folder.resolve("config/events/town-events/caravan.yml").toFile());
        assertFalse(caravan.getBoolean("caravan.enabled"));
        assertEquals(7, caravan.getInt("caravan.legacy-setting"));
    }

    @Test
    void exportsOnlyMissingResourcesWithoutOverwritingExistingFiles() throws Exception {
        Files.writeString(folder.resolve("town.yml"), "rally:\n  enabled: false\n");
        var exported = new ArrayList<String>();
        var files = new ConfigurationFiles(folder::toFile, (path, replace) -> {
            assertFalse(replace);
            exported.add(path);
        }, () -> Logger.getLogger("PluginConfigurationTest"));

        files.ensureResources();

        assertTrue(exported.contains("config/political/nation.yml"));
        assertTrue(exported.contains("config/political/town.yml"));
        assertFalse(exported.contains("config/tools.xml"));
        assertTrue(exported.contains("config/tools.yml"));
        assertTrue(exported.contains("config/political/positions/diplomat.yml"));
        assertTrue(exported.contains("config/political/positions/parliamentarian.yml"));
        assertTrue(exported.contains("config/political/positions/marshal.yml"));
        assertTrue(exported.contains("config/political/positions/regent.yml"));
        assertTrue(exported.contains("config/political/positions/treasurer.yml"));
        assertTrue(exported.contains("config/political/positions/state_minister.yml"));
        assertTrue(exported.contains("config/political/positions/chronicler.yml"));
        assertTrue(exported.contains("config/political/governments/dictatorship.yml"));
        assertTrue(exported.contains("config/political/governments/democracy.yml"));
        assertTrue(exported.contains("config/political/governments/noble_council.yml"));
        assertTrue(exported.contains("config/political/governments/monarchic_parliament.yml"));
        assertTrue(exported.contains("config/culture/doctrines/gardin233/wder/war.yml"));
        assertTrue(exported.contains("config/culture/doctrines/gardin233/wder/visit_nether.yml"));
        assertTrue(exported.contains("config/culture/doctrines/gardin233/wder/visit_end.yml"));
        assertTrue(exported.contains("config/culture/memes/nether_love.yml"));
        assertTrue(exported.contains("config/culture/memes/end_worship.yml"));
        assertTrue(exported.contains("config/culture/golden-bulls/fight_for_faith.yml"));
        assertTrue(exported.contains("config/culture/golden-bulls/divine_right.yml"));
        assertTrue(exported.contains("config/culture/golden-bulls/faithful_devotion.yml"));
        assertTrue(exported.contains("config/culture/golden-bulls/church_freedom.yml"));
        assertTrue(exported.contains("config/culture/golden-bulls/eternal_wisdom.yml"));
        assertTrue(exported.contains("config/culture/rituals/indoctrination.yml"));
        assertFalse(exported.contains("config/culture/doctrines/namespace/wde/war.yml"));
        assertTrue(exported.contains("config/culture/inspirations/arrow_armor_piercing.yml"));
        assertTrue(exported.contains("config/guilds/ui/farmers.xml"));
        assertTrue(exported.contains("config/guilds/ui/mercenaries.xml"));
        assertTrue(exported.contains("config/guilds/ui/lumberjacks.xml"));
        assertTrue(exported.contains("config/guilds/ui/fishers.xml"));
        assertTrue(exported.contains("config/guilds/ui/miners.xml"));
        assertTrue(exported.contains("config/guilds/ui/general.xml"));
        assertTrue(exported.contains("config/culture/inspirations/nonhuman_slayer.yml"));
        assertTrue(exported.contains("config/culture/inspirations/ritual_immersion.yml"));
        assertTrue(exported.contains("config/culture/inspirations/loyalty_trade.yml"));
        assertTrue(exported.contains("config/culture/collapses/wild_outburst.yml"));
        assertTrue(exported.contains("config/culture/collapses/arson.yml"));
        assertTrue(exported.contains("config/culture/collapses/overeating.yml"));
        assertTrue(exported.contains("config/culture/collapses/insulting_pleasure.yml"));
        assertTrue(exported.contains("config/culture/collapses/cold_indifference.yml"));
        assertTrue(exported.contains("config/culture/collapses/self_doubt.yml"));
        assertTrue(exported.contains("config/culture/collapses/humming_whispers.yml"));
        assertTrue(exported.contains("config/culture/collapses/photophobia.yml"));
        assertTrue(exported.contains("config/culture/collapses/confession.yml"));
        assertTrue(exported.contains("config/culture/collapses/no_light_longing.yml"));
        assertTrue(exported.contains("config/culture/collapses/nonhuman_fear.yml"));
        assertTrue(exported.contains("config/culture/collapses/nervous_vomiting.yml"));
        assertTrue(exported.contains("lang/en/messages.yml"));
        assertFalse(exported.contains("lang/es/messages.yml"));
        assertTrue(exported.contains("lang/tynan/zh/event-quests.yml"));
        assertTrue(exported.contains("lang/tynan/en/event-quests.yml"));
        assertTrue(exported.contains("config/background/stages.yml"));
        assertTrue(exported.contains("config/events/town-events/generation.yml"));
        assertTrue(exported.contains("config/events/town-events/caravan.yml"));
        assertTrue(exported.contains("config/events/road-events/settings.yml"));
        assertTrue(exported.contains("config/events/road-events/blocking-vindicator.yml"));
        assertTrue(exported.contains("config/events/road-events/pillager-tent.yml"));
        assertTrue(exported.contains("lang/zh_cn/message.yml"));
        assertTrue(exported.contains("lang/zh_cn/history.yml"));
        assertTrue(Files.exists(folder.resolve("town.yml")));
        assertEquals("rally:\n  enabled: false\n", Files.readString(folder.resolve("town.yml")));
        assertFalse(Files.exists(folder.resolve("config/political/town.yml")));
    }

    @Test
    void loadsAndSavesGoldenBullsAsIndependentCultureRegistryFiles() throws Exception {
        writeConfig("config/culture/settings.yml", """
                religionEnabled: true
                goldenBulls:
                  lifetime:
                    cooldownDays: 20
                """);
        writeConfig("config/culture/golden-bulls/custom_devotion.yml", """
                id: custom_devotion
                enabled: true
                effect: PERSISTENT_MOOD_BONUS
                moodBonus: 8
                """);
        var files = new ConfigurationFiles(
                folder::toFile, (path, replace) -> {}, () -> Logger.getLogger("PluginConfigurationTest"));
        Path settingsPath = folder.resolve("config/culture/settings.yml");

        var aggregate = files.loadCultureConfig(settingsPath.toFile());

        assertTrue(aggregate.getBoolean("goldenBullTypes.registry.custom_devotion.enabled"));
        assertEquals(8, aggregate.getInt("goldenBullTypes.registry.custom_devotion.moodBonus"));
        assertEquals(20, aggregate.getInt("goldenBulls.lifetime.cooldownDays"));
        files.saveCultureConfig(aggregate, settingsPath.toFile());

        var savedSettings = YamlConfiguration.loadConfiguration(settingsPath.toFile());
        var savedBull = YamlConfiguration.loadConfiguration(folder.resolve(
                "config/culture/golden-bulls/custom_devotion.yml").toFile());
        assertFalse(savedSettings.contains("goldenBullTypes"));
        assertEquals("custom_devotion", savedBull.getString("id"));
        assertEquals(8, savedBull.getInt("moodBonus"));
    }

    @Test
    void movesLegacyLocalizedFilesIntoLanguageFoldersWithoutOverwriting() throws Exception {
        Files.writeString(folder.resolve("message.yml"), "menu:\n  title: custom-menu\n");
        Files.writeString(folder.resolve("history.yml"), "town:\n  title: custom-history\n");
        Files.createDirectories(folder.resolve("lang"));
        Files.writeString(folder.resolve("messages_en.yml"), "hello: custom-en\n");
        var files = new ConfigurationFiles(
                folder::toFile, (path, replace) -> { }, () -> Logger.getLogger("PluginConfigurationTest"));

        files.ensureResources();

        assertFalse(Files.exists(folder.resolve("message.yml")));
        assertFalse(Files.exists(folder.resolve("history.yml")));
        assertFalse(Files.exists(folder.resolve("messages_en.yml")));
        assertEquals("menu:\n  title: custom-menu\n",
                Files.readString(folder.resolve("lang/zh_cn/message.yml")));
        assertEquals("town:\n  title: custom-history\n",
                Files.readString(folder.resolve("lang/zh_cn/history.yml")));
        assertEquals("hello: custom-en\n",
                Files.readString(folder.resolve("lang/en/messages.yml")));
    }

    @Test
    void migratesOldEventTemplateDirectlyIntoChineseHistoryFolder() throws Exception {
        Files.writeString(folder.resolve("event.yml"), "town:\n  title: legacy-event\n");
        var files = new ConfigurationFiles(
                folder::toFile, (path, replace) -> { }, () -> Logger.getLogger("PluginConfigurationTest"));

        files.ensureResources();

        assertFalse(Files.exists(folder.resolve("event.yml")));
        assertEquals("town:\n  title: legacy-event\n",
                Files.readString(folder.resolve("lang/zh_cn/history.yml")));
    }

    @Test
    void movesLegacyWarDoctrineFileAndMigratesItsIdAndCustomValues() throws Exception {
        writeConfig("config/culture/doctrines/namespace/wde/war.yml", """
                id: "namespace:wde/war"
                title: "自定义战争"
                color: "&6"
                attitudes:
                  - neutral:
                      title: "中立"
                """);
        var files = new ConfigurationFiles(
                folder::toFile, (path, replace) -> { }, () -> Logger.getLogger("PluginConfigurationTest"));
        files.ensureResources();
        var target = folder.resolve("config/culture/doctrines/gardin233/wder/war.yml");

        assertFalse(Files.exists(folder.resolve("config/culture/doctrines/namespace/wde/war.yml")));
        assertEquals("gardin233:wder/war",
                YamlConfiguration.loadConfiguration(target.toFile()).getString("id"));
        assertEquals("自定义战争",
                YamlConfiguration.loadConfiguration(target.toFile()).getString("title"));

        var culture = files.loadCultureConfig(folder.resolve("config/culture/settings.yml").toFile());
        files.saveCultureConfig(culture, folder.resolve("config/culture/settings.yml").toFile());

        assertTrue(Files.exists(target));
        assertFalse(Files.exists(folder.resolve("config/culture/doctrines/namespace/wde/war.yml")));
        assertEquals("自定义战争",
                YamlConfiguration.loadConfiguration(target.toFile()).getString("title"));
    }

    @Test
    void loadsRitualDefinitionsFromIndependentFiles() throws Exception {
        writeConfig("config/culture/settings.yml", "rituals:\n  creationCost: '2500.00'\n");
        writeConfig("config/culture/rituals/community_feast.yml", """
                id: community_feast
                displayName: Community Feast
                aliases:
                  - feast
                requiredParticipants: 1
                durationSeconds: 600
                rangeBlocks: 32
                weights:
                  follower: 0.03
                baptism:
                  enabled: true
                  minimumAudience: 2
                  forcedConversionChance: 0.35
                  conversionCostDiscount: 0.5
                  discountDurationSeconds: 604800
                """);
        var files = new ConfigurationFiles(
                folder::toFile, (path, replace) -> { }, () -> Logger.getLogger("PluginConfigurationTest"));

        var culture = files.loadCultureConfig(folder.resolve("config/culture/settings.yml").toFile());
        assertEquals("Community Feast",
                culture.getString("ritualTypes.community_feast.displayName"));
        assertEquals(List.of("feast"),
                culture.getStringList("ritualTypes.community_feast.aliases"));
        assertEquals(1, culture.getInt("ritualTypes.community_feast.requiredParticipants"));
        assertEquals(600L, culture.getLong("ritualTypes.community_feast.durationSeconds"));
        assertEquals(0.03D, culture.getDouble("ritualTypes.community_feast.weights.follower"));
        assertTrue(culture.getBoolean("ritualTypes.community_feast.baptism.enabled"));
        assertEquals(2, culture.getInt("ritualTypes.community_feast.baptism.minimumAudience"));
        assertEquals(0.35D,
                culture.getDouble("ritualTypes.community_feast.baptism.forcedConversionChance"));
        assertFalse(culture.contains("ritualTypes.community_feast.id"));
    }

    @Test
    void migratesLegacyRitualRuntimeSettingsIntoNewTemplateFiles() throws Exception {
        writeConfig("config/culture/settings.yml", """
                rituals:
                  creationCost: "2500.00"
                  durationSeconds: 1200
                  rangeBlocks: 64
                  weights:
                    follower: 0.03
                    cardinal: 0.06
                    ideologyLeader: 0.25
                    synodalChurchHead: 0.24
                """);
        var files = new ConfigurationFiles(folder::toFile, (resource, replace) -> {
            if (!resource.startsWith("config/culture/rituals/")) return;
            String defaults = """
                    id: %s
                    displayName: Ritual
                    requiredParticipants: 0
                    durationSeconds: 900
                    rangeBlocks: 48
                    weights:
                      follower: 0.02
                      cardinal: 0.05
                      ideologyLeader: 0.20
                      synodalChurchHead: 0.20
                    """.formatted(resource.endsWith("honor_duel.yml")
                    ? "honor_duel" : "inspiring_speech");
            try {
                Path target = folder.resolve(resource);
                Files.createDirectories(target.getParent());
                Files.writeString(target, defaults);
            } catch (IOException exception) {
                throw new IllegalStateException(exception);
            }
        }, () -> Logger.getLogger("PluginConfigurationTest"));

        files.ensureResources();

        var migrated = YamlConfiguration.loadConfiguration(
                folder.resolve("config/culture/rituals/inspiring_speech.yml").toFile());
        assertEquals(1200L, migrated.getLong("durationSeconds"));
        assertEquals(64D, migrated.getDouble("rangeBlocks"), 0D);
        assertEquals(0.03D, migrated.getDouble("weights.follower"), 0D);
        assertEquals(0.06D, migrated.getDouble("weights.cardinal"), 0D);
        var legacy = YamlConfiguration.loadConfiguration(
                folder.resolve("config/culture/settings.yml").toFile());
        assertFalse(legacy.contains("rituals.durationSeconds"));
        assertTrue(legacy.contains("rituals.creationCost"));
    }

    @Test
    void migratesLegacyMoodEffectsIntoIndividualFilesAndKeepsModuleValues() throws Exception {
        writeConfig("config/culture/settings.yml", """
                mood:
                  inspiration:
                    intervalMinutes: 9
                    effects:
                      nightingale:
                        enabled: false
                        durationMinutes: 7
                        weight: 3.0
                      stretch:
                        enabled: false
                        durationMinutes: 99
                        weight: 99.0
                  collapse:
                    effects:
                      darkVision:
                        enabled: false
                        durationSeconds: 50
                        soundVolume: 3.5
                        severity: severe
                        weight: 4.0
                    release:
                      moodBonus: 25
                """);
        writeConfig("config/culture/inspirations/stretch.yml", """
                id: stretch
                enabled: true
                durationMinutes: 15
                weight: 2.0
                """);
        var files = new ConfigurationFiles(folder::toFile, (resource, replace) -> {
            String defaults = switch (resource) {
                case "config/culture/inspirations/nightingale.yml" ->
                        """
                        id: nightingale
                        enabled: true
                        durationMinutes: 15
                        weight: 1.0
                        """;
                case "config/culture/collapses/dark_vision.yml" ->
                        """
                        id: dark_vision
                        enabled: true
                        durationSeconds: 180
                        soundVolume: 1.0
                        severity: moderate
                        weight: 1.0
                        """;
                default -> null;
            };
            if (defaults != null) {
                try {
                    writeConfig(resource, defaults);
                } catch (IOException exception) {
                    throw new IllegalStateException(exception);
                }
            }
        }, () -> Logger.getLogger("PluginConfigurationTest"));

        files.ensureResources();

        var nightingale = YamlConfiguration.loadConfiguration(
                folder.resolve("config/culture/inspirations/nightingale.yml").toFile());
        assertFalse(nightingale.getBoolean("enabled"));
        assertEquals(7, nightingale.getInt("durationMinutes"));
        assertEquals(3.0D, nightingale.getDouble("weight"), 0D);
        var stretch = YamlConfiguration.loadConfiguration(
                folder.resolve("config/culture/inspirations/stretch.yml").toFile());
        assertTrue(stretch.getBoolean("enabled"));
        assertEquals(15, stretch.getInt("durationMinutes"));
        assertEquals(2.0D, stretch.getDouble("weight"), 0D);
        var darkVision = YamlConfiguration.loadConfiguration(
                folder.resolve("config/culture/collapses/dark_vision.yml").toFile());
        assertFalse(darkVision.getBoolean("enabled"));
        assertEquals(50, darkVision.getInt("durationSeconds"));
        assertEquals(3.5D, darkVision.getDouble("soundVolume"), 0D);
        assertEquals("severe", darkVision.getString("severity"));
        assertEquals(4.0D, darkVision.getDouble("weight"), 0D);

        var culture = files.loadCultureConfig(folder.resolve("config/culture/settings.yml").toFile());
        assertEquals(9, culture.getInt("mood.inspiration.intervalMinutes"));
        assertEquals(7, culture.getInt("mood.inspiration.effects.nightingale.durationMinutes"));
        assertEquals(3.0D, culture.getDouble("mood.inspiration.effects.nightingale.weight"), 0D);
        assertEquals(15, culture.getInt("mood.inspiration.effects.stretch.durationMinutes"));
        assertEquals(2.0D, culture.getDouble("mood.inspiration.effects.stretch.weight"), 0D);
        assertEquals("severe", culture.getString("mood.collapse.effects.darkVision.severity"));
        assertEquals(4.0D, culture.getDouble("mood.collapse.effects.darkVision.weight"), 0D);
        assertEquals(25, culture.getInt("mood.collapse.release.moodBonus"));
        culture.set("mood.inspiration.effects.nightingale.durationMinutes", 11);
        culture.set("mood.inspiration.effects.nightingale.weight", 5.0D);
        files.saveCultureConfig(culture, folder.resolve("config/culture/settings.yml").toFile());

        var savedNightingale = YamlConfiguration.loadConfiguration(
                folder.resolve("config/culture/inspirations/nightingale.yml").toFile());
        assertEquals(11, savedNightingale.getInt("durationMinutes"));
        assertEquals(5.0D, savedNightingale.getDouble("weight"), 0D);
        var legacy = YamlConfiguration.loadConfiguration(
                folder.resolve("config/culture/settings.yml").toFile());
        assertFalse(legacy.contains("mood.inspiration.effects"));
        assertFalse(legacy.contains("mood.collapse.effects"));
        assertEquals(9, legacy.getInt("mood.inspiration.intervalMinutes"));
        assertEquals(25, legacy.getInt("mood.collapse.release.moodBonus"));
    }

    @Test
    void keepsGovernmentWideRulesButDoesNotRecreatePerGovernmentSeatSettings() throws Exception {
        var configs = configuration(folder);
        configs.loadAndMigrate();

        var nation = configs.getNationConfig();
        assertEquals(3, nation.getInt("government.parliament.minimumMembers"));
        assertEquals(0.2D, nation.getDouble("government.parliament.maximumPopulationRatio"), 0.0D);
        assertFalse(nation.contains("government.positions"));
        assertFalse(nation.contains("validGovernmentTypes"));
    }

    @Test
    void splitsLegacyTynanDataBeforeExportingNewDefaults() throws Exception {
        Path tynanFolder = Files.createDirectories(folder.resolve("lang/tynan"));
        Path legacyFile = tynanFolder.resolve("art-gen.yml");
        YamlConfiguration legacy = new YamlConfiguration();
        legacy.set("meta.version", "legacy");
        legacy.set("carriers", List.of(Map.of(
                "id", "sculpture",
                "label", Map.of("zh", "雕塑", "en", "Sculpture"))));
        legacy.set("rulepacks", Map.of("LegacyPack", Map.of("rulesByKeyword", Map.of(
                "root", List.of(Map.of("zh", "家具", "en", "furniture"))))));
        legacy.set("wordPools", Map.of("Animal", Map.of("zh", List.of("狼"))));
        legacy.set("tales", List.of(Map.of(
                "id", "LegacyTale",
                "package", "core",
                "label", Map.of("zh", "旧故事", "en", "Legacy tale"),
                "rulesByKeyword", Map.of("image", List.of(Map.of("zh", "故事", "en", "a tale"))))));
        legacy.save(legacyFile.toFile());
        var files = new ConfigurationFiles(
                folder::toFile, (path, replace) -> { }, () -> Logger.getLogger("PluginConfigurationTest"));

        files.ensureResources();

        assertFalse(Files.exists(legacyFile));
        var chineseCore = YamlConfiguration.loadConfiguration(
                folder.resolve("lang/tynan/zh/core.yml").toFile());
        var englishCore = YamlConfiguration.loadConfiguration(
                folder.resolve("lang/tynan/en/core.yml").toFile());
        var chineseRules = YamlConfiguration.loadConfiguration(
                folder.resolve("lang/tynan/zh/rulepacks/base.yml").toFile());
        var englishRules = YamlConfiguration.loadConfiguration(
                folder.resolve("lang/tynan/en/rulepacks/base.yml").toFile());
        var chineseTales = YamlConfiguration.loadConfiguration(
                folder.resolve("lang/tynan/zh/tales/core-01.yml").toFile());
        var englishTales = YamlConfiguration.loadConfiguration(
                folder.resolve("lang/tynan/en/tales/core-01.yml").toFile());
        assertEquals("legacy", chineseCore.getString("meta.version"));
        assertEquals("雕塑", ((Map<?, ?>) chineseCore.getMapList("carriers").get(0).get("label")).get("zh"));
        assertEquals("Sculpture", ((Map<?, ?>) englishCore.getMapList("carriers").get(0).get("label")).get("en"));
        assertTrue(chineseRules.contains("rulepacks.LegacyPack"));
        Map<?, ?> chineseRule = (Map<?, ?>) chineseRules
                .getMapList("rulepacks.LegacyPack.rulesByKeyword.root").get(0);
        Map<?, ?> englishRule = (Map<?, ?>) englishRules
                .getMapList("rulepacks.LegacyPack.rulesByKeyword.root").get(0);
        assertEquals("家具", chineseRule.get("zh"));
        assertFalse(chineseRule.containsKey("en"));
        assertEquals("furniture", englishRule.get("en"));
        assertFalse(englishRule.containsKey("zh"));
        assertEquals("LegacyTale",
                chineseTales.getMapList("tales").get(0).get("id"));
        assertEquals("旧故事", ((Map<?, ?>) chineseTales.getMapList("tales").get(0).get("label")).get("zh"));
        assertEquals("Legacy tale", ((Map<?, ?>) englishTales.getMapList("tales").get(0).get("label")).get("en"));
    }

    @Test
    void migratesThePreviousCombinedRulepackFile() throws Exception {
        Path tynanFolder = Files.createDirectories(folder.resolve("lang/tynan"));
        Path legacyFile = tynanFolder.resolve("rulepacks.yml");
        YamlConfiguration legacy = new YamlConfiguration();
        legacy.set("rulepacks.ArtDescription_Furniture.rulesByKeyword.root",
                List.of(Map.of("zh", "家具", "en", "furniture")));
        legacy.set("rulepacks.NamerArtCommon.rulesByKeyword.name",
                List.of(Map.of("zh", "作品", "en", "artwork")));
        legacy.save(legacyFile.toFile());
        var files = new ConfigurationFiles(
                folder::toFile, (path, replace) -> { }, () -> Logger.getLogger("PluginConfigurationTest"));

        files.ensureResources();

        assertFalse(Files.exists(legacyFile));
        var carrierRules = YamlConfiguration.loadConfiguration(
                folder.resolve("lang/tynan/zh/rulepacks/carriers.yml").toFile());
        var namingRules = YamlConfiguration.loadConfiguration(
                folder.resolve("lang/tynan/en/rulepacks/naming.yml").toFile());
        assertTrue(carrierRules.contains("rulepacks.ArtDescription_Furniture"));
        assertTrue(namingRules.contains("rulepacks.NamerArtCommon"));
    }

    @Test
    void migratesLegacyFolderAndLocaleWithoutRepeatingTheMove() throws Exception {
        Path legacy = Files.createDirectory(folder.resolve("WorldDynamicsEngine"));
        Files.writeString(legacy.resolve("messages_en.yml"), "message: legacy");
        Path current = folder.resolve("WorldDynamicsEngine-Reborn");
        var configs = configurationWithoutResources(current);

        configs.migrateLegacyDataFolderIfNeeded();
        configs.ensureResources();
        configs.migrateLegacyDataFolderIfNeeded();
        configs.ensureResources();

        assertFalse(Files.exists(legacy));
        assertFalse(Files.exists(current.resolve("messages_en.yml")));
        assertEquals("message: legacy",
                Files.readString(current.resolve("lang/en/messages.yml")));
    }

    @Test
    void migratesLegacyConfigAndPreservesUnrelatedCustomSettingsOnReload() throws Exception {
        root.set("validGovernmentTypes", List.of("custom"));
        root.set("religionEnabled", false);
        writeConfig("config/political/town.yml", "rally:\n  cost: '42.00'\n");
        writeConfig("config/culture/settings.yml", """
                economy:
                  treasury:
                    defaultTitheType: WEALTH_PERCENTAGE
                    defaultTitheAmount: '15'
                """);
        writeConfig("config/culture/memes/custom.yml", """
                id: custom
                title: Custom
                description: Custom meme
                moodEffects:
                  inspiration:
                    - custom_effect
                """);
        writeConfig("config/culture/doctrines/namespace/wder/killing_innocent_animals.yml", """
                id: "namespace:wder/killing_innocent_animals"
                title: "Legacy custom doctrine"
                attitudes:
                  - neutral:
                      title: "Legacy custom attitude"
                """);
        writeConfig("config/culture/doctrines/namespace/wde/killing_innocent_animals.yml", """
                id: "namespace:wde/killing_innocent_animals"
                lore: "Older legacy lore"
                """);
        var configs = configuration(folder);
        configs.loadAndMigrate();
        assertFalse(configs.readConfigSettings().religionEnabled());
        assertFalse(root.contains("validGovernmentTypes"));
        assertFalse(root.contains("religionEnabled"));
        assertTrue(configs.getValidGovernmentTypes().isEmpty());
        assertFalse(configs.getNationConfig().contains("validGovernmentTypes"));
        assertEquals("42.00", configs.getTownConfig().getString("rally.cost"));
        assertTrue(configs.getTownConfig().getBoolean("rally.enabled"));
        assertFalse(configs.getTownConfig().contains("townSpawn.requirePriorVisit"));
        assertTrue(configs.getToolsConfiguration().townSpawnRequiresPriorVisit());
        assertTrue(configs.getToolsYamlConfig()
                .getBoolean("town-spawn.require-prior-visit"));
        assertTrue(configs.getToolsYamlConfig()
                .getBoolean("villager-enchantment-trades.enabled"));
        assertEquals(List.of("minecraft:mending"), configs.getToolsYamlConfig()
                .getStringList("villager-enchantment-trades.blocked-enchantments"));
        assertFalse(configs.getTownConfig().getBoolean("history.enabled", true));
        assertTrue(configs.getTownConfig().getBoolean("wealth.enabled"));
        assertEquals("50.00", configs.getTownConfig().getString("wealth.plot-value"));
        assertEquals("1000.00", configs.getTownConfig().getString("wealth.population-value"));
        assertEquals(6000L, configs.getTownConfig().getLong("wealth.refresh-interval-ticks"));
        assertTrue(configs.getIdeologyConfig().getBoolean("mood.defaultCulture.enabled"));
        assertEquals("普世价值", configs.getIdeologyConfig().getString("mood.defaultCulture.name"));
        var defaultAttitudes = configs.getIdeologyConfig()
                .getConfigurationSection("mood.defaultCulture.doctrineAttitudes");
        assertEquals(28, defaultAttitudes.getKeys(false).size());
        assertEquals("abhor", defaultAttitudes.getString("cannibalism"));
        assertEquals("", defaultAttitudes.getString("display_of_heads"));
        assertEquals("Legacy custom doctrine", configs.getIdeologyConfig().getString(
                "doctrines.registry.gardin233:wder/killing_innocent_animals.title"));
        assertEquals("Older legacy lore", configs.getIdeologyConfig().getString(
                "doctrines.registry.gardin233:wder/killing_innocent_animals.lore"));
        assertFalse(configs.getIdeologyConfig().contains(
                "doctrines.registry.namespace:wder/killing_innocent_animals"));
        assertFalse(configs.getIdeologyConfig().contains(
                "doctrines.registry.namespace:wde/killing_innocent_animals"));
        assertTrue(Files.exists(folder.resolve(
                "config/culture/doctrines/gardin233/wder/killing_innocent_animals.yml")));
        assertTrue(Files.exists(folder.resolve(
                "config/legacy/culture/doctrines/namespace/wde/killing_innocent_animals.yml")));

        configs.loadAndMigrate();
        assertEquals(List.of("custom_effect"), configs.getIdeologyConfig()
                .getStringList("memes.registry.custom.moodEffects.inspiration"));
        assertFalse(configs.getIdeologyConfig().contains("economy.treasury.defaultTitheType"));
        assertEquals("0", configs.getIdeologyConfig().getString("economy.treasury.defaultTitheAmount"));
        assertEquals("42.00", configs.getTownConfig().getString("rally.cost"));
        assertEquals("50.00", configs.getTownConfig().getString("wealth.plot-value"));
    }

    @Test
    void preservesDisabledTownSpawnVisitRequirement() throws Exception {
        writeConfig("config/political/town.yml", """
                townSpawn:
                  requirePriorVisit: false
                """);
        var configs = configurationWithoutResources(folder);

        configs.loadAndMigrate();
        configs.readConfigSettings();

        assertFalse(configs.getTownConfig().contains("townSpawn.requirePriorVisit"));
        assertFalse(configs.getToolsConfiguration().townSpawnRequiresPriorVisit());
        assertFalse(configs.getToolsYamlConfig()
                .getBoolean("town-spawn.require-prior-visit"));
    }

    @Test
    void migratesLegacyToolsXmlIntoToolsYaml() throws Exception {
        writeConfig("config/tools.xml", """
                <?xml version="1.0" encoding="UTF-8"?>
                <tools>
                  <townSpawn><requirePriorVisit>false</requirePriorVisit></townSpawn>
                  <enchantmentBookFilter>
                    <enabled>true</enabled>
                    <blockedEnchantments>
                      <enchantment>MENDING</enchantment>
                      <enchantment>custom:blocked</enchantment>
                    </blockedEnchantments>
                  </enchantmentBookFilter>
                </tools>
                """);
        var configs = configurationWithoutResources(folder);

        configs.loadAndMigrate();

        assertFalse(configs.getToolsConfiguration().townSpawnRequiresPriorVisit());
        assertTrue(configs.getToolsConfiguration().enchantmentBookFilterEnabled());
        assertEquals(List.of("minecraft:mending", "custom:blocked"),
                configs.getToolsYamlConfig()
                        .getStringList("enchantment-book-filter.blocked-enchantments"));
        assertTrue(Files.exists(folder.resolve("config/tools.yml")));
    }

    @Test
    void preservesDisabledVillagerEnchantmentTradeFilterAndCustomBlockList() throws Exception {
        writeConfig("config/tools.yml", """
                villager-enchantment-trades:
                  enabled: false
                  blocked-enchantments:
                    - minecraft:sharpness
                """);
        var configs = configurationWithoutResources(folder);

        configs.loadAndMigrate();

        assertFalse(configs.getToolsYamlConfig()
                .getBoolean("villager-enchantment-trades.enabled"));
        assertEquals(List.of("minecraft:sharpness"), configs.getToolsYamlConfig()
                .getStringList("villager-enchantment-trades.blocked-enchantments"));
        assertTrue(configs.getToolsYamlConfig().getBoolean("spear-damage.enabled"));
        assertEquals(1.5D, configs.getToolsYamlConfig()
                .getDouble("spear-damage.multipliers.HORSE"));
        assertEquals(1.5D, configs.getToolsYamlConfig()
                .getDouble("spear-damage.multipliers.MULE"));
        assertEquals(1.5D, configs.getToolsYamlConfig()
                .getDouble("spear-damage.multipliers.DONKEY"));
        assertEquals(1.5D, configs.getToolsYamlConfig()
                .getDouble("spear-damage.multipliers.PHANTOM"));
        assertEquals(0.8D, configs.getToolsYamlConfig()
                .getDouble("spear-damage.multipliers.PLAYER"));
    }

    @Test
    void preservesCustomSpearDamageSettingsAndFillsMissingTargets() throws Exception {
        writeConfig("config/tools.yml", """
                spear-damage:
                  enabled: false
                  multipliers:
                    HORSE: 2.25
                """);
        var configs = configurationWithoutResources(folder);

        configs.loadAndMigrate();

        assertFalse(configs.getToolsYamlConfig().getBoolean("spear-damage.enabled"));
        assertEquals(2.25D, configs.getToolsYamlConfig()
                .getDouble("spear-damage.multipliers.HORSE"));
        assertEquals(1.5D, configs.getToolsYamlConfig()
                .getDouble("spear-damage.multipliers.MULE"));
        assertEquals(0.8D, configs.getToolsYamlConfig()
                .getDouble("spear-damage.multipliers.PLAYER"));
    }

    @Test
    void doesNotImportLegacyFlatModuleConfigs() throws Exception {
        Files.writeString(folder.resolve("ideology.yml"), "religionEnabled: false\n");
        Files.writeString(folder.resolve("town.yml"), "rally:\n  enabled: false\n");
        Files.writeString(folder.resolve("events.yml"), """
                generation:
                  enabled: false
                raiding:
                  maximum-mobs-per-raid: 17
                random-text-events:
                  children-request:
                    duration-seconds: 123
                """);
        configuration(folder);

        assertTrue(Files.exists(folder.resolve("ideology.yml")));
        assertTrue(Files.exists(folder.resolve("town.yml")));
        assertTrue(Files.exists(folder.resolve("events.yml")));
        assertEquals("religionEnabled: false\n", Files.readString(folder.resolve("ideology.yml")));
        assertEquals("rally:\n  enabled: false\n", Files.readString(folder.resolve("town.yml")));
        assertFalse(Files.exists(folder.resolve("config/culture/settings.yml")));
        assertFalse(Files.exists(folder.resolve("config/political/town.yml")));
        assertFalse(Files.exists(folder.resolve("config/legacy/events.yml")));
    }

    @Test
    void reducesKnownDefaultFeesAndPreservesCustomPrices() throws Exception {
        root.set("config-version", 5);
        root.set("economy.defaultCurrency", "USD");
        root.set("economy.exchangeRates.USD", "1.0");
        root.set("economy.exchangeRates.CC", "0.01");
        root.set("economy.charges.diplomacyVisitNeutralNone.amount", "1000.00");
        root.set("economy.charges.diplomacyVisitFriendly.amount", "777.00");
        writeConfig("config/political/town.yml", """
                wealth:
                  population-value: "1000.00"
                  plot-value: "100.00"
                rally:
                  cost: "100.00"
                """);
        writeConfig("config/political/nation.yml", "rally:\n  cost: '250.00'\n");
        writeConfig("config/political/organization.yml", """
                economy:
                  charges:
                    orgFormation:
                      amount: "25000.00"
                    orgMaintenance:
                      amount: "500.00"
                """);
        writeConfig("config/culture/settings.yml", """
                rituals:
                  creationCost: "10000.00"
                economy:
                  charges:
                    religionCreation:
                      amount: "5000.00"
                      currency: USD
                    religionTownConversion:
                      amount: "2000.00"
                      currency: CC
                """);

        var configs = configuration(folder);
        configs.loadAndMigrate();

        assertEquals("250.00", root.getString("economy.charges.diplomacyVisitNeutralNone.amount"));
        assertEquals("777.00", root.getString("economy.charges.diplomacyVisitFriendly.amount"));
        assertEquals("50.00", configs.getTownConfig().getString("wealth.plot-value"));
        assertEquals("25.00", configs.getTownConfig().getString("rally.cost"));
        assertEquals("62.50", configs.getNationConfig().getString("rally.cost"));
        assertEquals("6250.00", configs.getOrganizationConfig().getString(
                "economy.charges.orgFormation.amount"));
        assertEquals("125.00", configs.getOrganizationConfig().getString(
                "economy.charges.orgMaintenance.amount"));
        assertEquals("2500.00", configs.getIdeologyConfig().getString("rituals.creationCost"));
        assertEquals("1250.00", configs.getIdeologyConfig().getString(
                "economy.charges.religionCreation.amount"));
        assertEquals("default", configs.getIdeologyConfig().getString(
                "economy.charges.religionCreation.currency"));
        assertEquals("5.00", configs.getIdeologyConfig().getString(
                "economy.charges.religionTownConversion.amount"));
        assertEquals("default", configs.getIdeologyConfig().getString(
                "economy.charges.religionTownConversion.currency"));
    }

    @Test
    void migratesFlatBackgroundPresetsToTheirStageFileWithoutOverwritingCustomFilter() throws Exception {
        writeConfig("config/background/definitions.yml", """
                enabled: true
                forceSelectionOnFirstJoin: true
                content-filter:
                  enabled: true
                  blocked-words:
                    - "custom-blocked-word"
                backgrounds:
                  farm_child:
                    title: "My Farm Childhood"
                    lore:
                      - "A custom childhood story."
                    skillPoints:
                      "auraskills/farming": 5
                  custom_life:
                    title: "A Custom Life"
                    lore:
                      - "A custom story for both stages."
                    skillPoints:
                      "auraskills/mining": 3
                      "auraskills/farming": 2
                """);
        var configs = configuration(folder);

        configs.loadAndMigrate();

        var backgrounds = configs.getBackgroundConfig();
        var stageConfig = configs.getBackgroundStagesConfig();
        assertEquals("My Farm Childhood",
                stageConfig.getString("childhood.backgrounds.farm_child.title"));
        assertFalse(stageConfig.contains("adulthood.backgrounds.farm_child"));
        assertTrue(stageConfig.contains("childhood.backgrounds.custom_life"));
        assertTrue(stageConfig.contains("adulthood.backgrounds.custom_life"));
        Map<String, Object> migratedPoints = stageConfig.getConfigurationSection(
                "adulthood.backgrounds.custom_life.skillPoints").getValues(false);
        assertEquals(3, migratedPoints.get("auraskills/mining"));
        assertEquals(2, migratedPoints.get("auraskills/farming"));
        assertEquals(List.of("custom-blocked-word"),
                backgrounds.getStringList("content-filter.blocked-words"));
        assertFalse(backgrounds.contains("stages"));
        assertFalse(backgrounds.contains("backgrounds"));
        assertEquals("sqlite", backgrounds.getString("storage.type"));
        assertEquals("data/background-stages.db", backgrounds.getString("storage.sqlite.file"));
        assertEquals("data/background-stages.yml", backgrounds.getString("storage.yaml.file"));
        assertEquals("", backgrounds.getString("storage.internal.active-type"));
    }

    @Test
    void migratesTopLevelStagesIntoBackgroundStagesFileAndRemovesLegacyField() throws Exception {
        writeConfig("config/background/definitions.yml", """
                enabled: true
                stages:
                  childhood:
                    backgrounds:
                      farm_child:
                        title: "Custom childhood"
                        lore:
                          - "Custom story."
                        skillPoints:
                          "auraskills/mining": 5
                """);
        var configs = configuration(folder);

        configs.loadAndMigrate();

        assertEquals("Custom childhood", configs.getBackgroundStagesConfig()
                .getString("childhood.backgrounds.farm_child.title"));
        assertEquals(Map.of("auraskills/mining", 5),
                configs.getBackgroundStagesConfig().getConfigurationSection(
                        "childhood.backgrounds.farm_child.skillPoints").getValues(false));
        assertFalse(configs.getBackgroundConfig().contains("stages"));
    }

    @Test
    void migratesStageSectionAndPrefersItOverExistingStageFileValues() throws Exception {
        writeConfig("config/background/definitions.yml", """
                enabled: true
                stages:
                  childhood:
                    backgrounds:
                      farm_child:
                        title: "Legacy customized title"
                        lore:
                          - "Legacy customized story."
                        skillPoints:
                          "auraskills/mining": 5
                """);
        writeConfig("config/background/stages.yml", """
                childhood:
                  backgrounds:
                    farm_child:
                      title: "Existing stage file title"
                      lore:
                        - "Existing stage file story."
                      skillPoints:
                        "auraskills/farming": 5
                """);
        var configs = configuration(folder);

        configs.loadAndMigrate();

        assertEquals("Legacy customized title", configs.getBackgroundStagesConfig()
                .getString("childhood.backgrounds.farm_child.title"));
        assertEquals(Map.of("auraskills/mining", 5),
                configs.getBackgroundStagesConfig().getConfigurationSection(
                        "childhood.backgrounds.farm_child.skillPoints").getValues(false));
        assertFalse(configs.getBackgroundConfig().contains("stages"));
    }

    @Test
    void defaultsBackgroundStageStorageToConfiguredGlobalMysqlBackend() throws Exception {
        root.set("storage.type", "mysql");
        writeConfig("config/background/definitions.yml", "enabled: true\n");
        var configs = configuration(folder);

        configs.loadAndMigrate();

        assertEquals("mysql", configs.getBackgroundConfig().getString("storage.type"));
        assertEquals("data/background-stages.db",
                configs.getBackgroundConfig().getString("storage.sqlite.file"));
    }

    @Test
    void addsMadnessDependencyDecayDefaultToLegacyCultureConfig() {
        var culture = new YamlConfiguration();

        new CultureConfigRepair(culture, "default").apply();

        assertEquals(1.0D, culture.getDouble(
                "mood.doctrineActions.potions.dependencyDecayPercentPerMadnessHour"), 0.0D);
    }

    @Test
    void addsMoodEffectWeightsAndCollapseTypesToLegacyCultureConfig() {
        var culture = new YamlConfiguration();

        new CultureConfigRepair(culture, "default").apply();

        assertEquals(1.0D,
                culture.getDouble("mood.inspiration.effects.arrowArmorPiercing.weight"), 0D);
        assertTrue(culture.getBoolean("mood.inspiration.effects.loyaltyTrade.enabled"));
        assertEquals(1.0D,
                culture.getDouble("mood.inspiration.effects.loyaltyTrade.weight"), 0D);
        assertEquals(1.0D,
                culture.getDouble("mood.collapse.effects.darkVision.weight"), 0D);
        assertEquals("moderate",
                culture.getString("mood.collapse.effects.darkVision.severity"));
        assertEquals("severe",
                culture.getString("mood.collapse.effects.wildOutburst.severity"));
    }

    @Test
    void addsLoyaltyTradeInspirationToExistingLoyaltyMeme() {
        var culture = new YamlConfiguration();
        culture.set("memes.registry.loyalty.title", "赤胆忠心");
        culture.set("memes.registry.loyalty.moodEffects.inspiration", List.of("custom_effect"));

        new CultureConfigRepair(culture, "default").apply();

        assertEquals(List.of("custom_effect", "loyalty_trade"),
                culture.getStringList("memes.registry.loyalty.moodEffects.inspiration"));
    }

    @Test
    void replacesOnlineTimeExpectationSettingWithTownWealthThresholds() {
        var culture = new YamlConfiguration();
        culture.set("mood.expectations.newPlayer.stepHours", 3);

        new CultureConfigRepair(culture, "default").apply();

        assertFalse(culture.contains("mood.expectations.newPlayer.stepHours"));
        assertEquals(List.of(0, 10_000, 25_000, 50_000, 100_000, 250_000),
                culture.getIntegerList("mood.expectations.newPlayer.wealthThresholds"));
    }

    @Test
    void migratesLegacyWarDoctrineDefinitionToCurrentId() {
        var culture = new YamlConfiguration();
        culture.set("doctrines.registry.namespace:wde/war.title", "Custom war doctrine");
        culture.set("doctrines.registry.namespace:wde/war.lore", "Custom war lore");

        new CultureConfigRepair(culture, "default").apply();

        assertEquals("Custom war doctrine",
                culture.getString("doctrines.registry.gardin233:wder/war.title"));
        assertEquals("Custom war lore",
                culture.getString("doctrines.registry.gardin233:wder/war.lore"));
        assertFalse(culture.contains("doctrines.registry.namespace:wde/war"));
        assertTrue(culture.contains("doctrines.registry.gardin233:wder/war"));
    }

    @Test
    void hotReadsOnlyMoodExpectationsAndLeavesLastValuesOnInvalidYaml() throws Exception {
        var configs = configuration(folder);
        configs.loadAndMigrate();
        var ideology = folder.resolve("config/culture/settings.yml");
        Files.writeString(ideology, "religionEnabled: false\nmood:\n  expectations:\n    roles:\n      townMayor: -25\n");

        assertTrue(configs.reloadMoodExpectationSettingsFromDisk());
        assertFalse(configs.reloadMoodExpectationSettingsFromDisk());
        assertEquals(-25, configs.getIdeologyConfig().getInt("mood.expectations.roles.townMayor"));
        assertTrue(configs.getIdeologyConfig().getBoolean("religionEnabled"));
        assertEquals(List.of(0, 10_000, 25_000, 50_000, 100_000, 250_000),
                configs.getIdeologyConfig().getIntegerList(
                        "mood.expectations.newPlayer.wealthThresholds"));
        assertFalse(configs.getIdeologyConfig().contains("mood.expectations.newPlayer.stepHours"));
        Files.writeString(ideology, "mood: [");

        assertFalse(configs.reloadMoodExpectationSettingsFromDisk());
        assertEquals(-25, configs.getIdeologyConfig().getInt("mood.expectations.roles.townMayor"));
        assertEquals("mood: [", Files.readString(ideology));
    }

    private PluginConfiguration configuration(Path dataFolder) {
        var configuration = configurationWithoutResources(dataFolder);
        configuration.ensureResources();
        return configuration;
    }

    private PluginConfiguration configurationWithoutResources(Path dataFolder) {
        return new PluginConfiguration(dataFolder::toFile, () -> root, () -> {},
                (path, replace) -> {}, () -> Logger.getLogger("PluginConfigurationTest"));
    }

    private void writeConfig(String relativePath, String contents) throws IOException {
        Path file = folder.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, contents);
    }
}
