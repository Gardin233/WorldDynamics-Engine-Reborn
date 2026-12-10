package com.thatguycy.worlddynamicsengine.manager.organization;

import com.thatguycy.worlddynamicsengine.model.war.WarReason;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** A validated declaration, before the war domain creates and persists its state. */
public record WarDeclaration(String attackerLeader, String defenderLeader, Set<String> attackers,
                             Set<String> defenders, WarReason reason, String declarer, String target,
                             String goalTown, String goalOrganization, boolean bilateral, boolean setHostilities) {
    public WarDeclaration {
        attackers = Collections.unmodifiableSet(new LinkedHashSet<>(attackers));
        defenders = Collections.unmodifiableSet(new LinkedHashSet<>(defenders));
    }
}
