package com.thatguycy.worlddynamicsengine.events;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

/** Matches random-text reward items to their Tynan weapon carrier. */
final class RandomTextWeaponClassifier {
    static final String MELEE_CARRIER_ID = "weapon_melee";
    static final String RANGED_CARRIER_ID = "weapon_gun";

    private RandomTextWeaponClassifier() {
    }

    static String carrierId(Material material, String craftEngineItemId,
                            ConfigurationSection configuration) {
        if (configuration == null || !configuration.getBoolean("enabled", true)) {
            return null;
        }

        String materialName = material == null ? null : material.name();
        if (matchesCategory(configuration.getConfigurationSection("melee"),
                materialName, craftEngineItemId)) {
            return MELEE_CARRIER_ID;
        }
        if (matchesCategory(configuration.getConfigurationSection("ranged"),
                materialName, craftEngineItemId)) {
            return RANGED_CARRIER_ID;
        }
        return null;
    }

    private static boolean matchesCategory(ConfigurationSection category,
                                           String materialName, String craftEngineItemId) {
        if (category == null) {
            return false;
        }
        return matchesAny(materialName, category.getStringList("materials"))
                || matchesAny(craftEngineItemId, category.getStringList("craft-engine-items"));
    }

    private static boolean matchesAny(String value, Iterable<String> patterns) {
        if (value == null || value.isBlank() || patterns == null) {
            return false;
        }
        for (String pattern : patterns) {
            if (RandomTextRewardPool.matchesPattern(value, pattern)) {
                return true;
            }
        }
        return false;
    }
}
