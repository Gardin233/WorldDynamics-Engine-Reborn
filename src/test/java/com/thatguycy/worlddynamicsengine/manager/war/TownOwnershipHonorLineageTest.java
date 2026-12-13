package com.thatguycy.worlddynamicsengine.manager.war;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.model.WDEtown;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TownOwnershipHonorLineageTest {
    @Test
    void onlyNewlyTrackedIndependentTownsCanProveTheyNeverJoinedANation() {
        WDEtown newFreeTown = new WDEtown("New Free Town", "None");
        TownOwnershipHistory.initializeHonorLineage(newFreeTown, true);
        assertTrue(TownOwnershipHistory.isHonorFreeCity(newFreeTown));

        WDEtown existingUnknownTown = new WDEtown("Old Town", "None");
        TownOwnershipHistory.initializeHonorLineage(existingUnknownTown, false);
        assertFalse(TownOwnershipHistory.isHonorFreeCity(existingUnknownTown));
    }

    @Test
    void previousNationOwnershipPermanentlyDisqualifiesTown() {
        WDEtown formerNationTown = new WDEtown("Former Nation Town", "None");
        formerNationTown.getOwnershipHistory().put("honorsLineageKnown", true);
        formerNationTown.getOwnershipHistory().put("honorsEverNationMember", true);
        formerNationTown.getOwnershipHistory().put("intervals",
                List.of(Map.of("owner", "Old Empire")));

        assertFalse(TownOwnershipHistory.isHonorFreeCity(formerNationTown));
    }
}
