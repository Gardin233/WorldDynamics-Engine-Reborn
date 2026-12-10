package com.thatguycy.worlddynamicsengine.manager.organization;

import java.util.List;
import java.util.Set;

/** Organization facts for one declaration, detached from the live organization models. */
record OrganizationWarSnapshot(List<Alliance> attackerAlliances, List<Alliance> defenderAlliances,
                               List<Empire> empires, Set<String> neutralNations, String overlord,
                               boolean tradeSanctioned, List<Threat> threats) {
    OrganizationWarSnapshot {
        attackerAlliances = List.copyOf(attackerAlliances);
        defenderAlliances = List.copyOf(defenderAlliances);
        empires = List.copyOf(empires);
        neutralNations = Set.copyOf(neutralNations);
        threats = List.copyOf(threats);
    }

    boolean neutral(String nation) {
        return neutralNations.stream().anyMatch(n -> n.equalsIgnoreCase(nation));
    }

    List<String> threatNames(String chairman) {
        if (chairman == null || chairman.isBlank()) return List.of();
        return threats.stream().filter(t -> chairman.equalsIgnoreCase(t.chairman()))
                .map(Threat::name).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    record Alliance(String name, Set<String> members) {
        Alliance {
            members = java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(members));
        }

        boolean hasMemberNation(String nation) {
            return members.stream().anyMatch(n -> n.equalsIgnoreCase(nation));
        }
    }

    record Empire(String chairman, List<String> requiredSubjects) {
        Empire {
            requiredSubjects = List.copyOf(requiredSubjects);
        }
    }

    record Threat(String name, String chairman) {}
}
