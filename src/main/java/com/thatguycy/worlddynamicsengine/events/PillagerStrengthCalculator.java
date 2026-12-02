package com.thatguycy.worlddynamicsengine.events;

import java.math.BigDecimal;

/** 为保持兼容而保留的旧版分步计算工具；运行时事件使用 StrengthFormulaEvaluator。 */
@Deprecated
/**
 *
 * 保留旧版劫掠者强度计算接口，供兼容逻辑使用。
 */
public final class PillagerStrengthCalculator {
    private PillagerStrengthCalculator() {
    }

    public static int calculate(double wealth, double wealthPerStep, int baseCount,
                                int pillagersPerStep, int minimum, int maximum) {
        int safeMinimum = Math.max(1, minimum);
        int safeMaximum = Math.max(safeMinimum, maximum);
        int safeBase = Math.max(0, baseCount);
        int safePerStep = Math.max(0, pillagersPerStep);
        double safeWealth = Double.isFinite(wealth) ? Math.max(0.0D, wealth) : 0.0D;
        double safeWealthPerStep = Double.isFinite(wealthPerStep) ? Math.max(0.0D, wealthPerStep) : 0.0D;

        long count = safeBase;
        if (safeWealthPerStep > 0.0D && safePerStep > 0) {
            BigDecimal steps = BigDecimal.valueOf(safeWealth)
                    .divideToIntegralValue(BigDecimal.valueOf(safeWealthPerStep));
            try {
                count = Math.addExact(count, Math.multiplyExact(steps.longValueExact(), safePerStep));
            } catch (ArithmeticException ignored) {
                count = safeMaximum;
            }
        }
        return (int) Math.max(safeMinimum, Math.min(safeMaximum, count));
    }
}
