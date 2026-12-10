package com.thatguycy.worlddynamicsengine.manager.text;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * 用于 Tynan 风格文本组合及玩家个人角色预设的公开 Java API。
 * 生成数据和共享预设由 {@code lang/tynan/} 目录统一管理。
 */
public final class TynanTextCompositionManager {
    private static final String PRESET_PATH = "lang/tynan/presets.yml";

    private final WorldDynamicsEngine plugin;
    private Map<String, TynanTextComposer> composers;
    private Map<String, RimWorldPersonNameGenerator> personNameGenerators;
    private TynanPresetStore presetStore;

    public TynanTextCompositionManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
        reload();
    }

    public synchronized void reload() {
        FileConfiguration sharedPresets = loadConfiguration(PRESET_PATH);
        FileConfiguration calendar = loadConfiguration(TynanTextDataLoader.calendarPath());
        composers = Map.of(
                "zh", new TynanTextComposer(loadTextData("zh", calendar)),
                "en", new TynanTextComposer(loadTextData("en", calendar)));
        personNameGenerators = Map.of(
                "zh", new RimWorldPersonNameGenerator("zh"),
                "en", new RimWorldPersonNameGenerator("en"));
        presetStore = new TynanPresetStore(plugin.getDataFolder(), plugin.getLogger(), sharedPresets);
    }

    /** 根据单个事件和载体生成一至二十条描述。 */
    public synchronized List<TynanGeneratedText> compose(TynanCompositionRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Tynan composition request cannot be null.");
        }
        return composerFor(request.language()).generate(request);
    }

    /** 使用武器载体规则生成一条无故事线的泰南风格描述。 */
    public synchronized TynanGeneratedText generateRandomWeaponText(
            String language, String carrierId, long seed) {
        return generateRandomWeaponText(language, carrierId, seed, List.of());
    }

    /** 根据事件所在城镇或国家的完整玩家名池生成武器描述。 */
    public synchronized TynanGeneratedText generateRandomWeaponText(
            String language, String carrierId, long seed, List<String> fullPlayerNames) {
        TynanTextComposer composer = composerFor(language);
        List<TaleOption> compatibleTales = composer.tales(language, carrierId);
        if (compatibleTales.isEmpty()) {
            throw new IllegalArgumentException("No Tynan tales support carrier: " + carrierId);
        }
        TaleOption tale = compatibleTales.get(new Random(seed).nextInt(compatibleTales.size()));
        TynanCompositionRequest request = new TynanCompositionRequest(
                tale.id(), carrierId, Map.of(), language, "light", "auto",
                0.75D, "auto", "auto", List.of(), true, 1, Long.toString(seed));
        List<String> fullNamePool = new ArrayList<>();
        if (fullPlayerNames != null) {
            fullPlayerNames.stream().filter(name -> name != null && !name.isBlank())
                    .map(String::trim).forEach(fullNamePool::add);
        }
        Random nameRandom = new Random(seed ^ 0x5DEECE66DL);
        RimWorldPersonNameGenerator nameGenerator = nameGeneratorFor(language);
        for (int index = 0; index < 8; index++) {
            fullNamePool.add(nameGenerator.generate(nameRandom));
        }
        return composer.generate(request, fullNamePool).getFirst();
    }

    /** 使用现有 RimWorld 名称生成器，确定性地选择本地化访客名称。 */
    public synchronized String generateRandomPersonName(String language, long seed) {
        return nameGeneratorFor(language).generate(new Random(seed));
    }

    /** 使用默认随机文本事件配置生成任务风格的叙事文本。 */
    public synchronized TynanGeneratedText generateRandomEventText(String language, long seed) {
        String lang = "en".equalsIgnoreCase(language) ? "en" : "zh";
        return generateRandomEventText(language, "mislead_enemies", Map.of(
                "PERSON", "en".equals(lang) ? "a visitor" : "一位来访者",
                "TOWN", "en".equals(lang) ? "the town" : "城镇",
                "REWARD", "en".equals(lang) ? "an agreed reward" : "约定的报酬"), seed);
    }

    /** 仅已知访客时，也可便捷地调用事件专用生成器。 */
    public synchronized TynanGeneratedText generateRandomEventText(
            String language, String personName, long seed) {
        String lang = "en".equalsIgnoreCase(language) ? "en" : "zh";
        return generateRandomEventText(language, "mislead_enemies", Map.of(
                "PERSON", personName == null || personName.isBlank()
                        ? ("en".equals(lang) ? "a visitor" : "一位来访者")
                        : personName,
                "TOWN", "en".equals(lang) ? "the town" : "城镇",
                "REWARD", "en".equals(lang) ? "an agreed reward" : "约定的报酬"), seed);
    }

    /** 使用现有 Tynan 文本组合器生成特定事件的任务叙事文本。 */
    public synchronized TynanGeneratedText generateRandomEventText(
            String language, String eventId, Map<String, String> slots, long seed) {
        return composerFor(language).generateEventQuest(
                eventId, language, slots, seed, eventQuestRules(eventId));
    }

    /** 从随机文本事件自身配置的规则生成任务叙事文本。 */
    public synchronized TynanGeneratedText generateRandomEventText(
            String language, String eventId, Map<String, String> slots, long seed,
            ConfigurationSection eventRules) {
        return composerFor(language).generateEventQuest(
                eventId, language, slots, seed, eventRules);
    }

    /** 根据事件的 {@code phrases} 配置生成一条本地化加权短语。 */
    public synchronized TynanGeneratedText generateRandomEventPhrase(
            String language, String phraseId, Map<String, String> slots, long seed) {
        return composerFor(language).generateEventPhrase(
                phraseId, language, slots, seed, eventPhraseRules(phraseId));
    }

    /** 从随机文本事件自身配置的短语规则生成本地化加权文本。 */
    public synchronized TynanGeneratedText generateRandomEventPhrase(
            String language, String phraseId, Map<String, String> slots, long seed,
            ConfigurationSection phraseRules) {
        return composerFor(language).generateEventPhrase(
                phraseId, language, slots, seed, phraseRules);
    }

    private ConfigurationSection eventQuestRules(String eventId) {
        var eventManager = plugin.getEventManager();
        if (eventId == null || eventManager == null || eventManager.getConfig() == null) return null;
        String configId = eventId.replace('_', '-');
        return eventManager.getConfig().getConfigurationSection(
                "random-text-events." + configId + ".text-generation.quest");
    }

    private ConfigurationSection eventPhraseRules(String phraseId) {
        if (!"weird_villager_farewell".equals(phraseId)) return null;
        var eventManager = plugin.getEventManager();
        if (eventManager == null || eventManager.getConfig() == null) return null;
        return eventManager.getConfig().getConfigurationSection(
                "random-text-events.weird-villager.text-generation.phrases.farewell");
    }

    public synchronized List<TaleOption> getTales(String language, String carrierId) {
        return composerFor(language).tales(language, carrierId);
    }

    public synchronized List<CarrierOption> getCarriers(String language) {
        return composerFor(language).carriers(language);
    }

    public synchronized List<StyleClauseOption> getStyleClauses(String language) {
        return composerFor(language).styleClauses(language);
    }

    public synchronized List<StyleOption> getArtStyles(String language) {
        return composerFor(language).artStyles(language);
    }

    public synchronized List<ConceptTone> getConceptTones() {
        return composerFor("zh").conceptTones();
    }

    public synchronized List<TynanPersonPreset> getPersonPresets(UUID playerId) {
        return presetStore.list(playerId);
    }

    public synchronized TynanPersonPreset getDefaultPersonPreset(UUID playerId) {
        return presetStore.defaultPreset(playerId);
    }

    /** 保存或更新玩家拥有的预设；将其设为默认时会取消该玩家其他预设的默认状态。 */
    public synchronized boolean savePersonPreset(UUID playerId, TynanPersonPreset preset) {
        if (preset == null || preset.name().isBlank() || preset.name().length() > 80
                || composerFor("zh").pronoun(preset.pronounId()) == null) {
            return false;
        }
        return presetStore.save(playerId, preset);
    }

    public synchronized boolean deletePersonPreset(UUID playerId, String name) {
        return presetStore.delete(playerId, name);
    }

    /**
     * 将已保存的角色预设应用到指定角色前缀，例如 {@code COLONIST} 或 {@code PAWN}。
     */
    public synchronized Map<String, String> applyPersonPreset(
            UUID playerId, String presetName, String rolePrefix,
            String language, Map<String, String> existingSlots) {
        if (playerId == null || presetName == null || rolePrefix == null
                || !rolePrefix.matches("[A-Za-z][A-Za-z0-9]*")) {
            return existingSlots == null ? Map.of() : Map.copyOf(existingSlots);
        }
        TynanPersonPreset preset = presetStore.list(playerId).stream()
                .filter(value -> value.name().equals(presetName))
                .findFirst().orElse(null);
        if (preset == null) {
            return existingSlots == null ? Map.of() : Map.copyOf(existingSlots);
        }
        String lang = "en".equalsIgnoreCase(language) ? "en" : "zh";
        Map<String, Object> pronoun = composerFor(lang).pronoun(preset.pronounId());
        Map<String, Object> localizedPronouns = pronoun == null
                ? Map.of() : objectMap(pronoun.get(lang));
        Map<String, String> slots = new LinkedHashMap<>();
        if (existingSlots != null) {
            slots.putAll(existingSlots);
        }
        slots.put(rolePrefix + "_nameFull", preset.name());
        slots.put(rolePrefix + "_nameDef", preset.name());
        if (!preset.title().isBlank()) {
            slots.put(rolePrefix + "_title", preset.title());
        }
        putIfPresent(slots, rolePrefix + "_pronoun", localizedPronouns.get("pronoun"));
        putIfPresent(slots, rolePrefix + "_possessive", localizedPronouns.get("possessive"));
        putIfPresent(slots, rolePrefix + "_objective", localizedPronouns.get("objective"));
        return Map.copyOf(slots);
    }

    private FileConfiguration loadConfiguration(String resourcePath) {
        File file = new File(plugin.getDataFolder(), resourcePath);
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            plugin.getLogger().warning("Could not create Tynan data folder: " + parent.getAbsolutePath());
        }
        if (!file.exists()) {
            plugin.saveResource(resourcePath, false);
        }

        YamlConfiguration configuration = new YamlConfiguration();
        try {
            if (file.exists()) {
                configuration.load(file);
                return configuration;
            }
            throw new IOException("Missing data file " + resourcePath);
        } catch (IOException | InvalidConfigurationException exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not load " + resourcePath + "; falling back to the bundled defaults.", exception);
            try (InputStream resource = plugin.getResource(resourcePath)) {
                if (resource == null) {
                    throw new IllegalStateException("Missing bundled resource " + resourcePath, exception);
                }
                configuration.load(new InputStreamReader(resource, StandardCharsets.UTF_8));
                return configuration;
            } catch (IOException | InvalidConfigurationException fallbackException) {
                throw new IllegalStateException("Could not load bundled Tynan data " + resourcePath,
                        fallbackException);
            }
        }
    }

    private FileConfiguration loadTextData(String language, FileConfiguration calendar) {
        FileConfiguration core = loadConfiguration(TynanTextDataLoader.corePath(language));
        List<FileConfiguration> rulepacks = TynanTextDataLoader
                .rulepackPaths(plugin.getDataFolder(), language).stream()
                .map(this::loadConfiguration)
                .toList();
        FileConfiguration wordPools = loadConfiguration(TynanTextDataLoader.wordPoolsPath(language));
        String eventQuestPath = TynanTextDataLoader.eventQuestsPath(language);
        FileConfiguration eventQuests = TynanTextDataLoader.mergeEventQuests(
                loadConfiguration(eventQuestPath), loadBundledConfiguration(eventQuestPath));
        List<FileConfiguration> tales = TynanTextDataLoader.talePaths(plugin.getDataFolder(), language).stream()
                .map(this::loadConfiguration)
                .toList();
        return TynanTextDataLoader.merge(core, rulepacks, wordPools, eventQuests, calendar, tales);
    }

    private FileConfiguration loadBundledConfiguration(String resourcePath) {
        try (InputStream resource = plugin.getResource(resourcePath)) {
            if (resource == null) {
                throw new IllegalStateException("Missing bundled Tynan data " + resourcePath);
            }
            return YamlConfiguration.loadConfiguration(
                    new InputStreamReader(resource, StandardCharsets.UTF_8));
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read bundled Tynan data " + resourcePath, exception);
        }
    }

    private TynanTextComposer composerFor(String language) {
        return composers.get("en".equalsIgnoreCase(language) ? "en" : "zh");
    }

    private RimWorldPersonNameGenerator nameGeneratorFor(String language) {
        String normalized = language != null
                && language.toLowerCase(Locale.ROOT).startsWith("en") ? "en" : "zh";
        return personNameGenerators.get(normalized);
    }

    private static Map<String, Object> objectMap(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((key, item) -> result.put(String.valueOf(key), item));
        return result;
    }

    private static void putIfPresent(Map<String, String> target, String key, Object value) {
        if (value != null && !String.valueOf(value).isBlank()) {
            target.put(key, String.valueOf(value));
        }
    }

    /**
     * 表示叙事模板中可抽取的一项故事选项。
     */
    public record TaleOption(String id, String label, String packageId,
                             List<String> carrierIds, int ruleCount, Map<String, Object> slots) {
        public TaleOption {
            carrierIds = carrierIds == null ? List.of() : List.copyOf(carrierIds);
            slots = slots == null ? Map.of() : Map.copyOf(slots);
        }
    }

    /**
     * 表示文本组合中可抽取的一项载体选项。
     */
    public record CarrierOption(String id, String label, boolean available) {
    }

    /**
     * 表示风格模板中的一条可选修饰条款。
     */
    public record StyleClauseOption(String id, String label, String template, double weight,
                                    boolean usesArtStyle, boolean usesConcept,
                                    boolean usesComposition, boolean usesColor) {
    }

    /**
     * 封装文本生成所使用的风格配置。
     */
    public record StyleOption(String id, String chinese, String english) {
    }

    /**
     * 表示概念文本组合使用的语气类别。
     */
    public record ConceptTone(String id, String chinese, String english) {
    }
}
