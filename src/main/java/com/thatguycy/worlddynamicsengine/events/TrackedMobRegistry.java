package com.thatguycy.worlddynamicsengine.events;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** 独立于区块加载状态跟踪事件生物。 */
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
