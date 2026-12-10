package com.thatguycy.worlddynamicsengine.manager.organization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager.MilitaryWarState;
import com.thatguycy.worlddynamicsengine.manager.organization.WarResolution.OrganizationChange;
import com.thatguycy.worlddynamicsengine.manager.storage.DataStorageManager;
import com.thatguycy.worlddynamicsengine.model.WDEorg;
import com.thatguycy.worlddynamicsengine.model.WarLedger;
import com.thatguycy.worlddynamicsengine.model.war.WarReason;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.junit.jupiter.api.Test;

class WarResolutionTest {
    @Test
    void independenceSurrenderCommitsTheWarAndQueuesTheOrganizationChange() {
        var plugin = mock(WorldDynamicsEngine.class);
        var organizations = mock(OrgManager.class);
        var storage = mock(DataStorageManager.class);
        var empire = new WDEorg("Empire", UUID.randomUUID(), "Overlord", "Capital", "SOVEREIGN_EMPIRE");
        empire.addMemberNation("Rebel");
        var militaryWar = new MilitaryWarState("Overlord", "Rebel", List.of("Overlord"), List.of("Rebel"), 5L);
        militaryWar.reason = WarReason.INDEPENDENCE;
        var ledger = new WarLedger();
        ledger.wars.put(militaryWar.getWarKey(), militaryWar.toMap());
        var wars = new WarManager(plugin, null, organizations, storage, ledger);

        try (var ignored = mockStatic(Bukkit.class)) {
            assertNotNull(wars.surrenderIndependenceWar(empire, "Rebel"));
            assertNull(wars.surrenderIndependenceWar(empire, "Rebel"));
        }

        assertTrue(wars.getActiveMilitaryWars(null).isEmpty());
        assertEquals(List.of(OrganizationChange.removeMember("Empire", "Rebel")),
                wars.pendingResolutions().getFirst().organizationChanges());
        verify(organizations, never()).removeMemberNationAndAdjust(empire, "Rebel");
        verify(storage).saveEntity("wars", "ledger", ledger);
    }

    @Test
    void pendingResolutionSurvivesLedgerReloadAndCanBeAcknowledged() {
        var resolution = new WarResolution(UUID.randomUUID(), List.of(
                OrganizationChange.removeMember("Empire", "Rebel"), OrganizationChange.dissolve("Pact")));
        var initial = new WarLedger();
        initial.pendingResolutions.put(resolution.id().toString(), resolution.toStoredChanges());
        var reloaded = new WarLedger(initial.serialize());
        var storage = mock(DataStorageManager.class);
        var wars = new WarManager(null, null, null, storage, reloaded);

        assertEquals(List.of(resolution), wars.pendingResolutions());
        wars.acknowledgeResolution(resolution.id());
        wars.acknowledgeResolution(resolution.id());

        assertTrue(new WarLedger(reloaded.serialize()).pendingResolutions.isEmpty());
        verify(storage).saveEntity("wars", "ledger", reloaded);
    }

    @Test
    void retriesUnacknowledgedOrganizationChangesWithoutRemovingTheSameMemberTwice() {
        var resolution = new WarResolution(UUID.randomUUID(), List.of(OrganizationChange.removeMember("Empire", "Rebel")));
        var ledger = new WarLedger();
        ledger.pendingResolutions.put(resolution.id().toString(), resolution.toStoredChanges());
        var storage = mock(DataStorageManager.class);
        var organizations = mock(OrgManager.class);
        var empire = new WDEorg("Empire", UUID.randomUUID(), "Overlord", "Capital", "SOVEREIGN_EMPIRE");
        empire.addMemberNation("Rebel");
        when(organizations.getOrganization("Empire")).thenReturn(empire);
        doAnswer(invocation -> {
            empire.removeMemberNation("Rebel");
            return null;
        }).when(organizations).removeMemberNationAndAdjust(empire, "Rebel");
        org.mockito.Mockito.doCallRealMethod().when(organizations).applyWarResolution(resolution);
        org.mockito.Mockito.doThrow(new IllegalStateException("Storage unavailable")).doNothing()
                .when(storage).saveEntity("wars", "ledger", ledger);
        var wars = new WarManager(null, null, organizations, storage, ledger);
        var application = new WarApplication(organizations, wars, null);

        assertThrows(IllegalStateException.class, application::applyPendingResolutions);
        assertEquals(List.of(resolution), wars.pendingResolutions());
        application.applyPendingResolutions();
        application.applyPendingResolutions();

        verify(organizations).removeMemberNationAndAdjust(empire, "Rebel");
        assertTrue(wars.pendingResolutions().isEmpty());
    }
}
