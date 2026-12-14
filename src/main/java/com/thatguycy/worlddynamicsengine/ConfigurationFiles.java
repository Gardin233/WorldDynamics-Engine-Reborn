package com.thatguycy.worlddynamicsengine;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/** 负责导出资源、读写 YAML，以及迁移旧版文件。 */
final class ConfigurationFiles {
    private static final String LEGACY_DATA_FOLDER_NAME = "WorldDynamicsEngine";
    private static final String LEGACY_WAR_DOCTRINE_ID = "namespace:wde/war";
    private static final String WAR_DOCTRINE_ID = "gardin233:wder/war";
    private static final Map<String, String> INSPIRATION_CONFIG_KEYS = Map.ofEntries(
            Map.entry("arrow_armor_piercing", "arrowArmorPiercing"),
            Map.entry("melee_armor_piercing", "meleeArmorPiercing"),
            Map.entry("nonhuman_slayer", "nonhumanSlayer"),
            Map.entry("animal_taming", "animalTaming"),
            Map.entry("nightingale", "nightingale"),
            Map.entry("consolation", "consolation"),
            Map.entry("action_incentive", "actionIncentive"),
            Map.entry("mining_incentive", "miningIncentive"),
            Map.entry("stretch", "stretch"),
            Map.entry("loyalty_trade", "loyaltyTrade"),
            Map.entry("ritual_immersion", "ritualImmersion"));
    private static final Map<String, String> COLLAPSE_CONFIG_KEYS = Map.ofEntries(
            Map.entry("sad_wander", "sadWander"),
            Map.entry("dark_vision", "darkVision"),
            Map.entry("no_light_longing", "noLightLonging"),
            Map.entry("nonhuman_fear", "nonhumanFear"),
            Map.entry("nervous_vomiting", "nervousVomiting"),
            Map.entry("crazy_talk", "crazyTalk"),
            Map.entry("confession", "confession"),
            Map.entry("insulting_pleasure", "insultingPleasure"),
            Map.entry("cold_indifference", "coldIndifference"),
            Map.entry("self_doubt", "selfDoubt"),
            Map.entry("humanity_collapse", "humanityCollapse"),
            Map.entry("humming_whispers", "hummingWhispers"),
            Map.entry("photophobia", "photophobia"),
            Map.entry("catatonic_stupor", "catatonicStupor"),
            Map.entry("faith_crisis", "faithCrisis"),
            Map.entry("self_harm", "selfHarm"),
            Map.entry("arson", "arson"),
            Map.entry("wild_outburst", "wildOutburst"),
            Map.entry("overeating", "overeating"));
    private final Supplier<File> dataFolder;
    private final BiConsumer<String, Boolean> exportResource;
    private final Supplier<Logger> logger;

    ConfigurationFiles(Supplier<File> dataFolder, BiConsumer<String, Boolean> exportResource, Supplier<Logger> logger) {
        this.dataFolder = dataFolder;
        this.exportResource = exportResource;
        this.logger = logger;
    }

    File resolve(String name) {
        return new File(dataFolder.get(), name);
    }

    FileConfiguration load(File file) {
        return YamlConfiguration.loadConfiguration(file);
    }

    FileConfiguration loadStrict(File file) throws IOException, InvalidConfigurationException {
        var config = new YamlConfiguration();
        config.load(file);
        return config;
    }

    void ensureResources() {
        if (!dataFolder.get().exists() && !dataFolder.get().mkdirs()) {
            logger.get().warning("Failed to create plugin data folder.");
        }

        saveDefaultResource("config.yml");
        migrateLegacyWarDoctrinePath();
        migrateLegacyEventConfigFolders();
        List<String> moduleResources = moduleConfigResources();
        Set<String> ritualResourcesMissingBeforeExport = new java.util.LinkedHashSet<>();
        Set<String> moodEffectResourcesMissingBeforeExport = new java.util.LinkedHashSet<>();
        for (String resource : moduleResources) {
            if (resource.startsWith("config/culture/rituals/")
                    && !resolve(resource).exists()) {
                ritualResourcesMissingBeforeExport.add(resource);
            }
            if ((resource.startsWith("config/culture/inspirations/")
                    || resource.startsWith("config/culture/collapses/"))
                    && !resolve(resource).exists()) {
                moodEffectResourcesMissingBeforeExport.add(resource);
            }
            saveDefaultResource(resource);
        }
        migrateLegacyRitualSettings(ritualResourcesMissingBeforeExport);
        migrateLegacyMoodEffectSettings(moodEffectResourcesMissingBeforeExport);
        migrateLegacyHistoryTemplate();
        migrateLegacyMenuMessages();
        migrateLegacyLocales();
        migrateLegacyTynanData();
        migrateLegacyTynanRulepacks();
        saveDefaultResource("lang/tynan/presets.yml");
        migrateFlatTynanLanguages();
        for (String language : List.of("zh", "en")) {
            exportTynanLanguageDefaults(language);
        }
        saveDefaultResource("lang/en/messages.yml");
        saveDefaultResource("lang/zh_cn/messages.yml");
        saveDefaultResource("lang/zh_cn/message.yml");
        saveDefaultResource("lang/zh_cn/history.yml");
    }

    private List<String> moduleConfigResources() {
        List<String> resources = new ArrayList<>(List.of(
                "config/political/nation.yml",
                "config/political/town.yml",
                "config/political/organization.yml",
                "config/political/war.yml",
                "config/tools.yml",
                "config/culture/settings.yml",
                "config/culture/rituals/inspiring_speech.yml",
                "config/culture/rituals/honor_duel.yml",
                "config/culture/rituals/indoctrination.yml",
                "config/culture/golden-bulls/fight_for_faith.yml",
                "config/culture/golden-bulls/divine_right.yml",
                "config/culture/golden-bulls/faithful_devotion.yml",
                "config/culture/golden-bulls/church_freedom.yml",
                "config/culture/golden-bulls/eternal_wisdom.yml",
                "config/culture/foods.yml",
                "config/background/definitions.yml",
                "config/background/stages.yml",
                "config/gameplay/drops.yml",
                "config/gameplay/inn.yml",
                "config/gameplay/honors.yml",
                "config/events/town-events/generation.yml",
                "config/events/road-events/settings.yml",
                "config/events/road-events/blocking-vindicator.yml",
                "config/events/road-events/pillager-tent.yml",
                "config/events/road-events/structure-generation.yml"));
        INSPIRATION_CONFIG_KEYS.keySet().forEach(id ->
                resources.add("config/culture/inspirations/" + id + ".yml"));
        COLLAPSE_CONFIG_KEYS.keySet().forEach(id ->
                resources.add("config/culture/collapses/" + id + ".yml"));
        for (String position : List.of("diplomat", "parliamentarian", "marshal", "regent",
                "treasurer", "state_minister", "chronicler")) {
            resources.add("config/political/positions/" + position + ".yml");
        }
        for (String government : List.of("dictatorship", "democracy", "noble_council",
                "monarchic_parliament")) {
            resources.add("config/political/governments/" + government + ".yml");
        }
        for (String guildType : List.of("farmers", "mercenaries", "lumberjacks",
                "fishers", "miners", "general")) {
            resources.add("config/guilds/ui/" + guildType + ".xml");
        }
        for (String event : List.of("raiding", "zombie-siege", "refugees", "nether-invasion",
                "caravan", "lightning-storm", "wandering-livestock", "maddened-animals",
                "phantom-migration")) {
            resources.add("config/events/town-events/" + event + ".yml");
        }
        for (String event : List.of("children-request", "mislead-enemies", "weird-villager")) {
            resources.add("config/events/random-text/" + event + ".yml");
        }
        resources.add("config/events/random-text/weapons.yml");

        for (String meme : List.of("original_sin", "nature_primacy", "proselytizer", "loyalty",
                "supremacist", "collectivist", "ritualist", "darkness", "tunneler", "cannibal",
                "bloodfeeder", "pain_is_virtue", "nudist", "nonhuman_alienation", "raider",
                "individualist", "animal_personhood", "human_primacy", "nether_love",
                "end_worship")) {
            resources.add("config/culture/memes/" + meme + ".yml");
        }
        resources.add("config/culture/doctrines/gardin233/wder/war.yml");
        for (String doctrine : List.of("armor_wearing", "cannibalism", "blood_feeding",
                "multiculturalism", "display_of_heads", "slaughter_animals", "betrayal",
                "kindness", "potions", "killing_innocent_animals", "lighting", "field_battle",
                "meat_eating", "mining", "raiding", "logging", "trees", "nonhumanization",
                "rituals", "animal_resonance", "bonding", "comfort", "pain", "proselytizing",
                "ranching", "roughing_it", "indoors", "visit_nether", "visit_end")) {
            resources.add("config/culture/doctrines/gardin233/wder/" + doctrine + ".yml");
        }
        return resources;
    }

    private void migrateLegacyEventConfigFolders() {
        Map<String, String> migrations = Map.ofEntries(
                Map.entry("config/events/generation.yml",
                        "config/events/town-events/generation.yml"),
                Map.entry("config/events/road-events.yml",
                        "config/events/road-events/settings.yml"),
                Map.entry("config/events/raiding.yml",
                        "config/events/town-events/raiding.yml"),
                Map.entry("config/events/zombie-siege.yml",
                        "config/events/town-events/zombie-siege.yml"),
                Map.entry("config/events/refugees.yml",
                        "config/events/town-events/refugees.yml"),
                Map.entry("config/events/nether-invasion.yml",
                        "config/events/town-events/nether-invasion.yml"),
                Map.entry("config/events/caravan.yml",
                        "config/events/town-events/caravan.yml"),
                Map.entry("config/events/lightning-storm.yml",
                        "config/events/town-events/lightning-storm.yml"),
                Map.entry("config/events/wandering-livestock.yml",
                        "config/events/town-events/wandering-livestock.yml"),
                Map.entry("config/events/maddened-animals.yml",
                        "config/events/town-events/maddened-animals.yml"),
                Map.entry("config/events/phantom-migration.yml",
                        "config/events/town-events/phantom-migration.yml"));
        for (Map.Entry<String, String> entry : migrations.entrySet()) {
            migrateConfigFile(entry.getKey(), entry.getValue());
        }
    }

    private void migrateConfigFile(String oldPath, String newPath) {
        File oldFile = resolve(oldPath);
        if (!oldFile.isFile()) return;

        File newFile = resolve(newPath);
        File parent = newFile.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            logger.get().warning("Could not create event config folder: " + parent.getAbsolutePath());
            return;
        }

        try {
            if (!newFile.exists()) {
                Files.move(oldFile.toPath(), newFile.toPath());
            } else {
                FileConfiguration legacy = loadStrict(oldFile);
                FileConfiguration current = loadStrict(newFile);
                for (String path : legacy.getKeys(true)) {
                    if (!legacy.isConfigurationSection(path) && !current.contains(path)) {
                        current.set(path, copyYamlValue(legacy.get(path)));
                    }
                }
                save(current, newFile);
                Files.delete(oldFile.toPath());
            }
            logger.get().info("Moved legacy event config " + oldPath + " to " + newPath + ".");
        } catch (IOException | InvalidConfigurationException exception) {
            logger.get().warning("Could not migrate event config " + oldPath + ": "
                    + exception.getMessage());
        }
    }

    FileConfiguration loadCultureConfig(File settingsFile) {
        FileConfiguration aggregate = load(settingsFile);
        loadRegistryDirectory(aggregate, "memes", resolve("config/culture/memes"));
        loadRegistryDirectory(aggregate, "doctrines", resolve("config/culture/doctrines"));
        loadRegistryDirectory(aggregate, "goldenBullTypes", resolve("config/culture/golden-bulls"));
        loadRitualDirectory(aggregate, resolve("config/culture/rituals"));
        loadMoodEffectDirectory(aggregate, "inspiration", "inspirations",
                INSPIRATION_CONFIG_KEYS);
        loadMoodEffectDirectory(aggregate, "collapse", "collapses", COLLAPSE_CONFIG_KEYS);
        return aggregate;
    }

    private void loadMoodEffectDirectory(FileConfiguration aggregate, String type,
                                         String directoryName, Map<String, String> configKeys) {
        for (Map.Entry<String, String> entry : configKeys.entrySet()) {
            File file = resolve("config/culture/" + directoryName + "/" + entry.getKey() + ".yml");
            if (!file.isFile()) continue;
            FileConfiguration effect = load(file);
            String configuredId = effect.getString("id", entry.getKey());
            if (!entry.getKey().equals(configuredId)) {
                logger.get().warning("Ignoring " + type + " config with mismatched id: "
                        + file.getName());
                continue;
            }
            String target = "mood." + type + ".effects." + entry.getValue();
            for (String key : effect.getKeys(false)) {
                if (!"id".equals(key)) {
                    aggregate.set(target + "." + key, copyYamlValue(effect.get(key)));
                }
            }
        }
    }

    private void migrateLegacyMoodEffectSettings(Set<String> newlyExportedResources) {
        File legacyFile = resolve("config/culture/settings.yml");
        if (!legacyFile.isFile()) return;
        FileConfiguration legacy = load(legacyFile);
        boolean changed = false;
        for (Map.Entry<String, String> entry : INSPIRATION_CONFIG_KEYS.entrySet()) {
            changed |= migrateLegacyMoodEffect(legacy, newlyExportedResources,
                    "inspiration", "inspirations", entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, String> entry : COLLAPSE_CONFIG_KEYS.entrySet()) {
            changed |= migrateLegacyMoodEffect(legacy, newlyExportedResources,
                    "collapse", "collapses", entry.getKey(), entry.getValue());
        }
        if (changed) {
            save(legacy, legacyFile);
            logger.get().info("Migrated legacy inspiration and collapse settings into per-effect files.");
        }
    }

    private boolean migrateLegacyMoodEffect(FileConfiguration legacy, Set<String> newlyExportedResources,
                                            String type, String directoryName, String id,
                                            String configKey) {
        String legacyPath = "mood." + type + ".effects." + configKey;
        ConfigurationSection legacyEffect = legacy.getConfigurationSection(legacyPath);
        if (legacyEffect == null) return false;

        String resource = "config/culture/" + directoryName + "/" + id + ".yml";
        File targetFile = resolve(resource);
        boolean isNewModule = newlyExportedResources.contains(resource);
        FileConfiguration target = targetFile.isFile() ? load(targetFile) : new YamlConfiguration();
        for (String key : legacyEffect.getKeys(false)) {
            if (isNewModule || !target.contains(key)) {
                target.set(key, copyYamlValue(legacyEffect.get(key)));
            }
        }
        target.set("id", id);
        save(target, targetFile);
        legacy.set(legacyPath, null);
        return true;
    }

    private void loadRitualDirectory(FileConfiguration aggregate, File directory) {
        if (!directory.isDirectory()) return;
        try (var paths = Files.list(directory.toPath())) {
            paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".yml"))
                    .sorted()
                    .forEach(path -> {
                        FileConfiguration ritual = load(path.toFile());
                        String id = ritual.getString("id");
                        if (id == null || !id.matches("[a-z0-9_.-]+")) {
                            logger.get().warning("Ignoring ritual config with invalid id: "
                                    + path.getFileName());
                            return;
                        }
                        for (String key : ritual.getKeys(false)) {
                            if (!"id".equals(key)) {
                                String target = "ritualTypes." + id + "." + key;
                                Object value = copyYamlValue(ritual.get(key));
                                if (value instanceof Map<?, ?> nested) {
                                    Map<String, Object> nestedValues = new LinkedHashMap<>();
                                    nested.forEach((nestedKey, nestedValue) ->
                                            nestedValues.put(String.valueOf(nestedKey), nestedValue));
                                    setConfigurationValues(aggregate, target, nestedValues);
                                } else {
                                    aggregate.set(target, value);
                                }
                            }
                        }
                    });
        } catch (IOException exception) {
            logger.get().warning("Could not read ritual config folder: " + exception.getMessage());
        }
    }

    private void migrateLegacyWarDoctrinePath() {
        File legacy = resolve("config/culture/doctrines/namespace/wde/war.yml");
        File target = resolve("config/culture/doctrines/gardin233/wder/war.yml");
        if (legacy.isFile()) {
            File destination = target;
            if (target.exists()) {
                destination = resolve("config/legacy/culture/doctrines/namespace/wde/war.yml");
                if (destination.exists()) {
                    destination = resolve("config/legacy/culture/doctrines/namespace/wde/war-"
                            + System.currentTimeMillis() + ".yml");
                }
            }

            try {
                Files.createDirectories(destination.toPath().getParent());
                Files.move(legacy.toPath(), destination.toPath());
                logger.get().info(destination.equals(target)
                        ? "Moved the war doctrine config into gardin233/wder/."
                        : "Archived the duplicate legacy war doctrine config.");
            } catch (IOException exception) {
                logger.get().warning("Could not migrate the legacy war doctrine path: "
                        + exception.getMessage());
            }
        }

        if (!target.isFile()) return;
        FileConfiguration war = load(target);
        if (LEGACY_WAR_DOCTRINE_ID.equals(war.getString("id"))) {
            war.set("id", WAR_DOCTRINE_ID);
            save(war, target);
            logger.get().info("Migrated the war doctrine ID to " + WAR_DOCTRINE_ID + ".");
        }
    }

    private void migrateLegacyRitualSettings(Set<String> newlyExportedResources) {
        if (newlyExportedResources.isEmpty()) return;
        File legacyFile = resolve("config/culture/settings.yml");
        if (!legacyFile.isFile()) return;
        FileConfiguration legacy = load(legacyFile);
        List<String> legacyPaths = List.of(
                "rituals.durationSeconds", "rituals.rangeBlocks",
                "rituals.weights.follower", "rituals.weights.cardinal",
                "rituals.weights.ideologyLeader", "rituals.weights.synodalChurchHead");
        if (legacyPaths.stream().noneMatch(legacy::contains)) return;

        boolean migratedAny = false;
        for (String resource : newlyExportedResources) {
            File ritualFile = resolve(resource);
            if (!ritualFile.isFile()) continue;
            FileConfiguration ritual = load(ritualFile);
            for (String path : legacyPaths) {
                if (!legacy.contains(path)) continue;
                String ritualPath = path.substring("rituals.".length());
                ritual.set(ritualPath, copyYamlValue(legacy.get(path)));
            }
            save(ritual, ritualFile);
            migratedAny = true;
        }
        if (migratedAny) {
            for (String path : legacyPaths) {
                legacy.set(path, null);
            }
            save(legacy, legacyFile);
            logger.get().info("Migrated legacy culture ritual settings into per-ritual files.");
        }
    }

    private void loadRegistryDirectory(FileConfiguration aggregate, String type, File directory) {
        if (!directory.isDirectory()) return;
        try (var paths = Files.walk(directory.toPath())) {
            paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".yml"))
                    .sorted()
                    .forEach(path -> {
                        FileConfiguration entry = load(path.toFile());
                        String id = entry.getString("id");
                        if (id == null || id.isBlank()) {
                            String relative = directory.toPath().relativize(path).toString()
                                    .replace(File.separatorChar, '/').replaceAll("\\.yml$", "");
                            String[] parts = relative.split("/");
                            id = parts.length > 2
                                    ? parts[0] + ":" + String.join("/", java.util.Arrays.copyOfRange(parts, 1, parts.length))
                                    : relative;
                        }
                        Map<String, Object> values = new LinkedHashMap<>(
                                (Map<String, Object>) copyYamlValue(entry.getValues(false)));
                        values.remove("id");
                        setConfigurationValues(aggregate, type + ".registry." + id, values);
                    });
        } catch (IOException exception) {
            logger.get().warning("Could not read " + type + " config folder: " + exception.getMessage());
        }
    }

    private void setConfigurationValues(FileConfiguration configuration, String path,
                                         Map<String, Object> values) {
        values.forEach((key, value) -> {
            if (value instanceof Map<?, ?> nested) {
                Map<String, Object> nestedValues = new LinkedHashMap<>();
                nested.forEach((nestedKey, nestedValue) ->
                        nestedValues.put(String.valueOf(nestedKey), copyYamlValue(nestedValue)));
                setConfigurationValues(configuration, path + "." + key, nestedValues);
            } else {
                configuration.set(path + "." + key, value);
            }
        });
    }

    void saveCultureConfig(FileConfiguration aggregate, File settingsFile) {
        if (aggregate == null || settingsFile == null) return;
        saveMoodEffectDirectory(aggregate, "inspiration", "inspirations",
                INSPIRATION_CONFIG_KEYS);
        saveMoodEffectDirectory(aggregate, "collapse", "collapses", COLLAPSE_CONFIG_KEYS);
        FileConfiguration settings = new YamlConfiguration();
        for (String key : aggregate.getKeys(false)) {
            if (!"memes".equals(key) && !"doctrines".equals(key) && !"goldenBullTypes".equals(key)
                    && !"ritualTypes".equals(key)) {
                Object value = copyYamlValue(aggregate.get(key));
                if ("mood".equals(key) && value instanceof Map<?, ?> moodMap) {
                    Map<String, Object> moodValues = new LinkedHashMap<>();
                    moodMap.forEach((moodKey, moodValue) ->
                            moodValues.put(String.valueOf(moodKey), moodValue));
                    stripMoodEffectSettings(moodValues, "inspiration");
                    stripMoodEffectSettings(moodValues, "collapse");
                    value = moodValues;
                }
                settings.set(key, value);
            }
        }
        save(settings, settingsFile);
        saveRegistryDirectory(aggregate, "memes");
        saveRegistryDirectory(aggregate, "doctrines");
        saveRegistryDirectory(aggregate, "goldenBullTypes", "config/culture/golden-bulls");
        archiveMigratedDoctrineAliases(aggregate);
    }

    private void stripMoodEffectSettings(Map<String, Object> moodValues, String type) {
        Object section = moodValues.get(type);
        if (!(section instanceof Map<?, ?> sectionValues)) return;
        Map<String, Object> stripped = new LinkedHashMap<>();
        sectionValues.forEach((key, value) -> stripped.put(String.valueOf(key), value));
        stripped.remove("effects");
        moodValues.put(type, stripped);
    }

    private void saveMoodEffectDirectory(FileConfiguration aggregate, String type,
                                         String directoryName, Map<String, String> configKeys) {
        for (Map.Entry<String, String> entry : configKeys.entrySet()) {
            String configPath = "mood." + type + ".effects." + entry.getValue();
            ConfigurationSection section = aggregate.getConfigurationSection(configPath);
            if (section == null) continue;
            Map<String, Object> values = new LinkedHashMap<>(
                    (Map<String, Object>) copyYamlValue(section.getValues(false)));
            File targetFile = resolve("config/culture/" + directoryName + "/" + entry.getKey() + ".yml");
            if (targetFile.isFile()) {
                FileConfiguration existing = load(targetFile);
                Map<String, Object> existingValues = new LinkedHashMap<>(
                        (Map<String, Object>) copyYamlValue(existing.getValues(false)));
                existingValues.remove("id");
                if (values.equals(existingValues)) continue;
            }
            FileConfiguration output = new YamlConfiguration();
            output.set("id", entry.getKey());
            values.forEach(output::set);
            save(output, targetFile);
        }
    }

    private void archiveMigratedDoctrineAliases(FileConfiguration aggregate) {
        File directory = resolve("config/culture/doctrines");
        if (!directory.isDirectory()) return;
        try (var paths = Files.walk(directory.toPath())) {
            for (var path : paths.filter(Files::isRegularFile)
                    .filter(file -> file.toString().endsWith(".yml")).toList()) {
                FileConfiguration entry = load(path.toFile());
                String id = entry.getString("id", "");
                String oldPrefix = id.startsWith("namespace:wder/") ? "namespace:wder/"
                        : id.startsWith("namespace:wde/") ? "namespace:wde/" : null;
                if (oldPrefix == null) continue;
                String newId = "gardin233:wder/" + id.substring(oldPrefix.length());
                if (aggregate.contains("doctrines.registry." + id)
                        || !aggregate.contains("doctrines.registry." + newId)) {
                    continue;
                }

                var relative = directory.toPath().relativize(path);
                File archive = resolve("config/legacy/culture/doctrines/"
                        + relative.toString());
                Files.createDirectories(archive.toPath().getParent());
                if (archive.exists()) {
                    archive = resolve("config/legacy/culture/doctrines/"
                            + System.currentTimeMillis() + "-" + path.getFileName());
                }
                Files.move(path, archive.toPath());
            }
        } catch (IOException exception) {
            logger.get().warning("Could not archive migrated doctrine definitions: "
                    + exception.getMessage());
        }
    }

    private void saveRegistryDirectory(FileConfiguration aggregate, String type) {
        saveRegistryDirectory(aggregate, type, "config/culture/" + type);
    }

    private void saveRegistryDirectory(FileConfiguration aggregate, String type, String directory) {
        ConfigurationSection registry = aggregate.getConfigurationSection(type + ".registry");
        if (registry == null) return;
        for (String id : registry.getKeys(false)) {
            ConfigurationSection entry = registry.getConfigurationSection(id);
            if (entry == null) continue;
            Map<String, Object> values = new LinkedHashMap<>(
                    (Map<String, Object>) copyYamlValue(entry.getValues(false)));
            File existingFile = resolve(registryFilePath(directory, id));
            if (existingFile.isFile()) {
                FileConfiguration existing = load(existingFile);
                Map<String, Object> existingValues = new LinkedHashMap<>(
                        (Map<String, Object>) copyYamlValue(existing.getValues(false)));
                existingValues.remove("id");
                if (values.equals(existingValues)) continue;
            }
            FileConfiguration output = new YamlConfiguration();
            output.set("id", id);
            values.forEach(output::set);
            save(output, existingFile);
        }
    }

    private static String registryFilePath(String directory, String id) {
        String[] namespace = id.split(":", 2);
        if (namespace.length == 2 && namespace[1].matches("[a-z0-9_.-]+/[a-z0-9_.-]+")) {
            return directory + "/" + namespace[0] + "/"
                    + namespace[1].replace('/', File.separatorChar) + ".yml";
        }
        if (id.matches("[a-z0-9_.-]+")) return directory + "/" + id + ".yml";
        return directory + "/" + java.net.URLEncoder.encode(id,
                java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20") + ".yml";
    }

    private void exportTynanLanguageDefaults(String language) {
        String root = "lang/tynan/" + language + "/";
        saveDefaultResource(root + "core.yml");
        saveDefaultResource(root + "word-pools.yml");
        saveDefaultResource(root + "event-quests.yml");
        for (String category : List.of("base", "carriers", "naming")) {
            saveDefaultResource(root + "rulepacks/" + category + ".yml");
        }
        for (int chunk = 1; chunk <= 9; chunk++) {
            saveDefaultResource(root + "tales/core-%02d.yml".formatted(chunk));
        }
        for (String pack : List.of("royalty", "anomaly")) {
            saveDefaultResource(root + "tales/" + pack + ".yml");
        }
    }

    private void migrateFlatTynanLanguages() {
        File tynanFolder = new File(dataFolder.get(), "lang/tynan");
        if (hasLanguageTynanData(tynanFolder) || !hasFlatTynanData(tynanFolder)) {
            return;
        }

        File coreFile = new File(tynanFolder, "core.yml");
        File wordPoolsFile = new File(tynanFolder, "word-pools.yml");
        Map<String, Object> coreValues = configurationValues(loadExistingYaml(coreFile));
        Map<String, Object> wordPoolValues = configurationValues(loadExistingYaml(wordPoolsFile));
        Map<String, Object> allRulepacks = loadFlatRulepacks(tynanFolder);
        Map<String, Map<String, Object>> groupedRulepacks = groupTynanRulepacks(allRulepacks);
        List<File> taleFiles = orderedFlatTaleFiles(new File(tynanFolder, "tales"));
        List<File> migratedFiles = new ArrayList<>();

        try {
            for (String language : List.of("zh", "en")) {
                File languageFolder = new File(tynanFolder, language);
                if (coreFile.exists()) {
                    File target = new File(languageFolder, "core.yml");
                    migratedFiles.add(target);
                    writeLocalizedTynanFragment(target, coreValues, language);
                }
                if (wordPoolsFile.exists()) {
                    File target = new File(languageFolder, "word-pools.yml");
                    migratedFiles.add(target);
                    writeLocalizedTynanFragment(target, wordPoolValues, language);
                }
                for (Map.Entry<String, Map<String, Object>> entry : groupedRulepacks.entrySet()) {
                    File target = new File(
                            new File(languageFolder, "rulepacks"), entry.getKey() + ".yml");
                    migratedFiles.add(target);
                    writeLocalizedTynanFragment(
                            target, Map.of("rulepacks", entry.getValue()), language);
                }
                for (File taleFile : taleFiles) {
                    Map<String, Object> taleValues =
                            configurationValues(loadExistingYaml(taleFile));
                    File target = new File(
                            new File(languageFolder, "tales"), taleFile.getName());
                    migratedFiles.add(target);
                    writeLocalizedTynanFragment(target, taleValues, language);
                }
            }
        } catch (Exception exception) {
            for (File migratedFile : migratedFiles) {
                try {
                    Files.deleteIfExists(migratedFile.toPath());
                } catch (IOException cleanupException) {
                    logger.get().warning("Could not remove partial language split "
                            + migratedFile.getAbsolutePath() + ": " + cleanupException.getMessage());
                }
            }
            logger.get().warning("Could not split flat Tynan files into language folders: "
                    + exception.getMessage());
            return;
        }

        deleteFlatTynanFiles(tynanFolder, coreFile, wordPoolsFile, taleFiles);
        logger.get().info("Split flat Tynan data into independent zh/ and en/ language folders.");
    }

    private Map<String, Object> configurationValues(FileConfiguration configuration) {
        Map<String, Object> values = new LinkedHashMap<>();
        configuration.getValues(false).forEach(
                (key, value) -> values.put(key, copyYamlValue(value)));
        return values;
    }

    private boolean hasFlatTynanData(File tynanFolder) {
        if (new File(tynanFolder, "core.yml").exists()
                || new File(tynanFolder, "word-pools.yml").exists()
                || new File(tynanFolder, "rulepacks.yml").exists()) {
            return true;
        }
        for (String directory : List.of("rulepacks", "tales")) {
            File folder = new File(tynanFolder, directory);
            File[] files = folder.listFiles((parent, name) -> name.endsWith(".yml"));
            if (files != null && files.length > 0) {
                return true;
            }
        }
        return false;
    }

    private boolean hasLanguageTynanData(File tynanFolder) {
        return hasYamlFiles(new File(tynanFolder, "zh"))
                || hasYamlFiles(new File(tynanFolder, "en"));
    }

    private boolean hasYamlFiles(File folder) {
        File[] files = folder.listFiles();
        if (files == null) {
            return false;
        }
        for (File file : files) {
            if (file.isDirectory() ? hasYamlFiles(file) : file.getName().endsWith(".yml")) {
                return true;
            }
        }
        return false;
    }

    private FileConfiguration loadExistingYaml(File file) {
        return file.exists() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
    }

    private Map<String, Object> loadFlatRulepacks(File tynanFolder) {
        Map<String, Object> result = new LinkedHashMap<>();
        File combinedFile = new File(tynanFolder, "rulepacks.yml");
        addRulepacks(result, loadExistingYaml(combinedFile));
        File folder = new File(tynanFolder, "rulepacks");
        File[] files = folder.listFiles((parent, name) -> name.endsWith(".yml"));
        if (files != null) {
            java.util.Arrays.sort(files, (first, second) -> first.getName().compareTo(second.getName()));
            for (File file : files) {
                addRulepacks(result, loadExistingYaml(file));
            }
        }
        return result;
    }

    private void addRulepacks(Map<String, Object> target, FileConfiguration source) {
        ConfigurationSection section = source.getConfigurationSection("rulepacks");
        if (section == null) {
            return;
        }
        for (String packId : section.getKeys(false)) {
            target.put(packId, copyYamlValue(section.get(packId)));
        }
    }

    private List<File> orderedFlatTaleFiles(File talesFolder) {
        Map<String, File> byName = new LinkedHashMap<>();
        File[] files = talesFolder.listFiles((parent, name) -> name.endsWith(".yml"));
        if (files != null) {
            java.util.Arrays.sort(files, (first, second) -> first.getName().compareTo(second.getName()));
            for (File file : files) {
                byName.put(file.getName(), file);
            }
        }
        List<File> ordered = new ArrayList<>();
        for (int chunk = 1; chunk <= 9; chunk++) {
            addIfPresent(ordered, byName, "core-%02d.yml".formatted(chunk));
        }
        for (String pack : List.of("royalty", "anomaly")) {
            addIfPresent(ordered, byName, pack + ".yml");
        }
        byName.values().stream()
                .filter(file -> !ordered.contains(file))
                .filter(file -> !Set.of("biotech.yml", "odyssey.yml")
                        .contains(file.getName().toLowerCase(Locale.ROOT)))
                .forEach(ordered::add);
        return ordered;
    }

    private void addIfPresent(List<File> ordered, Map<String, File> files, String name) {
        File file = files.get(name);
        if (file != null) {
            ordered.add(file);
        }
    }

    private void writeLocalizedTynanFragment(File file, Object values, String language)
            throws IOException {
        Object localized = localizeTynanValue(copyYamlValue(values), language, "");
        if (!(localized instanceof Map<?, ?> map)) {
            throw new IOException("Expected a YAML map at " + file.getAbsolutePath());
        }
        Map<String, Object> stringKeys = new LinkedHashMap<>();
        map.forEach((key, value) -> stringKeys.put(String.valueOf(key), value));
        writeTynanFragment(file, stringKeys);
    }

    private Object localizeTynanValue(Object value, String language, String parentKey) {
        if (value instanceof Map<?, ?> source) {
            boolean hasLanguageValues = source.containsKey("zh") || source.containsKey("en");
            Map<String, Object> localized = new LinkedHashMap<>();
            source.forEach((keyValue, item) -> {
                String key = String.valueOf(keyValue);
                if (!hasLanguageValues || (!"zh".equals(key) && !"en".equals(key))) {
                    localized.put(key, localizeTynanValue(item, language, key));
                }
            });
            if (hasLanguageValues) {
                Object text = source.get(language);
                if (text == null) {
                    text = source.get("zh".equals(language) ? "en" : "zh");
                }
                if (text != null) {
                    localized.put(language, localizeTynanValue(text, language, ""));
                }
                if ("artstyle_adj".equals(parentKey)) {
                    Object id = source.get("en");
                    if (id == null) {
                        id = source.get("zh");
                    }
                    if (id != null) {
                        localized.put("id", id);
                    }
                }
            }
            return localized;
        }
        if (value instanceof List<?> values) {
            return values.stream()
                    .map(item -> localizeTynanValue(item, language, parentKey))
                    .toList();
        }
        return value;
    }

    private void deleteFlatTynanFiles(File tynanFolder, File coreFile,
                                      File wordPoolsFile, List<File> taleFiles) {
        for (File file : List.of(coreFile, wordPoolsFile, new File(tynanFolder, "rulepacks.yml"))) {
            deleteTynanFile(file);
        }
        deleteYamlFiles(new File(tynanFolder, "rulepacks"));
        for (File file : taleFiles) {
            deleteTynanFile(file);
        }
        new File(tynanFolder, "rulepacks").delete();
        new File(tynanFolder, "tales").delete();
    }

    private void deleteYamlFiles(File folder) {
        File[] files = folder.listFiles((parent, name) -> name.endsWith(".yml"));
        if (files != null) {
            for (File file : files) {
                deleteTynanFile(file);
            }
        }
    }

    private void deleteTynanFile(File file) {
        try {
            Files.deleteIfExists(file.toPath());
        } catch (IOException exception) {
            logger.get().warning("Could not remove migrated Tynan file "
                    + file.getAbsolutePath() + ": " + exception.getMessage());
        }
    }

    void migrateLegacyDataFolderIfNeeded() {
        File currentDataFolder = dataFolder.get();
        File parentFolder = currentDataFolder.getParentFile();
        if (parentFolder == null) {
            return;
        }

        File legacyDataFolder = new File(parentFolder, LEGACY_DATA_FOLDER_NAME);
        if (!legacyDataFolder.exists() || legacyDataFolder.equals(currentDataFolder) || currentDataFolder.exists()) {
            return;
        }

        try {
            Files.move(legacyDataFolder.toPath(), currentDataFolder.toPath());
            logger.get().info("Migrated legacy plugin data folder from " + legacyDataFolder.getName()
                    + " to " + currentDataFolder.getName() + ".");
        } catch (Exception e) {
            logger.get().warning("Failed to migrate legacy plugin data folder from "
                    + legacyDataFolder.getAbsolutePath() + " to " + currentDataFolder.getAbsolutePath()
                    + ": " + e.getMessage());
        }
    }

    private void saveDefaultResource(String resourcePath) {
        File targetFile = new File(dataFolder.get(), resourcePath);
        File parent = targetFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            logger.get().warning("Failed to create resource folder: " + parent.getAbsolutePath());
            return;
        }

        if (!targetFile.exists()) {
            exportResource.accept(resourcePath, false);
        }
    }

    private void migrateLegacyHistoryTemplate() {
        File targetFile = new File(dataFolder.get(), "lang/zh_cn/history.yml");
        File currentFile = new File(dataFolder.get(), "history.yml");
        File oldestFile = new File(dataFolder.get(), "event.yml");
        File source = currentFile.exists() ? currentFile : oldestFile;
        if (!source.exists() || targetFile.exists()) {
            return;
        }

        try {
            Files.createDirectories(targetFile.toPath().getParent());
            Files.move(source.toPath(), targetFile.toPath());
            logger.get().info("Moved history template " + source.getName() + " to lang/zh_cn/history.yml.");
        } catch (IOException exception) {
            logger.get().warning("Failed to migrate " + source.getName()
                    + " to lang/zh_cn/history.yml: " + exception.getMessage());
        }
    }

    private void migrateLegacyMenuMessages() {
        File legacyFile = new File(dataFolder.get(), "message.yml");
        File targetFile = new File(dataFolder.get(), "lang/zh_cn/message.yml");
        if (!legacyFile.exists() || targetFile.exists()) {
            return;
        }

        try {
            Files.createDirectories(targetFile.toPath().getParent());
            Files.move(legacyFile.toPath(), targetFile.toPath());
            logger.get().info("Moved legacy menu messages to lang/zh_cn/message.yml.");
        } catch (IOException exception) {
            logger.get().warning("Failed to migrate message.yml to lang/zh_cn/message.yml: "
                    + exception.getMessage());
        }
    }

    private void migrateLegacyTynanData() {
        File tynanFolder = new File(dataFolder.get(), "lang/tynan");
        File legacyFile = new File(tynanFolder, "art-gen.yml");
        if (!legacyFile.exists() || hasSplitTynanData(tynanFolder)) {
            return;
        }

        List<File> migratedFiles = new ArrayList<>();
        try {
            FileConfiguration legacy = new YamlConfiguration();
            legacy.load(legacyFile);
            Map<String, Object> core = new LinkedHashMap<>();
            for (String key : List.of("meta", "carriers", "systemRulePackIds",
                    "utilityAliases", "pronouns", "qualities", "pipeline")) {
                if (legacy.contains(key)) {
                    core.put(key, copyYamlValue(legacy.get(key)));
                }
            }
            File coreFile = new File(tynanFolder, "core.yml");
            migratedFiles.add(coreFile);
            writeTynanFragment(coreFile, core);
            Map<String, Map<String, Object>> groupedRulepacks =
                    groupTynanRulepacks(legacy.getConfigurationSection("rulepacks"));
            for (Map.Entry<String, Map<String, Object>> entry : groupedRulepacks.entrySet()) {
                File rulepackFile = new File(
                        new File(tynanFolder, "rulepacks"), entry.getKey() + ".yml");
                migratedFiles.add(rulepackFile);
                writeTynanFragment(rulepackFile, Map.of("rulepacks", entry.getValue()));
            }
            File wordPoolsFile = new File(tynanFolder, "word-pools.yml");
            migratedFiles.add(wordPoolsFile);
            writeTynanFragment(wordPoolsFile,
                    Map.of("wordPools", copyYamlValue(legacy.get("wordPools"))));

            Map<String, List<Map<String, Object>>> talesByPackage = new LinkedHashMap<>();
            for (Map<?, ?> tale : legacy.getMapList("tales")) {
                Map<String, Object> copiedTale = new LinkedHashMap<>();
                tale.forEach((key, value) ->
                        copiedTale.put(String.valueOf(key), copyYamlValue(value)));
                String packageName = String.valueOf(copiedTale.getOrDefault("package", "custom"));
                if (!packageName.matches("[a-z0-9_-]+")) {
                    packageName = "custom";
                }
                talesByPackage.computeIfAbsent(packageName, ignored -> new ArrayList<>()).add(copiedTale);
            }

            List<Map<String, Object>> coreTales = talesByPackage.getOrDefault("core", List.of());
            int coreChunk = 1;
            for (int start = 0; start < coreTales.size(); start += 9) {
                List<Map<String, Object>> chunk = coreTales.subList(
                        start, Math.min(start + 9, coreTales.size()));
                String fileName = String.format(Locale.ROOT, "core-%02d.yml", coreChunk++);
                File taleFile = new File(new File(tynanFolder, "tales"), fileName);
                migratedFiles.add(taleFile);
                writeTynanFragment(taleFile,
                        Map.of("tales", chunk));
            }
            for (Map.Entry<String, List<Map<String, Object>>> entry : talesByPackage.entrySet()) {
                if ("core".equals(entry.getKey())) {
                    continue;
                }
                File taleFile = new File(new File(tynanFolder, "tales"), entry.getKey() + ".yml");
                migratedFiles.add(taleFile);
                writeTynanFragment(taleFile,
                        Map.of("tales", entry.getValue()));
            }
            Files.delete(legacyFile.toPath());
            logger.get().info("Split legacy Tynan art-gen.yml into the lang/tynan YAML files.");
        } catch (Exception exception) {
            for (File migratedFile : migratedFiles) {
                try {
                    Files.deleteIfExists(migratedFile.toPath());
                } catch (IOException cleanupException) {
                    logger.get().warning("Could not remove partial Tynan migration file "
                            + migratedFile.getAbsolutePath() + ": " + cleanupException.getMessage());
                }
            }
            logger.get().warning("Could not split legacy Tynan art-gen.yml: " + exception.getMessage());
        }
    }

    private boolean hasSplitTynanData(File tynanFolder) {
        if (hasLanguageTynanData(tynanFolder)) {
            return true;
        }
        for (String fileName : List.of("core.yml", "word-pools.yml")) {
            if (new File(tynanFolder, fileName).exists()) {
                return true;
            }
        }
        File rulepackFolder = new File(tynanFolder, "rulepacks");
        File[] rulepackFiles = rulepackFolder.listFiles((directory, name) -> name.endsWith(".yml"));
        if (rulepackFiles != null && rulepackFiles.length > 0) {
            return true;
        }
        File talesFolder = new File(tynanFolder, "tales");
        File[] taleFiles = talesFolder.listFiles((directory, name) -> name.endsWith(".yml"));
        return taleFiles != null && taleFiles.length > 0;
    }

    private void migrateLegacyTynanRulepacks() {
        File tynanFolder = new File(dataFolder.get(), "lang/tynan");
        File legacyFile = new File(tynanFolder, "rulepacks.yml");
        File rulepackFolder = new File(tynanFolder, "rulepacks");
        if (!legacyFile.exists() || hasSplitTynanRulepacks(rulepackFolder)) {
            return;
        }

        List<File> migratedFiles = new ArrayList<>();
        try {
            FileConfiguration legacy = new YamlConfiguration();
            legacy.load(legacyFile);
            Map<String, Map<String, Object>> grouped =
                    groupTynanRulepacks(legacy.getConfigurationSection("rulepacks"));
            for (Map.Entry<String, Map<String, Object>> entry : grouped.entrySet()) {
                File target = new File(rulepackFolder, entry.getKey() + ".yml");
                migratedFiles.add(target);
                writeTynanFragment(target, Map.of("rulepacks", entry.getValue()));
            }
            Files.delete(legacyFile.toPath());
            logger.get().info("Split legacy Tynan rulepacks.yml into categorized rule files.");
        } catch (Exception exception) {
            for (File migratedFile : migratedFiles) {
                try {
                    Files.deleteIfExists(migratedFile.toPath());
                } catch (IOException cleanupException) {
                    logger.get().warning("Could not remove partial Tynan rule migration file "
                            + migratedFile.getAbsolutePath() + ": " + cleanupException.getMessage());
                }
            }
            logger.get().warning("Could not split legacy Tynan rulepacks.yml: " + exception.getMessage());
        }
    }

    private boolean hasSplitTynanRulepacks(File rulepackFolder) {
        File tynanFolder = rulepackFolder.getParentFile();
        if (tynanFolder != null && hasLanguageTynanData(tynanFolder)) {
            return true;
        }
        File[] files = rulepackFolder.listFiles((directory, name) -> name.endsWith(".yml"));
        return files != null && files.length > 0;
    }

    private Map<String, Map<String, Object>> groupTynanRulepacks(ConfigurationSection section) {
        if (section == null) {
            return new LinkedHashMap<>();
        }
        Map<String, Object> packs = new LinkedHashMap<>();
        for (String packId : section.getKeys(false)) {
            packs.put(packId, copyYamlValue(section.get(packId)));
        }
        return groupTynanRulepacks(packs);
    }

    private Map<String, Map<String, Object>> groupTynanRulepacks(Map<String, Object> packs) {
        Map<String, Map<String, Object>> grouped = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : packs.entrySet()) {
            String packId = entry.getKey();
            String category = packId.startsWith("Namer")
                    ? "naming" : packId.startsWith("ArtDescription_") ? "carriers" : "base";
            Map<String, Object> categoryPacks = grouped.computeIfAbsent(
                    category, ignored -> new LinkedHashMap<>());
            categoryPacks.put(packId, entry.getValue());
        }
        return grouped;
    }

    private Object copyYamlValue(Object value) {
        if (value instanceof org.bukkit.configuration.ConfigurationSection section) {
            Map<String, Object> copied = new LinkedHashMap<>();
            for (String key : section.getKeys(false)) {
                copied.put(key, copyYamlValue(section.get(key)));
            }
            return copied;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copied = new LinkedHashMap<>();
            map.forEach((key, item) -> copied.put(String.valueOf(key), copyYamlValue(item)));
            return copied;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(this::copyYamlValue).toList();
        }
        return value;
    }

    private void writeTynanFragment(File file, Map<String, Object> values) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create " + parent.getAbsolutePath());
        }
        FileConfiguration fragment = new YamlConfiguration();
        values.forEach(fragment::set);
        fragment.save(file);
    }

    void save(FileConfiguration configuration, File file) {
        if (configuration == null || file == null) {
            return;
        }

        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("Could not create " + parent.getAbsolutePath());
            }
            configuration.save(file);
        } catch (Exception e) {
            logger.get().warning("Failed to save configuration " + file.getName() + ": " + e.getMessage());
        }
    }

    private void migrateLegacyLocales() {
        File langFolder = new File(dataFolder.get(), "lang");
        if (!langFolder.exists() && !langFolder.mkdirs()) {
            logger.get().warning("Failed to create lang folder: " + langFolder.getAbsolutePath());
            return;
        }

        for (String locale : List.of("en", "zh_cn")) {
            File targetFile = new File(new File(langFolder, locale), "messages.yml");
            File flatFile = new File(langFolder, "messages_" + locale + ".yml");
            File rootFile = new File(dataFolder.get(), "messages_" + locale + ".yml");
            File source = flatFile.exists() ? flatFile : rootFile;
            if (!source.exists() || targetFile.exists()) {
                continue;
            }

            try {
                Files.createDirectories(targetFile.toPath().getParent());
                Files.move(source.toPath(), targetFile.toPath());
                logger.get().info("Moved legacy locale file " + source.getName()
                        + " to lang/" + locale + "/messages.yml.");
            } catch (IOException exception) {
                logger.get().warning("Failed to migrate locale file " + source.getName()
                        + ": " + exception.getMessage());
            }
        }
    }
}
