package com.thatguycy.worlddynamicsengine.manager.organization;

import java.util.Set;

record WarStatusSnapshot(boolean activeWar, Set<Pair> truces) {
    WarStatusSnapshot {
        truces = Set.copyOf(truces);
    }

    boolean hasTruce(String first, String second) {
        return truces.contains(new Pair(first, second)) || truces.contains(new Pair(second, first));
    }

    record Pair(String first, String second) {}
}
