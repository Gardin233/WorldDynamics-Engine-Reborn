package com.thatguycy.worlddynamicsengine.manager.event;

/** Calculates the signed mood change for helping or refusing a request. */
final class KindnessRequestMoodCalculator {
    private KindnessRequestMoodCalculator() {
    }

    static int delta(int moodWeight, int moodChangePerWeight, boolean helped) {
        long magnitude = (long) Math.max(0, moodWeight) * Math.max(0, moodChangePerWeight);
        int bounded = (int) Math.min(100L, magnitude);
        return helped ? bounded : -bounded;
    }
}
