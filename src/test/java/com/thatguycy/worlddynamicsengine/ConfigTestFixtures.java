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

/** Loads categorized bundled YAML as the runtime aggregate views used by managers. */
public final class ConfigTestFixtures {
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
        return aggregate;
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
