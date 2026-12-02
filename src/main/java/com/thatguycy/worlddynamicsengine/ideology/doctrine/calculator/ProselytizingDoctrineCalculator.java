package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;



/** 意识形态获得新信徒时，计算共用的正向心情奖励。 */
public final class ProselytizingDoctrineCalculator {
    private ProselytizingDoctrineCalculator() {}

    public static int calculateJoinBonus(int attitudeWeight, int compliantMoodChange, int followerCount) {
        if (followerCount < 2 || attitudeWeight <= 0 || compliantMoodChange <= 0) return 0;
        long bonus = (long) attitudeWeight * compliantMoodChange;
        return (int) Math.min(100L, bonus);
    }
}
