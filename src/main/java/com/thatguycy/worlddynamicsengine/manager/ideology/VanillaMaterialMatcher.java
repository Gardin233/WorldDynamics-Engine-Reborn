package com.thatguycy.worlddynamicsengine.manager.ideology;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.Material;

/** Expands exact names and case-insensitive glob patterns against vanilla materials. */
final class VanillaMaterialMatcher {
    private VanillaMaterialMatcher() {
    }

    static Set<Material> expand(String pattern, Predicate<Material> include) {
        if (pattern == null || pattern.isBlank()) {
            return Set.of();
        }
        String normalized = pattern.trim().toUpperCase(Locale.ROOT);
        EnumSet<Material> matches = EnumSet.noneOf(Material.class);
        if (normalized.indexOf('*') >= 0 || normalized.indexOf('?') >= 0) {
            for (Material material : Material.values()) {
                if (matchesGlob(material.name(), normalized) && include.test(material)) {
                    matches.add(material);
                }
            }
        } else {
            Material material = Material.matchMaterial(pattern.trim());
            if (material != null && include.test(material)) {
                matches.add(material);
            }
        }
        return matches.isEmpty() ? Set.of() : Collections.unmodifiableSet(matches);
    }

    static boolean matchesGlob(String value, String pattern) {
        int valueIndex = 0;
        int patternIndex = 0;
        int lastStar = -1;
        int starMatchIndex = 0;
        while (valueIndex < value.length()) {
            if (patternIndex < pattern.length()
                    && (pattern.charAt(patternIndex) == '?'
                    || pattern.charAt(patternIndex) == value.charAt(valueIndex))) {
                valueIndex++;
                patternIndex++;
            } else if (patternIndex < pattern.length() && pattern.charAt(patternIndex) == '*') {
                lastStar = patternIndex++;
                starMatchIndex = valueIndex;
            } else if (lastStar >= 0) {
                patternIndex = lastStar + 1;
                valueIndex = ++starMatchIndex;
            } else {
                return false;
            }
        }
        while (patternIndex < pattern.length() && pattern.charAt(patternIndex) == '*') {
            patternIndex++;
        }
        return patternIndex == pattern.length();
    }
}
