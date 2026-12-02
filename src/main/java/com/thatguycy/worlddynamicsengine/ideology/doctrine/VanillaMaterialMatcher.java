package com.thatguycy.worlddynamicsengine.ideology.doctrine;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.Material;

/**
 * 将配置中的原版材料名称和通配符表达式展开为材料集合。
 *
 * <p>支持精确材料名以及 {@code *}、{@code ?} 通配符；匹配时不区分大小写，
 * 并允许调用方通过谓词过滤结果。</p>
 */
public final class VanillaMaterialMatcher {
    /** 禁止实例化；本类仅提供静态匹配工具。 */
    private VanillaMaterialMatcher() {
    }

    /**
     * 将精确名称或通配符表达式展开为符合条件的原版材料。
     *
     * @param pattern 材料名称或通配符表达式；为空时返回空集合
     * @param include 用于筛选材料的谓词
     * @return 匹配到的不可变材料集合
     */
    public static Set<Material> expand(String pattern, Predicate<Material> include) {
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

    /**
     * 使用 {@code *} 匹配任意长度字符、使用 {@code ?} 匹配单个字符。
     *
     * @param value 待匹配的材料名称
     * @param pattern 通配符表达式
     * @return 整个名称均符合表达式时返回 {@code true}
     */
    public static boolean matchesGlob(String value, String pattern) {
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
