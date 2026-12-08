package com.thatguycy.worlddynamicsengine.manager.health;

import java.util.ArrayList;
import java.util.LinkedHashMap;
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
        double severityRecoveryPerMinute,
        double maximumTreatmentEfficiency,
        double foodBonusPerHungerPoint,
        double saturationBonusPerPoint,
        double armorPenaltyPerPoint,
        double maximumHealthReductionPercentAt100Severity,
        boolean enabled,
        List<Stage> stages) {

    public DiseaseDefinition(
            String id,
            Map<String, String> names,
            double initialSeverity,
            double initialImmunity,
            double severityGrowthPerMinute,
            double immunityGrowthPerMinute,
            double severityRecoveryPerMinute,
            double maximumTreatmentEfficiency,
            double foodBonusPerHungerPoint,
            double saturationBonusPerPoint,
            double armorPenaltyPerPoint,
            boolean enabled,
            List<Stage> stages) {
        this(id, names, initialSeverity, initialImmunity, severityGrowthPerMinute,
                immunityGrowthPerMinute, severityRecoveryPerMinute, maximumTreatmentEfficiency,
                foodBonusPerHungerPoint, saturationBonusPerPoint, armorPenaltyPerPoint,
                0.0D, enabled, stages);
    }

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
        severityRecoveryPerMinute = nonNegative(severityRecoveryPerMinute);
        maximumTreatmentEfficiency = nonNegative(maximumTreatmentEfficiency);
        foodBonusPerHungerPoint = nonNegative(foodBonusPerHungerPoint);
        saturationBonusPerPoint = nonNegative(saturationBonusPerPoint);
        armorPenaltyPerPoint = nonNegative(armorPenaltyPerPoint);
        maximumHealthReductionPercentAt100Severity =
                percentage(maximumHealthReductionPercentAt100Severity);
    }

    public String displayName(String locale) {
        return localized(names, locale, id);
    }

    public String stageName(double severity, String locale) {
        return stageAt(severity)
                .map(stage -> localized(stage.names(), locale, stage.id()))
                .orElse("en".equals(language(locale)) ? "Unstaged" : "未分期");
    }

    public String stageId(double severity) {
        return stageAt(severity).map(Stage::id).orElse("unstaged");
    }

    public List<StageEffect> effectsAt(double severity) {
        Stage activeStage = stageAt(severity).orElse(null);
        if (activeStage == null) return List.of();

        Map<String, StageEffect> effects = new LinkedHashMap<>();
        for (Stage stage : stages) {
            if (stage.minimumSeverity() > activeStage.minimumSeverity()) break;
            for (StageEffect effect : stage.effects()) {
                effects.merge(effect.type(), effect,
                        (previous, current) -> current.amplifier() > previous.amplifier()
                                ? current : previous);
            }
        }
        return List.copyOf(new ArrayList<>(effects.values()));
    }

    public double maximumHealthReductionPercent(double severity) {
        return percentage(severity) / 100.0D * maximumHealthReductionPercentAt100Severity;
    }

    private java.util.Optional<Stage> stageAt(double severity) {
        return stages.stream().filter(stage -> stage.contains(severity)).findFirst();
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
                        double minimumSeverity, double maximumSeverity,
                        List<StageEffect> effects) {
        public Stage(String id, Map<String, String> names,
                     double minimumSeverity, double maximumSeverity) {
            this(id, names, minimumSeverity, maximumSeverity, List.of());
        }

        public Stage {
            id = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
            names = names == null ? Map.of() : Map.copyOf(names);
            minimumSeverity = percentage(minimumSeverity);
            maximumSeverity = percentage(maximumSeverity);
            effects = effects == null ? List.of()
                    : effects.stream().filter(effect -> effect != null && !effect.type().isBlank()).toList();
        }

        public boolean contains(double severity) {
            return Double.isFinite(severity)
                    && severity >= minimumSeverity && severity <= maximumSeverity;
        }
    }

    /** 表示某严重度阶段新增的一种药水效果；前序阶段效果会继续生效。 */
    public record StageEffect(String type, int amplifier) {
        public StageEffect {
            type = type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
            amplifier = Math.max(0, amplifier);
        }
    }
}
