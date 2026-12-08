package com.thatguycy.worlddynamicsengine.manager.health;

import com.thatguycy.worlddynamicsengine.model.DiseaseStatus;

/** 计算疾病每周期的严重度、免疫值和动态治疗效率。 */
public final class DiseaseProgression {
    private DiseaseProgression() {
    }

    public static double treatmentEfficiency(double health, double maximumHealth,
                                            double maximumEfficiency) {
        return treatmentEfficiency(health, maximumHealth, maximumEfficiency,
                0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D);
    }

    public static double treatmentEfficiency(double health, double maximumHealth,
                                             double maximumEfficiency, double foodLevel,
                                             double saturation, double armor,
                                             double foodBonusPerPoint,
                                             double saturationBonusPerPoint,
                                             double armorPenaltyPerPoint) {
        double healthEfficiency = 0.0D;
        if (Double.isFinite(health) && Double.isFinite(maximumHealth)
                && maximumHealth > 1.0D && health > 1.0D) {
            double healthRatio = Math.max(0.0D, Math.min(1.0D,
                    (health - 1.0D) / (maximumHealth - 1.0D)));
            healthEfficiency = nonNegative(maximumEfficiency) * healthRatio;
        }
        double foodBonus = clamp(foodLevel, 0.0D, 20.0D) * nonNegative(foodBonusPerPoint);
        double saturationBonus = clamp(saturation, 0.0D, 20.0D)
                * nonNegative(saturationBonusPerPoint);
        double armorPenalty = nonNegative(armor) * nonNegative(armorPenaltyPerPoint);
        return oneDecimal(Math.max(0.0D,
                healthEfficiency + foodBonus + saturationBonus - armorPenalty));
    }

    public static DiseaseStatus advance(DiseaseStatus current,
                                        double severityGrowthPerMinute,
                                        double immunityGrowthPerMinute,
                                        double treatmentEfficiency) {
        return advance(current, severityGrowthPerMinute, immunityGrowthPerMinute,
                treatmentEfficiency, 2.0D);
    }

    public static DiseaseStatus advance(DiseaseStatus current,
                                        double severityGrowthPerMinute,
                                        double immunityGrowthPerMinute,
                                        double treatmentEfficiency,
                                        double severityRecoveryPerMinute) {
        if (current == null) return new DiseaseStatus(0.0D, 0.0D);
        double efficiencyRatio = nonNegative(treatmentEfficiency) / 100.0D;
        double nextImmunity = current.immunity();
        double nextSeverity;
        if (current.immunity() >= 100.0D) {
            nextImmunity = 100.0D;
            nextSeverity = current.severity() - nonNegative(severityRecoveryPerMinute);
        } else {
            nextImmunity += nonNegative(immunityGrowthPerMinute) * (1.0D + efficiencyRatio);
            nextSeverity = nextImmunity >= 100.0D
                    ? current.severity() - nonNegative(severityRecoveryPerMinute)
                    : current.severity() + nonNegative(severityGrowthPerMinute);
        }
        return new DiseaseStatus(nextSeverity, nextImmunity, treatmentEfficiency);
    }

    public static double increaseSeverity(double currentSeverity, double increase) {
        return clamp(clamp(currentSeverity, 0.0D, 100.0D) + nonNegative(increase),
                0.0D, 100.0D);
    }

    private static double clamp(double value, double minimum, double maximum) {
        if (!Double.isFinite(value)) return minimum;
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static double nonNegative(double value) {
        return Double.isFinite(value) ? Math.max(0.0D, value) : 0.0D;
    }

    private static double oneDecimal(double value) {
        return Math.round(value * 10.0D) / 10.0D;
    }
}
