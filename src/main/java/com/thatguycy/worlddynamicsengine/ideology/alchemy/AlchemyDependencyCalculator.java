package com.thatguycy.worlddynamicsengine.ideology.alchemy;

import org.bukkit.potion.PotionEffectType;

/** 将当前炼金满足度映射为对应的依赖阶段。 */
public final class AlchemyDependencyCalculator {
    /**
     * 定义炼金满足度对应的依赖阶段。
     */
    public enum Stage {
        SATISFIED("satisfied"),
        DEFICIENT("deficient"),
        CRAVING("craving"),
        MADNESS("madness");

        private final String id;

        Stage(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    private AlchemyDependencyCalculator() {}

    public static Stage stageAt(double satisfaction, int satisfiedMinimum,
                                int deficientMinimum, int cravingMinimum) {
        if (satisfaction >= clampThreshold(satisfiedMinimum)) return Stage.SATISFIED;
        if (satisfaction >= clampThreshold(deficientMinimum)) return Stage.DEFICIENT;
        if (satisfaction >= clampThreshold(cravingMinimum)) return Stage.CRAVING;
        return Stage.MADNESS;
    }

    public static PotionEffectType debuffFor(Stage stage) {
        if (stage == null) return null;
        return switch (stage) {
            case SATISFIED -> null;
            case DEFICIENT -> PotionEffectType.WEAKNESS;
            case CRAVING -> PotionEffectType.SLOWNESS;
            case MADNESS -> PotionEffectType.MINING_FATIGUE;
        };
    }

    public static int dependencyChancePercent(int consecutiveDrinks, int baseChancePercent,
                                              int increasePerDrinkPercent, int maximumChancePercent) {
        int maximum = clampThreshold(maximumChancePercent);
        int base = Math.min(maximum, clampThreshold(baseChancePercent));
        int drinkCount = Math.max(1, consecutiveDrinks);
        long chance = (long) base
                + (long) (drinkCount - 1) * Math.max(0, increasePerDrinkPercent);
        return (int) Math.min(maximum, chance);
    }

    /**
     * 按经过的疯狂阶段时长衰减依赖百分点，并保留不足一个百分点的进度。
     *
     * @param dependencyPercent 当前依赖值
     * @param fractionalRemainder 上次累计的不足一个百分点进度
     * @param elapsedHours 本次经过的疯狂阶段小时数
     * @param decayPercentPerHour 每小时衰减的百分点
     * @return 更新后的依赖值与小数余量
     */
    public static DependencyDecay decayDependency(int dependencyPercent, double fractionalRemainder,
                                                   double elapsedHours, double decayPercentPerHour) {
        int current = clampThreshold(dependencyPercent);
        if (current == 0) {
            return new DependencyDecay(0, 0.0D);
        }

        double remainder = Double.isFinite(fractionalRemainder)
                ? Math.max(0.0D, Math.min(1.0D, fractionalRemainder)) : 0.0D;
        double hours = Double.isFinite(elapsedHours) ? Math.max(0.0D, elapsedHours) : 0.0D;
        double rate = Double.isFinite(decayPercentPerHour)
                ? Math.max(0.0D, decayPercentPerHour) : 0.0D;
        double accumulated = remainder + hours * rate;
        int wholePoints = (int) Math.min(100.0D, Math.floor(accumulated + 1.0E-9D));
        int updated = Math.max(0, current - wholePoints);
        double updatedRemainder = updated == 0 ? 0.0D : accumulated - wholePoints;
        return new DependencyDecay(updated, updatedRemainder);
    }

    /**
     * 保存依赖衰减后的整数百分点及小数余量。
     */
    public record DependencyDecay(int dependencyPercent, double fractionalRemainder) {
    }

    private static int clampThreshold(int value) {
        return Math.max(0, Math.min(100, value));
    }
}
