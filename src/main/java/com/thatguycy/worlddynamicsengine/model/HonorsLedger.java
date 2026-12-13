package com.thatguycy.worlddynamicsengine.model;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.SerializableAs;

/** Persisted counters for honors that depend on wars played after this ledger was introduced. */
@SerializableAs("HonorsLedger")
public final class HonorsLedger implements ConfigurationSerializable {
    public static final String WAR_PARTICIPATIONS = "warParticipations";
    public static final String DEFENSIVE_WAR_WINS = "defensiveWarWins";
    public static final String HOLY_WARS_INITIATED = "holyWarsInitiated";

    private final Map<String, Map<String, Long>> nationStatistics = new LinkedHashMap<>();
    private final Set<String> countedWarStarts = new LinkedHashSet<>();
    private final Set<String> countedDefensiveWins = new LinkedHashSet<>();

    public HonorsLedger() {}

    public HonorsLedger(Map<String, Object> serialized) {
        Object rawStatistics = serialized.get("nationStatistics");
        if (rawStatistics instanceof Map<?, ?> statistics) {
            for (Map.Entry<?, ?> entry : statistics.entrySet()) {
                if (entry.getKey() == null || !(entry.getValue() instanceof Map<?, ?> counters)) continue;
                Map<String, Long> values = new LinkedHashMap<>();
                for (Map.Entry<?, ?> counter : counters.entrySet()) {
                    if (counter.getKey() == null || !(counter.getValue() instanceof Number number)) continue;
                    values.put(String.valueOf(counter.getKey()), Math.max(0L, number.longValue()));
                }
                nationStatistics.put(String.valueOf(entry.getKey()), values);
            }
        }
        copyStringSet(serialized.get("countedWarStarts"), countedWarStarts);
        copyStringSet(serialized.get("countedDefensiveWins"), countedDefensiveWins);
    }

    public synchronized long get(UUID nationId, String statistic) {
        if (nationId == null || statistic == null) return 0L;
        return nationStatistics.getOrDefault(nationId.toString(), Map.of())
                .getOrDefault(statistic, 0L);
    }

    public synchronized boolean recordWarStarted(String warId, Collection<UUID> participants,
                                                   UUID initiator, boolean holyWar) {
        if (warId == null || warId.isBlank() || !countedWarStarts.add(warId)) return false;
        if (participants != null) {
            for (UUID nationId : new LinkedHashSet<>(participants)) {
                increment(nationId, WAR_PARTICIPATIONS);
            }
        }
        if (holyWar) increment(initiator, HOLY_WARS_INITIATED);
        return true;
    }

    public synchronized boolean recordDefensiveWin(String warId, Collection<UUID> defenders) {
        if (warId == null || warId.isBlank() || !countedDefensiveWins.add(warId)) return false;
        if (defenders != null) {
            for (UUID nationId : new LinkedHashSet<>(defenders)) {
                increment(nationId, DEFENSIVE_WAR_WINS);
            }
        }
        return true;
    }

    private void increment(UUID nationId, String statistic) {
        if (nationId == null) return;
        Map<String, Long> counters = nationStatistics.computeIfAbsent(
                nationId.toString(), ignored -> new LinkedHashMap<>());
        long current = counters.getOrDefault(statistic, 0L);
        if (current < Long.MAX_VALUE) counters.put(statistic, current + 1L);
    }

    @Override
    public synchronized Map<String, Object> serialize() {
        Map<String, Object> statistics = new LinkedHashMap<>();
        nationStatistics.forEach((id, counters) -> statistics.put(id, new LinkedHashMap<>(counters)));
        return Map.of(
                "nationStatistics", statistics,
                "countedWarStarts", new LinkedHashSet<>(countedWarStarts),
                "countedDefensiveWins", new LinkedHashSet<>(countedDefensiveWins));
    }

    private static void copyStringSet(Object raw, Set<String> target) {
        if (!(raw instanceof Collection<?> values)) return;
        for (Object value : values) {
            if (value != null && !String.valueOf(value).isBlank()) {
                target.add(String.valueOf(value));
            }
        }
    }
}
