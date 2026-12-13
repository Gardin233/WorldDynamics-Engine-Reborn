package com.thatguycy.worlddynamicsengine.manager;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/** Loads shared guild settings and merges one YAML file per guild type. */
final class GuildConfigurationLoader {
    private static final String ROOT_PATH = "config/guilds.yml";
    private static final List<String> BUILT_IN_TYPES = List.of(
            "farmers", "mercenaries", "lumberjacks", "fishers", "miners", "general");

    private GuildConfigurationLoader() {}

    static FileConfiguration load(File dataFolder, Function<String, InputStream> resourceProvider,
                                 Consumer<String> warning) {
        File rootFile = new File(dataFolder, ROOT_PATH);
        boolean changed = ensureResource(rootFile, ROOT_PATH, resourceProvider, warning);
        FileConfiguration rootConfig = YamlConfiguration.loadConfiguration(rootFile);
        changed |= GuildManager.migrateLegacyProgressionConfiguration(rootConfig);

        Set<String> typeIds = new LinkedHashSet<>(BUILT_IN_TYPES);
        ConfigurationSection legacyTypeSection = rootConfig.getConfigurationSection("types");
        YamlConfiguration legacyTypes = new YamlConfiguration();
        boolean legacyTypesAreMigratable = legacyTypeSection == null
                || legacyTypeSection.getKeys(false).stream().allMatch(GuildConfigurationLoader::isSafeTypeId);
        if (legacyTypeSection != null) {
            copyLeaves(legacyTypeSection, legacyTypes, "types");
            legacyTypeSection.getKeys(false).stream()
                    .filter(GuildConfigurationLoader::isSafeTypeId)
                    .forEach(typeIds::add);
        }
        File typeDirectory = new File(dataFolder, "config/guilds");
        File[] existingFiles = typeDirectory.listFiles((directory, name) ->
                name.endsWith(".yml") && isSafeTypeId(name.substring(0, name.length() - 4)));
        if (existingFiles != null) {
            for (File file : existingFiles) {
                typeIds.add(file.getName().substring(0, file.getName().length() - 4));
            }
        }

        if (mergeResourceDefaults(rootConfig, ROOT_PATH, resourceProvider)) changed = true;
        rootConfig.set("types", null);
        FileConfiguration aggregate = new YamlConfiguration();
        copyLeaves(rootConfig, aggregate, "");

        boolean migrationSucceeded = true;
        for (String typeId : typeIds) {
            String resourcePath = "config/guilds/" + typeId + ".yml";
            File typeFile = new File(typeDirectory, typeId + ".yml");
            boolean existedBeforeLoad = typeFile.isFile();
            boolean typeChanged = ensureResource(typeFile, resourcePath, resourceProvider, warning);
            YamlConfiguration typeConfig = YamlConfiguration.loadConfiguration(typeFile);
            Set<String> explicitTypePaths = leafPaths(typeConfig);
            typeChanged |= mergeResourceDefaults(typeConfig, resourcePath, resourceProvider);

            ConfigurationSection legacyType = legacyTypes.getConfigurationSection("types." + typeId);
            if (legacyType != null) {
                FileConfiguration legacyFragment = new YamlConfiguration();
                copyLeaves(legacyType, legacyFragment, "types." + typeId);
                GuildManager.migrateLegacyProgressionConfiguration(legacyFragment);
                ConfigurationSection normalizedLegacy = legacyFragment.getConfigurationSection("types");
                if (normalizedLegacy != null) {
                    ConfigurationSection normalizedType = normalizedLegacy.getConfigurationSection(typeId);
                    if (normalizedType != null) {
                        boolean merged = mergeLegacyLeaves(normalizedType, typeConfig,
                                !existedBeforeLoad, explicitTypePaths);
                        typeChanged |= merged;
                    }
                }
            }

            typeChanged |= migrateLegacyProgressionInType(typeId, typeConfig);
            mergeIntoAggregate(typeConfig, aggregate, "types." + typeId);
            if (typeChanged) {
                try {
                    typeConfig.save(typeFile);
                } catch (IOException exception) {
                    migrationSucceeded = false;
                    warning.accept("Could not save guild type config " + typeFile.getPath()
                            + ": " + exception.getMessage());
                }
            }
        }

        if (legacyTypeSection != null) changed = true;
        if (legacyTypeSection != null && !legacyTypesAreMigratable) {
            warning.accept("Guild config contains an invalid type id; keeping the legacy types section.");
        }
        if (changed && (legacyTypeSection == null || (migrationSucceeded && legacyTypesAreMigratable))) {
            try {
                rootConfig.save(rootFile);
            } catch (IOException exception) {
                warning.accept("Could not save guild config " + rootFile.getPath()
                        + ": " + exception.getMessage());
            }
        }
        return aggregate;
    }

    private static boolean migrateLegacyProgressionInType(String typeId, FileConfiguration typeConfig) {
        FileConfiguration wrapped = new YamlConfiguration();
        copyLeaves(typeConfig, wrapped, "types." + typeId);
        if (!GuildManager.migrateLegacyProgressionConfiguration(wrapped)) return false;
        ConfigurationSection types = wrapped.getConfigurationSection("types");
        ConfigurationSection migratedType = types == null ? null : types.getConfigurationSection(typeId);
        if (migratedType == null) return false;
        boolean changed = mergeLeaves(migratedType, typeConfig, true);
        for (String legacyKey : List.of("technology", "ai-technology-points")) {
            if (typeConfig.contains(legacyKey)) {
                typeConfig.set(legacyKey, null);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean mergeResourceDefaults(FileConfiguration config, String resourcePath,
                                                 Function<String, InputStream> resourceProvider) {
        try (InputStream stream = resourceProvider.apply(resourcePath)) {
            if (stream == null) return false;
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
            boolean missingDefaults = hasMissingLeaves(defaults, config);
            config.setDefaults(defaults);
            config.options().copyDefaults(true);
            return missingDefaults;
        } catch (IOException exception) {
            return false;
        }
    }

    private static boolean hasMissingLeaves(ConfigurationSection source, FileConfiguration target) {
        for (String path : source.getKeys(true)) {
            if (!source.isConfigurationSection(path) && !target.contains(path)) return true;
        }
        return false;
    }

    private static boolean mergeLeaves(ConfigurationSection source, FileConfiguration target,
                                       boolean overwrite) {
        boolean changed = false;
        for (String path : source.getKeys(true)) {
            if (source.isConfigurationSection(path)) continue;
            if (!overwrite && target.contains(path)) continue;
            Object value = source.get(path);
            if (value == null) continue;
            target.set(path, value);
            changed = true;
        }
        return changed;
    }

    private static boolean mergeLegacyLeaves(ConfigurationSection source, FileConfiguration target,
                                              boolean overwrite, Set<String> protectedPaths) {
        boolean changed = false;
        for (String path : source.getKeys(true)) {
            if (source.isConfigurationSection(path)) continue;
            if (!overwrite && protectedPaths.contains(path)) continue;
            Object value = source.get(path);
            if (value == null) continue;
            target.set(path, value);
            changed = true;
        }
        return changed;
    }

    private static Set<String> leafPaths(ConfigurationSection section) {
        Set<String> paths = new LinkedHashSet<>();
        for (String path : section.getKeys(true)) {
            if (!section.isConfigurationSection(path)) paths.add(path);
        }
        return paths;
    }

    private static void copyLeaves(ConfigurationSection source, FileConfiguration target, String prefix) {
        for (String path : source.getKeys(true)) {
            if (source.isConfigurationSection(path)) continue;
            String targetPath = prefix.isBlank() ? path : prefix + "." + path;
            target.set(targetPath, source.get(path));
        }
    }

    private static void mergeIntoAggregate(FileConfiguration fragment, FileConfiguration aggregate,
                                           String prefix) {
        for (String path : fragment.getKeys(true)) {
            if (fragment.isConfigurationSection(path)) continue;
            aggregate.set(prefix + "." + path, fragment.get(path));
        }
    }

    private static boolean ensureResource(File target, String resourcePath,
                                          Function<String, InputStream> resourceProvider,
                                          Consumer<String> warning) {
        if (target.isFile()) return false;
        try (InputStream stream = resourceProvider.apply(resourcePath)) {
            if (stream == null) return false;
            File parent = target.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                warning.accept("Could not create guild config folder " + parent.getPath());
                return false;
            }
            Files.copy(stream, target.toPath());
            return true;
        } catch (IOException exception) {
            warning.accept("Could not export guild config " + resourcePath + ": " + exception.getMessage());
            return false;
        }
    }

    private static boolean isSafeTypeId(String typeId) {
        return typeId != null && typeId.matches("[a-z0-9_-]+");
    }
}
