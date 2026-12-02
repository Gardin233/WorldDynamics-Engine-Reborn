package com.thatguycy.worlddynamicsengine.manager.event;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Tracks whether every player involved in an event has died at least once. */
final class RaidSuccessTracker {
    private final Set<UUID> participants = new HashSet<>();
    private final Set<UUID> participantsWhoDied = new HashSet<>();
    private final Set<UUID> participantsWhoQuit = new HashSet<>();

    void addParticipant(UUID playerId) {
        if (playerId != null) {
            participants.add(playerId);
        }
    }

    void recordDeath(UUID playerId) {
        if (participants.contains(playerId)) {
            participantsWhoDied.add(playerId);
        }
    }

    void recordQuit(UUID playerId) {
        if (participants.contains(playerId)) {
            participantsWhoQuit.add(playerId);
        }
    }

    void recordOnline(UUID playerId) {
        if (participants.contains(playerId)) {
            participantsWhoQuit.remove(playerId);
        }
    }

    boolean wasSuccessful() {
        if (participants.isEmpty()) {
            return false;
        }
        Set<UUID> resolvedParticipants = new HashSet<>(participantsWhoDied);
        resolvedParticipants.addAll(participantsWhoQuit);
        return resolvedParticipants.containsAll(participants);
    }

    boolean wasSuccessfulOrTownEmpty(boolean townEmpty) {
        return townEmpty || wasSuccessful();
    }
}
