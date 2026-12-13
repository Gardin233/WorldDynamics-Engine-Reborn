package com.thatguycy.worlddynamicsengine.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;

/** Serializable snapshot of a vanilla banner's base color and ordered patterns. */
public final class BannerDesign {
    public static final int MAX_PATTERNS = 6;

    private final DyeColor baseColor;
    private final List<Layer> patterns;

    private BannerDesign(DyeColor baseColor, List<Layer> patterns) {
        this.baseColor = baseColor;
        this.patterns = List.copyOf(patterns);
    }

    public static boolean isBannerItem(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        String material = item.getType().name();
        return material.endsWith("_BANNER") && !material.endsWith("_WALL_BANNER");
    }

    public static BannerDesign capture(ItemStack item) {
        if (!isBannerItem(item)) {
            throw new IllegalArgumentException("Item is not a banner.");
        }
        if (!(item.getItemMeta() instanceof BannerMeta meta)) {
            throw new IllegalArgumentException("Banner item metadata is unavailable.");
        }

        String material = item.getType().name();
        String colorName = material.substring(0, material.length() - "_BANNER".length());
        DyeColor baseColor;
        try {
            baseColor = DyeColor.valueOf(colorName);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Banner base color is invalid.", exception);
        }

        List<Pattern> itemPatterns = meta.getPatterns();
        if (itemPatterns.size() > MAX_PATTERNS) {
            throw new PatternLimitException();
        }
        List<Layer> layers = itemPatterns.stream()
                .map(pattern -> new Layer(pattern.getColor(),
                        Registry.BANNER_PATTERN.getKey(pattern.getPattern()).toString()))
                .toList();
        return new BannerDesign(baseColor, layers);
    }

    public static BannerDesign fromMap(Object raw) {
        if (!(raw instanceof Map<?, ?> map)) {
            return null;
        }
        Object rawColor = map.get("baseColor");
        Object rawPatterns = map.get("patterns");
        if (!(rawColor instanceof String colorName) || !(rawPatterns instanceof List<?> entries)
                || entries.size() > MAX_PATTERNS) {
            return null;
        }

        try {
            DyeColor color = DyeColor.valueOf(colorName);
            List<Layer> layers = new ArrayList<>();
            for (Object entry : entries) {
                if (!(entry instanceof Map<?, ?> pattern)
                        || !(pattern.get("color") instanceof String patternColor)
                        || !(pattern.get("type") instanceof String patternType)) {
                    return null;
                }
                DyeColor dye = DyeColor.valueOf(patternColor);
                PatternType type = resolvePatternType(patternType);
                if (type == null) {
                    return null;
                }
                layers.add(new Layer(dye, Registry.BANNER_PATTERN.getKey(type).toString()));
            }
            return new BannerDesign(color, layers);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    public Map<String, Object> toMap() {
        Map<String, Object> serialized = new LinkedHashMap<>();
        serialized.put("baseColor", baseColor.name());
        List<Map<String, String>> serializedPatterns = new ArrayList<>();
        for (Layer layer : patterns) {
            Map<String, String> pattern = new LinkedHashMap<>();
            pattern.put("color", layer.color().name());
            pattern.put("type", layer.patternType());
            serializedPatterns.add(pattern);
        }
        serialized.put("patterns", serializedPatterns);
        return serialized;
    }

    public ItemStack toItemStack() {
        ItemStack item = new ItemStack(Material.valueOf(baseColor.name() + "_BANNER"));
        if (!(item.getItemMeta() instanceof BannerMeta meta)) {
            return item;
        }
        for (Layer layer : patterns) {
            PatternType type = resolvePatternType(layer.patternType());
            if (type != null) {
                meta.addPattern(new Pattern(layer.color(), type));
            }
        }
        item.setItemMeta(meta);
        return item;
    }

    public DyeColor baseColor() {
        return baseColor;
    }

    public int patternCount() {
        return patterns.size();
    }

    public String summary() {
        return baseColor.name() + " / " + patterns.size();
    }

    private static PatternType resolvePatternType(String key) {
        NamespacedKey namespacedKey = NamespacedKey.fromString(key);
        return namespacedKey == null ? null : Registry.BANNER_PATTERN.get(namespacedKey);
    }

    public static final class PatternLimitException extends IllegalArgumentException {
        private PatternLimitException() {
            super("Banner has too many patterns.");
        }
    }

    private record Layer(DyeColor color, String patternType) {}
}
