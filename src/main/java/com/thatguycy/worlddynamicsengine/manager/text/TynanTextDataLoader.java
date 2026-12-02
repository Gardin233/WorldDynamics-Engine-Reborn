package com.thatguycy.worlddynamicsengine.manager.text;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/** Combines the smaller Tynan YAML files into the in-memory data tree expected by the composer. */
final class TynanTextDataLoader {
    private static final List<String> RULEPACK_FILES = List.of(
            "rulepacks/base.yml", "rulepacks/carriers.yml", "rulepacks/naming.yml");
    private static final Set<String> SCIENCE_FICTION_TALE_IDS = Set.of(
            "launchedship", "putintocryptosleep", "endgame_shipescape",
            "enteredcryptosleep", "shippartcrash");
    private static final Set<String> SCIENCE_FICTION_PACKAGES = Set.of("biotech", "odyssey");
    private static final List<String> SCIENCE_FICTION_MARKERS = List.of(
            "space suit", "spacecraft", "spaceship", "space station", "power armor",
            "starship", "interstellar", "hyperdrive", "cryptosleep", "cryosleep",
            "mechanoid", "machine persona", "archotech", "android", "robot",
            "cyber", "cyborg", "mecha", "drone", "laser", "plasma", "quantum",
            "genetic", "prosthetic", "bionic", "hologram", "stasis", "orbital",
            "coolant", "black hole", "warp drive", "teleporter", "replicator",
            "nanotech", "persona core", "plasteel",
            "太空", "飞船", "星际", "外星", "星球", "机械族", "机器人",
            "机械人", "机械虫", "机仆", "机甲", "仿生", "赛博", "航天",
            "量子", "黑洞", "基因", "无人机", "动力装甲", "激光", "导弹",
            "核弹", "机械液", "冷却液", "折跃", "超凡智能");
    private static final List<String> TALE_FILES = createTalePaths();

    private TynanTextDataLoader() {
    }

    static String corePath(String language) {
        return languageRoot(language) + "core.yml";
    }

    static String wordPoolsPath(String language) {
        return languageRoot(language) + "word-pools.yml";
    }

    static String eventQuestsPath(String language) {
        return languageRoot(language) + "event-quests.yml";
    }

    static String calendarPath() {
        return "lang/tynan/calendar.yml";
    }

    static List<String> rulepackPaths(String language) {
        return withLanguageRoot(language, RULEPACK_FILES);
    }

    static List<String> rulepackPaths(File dataFolder, String language) {
        return withExtraFiles(dataFolder, language, "rulepacks", RULEPACK_FILES);
    }

    static List<String> talePaths(String language) {
        return withLanguageRoot(language, TALE_FILES);
    }

    static List<String> talePaths(File dataFolder, String language) {
        return withExtraFiles(dataFolder, language, "tales", TALE_FILES);
    }

    static FileConfiguration merge(FileConfiguration core, List<FileConfiguration> rulepacks,
                                   FileConfiguration wordPools, List<FileConfiguration> taleFiles) {
        return merge(core, rulepacks, wordPools,
                new YamlConfiguration(), new YamlConfiguration(), taleFiles);
    }

    static FileConfiguration merge(FileConfiguration core, List<FileConfiguration> rulepacks,
                                   FileConfiguration wordPools, FileConfiguration eventQuests,
                                   List<FileConfiguration> taleFiles) {
        return merge(core, rulepacks, wordPools,
                eventQuests, new YamlConfiguration(), taleFiles);
    }

    static FileConfiguration merge(FileConfiguration core, List<FileConfiguration> rulepacks,
                                   FileConfiguration wordPools, FileConfiguration eventQuests,
                                   FileConfiguration calendar, List<FileConfiguration> taleFiles) {
        YamlConfiguration combined = new YamlConfiguration();
        copySection(core, combined, "");
        for (FileConfiguration rulepack : rulepacks) {
            copySection(rulepack, combined, "");
        }
        copySection(wordPools, combined, "");
        copySection(eventQuests, combined, "");
        copySection(calendar, combined, "");
        List<Map<?, ?>> tales = new ArrayList<>();
        for (FileConfiguration taleFile : taleFiles) {
            tales.addAll(taleFile.getMapList("tales"));
        }
        combined.set("tales", tales);
        removeScienceFictionContent(combined);
        if (!combined.isConfigurationSection("wordPools")) {
            combined.createSection("wordPools");
        }
        return combined;
    }

    static FileConfiguration mergeEventQuests(FileConfiguration custom, FileConfiguration defaults) {
        YamlConfiguration merged = new YamlConfiguration();
        if (defaults != null) {
            copySection(defaults, merged, "");
        }
        if (custom != null) {
            copySection(custom, merged, "");
        }
        return merged;
    }

    private static void removeScienceFictionContent(ConfigurationSection section) {
        for (String key : new ArrayList<>(section.getKeys(false))) {
            Object filtered = removeScienceFictionValue(section.get(key));
            section.set(key, filtered);
        }
    }

    private static Object removeScienceFictionValue(Object value) {
        if (value instanceof ConfigurationSection section) {
            Map<String, Object> values = new LinkedHashMap<>();
            for (String key : section.getKeys(false)) {
                Object filtered = removeScienceFictionValue(section.get(key));
                if (!isScienceFictionText(key) && filtered != null) {
                    values.put(key, filtered);
                }
            }
            return values;
        }
        if (value instanceof Map<?, ?> map) {
            if (isExcludedTale(map) || hasScienceFictionLocalizedText(map)) {
                return null;
            }
            Map<String, Object> values = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                Object filtered = removeScienceFictionValue(entry.getValue());
                if (!isScienceFictionText(key) && filtered != null) {
                    values.put(key, filtered);
                }
            }
            return values;
        }
        if (value instanceof List<?> list) {
            List<Object> values = new ArrayList<>();
            for (Object entry : list) {
                Object filtered = removeScienceFictionValue(entry);
                if (filtered != null) {
                    values.add(filtered);
                }
            }
            return values;
        }
        if (value instanceof String text && isScienceFictionText(text)) {
            return null;
        }
        return value;
    }

    private static boolean isExcludedTale(Map<?, ?> tale) {
        Object id = tale.get("id");
        Object packageId = tale.get("package");
        return (id instanceof String idValue
                && SCIENCE_FICTION_TALE_IDS.contains(idValue.toLowerCase(Locale.ROOT)))
                || (packageId instanceof String packageValue
                && SCIENCE_FICTION_PACKAGES.contains(packageValue.toLowerCase(Locale.ROOT)));
    }

    private static boolean hasScienceFictionLocalizedText(Map<?, ?> value) {
        return containsScienceFictionText(value.get("zh"))
                || containsScienceFictionText(value.get("en"));
    }

    private static boolean containsScienceFictionText(Object value) {
        return value instanceof String text && isScienceFictionText(text);
    }

    private static boolean isScienceFictionText(String text) {
        String normalized = text.toLowerCase(Locale.ROOT);
        return SCIENCE_FICTION_MARKERS.stream().anyMatch(normalized::contains);
    }

    private static List<String> withLanguageRoot(String language, List<String> relativePaths) {
        String root = languageRoot(language);
        return relativePaths.stream().map(path -> root + path).toList();
    }

    private static List<String> withExtraFiles(File dataFolder, String language,
                                               String subfolder, List<String> defaults) {
        List<String> paths = new ArrayList<>(defaults);
        Set<String> known = new HashSet<>(defaults);
        File directory = new File(dataFolder, languageRoot(language) + subfolder);
        File[] files = directory.listFiles((parent, name) -> name.endsWith(".yml"));
        if (files != null) {
            Arrays.sort(files, (first, second) -> first.getName().compareTo(second.getName()));
            for (File file : files) {
                if ("tales".equals(subfolder)
                        && SCIENCE_FICTION_PACKAGES.contains(
                                file.getName().replaceFirst("(?i)\\.yml$", "").toLowerCase(Locale.ROOT))) {
                    continue;
                }
                String path = subfolder + "/" + file.getName();
                if (known.add(path)) {
                    paths.add(path);
                }
            }
        }
        return withLanguageRoot(language, paths);
    }

    private static String languageRoot(String language) {
        return "lang/tynan/" + ("en".equalsIgnoreCase(language) ? "en" : "zh") + "/";
    }

    private static List<String> createTalePaths() {
        List<String> paths = new ArrayList<>();
        for (int index = 1; index <= 9; index++) {
            paths.add("tales/core-%02d.yml".formatted(index));
        }
        paths.addAll(List.of(
                "tales/royalty.yml",
                "tales/anomaly.yml"));
        return List.copyOf(paths);
    }

    private static void copySection(ConfigurationSection source, YamlConfiguration target, String prefix) {
        for (String key : source.getKeys(false)) {
            String path = prefix.isEmpty() ? key : prefix + "." + key;
            ConfigurationSection child = source.getConfigurationSection(key);
            if (child == null) {
                target.set(path, source.get(key));
            } else {
                copySection(child, target, path);
            }
        }
    }
}
