package com.thatguycy.worlddynamicsengine.manager.organization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.governance.NationManager;
import com.thatguycy.worlddynamicsengine.manager.organization.MilitaryWarVoteResult.Status;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.model.WDEorg;
import com.thatguycy.worlddynamicsengine.model.WarLedger;
import com.thatguycy.worlddynamicsengine.model.war.WarReason;
import com.palmergames.bukkit.towny.object.Nation;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class WarStartJudgeTest {
    private final OrgManager organizations = mock(OrgManager.class);
    private final NationManager nations = mock(NationManager.class);
    private final WorldDynamicsEngine plugin = mock(WorldDynamicsEngine.class);
    private final WarManager wars = spy(new WarManager(plugin, null, organizations, null, new WarLedger()));
    private final WarStartJudge judge = new WarStartJudge(plugin, null, organizations, wars);
    private final WarApplication application = new WarApplication(organizations, wars, judge);
    private final WDEorg alliance = new WDEorg("Alliance", UUID.randomUUID(), "A", "Capital", "MILITARY_ALLIANCE");

    @BeforeEach
    void setUp() {
        alliance.addMemberNation("B");
        when(plugin.getNationManager()).thenReturn(nations);
        when(nations.getNation("A")).thenReturn(new WDEnation("A"));
        when(nations.getNation("C")).thenReturn(new WDEnation("C"));
        when(organizations.isMilitaryAlliance(alliance)).thenReturn(true);
        when(organizations.getMilitaryAlliancesByNation("A")).thenReturn(List.of(alliance));
        when(organizations.getAllOrganizations()).thenReturn(List.of(alliance));
        when(organizations.isNationTradeSanctionedBy("A", "C")).thenReturn(true);
        when(organizations.getNationWeight(eq(alliance), anyString(), eq(nations))).thenReturn(1D);
        when(organizations.findVoteIgnoreCase(any(), anyString())).thenCallRealMethod();
        when(organizations.snapshotForDeclaration(any(), any())).thenCallRealMethod();
        when(organizations.subjectOverlord(any())).thenCallRealMethod();
        when(organizations.startMilitaryWarVote(eq(alliance), anyString(), anyString(), eq(nations),
                any(), any(), any())).thenCallRealMethod();
        when(organizations.castMilitaryWarVote(eq(alliance), anyString(), anyString(), anyBoolean(), eq(nations)))
                .thenCallRealMethod();
        doNothing().when(wars).openApprovedWar(any(), eq(nations));
    }

    @Test
    void deniesUnauthorizedPlayerWithoutConsultingAllianceState() {
        var declaration = application.declareNationWar(mock(Player.class), "A", "C", nations,
                WarApplication.Authority.NATIONAL, null, WarReason.TRADE_CONFLICT, null, null);

        assertEquals("common_no_authority", declaration.war().getFailureMessageKey());
        assertNull(declaration.vote());
        verify(organizations, never()).getMilitaryAlliancesByNation("A");
    }

    @Test
    void subjectCannotProposeOrDirectlyDeclareExternalWar() {
        markAsSubject();

        assertEquals("war_subject_declaration_forbidden", propose().getFailureMessageKey());
        assertEquals("war_subject_declaration_forbidden", judge.handleMilitaryAllianceWar(
                "A", "C", nations, WarReason.TRADE_CONFLICT, null, null).getFailureMessageKey());
        assertTrue(MilitaryWarProposalStore.read(alliance).isEmpty());
    }

    @Test
    void subjectCanUseIndependenceReasonOnlyAgainstItsOverlord() {
        markAsSubject();

        assertEquals("war_reason_independence_invalid", judge.warReasonFailure(WarReason.INDEPENDENCE, "A", "D"));
        assertNull(judge.warReasonFailure(WarReason.INDEPENDENCE, "A", "C"));
    }

    @Test
    void imperialConquestRequiresEmpireChairmanAndEligibleTarget() {
        WDEorg empire = new WDEorg("Empire", UUID.randomUUID(), "A", "Capital", "SOVEREIGN_EMPIRE");
        empire.addMemberNation("B");
        WDEorg rivalEmpire = new WDEorg("Rival Empire", UUID.randomUUID(), "C", "RivalCapital",
                "SOVEREIGN_EMPIRE");
        when(organizations.getAllOrganizations()).thenReturn(List.of(alliance, empire, rivalEmpire));
        when(organizations.getSovereignEmpireByNation("A")).thenReturn(empire);
        when(organizations.getSovereignEmpireByNation("B")).thenReturn(empire);
        when(organizations.getSovereignEmpireByNation("C")).thenReturn(null);
        when(nations.getNation("B")).thenReturn(new WDEnation("B"));

        assertNull(judge.warReasonFailure(WarReason.IMPERIAL_CONQUEST, "A", "C"));
        assertEquals("war_reason_requires_empire_chairman",
                judge.warReasonFailure(WarReason.IMPERIAL_CONQUEST, "B", "C"));
        assertEquals("war_reason_imperial_conquest_target_invalid",
                judge.warReasonFailure(WarReason.IMPERIAL_CONQUEST, "A", "B"));

        when(organizations.getSovereignEmpireByNation("C")).thenReturn(rivalEmpire);
        assertEquals("war_reason_imperial_conquest_target_invalid",
                judge.warReasonFailure(WarReason.IMPERIAL_CONQUEST, "A", "C"));
    }

    @Test
    void requiresWeightedMajorityBeforeCreatingExactlyOneWar() {
        assertEquals("diplomacy_military_alliance_requires_vote", judge.handleMilitaryAllianceWar(
                "A", "C", nations, WarReason.TRADE_CONFLICT, null, null).getFailureMessageKey());
        assertEquals(Status.PENDING, propose().getStatus());
        assertEquals(Status.ALREADY_PENDING, propose().getStatus());
        verify(wars, never()).openApprovedWar(any(), eq(nations));

        assertEquals(Status.APPROVED, application.castMilitaryWarVote(alliance, "C", "B", true, nations).getStatus());
        assertEquals(Status.NOT_FOUND, application.castMilitaryWarVote(alliance, "C", "B", true, nations).getStatus());
        var war = ArgumentCaptor.forClass(WarDeclaration.class);
        verify(wars).openApprovedWar(war.capture(), eq(nations));
        assertEquals(Set.of("A", "B"), war.getValue().attackers());
        assertEquals(Set.of("C"), war.getValue().defenders());
    }

    @Test
    void nationWithoutMilitaryAllianceCanDeclareDirectly() {
        when(organizations.getMilitaryAlliancesByNation("A")).thenReturn(List.of());

        assertTrue(judge.handleMilitaryAllianceWar("A", "C", nations,
                WarReason.TRADE_CONFLICT, null, null).isSuccess());
        verify(wars).openApprovedWar(eq(new WarDeclaration("A", "C", Set.of("A"), Set.of("C"), WarReason.TRADE_CONFLICT, "A", "C", null, null, true, true)), eq(nations));
    }

    @Test
    void closesApprovedProposalWithoutCreatingWarWhenTruceAppears() {
        assertEquals(Status.PENDING, propose().getStatus());
        when(nations.hasActiveWarTruce("B", "C")).thenReturn(true);

        assertEquals(Status.TRUCE, application.castMilitaryWarVote(alliance, "C", "B", true, nations).getStatus());
        assertFalse(MilitaryWarProposalStore.read(alliance).containsKey("C"));
        verify(wars, never()).openApprovedWar(any(), eq(nations));
    }

    @Test
    void closesProposalIfTheProposerLeavesBeforeTheVoteCompletes() {
        assertEquals(Status.PENDING, propose().getStatus());
        alliance.removeMemberNation("A");

        assertEquals("common_no_authority",
                application.castMilitaryWarVote(alliance, "C", "B", true, nations).getFailureMessageKey());
        assertTrue(MilitaryWarProposalStore.read(alliance).isEmpty());
    }

    @Test
    void closesRejectedProposalWithoutCreatingWar() {
        assertEquals(Status.PENDING, propose().getStatus());

        assertEquals(Status.REJECTED, application.castMilitaryWarVote(alliance, "C", "B", false, nations).getStatus());
        assertTrue(MilitaryWarProposalStore.read(alliance).isEmpty());
        verify(wars, never()).openApprovedWar(any(), eq(nations));
    }

    @Test
    void organizationApprovalDoesNotCreateAWarAndCapturesTheRequest() {
        var pending = organizations.startMilitaryWarVote(alliance, "A", "C", nations,
                WarReason.TRADE_CONFLICT, null, null);
        assertEquals(Status.PENDING, pending.status());

        var decision = organizations.castMilitaryWarVote(alliance, "C", "B", true, nations);
        assertEquals(new ApprovedWarRequest("A", "C", WarReason.TRADE_CONFLICT, "", ""), decision.approvedRequest());
        verify(wars, never()).openApprovedWar(any(), any());
    }

    @Test
    void participantSnapshotDoesNotTrackLaterMembershipOrNeutralityChanges() {
        when(organizations.isNationNeutral("B")).thenReturn(true);
        var snapshot = organizations.snapshotForDeclaration("A", "C");
        alliance.removeMemberNation("B");
        when(organizations.isNationNeutral("B")).thenReturn(false);

        assertTrue(snapshot.attackerAlliances().getFirst().hasMemberNation("B"));
        assertTrue(snapshot.neutral("B"));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.attackerAlliances().getFirst().members().clear());
    }

    private MilitaryWarVoteResult propose() {
        return application.startMilitaryWarVote(alliance, "A", "C", nations, WarReason.TRADE_CONFLICT, null, null);
    }

    private void markAsSubject() {
        var empire = new WDEorg("Empire", UUID.randomUUID(), "C", "Capital", "SOVEREIGN_EMPIRE");
        empire.addMemberNation("A");
        when(organizations.getSovereignEmpireByNation("A")).thenReturn(empire);
        when(organizations.isSovereignSubjectNation(empire, "A")).thenCallRealMethod();
    }
}
