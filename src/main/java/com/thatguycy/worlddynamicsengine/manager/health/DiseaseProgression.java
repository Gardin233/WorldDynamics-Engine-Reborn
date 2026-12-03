package com.thatguycy.worlddynamicsengine.manager.health;

import com.thatguycy.worlddynamicsengine.model.DiseaseStatus;

/** 计算疾病每周期的严重度、免疫值和动态治疗效率。 */
public final class DiseaseProgression {
    private DiseaseProgression() {
    }

    public static double treatmentEfficiency(double health, double maximumHealth,
                                            double maximumEfficiency) {
        double efficiency = percentage(maximumEfficiency);
        if (!Double.isFinite(health) || !Double.isFinite(maximumHealth)
                || maximumHealth <= 1.0D || health <= 1.0D) {
            return 0.0D;
        }
        double healthRatio = Math.max(0.0D, Math.min(1.0D,
                (health - 1.0D) / (maximumHealth - 1.0D)));
        return oneDecimal(efficiency * healthRatio);
    }

    public static DiseaseStatus advance(DiseaseStatus current,
                                        double severityGrowthPerMinute,
                                        double immunityGrowthPerMinute,
                                        double treatmentEfficiency) {
        if (current == null) return new DiseaseStatus(0.0D, 0.0D);
        double efficiencyRatio = percentage(treatmentEfficiency) / 100.0D;
        double nextSeverity = current.severity() + nonNegative(severityGrowthPerMinute);
        double nextImmunity = current.immunity()
                + nonNegative(immunityGrowthPerMinute) * (1.0D + efficiencyRatio);
        return new DiseaseStatus(nextSeverity, nextImmunity, treatmentEfficiency);
    }

    private static double percentage(double value) {
        if (!Double.isFinite(value)) return 0.0D;
        return Math.max(0.0D, Math.min(100.0D, value));
    }

    private static double nonNegative(double value) {
        return Double.isFinite(value) ? Math.max(0.0D, value) : 0.0D;
    }

    private static double oneDecimal(double value) {
        return Math.round(value * 10.0D) / 10.0D;
    }
}
