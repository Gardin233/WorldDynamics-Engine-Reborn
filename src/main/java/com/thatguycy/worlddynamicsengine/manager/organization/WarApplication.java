package com.thatguycy.worlddynamicsengine.manager.organization;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.thatguycy.worlddynamicsengine.manager.governance.NationManager;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager.MilitaryWarResult;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager.IndependenceWarOutcome;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager.IndependenceWarResolutionResult;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager.PeaceTreatyClauseState;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager.PeaceTreatyProposalResult;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager.PeaceTreatyProposalState;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager.PeaceTreatyReviewResult;
import com.thatguycy.worlddynamicsengine.model.WDEorg;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.model.organization.SovereignSubjectState;
import com.thatguycy.worlddynamicsengine.model.war.WarReason;
import java.util.LinkedHashMap;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.plugin.java.JavaPlugin;

public final class WarApplication {
    private final OrgManager organizations;
    private final WarManager wars;
    private final WarStartJudge judge;

    public WarApplication(OrgManager organizations, WarManager wars, WarStartJudge judge) {
        this.organizations = organizations;
        this.wars = wars;
        this.judge = judge;
    }

    public void migrateLegacyState() {
        boolean changed = false;
        for (WDEorg org : organizations.getAllOrganizations()) changed |= wars.migrateOrganizationWars(org);
        changed |= wars.migrateLegacyIndependenceWarSides();
        if (changed) {
            wars.saveLedger();
            organizations.saveOrganizations();
        }
        wars.migrateLegacyPeaceTreatyTributes();
    }

    public void startCycles(JavaPlugin plugin) {
        wars.startGoalTracking();
        long interval = organizations.getSovereignWarParticipationCheckTicks();
        if (interval > 0L) {
            new BukkitRunnable() {
                @Override public void run() {
                    var combat = new LinkedHashMap<String, Boolean>();
                    for (WDEorg org : organizations.getAllOrganizations()) {
                        if (!org.isSovereignEmpire()) continue;
                        boolean independence = !wars.getActiveIndependenceWars(org).isEmpty();
                        if (independence || !wars.getActiveMilitaryWars(org).isEmpty()) {
                            combat.put(org.getOrganizationName(), independence);
                        }
                    }
                    organizations.processSovereignWarParticipation(combat);
                }
            }.runTaskTimer(plugin, interval, interval);
        }
        wars.startWarCycles();
    }

    public void enforceNeutralityOnStartup() {
        applyPendingResolutions();
        for (String nation : organizations.knownOrganizationNations()) enforceNeutralNation(nation);
    }

    public List<String> enforceNeutralNation(String nation) {
        if (!organizations.isNationNeutral(nation)) return List.of();
        // Clear wars before membership changes make their legacy organization scopes disappear.
        wars.clearWarsForNeutralNation(nation);
        return organizations.enforceNeutralNation(nation);
    }

    public boolean canPromoteSubjectAutonomy(WDEorg org, String nation) {
        return organizations.canPromoteSubjectAutonomy(org, nation) && !wars.hasActiveIndependenceWar(org, nation)
                && (organizations.getSubjectAutonomyTier(org, nation).canPromote() || !wars.isNationInActiveWar(nation));
    }

    public SovereignSubjectState.AutonomyTier promoteSubjectAutonomy(WDEorg org, String nation) {
        return canPromoteSubjectAutonomy(org, nation) ? organizations.promoteSubjectAutonomy(org, nation) : null;
    }

    public boolean peacefullyReleaseDominion(WDEorg org, String nation) {
        return canPromoteSubjectAutonomy(org, nation) && !wars.isNationInActiveWar(nation)
                && organizations.peacefullyReleaseDominion(org, nation);
    }

    public boolean adminSetSubject(WDEorg org, String nation, String field, String value) {
        return !wars.isNationInActiveWar(nation) && organizations.adminSetSubject(org, nation, field, value);
    }

    public boolean adminSetChairman(WDEorg org, String nation) {
        return org != null && org.getMemberNationNames().stream().noneMatch(wars::isNationInActiveWar)
                && organizations.adminSetChairman(org, nation);
    }

    public boolean setSubjectWarParticipationRequired(WDEorg org, String nation, boolean required) {
        return organizations.setSubjectWarParticipationRequired(org, nation, required,
                !wars.getActiveIndependenceWars(org).isEmpty());
    }

    public boolean startIndependenceWar(WDEorg org, String rebel, NationManager nations) {
        return org != null && judge.startAdministrativeWar(rebel, org.getChairmanNationName(),
                nations, WarReason.INDEPENDENCE).isSuccess();
    }

    public WDEorg resolveThreatOrganization(String name) {
        WDEorg org = organizations.getOrganization(name);
        return org != null && (org.isSovereignEmpire() || organizations.isMilitaryAlliance(org)) ? org : null;
    }

    public PeaceTreatyProposalResult proposePeaceTreaty(WDEorg org, String actor, String target,
            PeaceTreatyProposalState.ProposalType type, List<PeaceTreatyClauseState> clauses, NationManager nations) {
        applyPendingResolutions();
        var result = wars.proposePeaceTreaty(org, actor, target, type, clauses, nations);
        // A war goal may force acceptance during proposal submission.
        applyPendingResolutions();
        return result;
    }

    public PeaceTreatyReviewResult reviewPeaceTreaty(WDEorg org, String actor, String target,
                                                    boolean accept, NationManager nations) {
        applyPendingResolutions();
        var result = wars.reviewPeaceTreaty(org, actor, target, accept, nations);
        applyPendingResolutions();
        return result;
    }

    public IndependenceWarResolutionResult surrenderIndependenceWar(WDEorg org, String rebel) {
        applyPendingResolutions();
        var result = wars.surrenderIndependenceWar(org, rebel);
        applyPendingResolutions();
        return result;
    }

    public boolean adminResolveIndependence(WDEorg org, String rebel, IndependenceWarOutcome outcome) {
        applyPendingResolutions();
        var result = wars.adminResolveIndependence(org, rebel, outcome);
        applyPendingResolutions();
        return result;
    }

    void applyPendingResolutions() {
        for (WarResolution resolution : wars.pendingResolutions()) {
            // A crash before acknowledgement can replay these membership changes without re-settling the war.
            organizations.applyWarResolution(resolution);
            wars.acknowledgeResolution(resolution.id());
        }
    }

    public enum Authority {
        NATIONAL, ALLIANCE, DIPLOMATIC
    }

    public record NationDeclaration(MilitaryWarResult war, WDEorg alliance, MilitaryWarVoteResult vote) {}

    public NationDeclaration declareNationWar(Player player, String actor, String target, NationManager nations,
            Authority authority, WDEorg requestedAlliance, WarReason reason, String goalTown, String goalOrganization) {
        if (!hasNationAuthority(player, actor, nations, authority)) {
            return new NationDeclaration(WarStartJudge.failure("common_no_authority"), null, null);
        }
        if (requestedAlliance != null && (!organizations.isMilitaryAlliance(requestedAlliance)
                || !requestedAlliance.hasMemberNation(actor))) {
            return new NationDeclaration(WarStartJudge.failure("common_no_authority"), null, null);
        }
        List<WDEorg> alliances = organizations.getMilitaryAlliancesByNation(actor);
        WDEorg alliance = requestedAlliance != null ? requestedAlliance : alliances.isEmpty() ? null : alliances.getFirst();
        return alliance == null
                ? new NationDeclaration(judge.handleMilitaryAllianceWar(actor, target, nations, reason, goalTown, goalOrganization), null, null)
                : new NationDeclaration(null, alliance, startMilitaryWarVote(alliance, actor, target, nations, reason,
                        goalTown, goalOrganization));
    }

    MilitaryWarVoteResult startMilitaryWarVote(WDEorg alliance, String actor, String target, NationManager nations,
                                                WarReason reason, String town, String organization) {
        var denial = judge.validateNationWar(actor, target, nations, reason, town, organization);
        return denial == null
                ? finishBallot(organizations.startMilitaryWarVote(alliance, actor, target, nations, reason, town, organization), nations)
                : voteFailure(denial);
    }

    MilitaryWarVoteResult castMilitaryWarVote(WDEorg alliance, String target, String actor, boolean support,
                                               NationManager nations) {
        return finishBallot(organizations.castMilitaryWarVote(alliance, target, actor, support, nations), nations);
    }

    private MilitaryWarVoteResult finishBallot(OrgManager.WarBallot ballot, NationManager nations) {
        if (ballot.failureKey() != null) return MilitaryWarVoteResult.invalid(ballot.failureKey());
        if (ballot.approvedRequest() == null) return MilitaryWarVoteResult.ballot(ballot.status(), ballot.proposal());
        var result = judge.startApprovedWar(ballot.approvedRequest(), nations);
        return result.isSuccess() ? MilitaryWarVoteResult.approved(result, ballot.proposal()) : voteFailure(result);
    }

    public MilitaryWarVoteResult vote(Player player, String actor, WDEorg alliance, String target,
            boolean support, NationManager nations) {
        if (!hasNationAuthority(player, actor, nations, Authority.ALLIANCE)
                || alliance == null || !alliance.hasMemberNation(actor)) {
            return MilitaryWarVoteResult.invalid("common_no_authority");
        }
        return castMilitaryWarVote(alliance, target, actor, support, nations);
    }

    private boolean hasNationAuthority(Player player, String actor, NationManager nations, Authority authority) {
        if (player == null || actor == null || nations == null || !player.hasPermission("wde.player")) return false;
        Town home = TownyAPI.getInstance().getTown(player);
        Nation nation = home == null ? null : home.getNationOrNull();
        if (nation == null || !actor.equalsIgnoreCase(nation.getName())) return false;
        WDEnation data = nations.getNation(actor);
        if (authority == Authority.NATIONAL && data == null) return false;
        String playerName = player.getName();
        if (nations.hasNationExecutiveAuthority(actor, playerName)) return true;
        if (data == null) return false;
        return switch (authority) {
            case NATIONAL -> playerName.equalsIgnoreCase(data.getArmyCommander());
            case ALLIANCE -> playerName.equalsIgnoreCase(data.getGovernmentLeader())
                    || playerName.equalsIgnoreCase(data.getArmyLeader());
            case DIPLOMATIC -> playerName.equalsIgnoreCase(data.getGovernmentLeader())
                    || playerName.equalsIgnoreCase(data.getArmyCommander());
        };
    }

    private MilitaryWarVoteResult voteFailure(MilitaryWarResult denial) {
        return switch (denial.getFailureMessageKey()) {
            case "org_neutral_war_forbidden", "diplomacy_target_nation_peace_protected" ->
                    MilitaryWarVoteResult.ballot(MilitaryWarVoteResult.Status.PEACE_PROTECTED, null);
            case "org_war_vote_already_active" -> MilitaryWarVoteResult.ballot(MilitaryWarVoteResult.Status.ACTIVE_WAR, null);
            case "org_war_vote_target_truce" -> MilitaryWarVoteResult.ballot(MilitaryWarVoteResult.Status.TRUCE, null);
            default -> MilitaryWarVoteResult.invalid(denial.getFailureMessageKey(), denial.getFailureMessageArgs());
        };
    }

}
