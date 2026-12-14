package com.thatguycy.worlddynamicsengine.tools.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.tools.ToolsConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class TownSpawnVisitListenerTest {
    @Test
    void parsesTownSpawnAliasesAndOptionalTownNames() {
        assertEquals("Stonehaven",
                TownSpawnVisitListener.parseTownSpawnTarget("/town spawn Stonehaven"));
        assertEquals("New Town",
                TownSpawnVisitListener.parseTownSpawnTarget("/towny:town spawn \"New Town\""));
        assertEquals("Stonehaven",
                TownSpawnVisitListener.parseTownSpawnTarget("/t spawn Stonehaven OtherPlayer"));
        assertEquals("", TownSpawnVisitListener.parseTownSpawnTarget("/town spawn"));
        assertNull(TownSpawnVisitListener.parseTownSpawnTarget("/town set mayor Alice"));
        assertNull(TownSpawnVisitListener.parseTownSpawnTarget("/warp spawn Stonehaven"));
    }

    @Test
    void visitRequirementDefaultsOnAndCanBeDisabled() {
        assertTrue(TownSpawnVisitListener.requiresPriorVisit(
                ToolsConfiguration.load(null)));
        assertTrue(TownSpawnVisitListener.requiresPriorVisit(null));

        YamlConfiguration tools = new YamlConfiguration();
        tools.set("town-spawn.require-prior-visit", false);
        assertFalse(TownSpawnVisitListener.requiresPriorVisit(
                ToolsConfiguration.load(tools)));
    }
}
