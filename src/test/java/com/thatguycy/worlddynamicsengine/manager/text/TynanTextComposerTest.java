package com.thatguycy.worlddynamicsengine.manager.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code TynanTextComposer} 的预期行为及关键边界条件。
 */
class TynanTextComposerTest {
    @Test
    void fullYamlDataSupportsDeterministicBilingualGeneration() throws Exception {
        TynanTextComposer composer = loadComposer("zh");
        TynanCompositionRequest request = new TynanCompositionRequest(
                "TornadoFromItem",
                "weapon_melee",
                Map.of(
                        "COLONIST_nameFull", "Ada Vale",
                        "COLONIST_nameDef", "Ada Vale",
                        "PAWN_nameDef", "Ada Vale",
                        "COLONIST_possessive", "她的",
                        "DATE", "5500"),
                "zh", "light", "tale", 1.0D, "auto", "auto",
                List.of(), true, 2, "fixed-seed");

        List<TynanGeneratedText> first = composer.generate(request);
        List<TynanGeneratedText> second = composer.generate(request);

        assertEquals(2, first.size());
        assertTrue(first.stream().allMatch(item -> !item.text().isBlank()));
        assertEquals(first.stream().map(TynanGeneratedText::text).toList(),
                second.stream().map(TynanGeneratedText::text).toList());
        assertTrue(first.stream().allMatch(TynanGeneratedText::usedTale));
    }

    @Test
    void exposesTheImportedTalesCarriersAndStylePools() throws Exception {
        TynanTextComposer chineseComposer = loadComposer("zh");
        TynanTextComposer englishComposer = loadComposer("en");

        assertFalse(chineseComposer.tales("zh", null).isEmpty());
        assertEquals(Set.of("weapon_melee", "weapon_gun"),
                englishComposer.carriers("en").stream()
                        .map(TynanTextCompositionManager.CarrierOption::id)
                        .collect(java.util.stream.Collectors.toSet()));
        assertTrue(englishComposer.carriers("en").stream()
                .allMatch(TynanTextCompositionManager.CarrierOption::available));
        assertFalse(chineseComposer.styleClauses("zh").isEmpty());
        assertFalse(englishComposer.artStyles("en").isEmpty());
    }

    @Test
    void removedFurnitureAndSculptureCarriersCannotBeGenerated() throws Exception {
        TynanTextComposer composer = loadComposer("zh");
        for (String carrierId : Set.of("furniture", "sarcophagus", "sculpture", "statue",
                "cube_sculpture", "void_sculpture")) {
            TynanCompositionRequest request = new TynanCompositionRequest(
                    "TornadoFromItem", carrierId, Map.of(), "zh", "light",
                    "auto", 1D, "auto", "auto", List.of(), true, 1, "removed-carrier");
            assertThrows(IllegalArgumentException.class, () -> composer.generate(request));
        }
    }

    @Test
    void playerNamesEnterTynanNameSlotsAsOneCompleteName() {
        YamlConfiguration data = new YamlConfiguration();
        data.set("carriers", List.of(Map.of(
                "id", "weapon_melee", "rulePackId", "weapon_rules", "available", true)));
        data.set("tales", List.of(Map.of(
                "id", "test_weapon_tale",
                "carrierIds", List.of("weapon_melee"),
                "slots", Map.of("roles", List.of(Map.of("prefix", "PAWN"))))));
        data.set("rulepacks", Map.of("weapon_rules", Map.of("rulesByKeyword", Map.of(
                "physical_description_root", List.of(Map.of(
                        "keyword", "physical_description_root",
                        "en", "[PAWN_nameFull] forged this weapon for [NamePerson]."))))));
        TynanTextComposer composer = new TynanTextComposer(data);
        TynanCompositionRequest request = new TynanCompositionRequest(
                "test_weapon_tale", "weapon_melee", Map.of(), "en", "light",
                "taleless", 0D, "auto", "auto", List.of(), false, 1, "complete-name");

        String playerName = "Ada Vale North";
        String generated = composer.generate(request, List.of(playerName)).getFirst().text();

        assertEquals(2, generated.split(Pattern.quote(playerName), -1).length - 1);
    }

    @Test
    void mergedGeneratorDataExcludesScienceFictionTalesAndVocabulary() throws Exception {
        FileConfiguration data = loadMergedData("zh");
        Set<String> excludedTales = Set.of(
                "LaunchedShip", "PutIntoCryptosleep", "EndGame_ShipEscape",
                "EnteredCryptosleep", "ShipPartCrash");

        assertFalse(data.getMapList("tales").stream()
                .anyMatch(tale -> excludedTales.contains(String.valueOf(tale.get("id")))
                        || Set.of("biotech", "odyssey").contains(
                        String.valueOf(tale.get("package")).toLowerCase(java.util.Locale.ROOT))));
        assertFalse(data.getConfigurationSection("wordPools").contains("Mechanoid"));
        String serialized = data.saveToString().toLowerCase(java.util.Locale.ROOT);
        assertFalse(serialized.contains("spaceship"));
        assertFalse(serialized.contains("robot"));
        assertFalse(serialized.contains("外星"));
        assertFalse(serialized.contains("星际"));
    }

    @Test
    void languageFoldersContainOnlyTheirOwnLocalizedText() throws Exception {
        FileConfiguration chineseCore = loadYaml(TynanTextDataLoader.corePath("zh"));
        FileConfiguration englishCore = loadYaml(TynanTextDataLoader.corePath("en"));
        Map<?, ?> chineseLabel = (Map<?, ?>) chineseCore.getMapList("carriers").get(0).get("label");
        Map<?, ?> englishLabel = (Map<?, ?>) englishCore.getMapList("carriers").get(0).get("label");

        assertTrue(chineseLabel.containsKey("zh"));
        assertFalse(chineseLabel.containsKey("en"));
        assertTrue(englishLabel.containsKey("en"));
        assertFalse(englishLabel.containsKey("zh"));
    }

    @Test
    void strictModeResolvesTheOfficialRootTemplate() throws Exception {
        TynanTextComposer composer = loadComposer("en");
        TynanCompositionRequest request = new TynanCompositionRequest(
                "TornadoFromItem", "weapon_melee",
                Map.of("COLONIST_nameDef", "Ada Vale", "PAWN_nameDef", "Ada Vale"),
                "en", "strict", "tale", 1.0D, "auto", "auto",
                List.of(), true, 1, "strict-seed");

        TynanGeneratedText generated = composer.generate(request).get(0);

        assertEquals("strict", generated.mode());
        assertTrue(generated.usedTale());
        assertFalse(generated.text().isBlank());
    }

    @Test
    void randomEventNarrativesUseDeterministicQuestProfilesInsteadOfArtTales() throws Exception {
        Map<String, String> chineseSlots = Map.of(
                "PERSON", "林岚", "TOWN", "石桥镇", "REWARD", "120枚银币与一包药品");
        Map<String, String> englishSlots = Map.of(
                "PERSON", "Ada Vale", "TOWN", "Stonebridge", "REWARD", "120 silver and a medicine pack");
        var eventRules = loadYaml("config/events/random-text/mislead-enemies.yml")
                .getConfigurationSection("random-text-events.mislead-enemies.text-generation.quest");

        TynanGeneratedText chinese = loadComposer("zh")
                .generateEventQuest("mislead_enemies", "zh", chineseSlots, 811L, eventRules);
        TynanGeneratedText chineseRepeat = loadComposer("zh")
                .generateEventQuest("mislead_enemies", "zh", chineseSlots, 811L, eventRules);
        TynanGeneratedText english = loadComposer("en")
                .generateEventQuest("mislead_enemies", "en", englishSlots, 811L, eventRules);

        assertFalse(chinese.text().isBlank());
        assertEquals(chinese.text(), chineseRepeat.text());
        assertEquals(5, chinese.text().split("\\R\\R").length);
        assertTrue(chinese.text().contains("林岚"));
        assertTrue(chinese.text().contains("石桥镇"));
        assertTrue(chinese.text().contains("追兵"));
        assertTrue(chinese.text().contains("120枚银币与一包药品"));
        assertTrue(chinese.text().contains("环世界历"));
        assertFalse(chinese.text().contains("雕塑"));
        assertEquals(5, english.text().split("\\R\\R").length);
        assertTrue(english.text().contains("Ada Vale"));
        assertTrue(english.text().contains("Stonebridge"));
        assertTrue(english.text().contains("pursuers"));
        assertTrue(english.text().contains("120 silver and a medicine pack"));
        assertTrue(english.text().contains("RimWorld Calendar"));
        assertFalse(english.text().contains("sculpture"));
        assertEquals("quest", chinese.mode());
        assertFalse(chinese.usedTale());
    }

    @Test
    void childrenRequestNarrativeExistsInBothSupportedLanguages() throws Exception {
        Map<String, String> chineseSlots = Map.of("PERSON", "林岚", "TOWN", "石桥镇");
        Map<String, String> englishSlots = Map.of("PERSON", "Ada Vale", "TOWN", "Stonebridge");
        var eventRules = loadYaml("config/events/random-text/children-request.yml")
                .getConfigurationSection("random-text-events.children-request.text-generation.quest");

        TynanGeneratedText chinese = loadComposer("zh")
                .generateEventQuest("children_request", "zh", chineseSlots, 321L, eventRules);
        TynanGeneratedText english = loadComposer("en")
                .generateEventQuest("children_request", "en", englishSlots, 321L, eventRules);

        assertEquals(5, chinese.text().split("\\R\\R").length);
        assertEquals(5, english.text().split("\\R\\R").length);
        assertTrue(chinese.text().contains("林岚"));
        assertTrue(chinese.text().contains("石桥镇"));
        assertTrue(chinese.text().contains("孩子"));
        assertTrue(english.text().contains("Ada Vale"));
        assertTrue(english.text().contains("Stonebridge"));
        assertTrue(english.text().contains("children"));
        assertEquals("quest", chinese.mode());
        assertEquals("quest", english.mode());
    }

    @Test
    void weirdVillagerNarrativeUsesItsEventRulesAndRetainsLegacyQuestMerge() throws Exception {
        Map<String, String> chineseSlots = Map.of("PERSON", "林岚", "TOWN", "石桥镇");
        Map<String, String> englishSlots = Map.of("PERSON", "Ada Vale", "TOWN", "Stonebridge");
        FileConfiguration oldCustomFile = new YamlConfiguration();
        oldCustomFile.set("eventQuests.children_request.opening",
                List.of(Map.of("weight", 1.0, "zh", "custom opening")));

        FileConfiguration merged = TynanTextDataLoader.mergeEventQuests(
                oldCustomFile, loadYaml(TynanTextDataLoader.eventQuestsPath("zh")));
        FileConfiguration eventConfig = loadYaml("config/events/random-text/weird-villager.yml");
        var eventRules = eventConfig.getConfigurationSection(
                "random-text-events.weird-villager.text-generation.quest");
        TynanGeneratedText chinese = loadComposer("zh")
                .generateEventQuest("weird_villager", "zh", chineseSlots, 918L, eventRules);
        TynanGeneratedText english = loadComposer("en")
                .generateEventQuest("weird_villager", "en", englishSlots, 918L, eventRules);

        assertEquals("custom opening",
                merged.getMapList("eventQuests.children_request.opening").getFirst().get("zh"));
        assertEquals(6, eventRules.getMapList("anomaly").size());
        assertEquals(6, chinese.text().split("\\R\\R").length);
        assertEquals(6, english.text().split("\\R\\R").length);
        assertTrue(chinese.text().contains("林岚"));
        assertTrue(english.text().contains("Ada Vale"));
        assertTrue(List.of("虚空", "黑暗", "动物", "实体", "心灵", "死灵")
                .stream().anyMatch(chinese.text()::contains));
        assertTrue(List.of("void", "darkness", "animals", "entity", "psychic", "death pall")
                .stream().anyMatch(english.text()::contains));
    }

    @Test
    void weirdVillagerFarewellPhrasesAreLocalizedAndRandomized() throws Exception {
        Map<String, String> chineseSlots = Map.of("PERSON", "林岚", "TOWN", "石桥镇");
        Map<String, String> englishSlots = Map.of("PERSON", "Ada Vale", "TOWN", "Stonebridge");
        TynanTextComposer chineseComposer = loadComposer("zh");
        var farewellRules = loadYaml("config/events/random-text/weird-villager.yml")
                .getConfigurationSection(
                        "random-text-events.weird-villager.text-generation.phrases.farewell");
        TynanGeneratedText chinese = chineseComposer.generateEventPhrase(
                "farewell", "zh", chineseSlots, 42L, farewellRules);
        TynanGeneratedText chineseRepeat = chineseComposer.generateEventPhrase(
                "farewell", "zh", chineseSlots, 42L, farewellRules);
        TynanGeneratedText english = loadComposer("en").generateEventPhrase(
                "farewell", "en", englishSlots, 42L, farewellRules);
        Set<String> variations = new java.util.HashSet<>();
        for (long seed = 0; seed < 30; seed++) {
            variations.add(chineseComposer.generateEventPhrase(
                    "farewell", "zh", chineseSlots, seed * 0x9E3779B97F4A7C15L,
                    farewellRules).text());
        }

        assertEquals(chinese.text(), chineseRepeat.text());
        assertTrue(chinese.text().contains("林岚"));
        assertTrue(english.text().contains("Ada Vale"));
        assertTrue(variations.size() > 1);
    }

    private TynanTextComposer loadComposer(String language) throws Exception {
        return new TynanTextComposer(loadMergedData(language));
    }

    private FileConfiguration loadMergedData(String language) throws Exception {
        List<FileConfiguration> rulepacks = new ArrayList<>();
        for (String path : TynanTextDataLoader.rulepackPaths(language)) {
            rulepacks.add(loadYaml(path));
        }
        List<FileConfiguration> taleFiles = new ArrayList<>();
        for (String path : TynanTextDataLoader.talePaths(language)) {
            taleFiles.add(loadYaml(path));
        }
        return TynanTextDataLoader.merge(
                loadYaml(TynanTextDataLoader.corePath(language)),
                rulepacks,
                loadYaml(TynanTextDataLoader.wordPoolsPath(language)),
                loadYaml(TynanTextDataLoader.eventQuestsPath(language)),
                loadYaml(TynanTextDataLoader.calendarPath()),
                taleFiles);
    }

    private FileConfiguration loadYaml(String path) throws Exception {
        InputStream resource = getClass().getResourceAsStream("/" + path);
        if (resource == null) {
            throw new IllegalStateException("Missing test resource " + path);
        }
        try (InputStreamReader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }
}
