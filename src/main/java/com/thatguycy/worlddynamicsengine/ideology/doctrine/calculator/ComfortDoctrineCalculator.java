package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;



/** 计算态度配置的正向心情变化值。 */
public final class ComfortDoctrineCalculator {
    private ComfortDoctrineCalculator() {}

    public static int calculateCompliantBonus(int attitudeWeight, int compliantMoodChange) {
        if (attitudeWeight <= 0 || compliantMoodChange <= 0) return 0;
        long bonus = (long) attitudeWeight * compliantMoodChange;
        return (int) Math.min(100L, bonus);
    }
}
