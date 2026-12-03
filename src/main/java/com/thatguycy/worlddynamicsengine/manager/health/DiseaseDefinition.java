package com.thatguycy.worlddynamicsengine.manager.health;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 保存单项疾病的本地化名称、数值增长规则和严重度分期。 */
public record DiseaseDefinition(
        String id,
        Map<String, String> names,
        double initialSeverity,
        double initialImmunity,
        double severityGrowthPerMinute,
        double immunityGrowthPerMinute,
        double maximumTreatmentEfficiency,
        boolean enabled,
        List<Stage> stages) {

    public DiseaseDefinition {
        id = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
        names = names == null ? Map.of() : Map.copyOf(names);
        stages = stages == null ? List.of()
                : stages.stream().sorted((first, second) ->
                        Double.compare(first.minimumSeverity(), second.minimumSeverity())).toList();
        initialSeverity = percentage(initialSeverity);
        initialImmunity = percentage(initialImmunity);
        severityGrowthPerMinute = nonNegative(severityGrowthPerMinute);
        immunityGrowthPerMinute = nonNegative(immunityGrowthPerMinute);
        maximumTreatmentEfficiency = percentage(maximumTreatmentEfficiency);
    }

    public String displayName(String locale) {
        return localized(names, locale, id);
    }

    public String stageName(double severity, String locale) {
        return stages.stream()
                .filter(stage -> stage.contains(severity))
                .findFirst()
                .map(stage -> localized(stage.names(), locale, stage.id()))
                .orElse("en".equals(language(locale)) ? "Unstaged" : "未分期");
    }

    private static String localized(Map<String, String> values, String locale, String fallback) {
        String language = language(locale);
        String value = values.get(language);
        if (value == null || value.isBlank()) value = values.get("zh_cn");
        if (value == null || value.isBlank()) value = values.get("en");
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String language(String locale) {
        return locale != null && locale.toLowerCase(Locale.ROOT).startsWith("en") ? "en" : "zh_cn";
    }

    private static double percentage(double value) {
        if (!Double.isFinite(value)) return 0.0D;
        return Math.max(0.0D, Math.min(100.0D, value));
    }

    private static double nonNegative(double value) {
        return Double.isFinite(value) ? Math.max(0.0D, value) : 0.0D;
    }

    /** 表示一个左闭右闭的严重度区间。 */
    public record Stage(String id, Map<String, String> names,
                        double minimumSeverity, double maximumSeverity) {
        public Stage {
            id = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
            names = names == null ? Map.of() : Map.copyOf(names);
            minimumSeverity = percentage(minimumSeverity);
            maximumSeverity = percentage(maximumSeverity);
        }

        public boolean contains(double severity) {
            return Double.isFinite(severity)
                    && severity >= minimumSeverity && severity <= maximumSeverity;
        }
    }
}
