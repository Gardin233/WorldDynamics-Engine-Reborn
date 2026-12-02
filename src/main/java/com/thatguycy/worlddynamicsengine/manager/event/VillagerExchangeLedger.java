package com.thatguycy.worlddynamicsengine.manager.event;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Tracks successful iron exchanges per villager and town resident. */
final class VillagerExchangeLedger {
    private final Map<UUID, Set<UUID>> usedByVillager = new HashMap<>();

    boolean hasUsed(UUID villagerId, UUID residentId) {
        return usedByVillager.getOrDefault(villagerId, Set.of()).contains(residentId);
    }

    boolean recordUse(UUID villagerId, UUID residentId) {
        return usedByVillager.computeIfAbsent(villagerId, ignored -> new HashSet<>()).add(residentId);
    }

    void forgetVillager(UUID villagerId) {
        usedByVillager.remove(villagerId);
    }
}
