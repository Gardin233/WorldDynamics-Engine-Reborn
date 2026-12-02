package com.thatguycy.worlddynamicsengine.manager.event;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Tracks unique raid mob deaths toward the configured defense threshold. */
final class RaidDefenseTracker {
    private final int totalMobs;
    private final int successPercentage;
    private final Set<UUID> deadMobs = new HashSet<>();

    RaidDefenseTracker(int totalMobs, int successPercentage) {
        this.totalMobs = Math.max(0, totalMobs);
        this.successPercentage = Math.max(1, Math.min(100, successPercentage));
    }

    boolean recordDeath(UUID mobId) {
        return recordDeath(mobId, successPercentage);
    }

    boolean recordDeath(UUID mobId, int currentSuccessPercentage) {
        if (totalMobs == 0 || mobId == null || !deadMobs.add(mobId)) {
            return false;
        }
        return isDefenseSuccessful(currentSuccessPercentage);
    }

    boolean isDefenseSuccessful(int currentSuccessPercentage) {
        return totalMobs > 0 && deadMobs.size() >= requiredDeaths(currentSuccessPercentage);
    }

    int totalMobs() {
        return totalMobs;
    }

    int deaths() {
        return deadMobs.size();
    }

    static int decayedSuccessPercentage(int basePercentage, long elapsedTicks, long intervalTicks) {
        int base = Math.max(1, Math.min(100, basePercentage));
        if (elapsedTicks <= 0L || intervalTicks <= 0L) {
            return base;
        }
        long intervals = elapsedTicks / intervalTicks;
        return (int) Math.max(1L, base - intervals);
    }

    private int requiredDeaths(int currentSuccessPercentage) {
        int percentage = Math.max(1, Math.min(100, currentSuccessPercentage));
        return Math.max(1, (int) (totalMobs * (long) percentage / 100L));
    }
}
