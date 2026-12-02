package com.thatguycy.worlddynamicsengine.events;

/** 计算接受或拒绝请求对应的带正负号心情变化值。 */
final class KindnessRequestMoodCalculator {
    private KindnessRequestMoodCalculator() {
    }

    static int delta(int moodWeight, int moodChangePerWeight, boolean helped) {
        long magnitude = (long) Math.max(0, moodWeight) * Math.max(0, moodChangePerWeight);
        int bounded = (int) Math.min(100L, magnitude);
        return helped ? bounded : -bounded;
    }
}
