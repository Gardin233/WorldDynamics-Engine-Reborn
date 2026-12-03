package com.thatguycy.worlddynamicsengine.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** 保存玩家某项疾病的严重度、免疫值和上次治疗效率百分比。 */
public record DiseaseStatus(double severity, double immunity, double treatmentEfficiency) {
    public DiseaseStatus(double severity, double immunity) {
        this(severity, immunity, 50.0D);
    }

    public DiseaseStatus {
        severity = normalize(severity);
        immunity = normalize(immunity);
        treatmentEfficiency = normalize(treatmentEfficiency);
    }

    private static double normalize(double value) {
        if (!Double.isFinite(value)) return 0.0D;
        double bounded = Math.max(0.0D, Math.min(100.0D, value));
        return BigDecimal.valueOf(bounded).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }
}
