package com.thatguycy.worlddynamicsengine.tools.listener;

/** Probability bands for mutually exclusive extra crop growth outcomes. */
final class FertilizerGrowthRules {
    private FertilizerGrowthRules() {}

    static int bonusStages(double plusOneChance, double plusTwoChance, double roll) {
        double plusTwo = clamp(plusTwoChance);
        double plusOne = Math.min(clamp(plusOneChance), 1D - plusTwo);
        if (roll < plusTwo) return 2;
        return roll < plusTwo + plusOne ? 1 : 0;
    }

    static boolean succeeds(double chance, double roll) {
        return roll < clamp(chance);
    }

    private static double clamp(double chance) {
        return Double.isFinite(chance) ? Math.max(0D, Math.min(1D, chance)) : 0D;
    }
}
