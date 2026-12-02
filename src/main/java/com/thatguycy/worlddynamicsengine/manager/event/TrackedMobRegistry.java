package com.thatguycy.worlddynamicsengine.manager.event;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Tracks event mobs independently of whether their chunks are currently loaded. */
final class TrackedMobRegistry {
    private final Set<UUID> livingMobs = new HashSet<>();

    boolean register(UUID mobId) {
        return mobId != null && livingMobs.add(mobId);
    }

    boolean recordDeath(UUID mobId) {
        return mobId != null && livingMobs.remove(mobId);
    }

    int livingCount() {
        return livingMobs.size();
    }
}
