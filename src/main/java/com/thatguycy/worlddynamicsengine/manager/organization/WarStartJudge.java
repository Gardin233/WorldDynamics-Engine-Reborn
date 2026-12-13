package com.thatguycy.worlddynamicsengine.manager.organization;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.thatguycy.worlddynamicsengine.manager.governance.NationManager;
import com.thatguycy.worlddynamicsengine.manager.governance.TownManager;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager.MilitaryWarResult;
import com.thatguycy.worlddynamicsengine.manager.organization.OrganizationWarSnapshot.Alliance;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager.TownWarStartResult;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.model.WDEtown;
import com.thatguycy.worlddynamicsengine.model.war.WarGoalType;
import com.thatguycy.worlddynamicsengine.model.war.WarReason;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Validates declaration requests and assembles the two sides from snapshots. */
public final class WarStartJudge {
    private final JavaPlugin plugin;
    private final TownManager townManager;
    private final OrgManager organizations;
    private final WarManager wars;

    public WarStartJudge(JavaPlugin plugin, TownManager townManager, OrgManager organizations, WarManager wars) {
        this.plugin = plugin;
        this.townManager = townManager;
        this.organizations = organizations;
        this.wars = wars;
    }

    private boolean hasTownAuthority(Player player, Town town) {
        return player != null && player.hasPermission("wde.player") && town != null && town.getMayor() != null
                && town.getMayor().getUUID().equals(player.getUniqueId());
    }

    public TownWarStartResult declareTownWar(Player player, Town town, String targetName, WarReason reason) {
        if (!hasTownAuthority(player, town)) return TownWarStartResult.failed("common_no_authority");
        Town target = TownyAPI.getInstance().getTown(targetName);
        return target == null ? TownWarStartResult.failed("town_not_found", targetName)
                : startTownWarDetailed(town, target, reason);
    }

    public MilitaryWarResult declareTownIndependence(Player player, Town town, String target, NationManager nations) {
        return hasTownAuthority(player, town) ? declareTownIndependence(town, target, nations) : failure("common_no_authority");
    }

    private String subjectFailure(OrganizationWarSnapshot snapshot, WarReason reason) {
        return reason != WarReason.INDEPENDENCE && snapshot.overlord() != null
                ? "war_subject_declaration_forbidden" : null;
    }

    static MilitaryWarResult failure(String key, Object... args) {
        MilitaryWarResult result = new MilitaryWarResult();
        result.fail(key, args);
        return result;
    }

    MilitaryWarResult handleMilitaryAllianceWar(String attackerNationName, String defenderNationName,
            NationManager nationManager, WarReason reason, String goalTownName, String goalOrganizationName) {
        var snapshot = organizations.snapshotForDeclaration(attackerNationName, defenderNationName);
        String subjectError = subjectFailure(snapshot, reason);
        if (subjectError != null) return failure(subjectError);
        if (!snapshot.attackerAlliances().isEmpty()) {
            return failure("diplomacy_military_alliance_requires_vote");
        }
        return openNationWar(attackerNationName, defenderNationName, nationManager, reason, goalTownName, goalOrganizationName, snapshot);
    }

    /** 管理员指令可跳过联盟表决，但仍执行战争合法性检查。 */
    public MilitaryWarResult startAdministrativeWar(String actor, String target, NationManager nations, WarReason reason) {
        return startApprovedWar(new ApprovedWarRequest(actor, target, reason, null, null), nations);
    }

    MilitaryWarResult startApprovedWar(ApprovedWarRequest request, NationManager nations) {
        return openNationWar(request.declarer(), request.target(), nations, request.reason(), request.goalTown(),
                request.goalOrganization(), organizations.snapshotForDeclaration(request.declarer(), request.target()));
    }

    MilitaryWarResult validateNationWar(String actor, String target, NationManager nations,
                                       WarReason reason, String town, String organization) {
        return validateNationWar(actor, target, nations, reason, town, organization,
                organizations.snapshotForDeclaration(actor, target));
    }

    private MilitaryWarResult validateNationWar(String attackerNationName, String defenderNationName,
            NationManager nationManager, WarReason reason, String goalTownName, String goalOrganizationName,
            OrganizationWarSnapshot snapshot) {
        if (attackerNationName == null || defenderNationName == null || nationManager == null
                || attackerNationName.equalsIgnoreCase(defenderNationName)) {
            return failure("war_declaration_blocked");
        }
        if (nationManager.getNation(attackerNationName) == null) return failure("nation_not_found_with_name", attackerNationName);
        if (nationManager.getNation(defenderNationName) == null) return failure("nation_not_found_with_name", defenderNationName);
        String subjectError = subjectFailure(snapshot, reason);
        if (subjectError != null) return failure(subjectError);
        if (snapshot.neutral(attackerNationName)) {
            return failure("org_neutral_war_forbidden");
        }
        if (snapshot.neutral(defenderNationName) || nationManager.isNationPeaceProtected(defenderNationName)) {
            return failure("diplomacy_target_nation_peace_protected", defenderNationName);
        }

        var attackerAlliances = snapshot.attackerAlliances();
        var defenderAlliances = snapshot.defenderAlliances();
        if (attackerAlliances.stream().anyMatch(a -> a.hasMemberNation(defenderNationName))) {
            return failure("war_target_same_military_alliance", defenderNationName);
        }
        var declaring = declarationSide(attackerNationName, attackerAlliances, reason, true, attackerNationName, snapshot);
        var opposing = declarationSide(defenderNationName, defenderAlliances, reason, false, attackerNationName, snapshot);
        var state = wars.snapshotForDeclaration(attackerNationName, defenderNationName, declaring, opposing,
                nationManager, false);
        if (state.activeWar()) {
            return failure("org_war_vote_already_active", defenderNationName);
        }
        String reasonError = warReasonFailure(reason, attackerNationName, defenderNationName, snapshot);
        if (reasonError != null) return failure(reasonError);
        String goalError = validateWarGoalSelection(reason, attackerNationName, defenderNationName,
                goalTownName, goalOrganizationName, snapshot);
        if (goalError != null) return failure(goalError);
        if (!state.truces().isEmpty()) {
            return failure("org_war_vote_target_truce", defenderNationName);
        }

        return null;
    }

    private MilitaryWarResult openNationWar(String attackerNationName, String defenderNationName,
            NationManager nationManager, WarReason reason, String goalTownName, String goalOrganizationName,
            OrganizationWarSnapshot snapshot) {
        MilitaryWarResult denial = validateNationWar(attackerNationName, defenderNationName, nationManager,
                reason, goalTownName, goalOrganizationName, snapshot);
        if (denial != null) return denial;
        var attackerAlliances = snapshot.attackerAlliances();
        var defenderAlliances = snapshot.defenderAlliances();
        MilitaryWarResult result = new MilitaryWarResult();
        result.attackerAllianceInvolved = reason == WarReason.INDEPENDENCE
                ? !defenderAlliances.isEmpty() : !attackerAlliances.isEmpty();
        result.defenderAllianceInvolved = reason == WarReason.INDEPENDENCE
                ? !attackerAlliances.isEmpty() : !defenderAlliances.isEmpty();

        Map<Alliance, Set<String>> overlaps = new LinkedHashMap<>();
        for (Alliance attackerAlliance : attackerAlliances) {
            for (Alliance defenderAlliance : defenderAlliances) {
                for (String member : attackerAlliance.members()) {
                    if (defenderAlliance.hasMemberNation(member)) {
                        overlaps.computeIfAbsent(attackerAlliance, ignored -> new LinkedHashSet<>()).add(member);
                    }
                }
            }
        }

        Set<String> declaredSide = reason == WarReason.INDEPENDENCE ? new LinkedHashSet<>(Set.of(attackerNationName))
                : collectWarSide(attackerNationName, attackerAlliances, overlaps, snapshot);
        Set<String> targetSide = declarationSide(defenderNationName, defenderAlliances,
                reason, false, attackerNationName, snapshot);
        Set<String> attackerSide = reason == WarReason.INDEPENDENCE ? targetSide : declaredSide;
        Set<String> defenderSide = reason == WarReason.INDEPENDENCE ? declaredSide : targetSide;
        defenderSide.removeIf(defender -> attackerSide.stream().anyMatch(defender::equalsIgnoreCase));
        String warDefenderLeader = reason == WarReason.INDEPENDENCE ? attackerNationName : defenderNationName;
        String warAttackerLeader = reason == WarReason.INDEPENDENCE ? defenderNationName : attackerNationName;
        if (defenderSide.isEmpty() || !defenderSide.contains(warDefenderLeader)) {
            result.fail("war_target_same_military_alliance", defenderNationName);
            return result;
        }
        var finalState = wars.snapshotForDeclaration(attackerNationName, defenderNationName,
                attackerSide, defenderSide, nationManager, false);
        if (!finalState.truces().isEmpty()) return failure("org_war_vote_target_truce", defenderNationName);

        overlaps.forEach((alliance, members) -> result.removedFromAttackerAlliances.addAll(
                organizations.removeConflictingAllianceMembers(alliance.name(), members)));
        result.hostilePairsApplied = attackerSide.size() * defenderSide.size();
        boolean forcedTreatyAllowed = attackerAlliances.isEmpty() && defenderAlliances.isEmpty()
                && defenderSide.size() == 1
                && (attackerSide.size() == 1 || reason == WarReason.IMPERIAL_CONQUEST);
        String selectedOrganization = goalOrganizationName;
        if (reason == WarReason.DESTROY_THREAT && (selectedOrganization == null || selectedOrganization.isBlank())) {
            selectedOrganization = snapshot.threatNames(defenderNationName).getFirst();
        }
        wars.openApprovedWar(new WarDeclaration(warAttackerLeader, warDefenderLeader, attackerSide, defenderSide,
                reason, attackerNationName, defenderNationName, goalTownName, selectedOrganization,
                forcedTreatyAllowed, true), nationManager);

        return result;
    }

    private Set<String> declarationSide(String nation, List<Alliance> alliances, WarReason reason,
                                        boolean attacker, String rebel, OrganizationWarSnapshot snapshot) {
        if (reason != WarReason.INDEPENDENCE) return collectWarSide(nation, alliances, Map.of(), snapshot);
        if (attacker) return new LinkedHashSet<>(Set.of(rebel));
        Set<String> side = collectWarSide(nation, alliances, Map.of(), snapshot);
        side.removeIf(member -> member.equalsIgnoreCase(rebel));
        return side;
    }

    private Set<String> collectWarSide(String primaryNation, List<Alliance> alliances,
                                       Map<Alliance, Set<String>> exclusions, OrganizationWarSnapshot snapshot) {
        Set<String> nations = new LinkedHashSet<>();
        nations.add(primaryNation);
        for (Alliance alliance : alliances) {
            Set<String> excluded = exclusions.getOrDefault(alliance, Set.of());
            for (String member : alliance.members()) {
                if (!excluded.contains(member)) nations.add(member);
            }
        }
        for (var empire : snapshot.empires()) {
            if (nations.contains(empire.chairman())) nations.addAll(empire.requiredSubjects());
        }
        nations.removeIf(snapshot::neutral);
        return nations;
    }

    public MilitaryWarResult declareTownIndependence(Town town, String target, NationManager nations) {
        MilitaryWarResult result = new MilitaryWarResult();
        var engine = (com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin;
        if (!engine.isRegularTownWarParticipationAllowed()) {
            result.fail("war_town_regular_disabled"); return result;
        }
        String actor = town == null ? null : "town:" + town.getName();
        var snapshot = organizations.snapshotForDeclaration(actor, target);
        String error = warReasonFailure(WarReason.INDEPENDENCE, actor, target, snapshot);
        if (error != null) { result.fail(error); return result; }
        if (town == null || town.isNeutral() || snapshot.neutral(target)) {
            result.fail("org_neutral_war_forbidden"); return result;
        }
        var attackers = collectWarSide(target, snapshot.defenderAlliances(), Map.of(), snapshot);
        var state = wars.snapshotForDeclaration(actor, target, Set.of(actor), attackers, nations, false);
        if (state.activeWar()) {
            result.fail("org_war_vote_already_active", target); return result;
        }
        if (state.hasTruce(actor, target)) {
            result.fail("org_war_vote_target_truce", target); return result;
        }
        for (String attacker : attackers) {
            if (state.hasTruce(actor, attacker)) {
                result.fail("org_war_vote_target_truce", attacker); return result;
            }
        }
        wars.openApprovedWar(new WarDeclaration(target, actor, attackers, Set.of(actor), WarReason.INDEPENDENCE,
                actor, target, null, null, snapshot.defenderAlliances().isEmpty() && attackers.size() == 1, false), nations);
        result.hostilePairsApplied = attackers.size();
        return result;
    }

    public TownWarStartResult startTownWarDetailed(Town attacker, Town defender, WarReason reason) {
        var engine = (com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin;
        if (!engine.isRegularTownWarParticipationAllowed() || attacker == null || defender == null
                || attacker == defender || reason == null || reason == WarReason.INDEPENDENCE
                || reason == WarReason.DESTROY_THREAT || reason == WarReason.IMPERIAL_CONQUEST) {
            if (!engine.isRegularTownWarParticipationAllowed()) {
                return TownWarStartResult.failed("war_town_regular_disabled");
            }
            if (attacker == null || defender == null) {
                return TownWarStartResult.failed("town_not_found_generic");
            }
            return TownWarStartResult.failed("war_reason_invalid");
        }
        if (attacker.isNeutral() || defender.isNeutral()) {
            return TownWarStartResult.failed("war_town_neutral_blocked");
        }
        var aNation = attacker.getNationOrNull();
        var dNation = defender.getNationOrNull();
        String reasonError = warReasonFailure(reason, aNation == null ? null : aNation.getName(),
                dNation == null ? null : dNation.getName());
        if (reasonError != null) return TownWarStartResult.failed(reasonError);
        String goalTownName = WarGoalType.forReason(reason) == WarGoalType.CAPTURE_TOWN
                ? defender.getName() : null;
        String goalDefenderId = dNation == null ? "town:" + defender.getName() : dNation.getName();
        String goalError = validateWarGoalSelection(reason, aNation == null ? null : aNation.getName(),
                goalDefenderId, goalTownName, null);
        if (goalError != null) return TownWarStartResult.failed(goalError);
        String a = "town:" + attacker.getName(), d = "town:" + defender.getName();
        var state = wars.snapshotForDeclaration(a, d, Set.of(a), Set.of(d), engine.getNationManager(), true);
        if (state.hasTruce(a, d)) {
            return TownWarStartResult.failed("war_town_target_truce", defender.getName());
        }
        if (attacker.getNationOrNull() != null && attacker.getNationOrNull() == defender.getNationOrNull()) {
            return TownWarStartResult.failed("war_town_same_nation");
        }
        if (state.activeWar()) {
            return TownWarStartResult.failed("war_town_already_active", defender.getName());
        }
        wars.openApprovedWar(new WarDeclaration(a, d, Set.of(a), Set.of(d), reason, aNation == null ? a : aNation.getName(),
                goalDefenderId, goalTownName, null, false, false), engine.getNationManager());
        return TownWarStartResult.success();
    }

    public String warReasonFailure(WarReason reason, String actor, String target) {
        return warReasonFailure(reason, actor, target, organizations.snapshotForDeclaration(actor, target));
    }

    private String warReasonFailure(WarReason reason, String actor, String target, OrganizationWarSnapshot snapshot) {
        if (reason == WarReason.DESTROY_THREAT && snapshot.threatNames(target).isEmpty()) {
            return "war_reason_requires_threat_chairman";
        }
        if (reason == null) return "war_reason_invalid";
        var engine = (com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin;
        NationManager nations = engine.getNationManager();
        WDEnation attacker = nations.getNation(actor), defender = nations.getNation(target);
        return switch (reason) {
            case INDEPENDENCE -> IndependenceWarRule.isValid(actor, target, snapshot.overlord())
                    ? null : "war_reason_independence_invalid";
            case IMPERIAL_CONQUEST -> {
                var empire = organizations.getSovereignEmpireByNation(actor);
                if (empire == null || !actor.equalsIgnoreCase(empire.getChairmanNationName())) {
                    yield "war_reason_requires_empire_chairman";
                }
                var targetEmpire = organizations.getSovereignEmpireByNation(target);
                boolean targetIsEmpireChairman = targetEmpire != null
                        && target.equalsIgnoreCase(targetEmpire.getChairmanNationName());
                boolean eligible = defender != null && !empire.hasMemberNation(target)
                        && !targetIsEmpireChairman;
                yield eligible ? null : "war_reason_imperial_conquest_target_invalid";
            }
            case HOLY_WAR -> {
                String ownIdeology = attacker == null ? null : attacker.getReligionName();
                String enemyIdeology = defender == null ? null : defender.getReligionName();
                boolean eligible = ownIdeology != null && !ownIdeology.isBlank() && !"None".equalsIgnoreCase(ownIdeology)
                        && enemyIdeology != null && !enemyIdeology.isBlank() && !"None".equalsIgnoreCase(enemyIdeology)
                        && !ownIdeology.equalsIgnoreCase(enemyIdeology);
                yield eligible ? null : "war_reason_requires_different_ideologies";
            }
            case EXPORT_REVOLUTION -> attacker != null && "DEMOCRACY".equalsIgnoreCase(attacker.getGovernmentType())
                    ? null : "war_reason_requires_democracy";
            case RECONQUEST -> {
                Nation enemy = nations.getTownyNation(target);
                boolean eligible = actor != null && enemy != null && enemy.getTowns().stream()
                        .map(town -> townManager.getTown(town.getName())).filter(java.util.Objects::nonNull)
                        .anyMatch(town -> com.thatguycy.worlddynamicsengine.manager.war.TownOwnershipHistory.qualifies(engine, town, actor));
                yield eligible ? null : "war_reason_requires_lost_town";
            }
            case TRADE_CONFLICT -> snapshot.tradeSanctioned() ? null : "war_reason_requires_trade_blockade";
            case HUMILIATE_RIVAL -> hostileToward(attacker, defender, nations) && hostileToward(defender, attacker, nations)
                    ? null : "war_reason_requires_mutual_hostility";
            default -> null;
        };
    }

    public List<String> getWarGoalTownOptions(WarReason reason, String attackerNationName, String targetNationName) {
        Nation target = organizations.resolveTownyNation(targetNationName);
        if (target == null || WarGoalType.forReason(reason) != WarGoalType.CAPTURE_TOWN) return List.of();
        com.thatguycy.worlddynamicsengine.WorldDynamicsEngine engine =
                (com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin;
        return target.getTowns().stream()
                .map(Town::getName)
                .filter(name -> {
                    if (reason != WarReason.RECONQUEST) return true;
                    WDEtown record = townManager.getTown(name);
                    return record != null && com.thatguycy.worlddynamicsengine.manager.war.TownOwnershipHistory
                            .qualifies(engine, record, attackerNationName);
                })
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    public List<String> getThreatOrganizationOptions(String targetNationName) {
        return organizations.snapshotForDeclaration(null, targetNationName).threatNames(targetNationName);
    }

    public String validateWarGoalSelection(WarReason reason, String attackerNationName,
            String targetNationName, String goalTownName, String goalOrganizationName) {
        return validateWarGoalSelection(reason, attackerNationName, targetNationName, goalTownName, goalOrganizationName,
                organizations.snapshotForDeclaration(attackerNationName, targetNationName));
    }

    private String validateWarGoalSelection(WarReason reason, String attackerNationName,
            String targetNationName, String goalTownName, String goalOrganizationName, OrganizationWarSnapshot snapshot) {
        WarGoalType goalType = WarGoalType.forReason(reason);
        if (goalType == WarGoalType.NONE) {
            return reason == WarReason.TRADE_CONFLICT ? null : "war_goal_reason_unsupported";
        }
        if (goalType == WarGoalType.CAPTURE_TOWN) {
            if (goalTownName == null || goalTownName.isBlank()) return "war_goal_town_required";
            Town goalTown = TownyAPI.getInstance().getTown(goalTownName);
            if (goalTown == null) return "war_goal_town_not_target";
            if (targetNationName != null && targetNationName.startsWith("town:")) {
                if (!goalTown.getName().equalsIgnoreCase(targetNationName.substring(5))) {
                    return "war_goal_town_not_target";
                }
            } else if (goalTown.getNationOrNull() == null
                    || !goalTown.getNationOrNull().getName().equalsIgnoreCase(targetNationName)) {
                return "war_goal_town_not_target";
            }
            if (reason == WarReason.RECONQUEST) {
                WDEtown town = townManager.getTown(goalTown.getName());
                com.thatguycy.worlddynamicsengine.WorldDynamicsEngine engine =
                        (com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin;
                if (town == null || !com.thatguycy.worlddynamicsengine.manager.war.TownOwnershipHistory
                        .qualifies(engine, town, attackerNationName)) {
                    return "war_goal_town_not_reconquest";
                }
            }
            return null;
        }
        if (goalType == WarGoalType.OCCUPY_CAPITAL) {
            String capitalOwner = reason == WarReason.INDEPENDENCE
                    ? attackerNationName : targetNationName;
            if (capitalOwner != null && capitalOwner.startsWith("town:")) {
                return TownyAPI.getInstance().getTown(capitalOwner.substring(5)) == null
                        ? "war_goal_target_capital_missing" : null;
            }
            Nation target = organizations.resolveTownyNation(capitalOwner);
            return target == null || target.getCapital() == null
                    ? "war_goal_target_capital_missing" : null;
        }
        if (reason == WarReason.DESTROY_THREAT) {
            List<String> candidates = snapshot.threatNames(targetNationName);
            if (goalOrganizationName == null || goalOrganizationName.isBlank()) {
                return candidates.size() == 1 ? null : "war_goal_organization_required";
            }
            return candidates.contains(goalOrganizationName) ? null : "war_goal_organization_not_target";
        }
        return null;
    }

    private boolean hostileToward(WDEnation actor, WDEnation target, NationManager nations) {
        if (actor == null || target == null) return false;
        Nation a = nations.getTownyNation(actor.getNationName()), d = nations.getTownyNation(target.getNationName());
        return a != null && d != null && a.hasEnemy(d) || actor.getDiplomaticRelations().entrySet().stream()
                .anyMatch(entry -> entry.getKey().equalsIgnoreCase(target.getNationName()) && "unfriendly".equalsIgnoreCase(entry.getValue()));
    }
}
