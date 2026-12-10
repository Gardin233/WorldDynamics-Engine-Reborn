package com.thatguycy.worlddynamicsengine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.mockbukkit.mockbukkit.MockBukkit;

/** 加载分类存放的内置 YAML，并构建供管理器使用的运行时聚合视图。 */
public final class ConfigTestFixtures {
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

    private ConfigTestFixtures() {}

    public static YamlConfiguration loadEvents() throws IOException {
        boolean startedMockServer = Bukkit.getServer() == null;
        if (startedMockServer) MockBukkit.mock();
        try {
            YamlConfiguration aggregate = new YamlConfiguration();
            mergeDirectory(aggregate, Path.of("src/main/resources/config/events"));
            return aggregate;
        } finally {
            if (startedMockServer) MockBukkit.unmock();
        }
    }

    public static YamlConfiguration loadCulture() throws IOException {
        Path root = Path.of("src/main/resources/config/culture");
        YamlConfiguration aggregate = loadStrict(root.resolve("settings.yml"));
        loadRegistry(aggregate, "memes", root.resolve("memes"));
        loadRegistry(aggregate, "doctrines", root.resolve("doctrines"));
        loadRegistry(aggregate, "goldenBullTypes", root.resolve("golden-bulls"));
        loadMoodEffects(aggregate, "inspiration", root.resolve("inspirations"),
                INSPIRATION_CONFIG_KEYS);
        loadMoodEffects(aggregate, "collapse", root.resolve("collapses"), COLLAPSE_CONFIG_KEYS);
        return aggregate;
    }

    private static void loadMoodEffects(YamlConfiguration aggregate, String type, Path directory,
                                        Map<String, String> configKeys) throws IOException {
        for (Map.Entry<String, String> entry : configKeys.entrySet()) {
            YamlConfiguration effect = loadStrict(directory.resolve(entry.getKey() + ".yml"));
            for (String key : effect.getKeys(false)) {
                if (!"id".equals(key)) {
                    aggregate.set("mood." + type + ".effects." + entry.getValue() + "." + key,
                            copyValue(effect.get(key)));
                }
            }
        }
    }

    private static void mergeDirectory(YamlConfiguration aggregate, Path directory) throws IOException {
        try (var paths = Files.walk(directory)) {
            for (Path path : paths.filter(Files::isRegularFile)
                    .filter(file -> file.toString().endsWith(".yml")).sorted().toList()) {
                YamlConfiguration fragment = YamlConfiguration.loadConfiguration(path.toFile());
                for (String key : fragment.getKeys(true)) {
                    if (!fragment.isConfigurationSection(key)) {
                        aggregate.set(key, fragment.get(key));
                    }
                }
            }
        }
    }

    private static void loadRegistry(YamlConfiguration aggregate, String type, Path directory)
            throws IOException {
        try (var paths = Files.walk(directory)) {
            for (Path path : paths.filter(Files::isRegularFile)
                    .filter(file -> file.toString().endsWith(".yml")).sorted().toList()) {
                YamlConfiguration entry = loadStrict(path);
                String id = entry.getString("id");
                if (id == null || id.isBlank()) continue;
                Map<String, Object> values = new LinkedHashMap<>();
                entry.getValues(false).forEach((key, value) -> values.put(key, copyValue(value)));
                values.remove("id");
                setValues(aggregate, type + ".registry." + id, values);
            }
        }
    }

    private static void setValues(YamlConfiguration aggregate, String path, Map<String, Object> values) {
        values.forEach((key, value) -> {
            if (value instanceof Map<?, ?> nested) {
                Map<String, Object> copied = new LinkedHashMap<>();
                nested.forEach((nestedKey, nestedValue) ->
                        copied.put(String.valueOf(nestedKey), copyValue(nestedValue)));
                setValues(aggregate, path + "." + key, copied);
            } else {
                aggregate.set(path + "." + key, value);
            }
        });
    }

    private static Object copyValue(Object value) {
        if (value instanceof ConfigurationSection section) {
            Map<String, Object> copied = new LinkedHashMap<>();
            section.getValues(false).forEach((key, nested) -> copied.put(key, copyValue(nested)));
            return copied;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copied = new LinkedHashMap<>();
            map.forEach((key, nested) -> copied.put(String.valueOf(key), copyValue(nested)));
            return copied;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(ConfigTestFixtures::copyValue).toList();
        }
        return value;
    }

    private static YamlConfiguration loadStrict(Path path) throws IOException {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.load(path.toFile());
        } catch (InvalidConfigurationException exception) {
            throw new IOException("Invalid YAML in " + path, exception);
        }
        return config;
    }
}
