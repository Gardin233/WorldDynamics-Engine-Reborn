package com.thatguycy.worlddynamicsengine.manager.organization;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A committed war outcome and its pending organization changes. */
public record WarResolution(UUID id, List<OrganizationChange> organizationChanges) {
    public WarResolution {
        organizationChanges = List.copyOf(organizationChanges);
    }

    public enum Kind { DISSOLVE, REMOVE_MEMBER, INSTALL_VASSAL }

    public record OrganizationChange(Kind kind, String organization, String nation) {
        static OrganizationChange dissolve(String org) {
            return new OrganizationChange(Kind.DISSOLVE, org, "");
        }

        static OrganizationChange removeMember(String org, String nation) {
            return new OrganizationChange(Kind.REMOVE_MEMBER, org, nation);
        }

        static OrganizationChange installVassal(String org, String nation) {
            return new OrganizationChange(Kind.INSTALL_VASSAL, org, nation);
        }
    }

    List<Map<String, String>> toStoredChanges() {
        return organizationChanges.stream().map(change -> Map.of("kind", change.kind().name(),
                "organization", change.organization(), "nation", change.nation())).toList();
    }

    static WarResolution fromStoredChanges(String id, Object stored) {
        if (!(stored instanceof List<?> entries)) throw new IllegalArgumentException("Invalid war resolution: " + id);
        List<OrganizationChange> changes = new ArrayList<>();
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> fields)) throw new IllegalArgumentException("Invalid war resolution: " + id);
            changes.add(new OrganizationChange(Kind.valueOf((String) fields.get("kind")),
                    (String) fields.get("organization"), (String) fields.get("nation")));
        }
        return new WarResolution(UUID.fromString(id), changes);
    }
}
