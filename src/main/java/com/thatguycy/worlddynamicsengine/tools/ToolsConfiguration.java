package com.thatguycy.worlddynamicsengine.tools;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import org.bukkit.configuration.file.FileConfiguration;

/** Typed view of the player-facing configuration values stored in config/tools.yml. */
public final class ToolsConfiguration {
    private static final String TOWN_SPAWN_PATH = "town-spawn.require-prior-visit";
    private static final String FILTER_ENABLED_PATH = "enchantment-book-filter.enabled";
    private static final String BLOCKED_ENCHANTMENTS_PATH =
            "enchantment-book-filter.blocked-enchantments";
    private static final Set<String> DEFAULT_BLOCKED_ENCHANTMENTS = Set.of("minecraft:mending");
    private static final ToolsConfiguration DEFAULTS =
            new ToolsConfiguration(true, false, DEFAULT_BLOCKED_ENCHANTMENTS);

    private final boolean townSpawnRequiresPriorVisit;
    private final boolean enchantmentBookFilterEnabled;
    private final Set<String> blockedEnchantments;

    private ToolsConfiguration(boolean townSpawnRequiresPriorVisit,
                               boolean enchantmentBookFilterEnabled,
                               Set<String> blockedEnchantments) {
        this.townSpawnRequiresPriorVisit = townSpawnRequiresPriorVisit;
        this.enchantmentBookFilterEnabled = enchantmentBookFilterEnabled;
        this.blockedEnchantments = Set.copyOf(blockedEnchantments);
    }

    public boolean townSpawnRequiresPriorVisit() {
        return townSpawnRequiresPriorVisit;
    }

    public boolean enchantmentBookFilterEnabled() {
        return enchantmentBookFilterEnabled;
    }

    public Set<String> blockedEnchantments() {
        return blockedEnchantments;
    }

    public static ToolsConfiguration load(FileConfiguration config) {
        if (config == null) return DEFAULTS;
        Set<String> blocked = new LinkedHashSet<>();
        if (config.contains(BLOCKED_ENCHANTMENTS_PATH)) {
            for (String enchantment : config.getStringList(BLOCKED_ENCHANTMENTS_PATH)) {
                String normalized = normalizeEnchantmentId(enchantment);
                if (!normalized.isBlank()) blocked.add(normalized);
            }
        } else {
            blocked.addAll(DEFAULT_BLOCKED_ENCHANTMENTS);
        }
        return new ToolsConfiguration(
                config.getBoolean(TOWN_SPAWN_PATH, DEFAULTS.townSpawnRequiresPriorVisit),
                config.getBoolean(FILTER_ENABLED_PATH, DEFAULTS.enchantmentBookFilterEnabled),
                blocked);
    }

    public static String normalizeEnchantmentId(String value) {
        if (value == null || value.isBlank()) return "";
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.contains(":") ? normalized : "minecraft:" + normalized;
    }
}
