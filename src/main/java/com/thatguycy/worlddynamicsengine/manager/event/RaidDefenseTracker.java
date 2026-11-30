package com.thatguycy.worlddynamicsengine.manager.event;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Tracks unique raid mob deaths toward the configured defense threshold. */
final class RaidDefenseTracker {
    private final int totalMobs;
    private final int requiredDeaths;
    private final Set<UUID> deadMobs = new HashSet<>();

    RaidDefenseTracker(int totalMobs, int successPercentage) {
        this.totalMobs = Math.max(0, totalMobs);
        int percentage = Math.max(1, Math.min(100, successPercentage));
        requiredDeaths = this.totalMobs == 0
                ? 0 : Math.max(1, (int) (this.totalMobs * (long) percentage / 100L));
    }

    boolean recordDeath(UUID mobId) {
        if (requiredDeaths == 0 || mobId == null || !deadMobs.add(mobId)) {
            return false;
        }
        return deadMobs.size() >= requiredDeaths;
    }

    int totalMobs() {
        return totalMobs;
    }

    int deaths() {
        return deadMobs.size();
    }
}
