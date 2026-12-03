package com.thatguycy.worlddynamicsengine.util;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.ToDoubleFunction;

/** 按非负权重选择列表项。 */
public final class WeightedSelector {
    private WeightedSelector() {}

    public static <T> T select(List<T> candidates, ToDoubleFunction<T> weightProvider) {
        double totalWeight = totalWeight(candidates, weightProvider);
        if (totalWeight <= 0D) return null;
        return select(candidates, weightProvider, ThreadLocalRandom.current().nextDouble(totalWeight));
    }

    static <T> T select(List<T> candidates, ToDoubleFunction<T> weightProvider, double roll) {
        if (candidates == null || weightProvider == null || !Double.isFinite(roll) || roll < 0D) {
            return null;
        }
        for (T candidate : candidates) {
            double weight = validWeight(weightProvider.applyAsDouble(candidate));
            if (weight <= 0D) continue;
            if (roll < weight) return candidate;
            roll -= weight;
        }
        return null;
    }

    private static <T> double totalWeight(List<T> candidates, ToDoubleFunction<T> weightProvider) {
        if (candidates == null || weightProvider == null) return 0D;
        double total = 0D;
        for (T candidate : candidates) {
            total += validWeight(weightProvider.applyAsDouble(candidate));
        }
        return total;
    }

    private static double validWeight(double weight) {
        return Double.isFinite(weight) && weight > 0D ? weight : 0D;
    }
}
