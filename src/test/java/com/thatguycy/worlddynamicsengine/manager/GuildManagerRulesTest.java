package com.thatguycy.worlddynamicsengine.manager;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GuildManagerRulesTest {
    @Test
    void onlySameNationPlayerKillsQualifyForOutlawExpulsion() {
        assertTrue(GuildManager.isSameNationExecution("Northland", "northland"));
        assertFalse(GuildManager.isSameNationExecution("Northland", "Southland"));
        assertFalse(GuildManager.isSameNationExecution(null, "Northland"));
        assertFalse(GuildManager.isSameNationExecution("Northland", " "));
    }
}
