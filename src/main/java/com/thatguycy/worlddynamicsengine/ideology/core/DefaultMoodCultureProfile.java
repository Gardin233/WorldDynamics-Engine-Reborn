package com.thatguycy.worlddynamicsengine.ideology.core;

import com.thatguycy.worlddynamicsengine.model.IdeologyDoctrineDefinition;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** 构建仅含戒律且不持久化的“普世价值”心情评估档案。 */
public final class DefaultMoodCultureProfile {
    private static final String CONFIG_PATH = "mood.defaultCulture";
    private static final List<String> NO_MEMES = List.of();

    private DefaultMoodCultureProfile() {}

    public static boolean isEnabled(FileConfiguration config) {
        return config != null && config.getBoolean(CONFIG_PATH + ".enabled", true);
    }

    public static Map<String, String> doctrineAttitudes(FileConfiguration config,
                                                        Collection<IdeologyDoctrineDefinition> doctrines) {
        if (!isEnabled(config) || doctrines == null || doctrines.isEmpty()) return Map.of();

        Map<String, IdeologyDoctrineDefinition> definitions = new LinkedHashMap<>();
        Map<String, String> result = new LinkedHashMap<>();
        for (IdeologyDoctrineDefinition doctrine : doctrines) {
            if (doctrine == null) continue;
            definitions.put(doctrine.getId(), doctrine);
            String neutral = neutralAttitude(doctrine);
            if (neutral == null && doctrine.getAttitudes().values().stream()
                    .anyMatch(attitude -> !attitude.getRequiredMemeId().isBlank())) {
                neutral = doctrine.getDefaultAttitudeId();
            }
            if (neutral != null && DoctrineAttitudePolicy.canUse(doctrine, neutral, NO_MEMES)) {
                result.put(doctrine.getId(), neutral);
            }
        }

        ConfigurationSection overrides = config.getConfigurationSection(CONFIG_PATH + ".doctrineAttitudes");
        if (overrides == null) return Map.copyOf(result);
        for (String configuredId : overrides.getKeys(false)) {
            IdeologyDoctrineDefinition doctrine = resolveDoctrine(configuredId, definitions);
            if (doctrine == null) continue;
            String configuredAttitude = overrides.getString(configuredId);
            if (configuredAttitude == null || configuredAttitude.isBlank()) {
                result.remove(doctrine.getId());
                continue;
            }
            String attitude = DoctrineAttitudePolicy.normalizeAttitudeId(doctrine.getId(), configuredAttitude);
            if (attitude != null && doctrine.getAttitude(attitude) != null
                    && DoctrineAttitudePolicy.canUse(doctrine, attitude, NO_MEMES)) {
                result.put(doctrine.getId(), attitude);
            }
        }
        return Map.copyOf(result);
    }

    private static String neutralAttitude(IdeologyDoctrineDefinition doctrine) {
        for (String candidate : List.of("neutral", "none", "unrestricted", "indifferent")) {
            String id = doctrine.getId() + "/" + candidate;
            if (doctrine.getAttitude(id) != null) return id;
        }
        return null;
    }

    private static IdeologyDoctrineDefinition resolveDoctrine(
            String configuredId, Map<String, IdeologyDoctrineDefinition> definitions) {
        if (configuredId == null || configuredId.isBlank()) return null;
        String normalized = configuredId.trim().toLowerCase(Locale.ROOT);
        IdeologyDoctrineDefinition exact = definitions.get(normalized);
        if (exact != null) return exact;
        String localId = normalized.contains("/")
                ? normalized.substring(normalized.lastIndexOf('/') + 1) : normalized;
        IdeologyDoctrineDefinition match = null;
        for (IdeologyDoctrineDefinition doctrine : definitions.values()) {
            if (!doctrine.getId().endsWith("/" + localId)) continue;
            if (match != null) return null;
            match = doctrine;
        }
        return match;
    }
}
