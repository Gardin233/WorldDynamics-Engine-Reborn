package com.thatguycy.worlddynamicsengine.command.governance;

import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.thatguycy.worlddynamicsengine.manager.governance.NationManager;
import com.thatguycy.worlddynamicsengine.manager.governance.ResidentManager;
import com.thatguycy.worlddynamicsengine.manager.governance.TownManager;
import com.thatguycy.worlddynamicsengine.manager.organization.OrgManager;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.model.WDEorg;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import com.thatguycy.worlddynamicsengine.model.WDEtown;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.thatguycy.worlddynamicsengine.util.TextColors;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.OfflinePlayer;

/**
 * 处理国家政体、职位、选举、税制和军队指令，并核验当前 Towny 归属及操作角色。
 */
public class NationCommand implements CommandExecutor {

    private NationManager nationManager;
    private ResidentManager residentManager;

    public NationCommand(NationManager nationManager, ResidentManager residentManager) {
        this.nationManager = nationManager;
        this.residentManager = residentManager;
    }

    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player player && (args.length == 1 || args.length == 2 && "menu".equalsIgnoreCase(args[1]))) {
            WorldDynamicsEngine.getInstance().getPlayerMenuManager().openNationManagement(player, null);
            return true;
        }
        // 检查是否提供了国家子命令和国家名称
        if (args.length < 2) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_root"));
            return true;
        }

        // args[0] 是“nation”，args[1] 应为国家名称
        String nationName = args[1];
        WDEnation nation = nationManager.getNation(nationName);

        // 如果只提供国家名称，则显示国家信息
        if (args.length == 2) {
            return displayNationInfo(sender, nationName, nation);
        }

        // 处理包含额外子命令的情况
        else if (args.length > 2) {
            switch (args[2].toLowerCase()) {
                case "menu":
                    if (sender instanceof Player player) {
                        WorldDynamicsEngine.getInstance().getPlayerMenuManager().openNationManagement(player, nationName);
                    } else {
                        sender.sendMessage(TextColors.RED + msg("common_only_players"));
                    }
                    return true;
                case "banner":
                    if (nation == null) {
                        sender.sendMessage(TextColors.RED + msg("nation_not_found_with_name", nationName));
                        return true;
                    }
                    return BannerBindingCommand.execute(sender, "nation", nationName,
                            args.length == 4 ? args[3] : null, nation.getBannerDesign(),
                            () -> sender instanceof Player player
                                    && nationManager.hasNationExecutiveAuthority(nationName, player.getName()),
                            nation::setBannerDesign, nationManager::saveNations);
                case "illegalguild":
                    return handleIllegalGuild(sender, nationName, args);
                case "hireguild":
                    return handleGuildEmployment(sender, nationName, args, true);
                case "fireguild":
                    return handleGuildEmployment(sender, nationName, args, false);
                case "setgovtype":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleSetGovType(sender, nation, args, WorldDynamicsEngine.getInstance());
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "setgovleader":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleSetGovLeader(sender, nation, args, WorldDynamicsEngine.getInstance());
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "startelection":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleStartDemocracyElection(sender, nation);
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "voteleader":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleVoteGovLeader(sender, nation, args);
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "votearmycommander":
                    if (WorldDynamicsEngine.getInstance().armyEnabled) {
                        return handleVoteArmyCommander(sender, nation, args);
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "voteposition":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleVoteGovernmentPosition(sender, nation, args);
                    }
                    return unavailable(sender);
                case "addgovmember":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleAddGovMember(sender, nation, args, WorldDynamicsEngine.getInstance());
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "appointposition":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleAppointGovernmentPosition(sender, nation, args);
                    }
                    return unavailable(sender);
                case "dismissposition":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleDismissGovernmentPosition(sender, nation, args);
                    }
                    return unavailable(sender);
                case "withdraw":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleWithdrawNationTreasury(sender, nation, args);
                    }
                    return unavailable(sender);
                case "historyadd":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleAddCustomHistoryEntry(sender, nation, args);
                    }
                    return unavailable(sender);
                case "historyedit":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleEditCustomHistoryEntry(sender, nation, args);
                    }
                    return unavailable(sender);
                case "kickgovmember":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleKickGovMember(sender, nation, args, WorldDynamicsEngine.getInstance());
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "appointarmycommander":
                    if (WorldDynamicsEngine.getInstance().armyEnabled) {
                        return handleAppointArmyCommander(sender, nation, args, WorldDynamicsEngine.getInstance());
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "enlistarmymember":
                    if (WorldDynamicsEngine.getInstance().armyEnabled) {
                        return handleEnlistArmyMember(sender, nation, args, WorldDynamicsEngine.getInstance());
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "dischargearmymember":
                    if (WorldDynamicsEngine.getInstance().armyEnabled) {
                        return handleDischargeArmyMember(sender, nation, args, WorldDynamicsEngine.getInstance());
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "tpconscript":
                    if (WorldDynamicsEngine.getInstance().armyEnabled) {
                        return handleTeleportToConscript(sender, nation, args);
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "tpchaircommander":
                    if (WorldDynamicsEngine.getInstance().armyEnabled) {
                        return handleTeleportToChairmanCommander(sender, nation, args);
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "adddiplomat":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        if (args.length < 4) {
                            sender.sendMessage(TextColors.RED + msg("nation_usage_adddiplomat"));
                            return true;
                        }
                        if (!hasNationAuthority(sender, nationManager)) {
                            sender.sendMessage(TextColors.RED + msg("common_no_authority"));
                            return true;
                        }
                        return handleAddDiplomat(sender, args[3], residentManager);
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "removediplomat":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        if (args.length < 4) {
                            sender.sendMessage(TextColors.RED + msg("nation_usage_removediplomat"));
                            return true;
                        }
                        if (!hasNationAuthority(sender, nationManager)) {
                            sender.sendMessage(TextColors.RED + msg("common_no_authority"));
                            return true;
                        }
                        return handleRemoveDiplomat(sender, args[3], residentManager);
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                case "settowntax":
                    if (WorldDynamicsEngine.getInstance().govEnabled) {
                        return handleSetTownTax(sender, nation, args);
                    } else {
                        sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                        return true;
                    }
                default:
                    sender.sendMessage(TextColors.RED + WorldDynamicsEngine.getInstance().getLocaleMessage(WorldDynamicsEngine.getInstance().userLang, "unknownsub"));
                    return true;
            }
        }

        return true;
    }


    private boolean displayNationInfo(CommandSender sender, String nationName, WDEnation nation) {
        if (nation == null) {
            sender.sendMessage(TextColors.RED + msg("nation_not_found_with_name", nationName));
            return true;
        }

        // 以类似 Towny /t 和 /n 命令的格式显示国家信息
        sender.sendMessage(TextColors.GOLD + msg("nation_info_header", nationName));
        sender.sendMessage(TextColors.YELLOW + msg("nation_info_government_type") + TextColors.WHITE + formatNationGovernmentType(nation.getGovernmentType()));
        sender.sendMessage(TextColors.YELLOW + msg("nation_info_religion") + TextColors.WHITE + nation.getReligionName());
        sender.sendMessage(TextColors.YELLOW + msg("nation_info_government_leader") + TextColors.WHITE + nation.getGovernmentLeader());

        // 格式化政府成员列表
        String membersList = String.join(", ", nation.getGovernmentMembers());
        sender.sendMessage(TextColors.YELLOW + msg("nation_info_government_members") + TextColors.WHITE + (membersList.isEmpty() ? msg("common_none") : membersList));
        var positionRegistry = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
        if (positionRegistry != null) {
            for (var position : positionRegistry.getPositions()) {
                List<String> holders = positionRegistry.getMembers(nationName, position.id());
                if (!holders.isEmpty() || "parliamentarian".equals(position.id())) {
                    sender.sendMessage(TextColors.YELLOW + formatGovernmentPositionName(position) + ": "
                            + TextColors.WHITE + String.join(", ", holders) + TextColors.GRAY
                            + " (" + holders.size() + "/" + positionRegistry.getMaximumMembers(nationName, position.id()) + ")");
                }
                String positionCandidate = nationManager.getGovernmentPositionElectionCandidate(nation, position.id());
                if (positionCandidate != null) {
                    sender.sendMessage(TextColors.YELLOW + msg("nation_info_position_election",
                            formatGovernmentPositionName(position), positionCandidate));
                }
            }
        }

        sender.sendMessage(TextColors.YELLOW + msg("nation_info_army_commander") + TextColors.WHITE + nation.getArmyLeader());

        // 格式化政府成员列表
        String armyMembersList = String.join(", ", nation.getArmyMembers());
        sender.sendMessage(TextColors.YELLOW + msg("nation_info_army_members") + TextColors.WHITE + (armyMembersList.isEmpty() ? msg("common_none") : armyMembersList));
        String townList = String.join(", ", nation.getTownNames());
        sender.sendMessage(TextColors.YELLOW + msg("nation_info_towns") + TextColors.WHITE + (townList.isEmpty() ? msg("common_none") : townList));
        boolean showElections = governmentSelection(nation)
                != com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.DIRECT_APPOINTMENT;
        if (showElections && nation.hasActiveElection()) {
            if (isScheduledElectionGovernment(nation) && !nation.getGovernmentLeaderCandidates().isEmpty()) {
                sender.sendMessage(TextColors.YELLOW + msg("nation_info_pending_leader_vote") + TextColors.WHITE + formatCandidateList(nation.getGovernmentLeaderCandidates()));
                sender.sendMessage(TextColors.YELLOW + msg("nation_info_current_votes") + TextColors.WHITE + summarizeCandidateVotes(nationManager.countGovernmentLeaderBallots(nation)));
            } else if (nation.getPendingGovernmentLeader() != null && !nation.getPendingGovernmentLeader().equalsIgnoreCase("None")) {
                sender.sendMessage(TextColors.YELLOW + msg("nation_info_pending_leader_vote") + TextColors.WHITE + nation.getPendingGovernmentLeader());
                sender.sendMessage(TextColors.YELLOW + msg("nation_info_current_votes") + TextColors.WHITE + summarizeVotes(nation.getGovernmentLeaderVotes()));
            }
        }
        if (showElections && nation.hasActiveArmyCommanderVote()) {
            if (isScheduledElectionGovernment(nation) && !nation.getArmyCommanderCandidates().isEmpty()) {
                sender.sendMessage(TextColors.YELLOW + msg("nation_info_pending_army_commander_vote") + TextColors.WHITE + formatCandidateList(nation.getArmyCommanderCandidates()));
                sender.sendMessage(TextColors.YELLOW + msg("nation_info_current_votes") + TextColors.WHITE + summarizeCandidateVotes(nationManager.countArmyCommanderBallots(nation)));
            } else if (nation.getPendingArmyCommander() != null && !nation.getPendingArmyCommander().equalsIgnoreCase("None")) {
                sender.sendMessage(TextColors.YELLOW + msg("nation_info_pending_army_commander_vote") + TextColors.WHITE + nation.getPendingArmyCommander());
                sender.sendMessage(TextColors.YELLOW + msg("nation_info_current_votes") + TextColors.WHITE + summarizeVotes(nation.getArmyCommanderVotes()));
            }
        }

        return true;
    }

    private boolean handleSetGovType(CommandSender sender, WDEnation nation, String[] args, WorldDynamicsEngine plugin) {
        if (nation == null || args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_setgovtype"));
            return true;
        }

        Resident resident = TownyUniverse.getInstance().getResident(sender.getName());
        if (resident == null) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_resident"));
            return true;
        }

        Nation townyNation = TownyUniverse.getInstance().getNation(args[1]);
        if (townyNation == null) {
            sender.sendMessage(TextColors.RED + msg("nation_not_found_in_towny"));
            sender.sendMessage(TextColors.RED + args[1]);
            return true;
        }

        // 切换政体会重置投票状态，仅国家领袖可执行，避免摄政借此绕开现行投票规则。
        if (!nationManager.hasNationGovernmentChangeAuthority(nation.getNationName(), sender.getName())) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_leader"));
            return true;
        }

        String govType = normalizeNationGovernmentType(args[3]);
        List<String> validGovTypes = plugin.getValidGovernmentTypes();
        String validGovTypeDisplay = validGovTypes.stream()
                .map(this::formatNationGovernmentType)
                .collect(java.util.stream.Collectors.joining(", "));

        // 检查提供的政府类型是否有效
        if (validGovTypes.stream().noneMatch(type -> type.equalsIgnoreCase(govType))) {
            sender.sendMessage(TextColors.RED + msg("nation_invalid_govtype", validGovTypeDisplay));
            return true;
        }
        if ("MONARCHIC_PARLIAMENT".equals(govType)) {
            int required = plugin.getGovernmentPositionRegistry() instanceof com.thatguycy.worlddynamicsengine.manager.governance.GovernmentPositionRegistryImpl registry
                    ? registry.getParliamentMinimumMembers() : 3;
            int current = plugin.getGovernmentPositionRegistry() == null ? 0
                    : plugin.getGovernmentPositionRegistry().getMembers(nation.getNationName(), "parliamentarian").size();
            if (current < required) {
                sender.sendMessage(TextColors.RED + msg("nation_parliament_minimum_members", required));
                return true;
            }
        }
        if (nationManager.isNationRegimeLocked(nation)) {
            sender.sendMessage(TextColors.RED + msg("nation_regime_locked"));
            return true;
        }

        if (!nation.getGovernmentType().equalsIgnoreCase(govType)) {
            nationManager.cancelGovernmentPositionElections(nation);
        }

        // 设置政府类型
        nation.setGovernmentType(govType);
        nation.setPendingGovernmentLeader("None");
        nation.setGovernmentLeaderVotes(new java.util.HashMap<>());
        nation.setGovernmentLeaderCandidates(new java.util.ArrayList<>());
        nation.setGovernmentLeaderBallots(new java.util.HashMap<>());
        nation.setPendingArmyCommander("None");
        nation.setArmyCommanderVotes(new java.util.HashMap<>());
        nation.setArmyCommanderCandidates(new java.util.ArrayList<>());
        nation.setArmyCommanderBallots(new java.util.HashMap<>());
        nation.setArmyElectionEndAt(0L);
        var government = plugin.getNationGovernmentRegistry() == null ? null
                : plugin.getNationGovernmentRegistry().getGovernment(govType);
        if (government != null && government.leaderSelection()
                == com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.SCHEDULED_ELECTION) {
            nation.setElectionIntervalDays(nationManager.getDefaultNationElectionIntervalDays());
            nation.setLastElectionAt(System.currentTimeMillis());
            nation.setElectionEndAt(0L);
        } else {
            nation.setElectionEndAt(0L);
        }
        sender.sendMessage(TextColors.GREEN + msg("nation_govtype_set", formatNationGovernmentType(govType), nation.getNationName()));

        // 保存更新后的国家信息
        nationManager.saveNations();

        return true;
    }

    private boolean handleSetGovLeader(CommandSender sender, WDEnation nation, String[] args, WorldDynamicsEngine plugin) {
        if (nation == null || args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_setgovleader"));
            return true;
        }

        Resident resident = TownyUniverse.getInstance().getResident(sender.getName());
        Nation townyNation = TownyUniverse.getInstance().getNation(nation.getNationName());
        if (townyNation == null || resident == null
                || !nationManager.hasNationLeaderChangeAuthority(nation.getNationName(), sender.getName())) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_king"));
            return true;
        }

        var selection = governmentSelection(nation);
        if (selection == com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.SCHEDULED_ELECTION) {
            sender.sendMessage(TextColors.RED + msg("DEMOCRACY".equalsIgnoreCase(nation.getGovernmentType())
                    ? "nation_democracy_setgovleader_disabled" : "nation_scheduled_setgovleader_disabled"));
            return true;
        }
        if (selection == com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.LIFELONG) {
            sender.sendMessage(TextColors.RED + msg("nation_lifelong_leader_unchangeable"));
            return true;
        }

        String newLeaderName = args[3];
        if (!nationManager.isNationResidentCandidate(nation, newLeaderName)) {
            sender.sendMessage(TextColors.RED + msg("nation_candidate_must_be_nation_resident"));
            return true;
        }

        if (selection == com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.DIRECT_APPOINTMENT) {
            nation.setGovernmentLeader(newLeaderName);
            nation.setPendingGovernmentLeader("None");
            nation.setGovernmentLeaderVotes(new java.util.HashMap<>());
            nation.setGovernmentLeaderCandidates(new java.util.ArrayList<>());
            nation.setGovernmentLeaderBallots(new java.util.HashMap<>());
            sender.sendMessage(TextColors.GREEN + msg("nation_govleader_set", newLeaderName, nation.getNationName()));
        } else {
            nationManager.startNationLeadershipVote(nation, newLeaderName);
            if (selection == com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.SCHEDULED_ELECTION) {
                sender.sendMessage(TextColors.GREEN + msg("nation_democracy_election_started", formatCandidateList(nation.getGovernmentLeaderCandidates())));
            } else if ("NOBLE_COUNCIL".equalsIgnoreCase(nation.getGovernmentType())) {
                sender.sendMessage(TextColors.GREEN + msg("nation_noble_vote_started", newLeaderName));
            } else {
                sender.sendMessage(TextColors.GREEN + msg("nation_national_vote_started", newLeaderName));
            }
        }

        nationManager.saveNations();
        return true;
    }

    private boolean handleStartDemocracyElection(CommandSender sender, WDEnation nation) {
        if (nation == null) {
            sender.sendMessage(TextColors.RED + msg("nation_not_found"));
            return true;
        }

        if (!isScheduledElectionGovernment(nation)) {
            sender.sendMessage(TextColors.RED + msg("nation_start_election_scheduled_only"));
            return true;
        }

        if (!nationManager.hasNationLeaderChangeAuthority(nation.getNationName(), sender.getName())) {
            sender.sendMessage(TextColors.RED + msg("nation_start_election_only_leader"));
            return true;
        }

        if (nation.hasActiveElection()) {
            sender.sendMessage(TextColors.RED + msg("nation_election_already_active"));
            return true;
        }

        String excludedLeader = sender.getName();
        if (!nationManager.startEarlyDemocracyLeadershipElection(nation, excludedLeader)) {
            sender.sendMessage(TextColors.RED + msg("DEMOCRACY".equalsIgnoreCase(nation.getGovernmentType())
                    ? "nation_no_democracy_candidates_after_exclusion"
                    : "nation_no_scheduled_candidates_after_exclusion"));
            return true;
        }

        sender.sendMessage(TextColors.GREEN + msg("DEMOCRACY".equalsIgnoreCase(nation.getGovernmentType())
                ? "nation_democracy_early_election_started" : "nation_scheduled_early_election_started",
                excludedLeader, formatCandidateList(nation.getGovernmentLeaderCandidates())));
        return true;
    }

    private boolean handleVoteArmyCommander(CommandSender sender, WDEnation nation, String[] args) {
        if (nation == null || args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_votearmycommander"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextColors.RED + msg("nation_only_players_vote"));
            return true;
        }

        if (!nation.hasActiveArmyCommanderVote()) {
            sender.sendMessage(TextColors.RED + msg("nation_no_active_army_vote"));
            return true;
        }

        if (!nationManager.isEligibleNationVoter(nation, player.getUniqueId())) {
            sender.sendMessage(TextColors.RED + msg("nation_not_eligible_vote"));
            return true;
        }

        if (isScheduledElectionGovernment(nation)) {
            String candidateName = findMatchingCandidate(nation.getArmyCommanderCandidates(), args[3]);
            if (candidateName == null) {
                sender.sendMessage(TextColors.RED + msg("nation_vote_candidate_invalid", formatCandidateList(nation.getArmyCommanderCandidates())));
                return true;
            }

            boolean applied = nationManager.castArmyCommanderVote(nation, player.getUniqueId().toString(), candidateName);
            if (applied) {
                sender.sendMessage(TextColors.GREEN + msg("nation_army_vote_passed", nation.getArmyCommander()));
            } else {
                sender.sendMessage(TextColors.GREEN + msg("nation_army_vote_recorded", candidateName));
            }
            return true;
        }

        boolean support;
        if ("yes".equalsIgnoreCase(args[3])) {
            support = true;
        } else if ("no".equalsIgnoreCase(args[3])) {
            support = false;
        } else {
            sender.sendMessage(TextColors.RED + msg("common_vote_yes_no"));
            return true;
        }

        boolean applied = nationManager.castArmyCommanderVote(nation, player.getUniqueId().toString(), support);
        if (applied) {
            sender.sendMessage(TextColors.GREEN + msg("nation_army_vote_passed", nation.getArmyCommander()));
        } else {
            sender.sendMessage(TextColors.GREEN + msg("nation_army_vote_recorded", nation.getPendingArmyCommander()));
        }
        return true;
    }

    private boolean handleVoteGovernmentPosition(CommandSender sender, WDEnation nation, String[] args) {
        if (nation == null || args.length < 5) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_voteposition"));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextColors.RED + msg("nation_only_players_vote"));
            return true;
        }

        String positionId = normalizeGovernmentPositionId(args[3]);
        var positions = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
        if (positions == null || positions.getPosition(positionId) == null) {
            sender.sendMessage(TextColors.RED + msg("nation_position_not_found"));
            return true;
        }
        if (nationManager.getGovernmentPositionElectionCandidate(nation, positionId) == null) {
            sender.sendMessage(TextColors.RED + msg("nation_position_no_active_election"));
            return true;
        }
        if (!nationManager.isEligibleNationVoter(nation, player.getUniqueId())) {
            sender.sendMessage(TextColors.RED + msg("nation_not_eligible_vote"));
            return true;
        }

        boolean support;
        if ("yes".equalsIgnoreCase(args[4]) || "是".equals(args[4])) {
            support = true;
        } else if ("no".equalsIgnoreCase(args[4]) || "否".equals(args[4])) {
            support = false;
        } else {
            sender.sendMessage(TextColors.RED + msg("common_vote_yes_no"));
            return true;
        }

        var result = nationManager.castGovernmentPositionVote(
                nation, positionId, player.getUniqueId(), support);
        String positionName = formatGovernmentPositionName(positions.getPosition(positionId));
        switch (result.status()) {
            case RECORDED -> sender.sendMessage(TextColors.GREEN + msg(
                    "nation_position_vote_recorded", positionName));
            case ELECTED -> sender.sendMessage(TextColors.GREEN + msg(
                    "nation_position_election_approved", result.candidateName(), positionName));
            case REJECTED -> sender.sendMessage(TextColors.YELLOW + msg(
                    "nation_position_election_rejected", result.candidateName(), positionName));
            case EXPIRED -> sender.sendMessage(TextColors.YELLOW + msg(
                    "nation_position_election_expired", positionName));
            default -> sender.sendMessage(TextColors.RED + msg("nation_position_no_active_election"));
        }
        return true;
    }

    private boolean handleAppointGovernmentPosition(CommandSender sender, WDEnation nation, String[] args) {
        if (nation == null || args.length < 5) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_appoint_position"));
            return true;
        }
        if (!nationManager.hasNationExecutiveAuthority(nation.getNationName(), sender.getName())) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_leader"));
            return true;
        }
        String positionId = normalizeGovernmentPositionId(args[3]);
        var registry = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
        var position = registry == null ? null : registry.getPosition(positionId);
        if (position == null) {
            sender.sendMessage(TextColors.RED + msg("nation_position_not_found"));
            return true;
        }
        int maximum = registry.getMaximumMembers(nation.getNationName(), positionId);
        if (nationManager.requiresGovernmentPositionElection(nation)) {
            var result = nationManager.startGovernmentPositionElection(nation, positionId, args[4]);
            if (result.status() == NationManager.GovernmentPositionElectionStatus.ALREADY_ACTIVE) {
                sender.sendMessage(TextColors.RED + msg("nation_position_election_already_active",
                        result.candidateName(), formatGovernmentPositionName(position)));
                return true;
            }
            if (result.status() != NationManager.GovernmentPositionElectionStatus.STARTED) {
                sender.sendMessage(TextColors.RED + msg("nation_position_appointment_failed",
                        formatGovernmentPositionName(position), maximum));
                return true;
            }
            sender.sendMessage(TextColors.GREEN + msg("nation_position_election_started",
                    result.candidateName(), formatGovernmentPositionName(position)));
            for (Player voter : WorldDynamicsEngine.getInstance().getServer().getOnlinePlayers()) {
                if (nationManager.isEligibleNationVoter(nation, voter.getUniqueId())) {
                    voter.sendMessage(TextColors.YELLOW + msg("nation_position_election_notice",
                            nation.getNationName(), result.candidateName(),
                            formatGovernmentPositionName(position)));
                }
            }
            return true;
        }
        if (!registry.appoint(nation.getNationName(), positionId, args[4])) {
            sender.sendMessage(TextColors.RED + msg("nation_position_appointment_failed",
                    formatGovernmentPositionName(position), maximum));
            return true;
        }
        sender.sendMessage(TextColors.GREEN + msg("nation_position_appointed",
                args[4], formatGovernmentPositionName(position), nation.getNationName()));
        return true;
    }

    private boolean handleDismissGovernmentPosition(CommandSender sender, WDEnation nation, String[] args) {
        if (nation == null || args.length < 5) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_dismiss_position"));
            return true;
        }
        if (!nationManager.hasNationExecutiveAuthority(nation.getNationName(), sender.getName())) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_leader"));
            return true;
        }
        String positionId = normalizeGovernmentPositionId(args[3]);
        var registry = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
        var position = registry == null ? null : registry.getPosition(positionId);
        if (position == null) {
            sender.sendMessage(TextColors.RED + msg("nation_position_not_found"));
            return true;
        }
        if (!registry.dismiss(nation.getNationName(), positionId, args[4])) {
            sender.sendMessage(TextColors.RED + msg("nation_position_dismissal_failed"));
            return true;
        }
        sender.sendMessage(TextColors.GREEN + msg("nation_position_dismissed",
                args[4], formatGovernmentPositionName(position)));
        return true;
    }

    private boolean handleWithdrawNationTreasury(CommandSender sender, WDEnation nation, String[] args) {
        if (!(sender instanceof Player player) || nation == null || args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_withdraw"));
            return true;
        }
        var registry = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
        if (registry == null || !registry.hasCapability(nation.getNationName(), player.getName(),
                com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry.CAPABILITY_TREASURY_WITHDRAW)) {
            sender.sendMessage(TextColors.RED + msg("common_no_authority"));
            return true;
        }
        try {
            java.math.BigDecimal amount = new java.math.BigDecimal(args[3]).setScale(2, java.math.RoundingMode.UNNECESSARY);
            if (amount.signum() <= 0 || !Double.isFinite(amount.doubleValue())) {
                throw new NumberFormatException();
            }
            Nation townyNation = nationManager.getTownyNation(nation.getNationName());
            var economy = WorldDynamicsEngine.getInstance().getEconomyBridge();
            if (townyNation == null || economy == null || !economy.hasProvider()
                    || !economy.supportsExactCurrency(WorldDynamicsEngine.getInstance().getDefaultEconomyCurrency())) {
                sender.sendMessage(TextColors.RED + msg("nation_treasury_withdraw_failed"));
                return true;
            }
            var account = townyNation.getAccount();
            if (account == null || !account.canPayFromHoldings(amount.doubleValue())
                    || !account.withdraw(amount.doubleValue(), "Government treasury withdrawal by " + player.getName())) {
                sender.sendMessage(TextColors.RED + msg("nation_treasury_insufficient"));
                return true;
            }
            try {
                townyNation.save();
            } catch (Exception saveFailure) {
                boolean refunded = account.deposit(amount.doubleValue(), "Refund failed government treasury save");
                try {
                    if (refunded) townyNation.save();
                } catch (Exception refundSaveFailure) {
                    refunded = false;
                }
                if (!refunded) {
                    WorldDynamicsEngine.getInstance().getLogger().severe(
                            "Failed to refund nation treasury after save failure for " + player.getName());
                }
                sender.sendMessage(TextColors.RED + msg("nation_treasury_withdraw_failed"));
                return true;
            }
            var result = economy.deposit(player, amount, WorldDynamicsEngine.getInstance().getDefaultEconomyCurrency());
            if (!result.success()) {
                boolean refunded = account.deposit(amount.doubleValue(), "Refund failed government withdrawal");
                if (refunded) {
                    try {
                        townyNation.save();
                    } catch (Exception refundSaveFailure) {
                        refunded = false;
                    }
                }
                if (!refunded) {
                    WorldDynamicsEngine.getInstance().getLogger().severe("Failed to refund nation treasury withdrawal for " + player.getName());
                }
                sender.sendMessage(TextColors.RED + msg("nation_treasury_withdraw_failed"));
                return true;
            }
            sender.sendMessage(TextColors.GREEN + msg("nation_treasury_withdrawn", amount.toPlainString()));
        } catch (NumberFormatException | ArithmeticException ex) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_withdraw"));
        } catch (Exception ex) {
            sender.sendMessage(TextColors.RED + msg("nation_treasury_withdraw_failed"));
        }
        return true;
    }

    private boolean handleAddCustomHistoryEntry(CommandSender sender, WDEnation nation, String[] args) {
        if (nation == null || args.length < 5) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_history_add"));
            return true;
        }
        if (!hasNationCapability(sender, nation, com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry.CAPABILITY_CUSTOM_HISTORY)) {
            sender.sendMessage(TextColors.RED + msg("common_no_authority"));
            return true;
        }
        String title = args[3];
        String body = String.join(" ", java.util.Arrays.copyOfRange(args, 4, args.length));
        var history = WorldDynamicsEngine.getInstance().getNationHistoryManager();
        String entryId = history == null ? null : history.addCustomEntry(nation.getNationName(), title, body);
        if (entryId == null) {
            sender.sendMessage(TextColors.RED + msg("nation_history_custom_failed"));
        } else {
            sender.sendMessage(TextColors.GREEN + msg("nation_history_custom_added", entryId));
        }
        return true;
    }

    private boolean handleEditCustomHistoryEntry(CommandSender sender, WDEnation nation, String[] args) {
        if (nation == null || args.length < 6) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_history_edit"));
            return true;
        }
        if (!hasNationCapability(sender, nation, com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry.CAPABILITY_CUSTOM_HISTORY)) {
            sender.sendMessage(TextColors.RED + msg("common_no_authority"));
            return true;
        }
        String title = args[4];
        String body = String.join(" ", java.util.Arrays.copyOfRange(args, 5, args.length));
        var history = WorldDynamicsEngine.getInstance().getNationHistoryManager();
        if (history == null || !history.editCustomEntry(nation.getNationName(), args[3], title, body)) {
            sender.sendMessage(TextColors.RED + msg("nation_history_custom_edit_failed"));
        } else {
            sender.sendMessage(TextColors.GREEN + msg("nation_history_custom_edited"));
        }
        return true;
    }

    private boolean hasNationCapability(CommandSender sender, WDEnation nation, String capability) {
        if (!(sender instanceof Player player)) {
            return false;
        }
        var registry = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
        return registry != null && registry.hasCapability(nation.getNationName(), player.getName(), capability);
    }

    private boolean handleVoteGovLeader(CommandSender sender, WDEnation nation, String[] args) {
        if (nation == null || args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_voteleader"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextColors.RED + msg("nation_only_players_vote"));
            return true;
        }

        if (!nation.hasActiveElection()) {
            sender.sendMessage(TextColors.RED + msg("nation_no_active_vote"));
            return true;
        }

        if (!nationManager.isEligibleNationVoter(nation, player.getUniqueId())) {
            sender.sendMessage(TextColors.RED + msg("nation_not_eligible_vote"));
            return true;
        }

        if (isScheduledElectionGovernment(nation)) {
            String candidateName = findMatchingCandidate(nation.getGovernmentLeaderCandidates(), args[3]);
            if (candidateName == null) {
                sender.sendMessage(TextColors.RED + msg("nation_vote_candidate_invalid", formatCandidateList(nation.getGovernmentLeaderCandidates())));
                return true;
            }

            boolean applied = nationManager.castNationLeaderVote(nation, player.getUniqueId().toString(), candidateName);
            if (applied) {
                String capitalTownName = nationManager.findResidentTownName(nation, nation.getGovernmentLeader());
                String resultKey = "DEMOCRACY".equalsIgnoreCase(nation.getGovernmentType())
                        ? "nation_vote_passed_democracy" : "nation_vote_passed_scheduled";
                sender.sendMessage(TextColors.GREEN + msg(resultKey, nation.getGovernmentLeader(),
                        capitalTownName == null ? msg("common_none") : capitalTownName));
            } else {
                sender.sendMessage(TextColors.GREEN + msg("nation_vote_recorded", candidateName));
            }
            return true;
        }

        boolean support;
        if ("yes".equalsIgnoreCase(args[3])) {
            support = true;
        } else if ("no".equalsIgnoreCase(args[3])) {
            support = false;
        } else {
            sender.sendMessage(TextColors.RED + msg("common_vote_yes_no"));
            return true;
        }

        boolean applied = nationManager.castNationLeaderVote(nation, player.getUniqueId().toString(), support);
        if (applied) {
            if (isScheduledElectionGovernment(nation)) {
                String capitalTownName = nationManager.findTownLedByCandidate(nation, nation.getGovernmentLeader());
                String resultKey = "DEMOCRACY".equalsIgnoreCase(nation.getGovernmentType())
                        ? "nation_vote_passed_democracy" : "nation_vote_passed_scheduled";
                sender.sendMessage(TextColors.GREEN + msg(resultKey, nation.getGovernmentLeader(),
                        capitalTownName == null ? msg("common_none") : capitalTownName));
            } else {
                sender.sendMessage(TextColors.GREEN + msg("nation_vote_passed", nation.getGovernmentLeader()));
            }
        } else {
            sender.sendMessage(TextColors.GREEN + msg("nation_vote_recorded", nation.getPendingGovernmentLeader()));
        }
        return true;
    }

    private boolean handleAddGovMember(CommandSender sender, WDEnation nation, String[] args, WorldDynamicsEngine plugin) {
        if (nation == null || args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_addgovmember"));
            return true;
        }

        if (!nationManager.hasNationExecutiveAuthority(nation.getNationName(), sender.getName())
                && !sender.getName().equalsIgnoreCase(nation.getGovernmentLeader())) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_government_leader"));
            return true;
        }
        if (nationManager.requiresGovernmentPositionElection(nation)) {
            sender.sendMessage(TextColors.RED + msg("nation_legacy_gov_member_use_position"));
            return true;
        }

        String memberName = args[3];
        List<String> members = nation.getGovernmentMembers();
        if (!members.contains(memberName)) {
            members.add(memberName);
            nation.setGovernmentMembers(members);
            sender.sendMessage(TextColors.GREEN + msg("nation_govmember_added", memberName));
        } else {
            sender.sendMessage(TextColors.RED + msg("nation_member_already_government"));
        }

        nationManager.saveNations();
        return true;
    }


    private boolean handleKickGovMember(CommandSender sender, WDEnation nation, String[] args, WorldDynamicsEngine plugin) {
        if (nation == null || args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_kickgovmember"));
            return true;
        }

        if (!nationManager.hasNationExecutiveAuthority(nation.getNationName(), sender.getName())
                && !sender.getName().equalsIgnoreCase(nation.getGovernmentLeader())) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_government_leader"));
            return true;
        }

        String memberName = args[3];
        List<String> members = nation.getGovernmentMembers();
        if (members.contains(memberName)) {
            members.remove(memberName);
            nation.setGovernmentMembers(members);
            sender.sendMessage(TextColors.GREEN + msg("nation_govmember_removed", memberName));
        } else {
            sender.sendMessage(TextColors.RED + msg("nation_member_not_government"));
        }

        nationManager.saveNations();
        return true;
    }


    private boolean handleAppointArmyCommander(CommandSender sender, WDEnation nation, String[] args, WorldDynamicsEngine plugin) {
        if (nation == null || args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_appointarmycommander"));
            return true;
        }

        Resident resident = TownyUniverse.getInstance().getResident(sender.getName());
        Nation townyNation = TownyUniverse.getInstance().getNation(nation.getNationName());
        if (townyNation == null || resident == null
                || !nationManager.hasNationExecutiveAuthority(nation.getNationName(), sender.getName())) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_king"));
            return true;
        }

        String commanderName = args[3];
        if (!nationManager.isNationResidentCandidate(nation, commanderName)) {
            sender.sendMessage(TextColors.RED + msg("nation_candidate_must_be_nation_resident"));
            return true;
        }

        if (governmentSelection(nation)
                == com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.DIRECT_APPOINTMENT) {
            nation.setArmyCommander(commanderName);
            nation.setPendingArmyCommander("None");
            nation.setArmyCommanderVotes(new java.util.HashMap<>());
            nation.setArmyCommanderCandidates(new java.util.ArrayList<>());
            nation.setArmyCommanderBallots(new java.util.HashMap<>());
            nation.setArmyElectionEndAt(0L);
            sender.sendMessage(TextColors.GREEN + msg("nation_army_commander_appointed", commanderName));
        } else {
            nationManager.startArmyCommanderVote(nation, commanderName);
            if (isScheduledElectionGovernment(nation)) {
                String messageKey = "DEMOCRACY".equalsIgnoreCase(nation.getGovernmentType())
                        ? "nation_army_commander_democracy_started"
                        : "nation_army_commander_scheduled_started";
                sender.sendMessage(TextColors.GREEN + msg(messageKey, commanderName,
                        formatCandidateList(nation.getArmyCommanderCandidates())));
            } else {
                sender.sendMessage(TextColors.GREEN + msg("nation_army_commander_vote_started", commanderName));
            }
        }

        nationManager.saveNations();
        return true;
    }

    private boolean handleEnlistArmyMember(CommandSender sender, WDEnation nation, String[] args, WorldDynamicsEngine plugin) {
        if (nation == null || args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_enlistarmymember"));
            return true;
        }

        if (!sender.getName().equalsIgnoreCase(nation.getArmyCommander())) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_army_commander"));
            return true;
        }

        String memberName = args[3];
        List<String> armyMembers = nation.getArmyMembers();
        if (!armyMembers.contains(memberName)) {
            armyMembers.add(memberName);
            nation.setArmyMembers(armyMembers);
            sender.sendMessage(TextColors.GREEN + msg("nation_army_member_enlisted", memberName));
        } else {
            sender.sendMessage(TextColors.RED + msg("nation_member_already_army"));
        }

        nationManager.saveNations();
        return true;
    }


    private boolean handleDischargeArmyMember(CommandSender sender, WDEnation nation, String[] args, WorldDynamicsEngine plugin) {
        if (nation == null || args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_dischargearmymember"));
            return true;
        }

        if (!sender.getName().equalsIgnoreCase(nation.getArmyCommander())) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_army_commander"));
            return true;
        }

        String memberName = args[3];
        List<String> armyMembers = nation.getArmyMembers();
        if (armyMembers.contains(memberName)) {
            armyMembers.remove(memberName);
            nation.setArmyMembers(armyMembers);
            sender.sendMessage(TextColors.GREEN + msg("nation_army_member_discharged", memberName));
        } else {
            sender.sendMessage(TextColors.RED + msg("nation_member_not_army"));
        }

        nationManager.saveNations();
        return true;
    }

    private boolean handleTeleportToConscript(CommandSender sender, WDEnation nation, String[] args) {
        if (nation == null || args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_tpconscript"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextColors.RED + msg("common_only_players"));
            return true;
        }

        String actorNationName = getPlayerNationName(player);
        if (actorNationName == null) {
            sender.sendMessage(TextColors.RED + msg("common_no_authority"));
            return true;
        }

        OrgManager orgManager = WorldDynamicsEngine.getInstance().getOrgManager();
        WDEorg sovereignEmpire = orgManager != null ? orgManager.getSovereignEmpireByNation(nation.getNationName()) : null;
        var positions = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
        boolean marshal = positions != null && positions.hasCapability(nation.getNationName(), player.getName(),
                com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry.CAPABILITY_MARSHAL_TELEPORT);
        boolean sameNationCommander = actorNationName.equalsIgnoreCase(nation.getNationName())
                && (player.getName().equalsIgnoreCase(nation.getArmyCommander()) || marshal);
        boolean chairmanCommanderDispatch = sovereignEmpire != null
                && sovereignEmpire.isSovereignEmpire()
                && !actorNationName.equalsIgnoreCase(nation.getNationName())
                && actorNationName.equalsIgnoreCase(sovereignEmpire.getChairmanNationName());

        if (!sameNationCommander && !chairmanCommanderDispatch) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_army_commander"));
            return true;
        }

        if (chairmanCommanderDispatch) {
            WDEnation chairmanNation = nationManager.getNation(actorNationName);
            if (chairmanNation == null || !player.getName().equalsIgnoreCase(chairmanNation.getArmyCommander())) {
                sender.sendMessage(TextColors.RED + msg("nation_sovereign_only_chairman_commander_dispatch"));
                return true;
            }
        }

        Player target = WorldDynamicsEngine.getInstance().getServer().getPlayerExact(args[3]);
        if (target == null || !target.isOnline()) {
            sender.sendMessage(TextColors.RED + msg("player_not_found"));
            return true;
        }

        try {
            Resident targetResident = TownyUniverse.getInstance().getResident(target.getUniqueId());
            if (targetResident == null || !targetResident.hasTown()) {
                sender.sendMessage(TextColors.RED + msg("nation_conscript_target_invalid"));
                return true;
            }

            Town targetTown = targetResident.getTown();
            TownManager townManager = WorldDynamicsEngine.getInstance().getTownManager();
            WDEtown wdeTown = townManager != null ? townManager.getTown(targetTown.getName()) : null;
            boolean validSameNationConscript = wdeTown != null
                    && nation.getNationName().equalsIgnoreCase(wdeTown.getNationName())
                    && !chairmanCommanderDispatch
                    && wdeTown.isConscript(target.getName());
            boolean validChairmanDispatchConscript = wdeTown != null
                    && chairmanCommanderDispatch
                    && sovereignEmpire != null
                    && sovereignEmpire.hasMemberNation(wdeTown.getNationName())
                    && !sovereignEmpire.getChairmanNationName().equalsIgnoreCase(wdeTown.getNationName())
                    && wdeTown.isConscript(target.getName());
            if (!validSameNationConscript && !validChairmanDispatchConscript) {
                sender.sendMessage(TextColors.RED + msg("nation_conscript_target_invalid"));
                return true;
            }

            player.teleport(target.getLocation());
            sender.sendMessage(TextColors.GREEN + msg(chairmanCommanderDispatch
                    ? "nation_tp_vassal_conscript_success"
                    : "nation_tpconscript_success", target.getName(), targetTown.getName()));
            return true;
        } catch (Exception e) {
            sender.sendMessage(TextColors.RED + msg("nation_conscript_target_invalid"));
            return true;
        }
    }

    private boolean handleTeleportToChairmanCommander(CommandSender sender, WDEnation nation, String[] args) {
        if (nation == null) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_tpchaircommander"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextColors.RED + msg("common_only_players"));
            return true;
        }

        String actorNationName = getPlayerNationName(player);
        if (actorNationName == null || !actorNationName.equalsIgnoreCase(nation.getNationName())) {
            sender.sendMessage(TextColors.RED + msg("common_no_authority"));
            return true;
        }

        var positions = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
        boolean marshal = positions != null && positions.hasCapability(nation.getNationName(), player.getName(),
                com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry.CAPABILITY_MARSHAL_TELEPORT);
        if (!player.getName().equalsIgnoreCase(nation.getArmyCommander()) && !marshal) {
            sender.sendMessage(TextColors.RED + msg("nation_must_be_army_commander"));
            return true;
        }

        OrgManager orgManager = WorldDynamicsEngine.getInstance().getOrgManager();
        WDEorg sovereignEmpire = orgManager != null ? orgManager.getSovereignEmpireByNation(nation.getNationName()) : null;
        if (sovereignEmpire == null || !sovereignEmpire.isSovereignEmpire() || sovereignEmpire.getChairmanNationName().equalsIgnoreCase(nation.getNationName())) {
            sender.sendMessage(TextColors.RED + msg("nation_not_vassal_state"));
            return true;
        }

        WDEnation chairmanNation = nationManager.getNation(sovereignEmpire.getChairmanNationName());
        if (chairmanNation == null || chairmanNation.getArmyCommander() == null || chairmanNation.getArmyCommander().equalsIgnoreCase("None")) {
            sender.sendMessage(TextColors.RED + msg("nation_chairman_commander_unavailable"));
            return true;
        }

        Player chairmanCommander = WorldDynamicsEngine.getInstance().getServer().getPlayerExact(chairmanNation.getArmyCommander());
        if (chairmanCommander == null || !chairmanCommander.isOnline()) {
            sender.sendMessage(TextColors.RED + msg("nation_chairman_commander_unavailable"));
            return true;
        }

        player.teleport(chairmanCommander.getLocation());
        sender.sendMessage(TextColors.GREEN + msg("nation_tpchaircommander_success", chairmanCommander.getName(), sovereignEmpire.getChairmanNationName()));
        return true;
    }

    private boolean handleAddDiplomat(CommandSender sender, String username, ResidentManager residentManager) {
        OfflinePlayer targetPlayer = WorldDynamicsEngine.getInstance().getServer().getOfflinePlayer(username);
        if (targetPlayer.getUniqueId() == null) {
            sender.sendMessage(TextColors.RED + msg("player_not_found"));
            return true;
        }

        UUID uuid = targetPlayer.getUniqueId();
        WDEresident resident = residentManager.getResident(uuid);
        if (resident == null) {
            resident = new WDEresident(uuid, username); // 不存在时创建新的居民资料
            residentManager.addResident(resident);
        }

        resident.addFlag("diplomat");
        residentManager.saveResidents(); // 保存更改
        var positions = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
        if (positions instanceof com.thatguycy.worlddynamicsengine.manager.governance.GovernmentPositionRegistryImpl registry) {
            registry.refreshAllOnlinePermissions();
        }
        sender.sendMessage(TextColors.GREEN + msg("nation_diplomat_added", username));
        return true;
    }


    private boolean handleRemoveDiplomat(CommandSender sender, String username, ResidentManager residentManager) {
        OfflinePlayer targetPlayer = WorldDynamicsEngine.getInstance().getServer().getOfflinePlayer(username);
        if (targetPlayer.getUniqueId() == null) {
            sender.sendMessage(TextColors.RED + msg("player_not_found"));
            return true;
        }

        UUID uuid = targetPlayer.getUniqueId();
        WDEresident resident = residentManager.getResident(uuid);
        if (resident == null) {
            sender.sendMessage(TextColors.RED + msg("nation_resident_data_not_found", username));
            return true;
        }

        resident.removeFlag("diplomat");
        residentManager.saveResidents(); // 保存更改
        var positions = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
        if (positions instanceof com.thatguycy.worlddynamicsengine.manager.governance.GovernmentPositionRegistryImpl registry) {
            registry.refreshAllOnlinePermissions();
        }
        sender.sendMessage(TextColors.GREEN + msg("nation_diplomat_removed", username));
        return true;
    }

    private boolean handleSetTownTax(CommandSender sender, WDEnation nation, String[] args) {
        if (nation == null || args.length < 6) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_settowntax"));
            return true;
        }

        if (!hasNationAuthority(sender, nationManager)) {
            sender.sendMessage(TextColors.RED + msg("common_no_authority"));
            return true;
        }

        String actorNationName = getAuthorizedNationName(sender);
        if (actorNationName == null || !actorNationName.equalsIgnoreCase(nation.getNationName())) {
            sender.sendMessage(TextColors.RED + msg("common_no_authority"));
            return true;
        }

        String townName = args[3];
        TownManager townManager = WorldDynamicsEngine.getInstance().getTownManager();
        WDEtown town = townManager != null ? townManager.getTown(townName) : null;
        if (town == null) {
            sender.sendMessage(TextColors.RED + msg("town_not_found", townName));
            return true;
        }

        if (!nation.getNationName().equalsIgnoreCase(town.getNationName())) {
            sender.sendMessage(TextColors.RED + msg("nation_town_not_subordinate", townName, nation.getNationName()));
            return true;
        }

        String normalizedTaxType = normalizeTownTaxType(args[4]);
        if (normalizedTaxType == null) {
            sender.sendMessage(TextColors.RED + msg("nation_invalid_town_tax_type"));
            return true;
        }

        double amount;
        try {
            amount = Double.parseDouble(args[5]);
        } catch (NumberFormatException e) {
            sender.sendMessage(TextColors.RED + msg("nation_town_tax_amount_number"));
            return true;
        }

        if (amount < 0D) {
            sender.sendMessage(TextColors.RED + msg("nation_town_tax_amount_non_negative"));
            return true;
        }

        OrgManager orgManager = WorldDynamicsEngine.getInstance().getOrgManager();
        WDEorg sovereignEmpire = orgManager != null ? orgManager.getSovereignEmpireByNation(nation.getNationName()) : null;
        if (orgManager != null
                && sovereignEmpire != null
                && sovereignEmpire.isSovereignEmpire()
                && orgManager.isSovereignSubjectNation(sovereignEmpire, nation.getNationName())) {
            double maxTax = orgManager.getSubjectTownTaxCap(sovereignEmpire, nation.getNationName(), normalizedTaxType);
            if (maxTax != Double.MAX_VALUE && amount > maxTax) {
                sender.sendMessage(TextColors.RED + msg("nation_subject_town_tax_cap_exceeded",
                        formatTownTaxAmount(normalizedTaxType, amount),
                        msg("org_subject_tier_" + orgManager.getSubjectAutonomyTier(sovereignEmpire, nation.getNationName()).name().toLowerCase()),
                        formatTownTaxAmount(normalizedTaxType, maxTax)));
                return true;
            }
        }

        if (townManager == null || !townManager.configureResidentTax(town, normalizedTaxType, amount, true)) {
            sender.sendMessage(TextColors.RED + msg("nation_town_tax_apply_failed", townName));
            return true;
        }

        sender.sendMessage(TextColors.GREEN + msg("nation_town_tax_updated", townName, msg("town_tax_type_" + normalizedTaxType.toLowerCase()), formatTownTaxAmount(normalizedTaxType, amount)));
        return true;
    }

    private boolean handleIllegalGuild(CommandSender sender, String nationName, String[] args) {
        if (args.length < 5) {
            sender.sendMessage(TextColors.RED + msg("nation_usage_illegalguild"));
            return true;
        }
        if (!(sender instanceof Player player)
                || !nationManager.hasNationExecutiveAuthority(nationName, player.getName())) {
            sender.sendMessage(TextColors.RED + msg("common_no_authority"));
            return true;
        }
        Boolean illegal = parseEnabledFlag(args[4]);
        if (illegal == null) {
            sender.sendMessage(TextColors.RED + msg("common_enabled_disabled"));
            return true;
        }
        var guilds = WorldDynamicsEngine.getInstance().getGuildManager();
        var guild = guilds.getGuild(args[3]);
        if (guild == null) {
            sender.sendMessage(TextColors.RED + msg("guild_error_not_found"));
            return true;
        }
        try {
            guilds.setNationIllegal(args[3], nationName, illegal);
        } catch (IllegalArgumentException exception) {
            String key = switch (exception.getMessage() == null ? "" : exception.getMessage()) {
                case "guild_employed_by_nation" -> "guild_error_outlaw_employment";
                default -> "guild_employment_failed";
            };
            sender.sendMessage(TextColors.RED + msg(key));
            return true;
        } catch (IllegalStateException exception) {
            sender.sendMessage(TextColors.RED + msg("guild_employment_storage_failed"));
            return true;
        }
        sender.sendMessage(TextColors.GREEN + msg(illegal ? "guild_outlawed_by_nation" : "guild_legalized_by_nation",
                guild.getName(), nationName));
        return true;
    }

    private boolean handleGuildEmployment(CommandSender sender, String nationName, String[] args, boolean hire) {
        if (args.length < 4) {
            sender.sendMessage(TextColors.RED + msg(hire ? "nation_usage_hireguild" : "nation_usage_fireguild"));
            return true;
        }
        if (!(sender instanceof Player player)
                || !nationManager.hasNationExecutiveAuthority(nationName, player.getName())) {
            sender.sendMessage(TextColors.RED + msg("common_no_authority"));
            return true;
        }
        Nation townyNation = TownyUniverse.getInstance().getNation(nationName);
        if (townyNation == null) {
            sender.sendMessage(TextColors.RED + msg("nation_not_found_with_name", nationName));
            return true;
        }
        var guilds = WorldDynamicsEngine.getInstance().getGuildManager();
        try {
            if (hire) {
                long expiry = guilds.hire(player, args[3], townyNation, true);
                var guild = guilds.getGuild(args[3]);
                sender.sendMessage(TextColors.GREEN + msg("guild_employment_started",
                        guild == null ? args[3] : guild.getName(), formatGuildEmploymentExpiry(expiry)));
            } else if (guilds.endEmployment(args[3], true, nationName)) {
                sender.sendMessage(TextColors.GREEN + msg("guild_employment_ended", args[3], nationName));
            } else {
                sender.sendMessage(TextColors.RED + msg("guild_employment_not_active"));
            }
        } catch (IllegalArgumentException exception) {
            sender.sendMessage(TextColors.RED + msg(guildFailureMessageKey(exception.getMessage())));
        } catch (IllegalStateException exception) {
            sender.sendMessage(TextColors.RED + msg("guild_employment_storage_failed"));
            WorldDynamicsEngine.getInstance().getLogger().warning(
                    "Nation guild employment operation failed: " + exception.getMessage());
        }
        return true;
    }

    private static Boolean parseEnabledFlag(String value) {
        return switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "enabled", "enable", "true", "on", "yes" -> true;
            case "disabled", "disable", "false", "off", "no" -> false;
            default -> null;
        };
    }

    private static String guildFailureMessageKey(String code) {
        return switch (code == null ? "" : code) {
            case "only_mercenary_guild" -> "guild_error_only_mercenary";
            case "guild_outlawed_in_nation" -> "guild_error_outlawed";
            case "employer_insufficient_funds" -> "guild_error_employer_funds";
            case "invalid_guild_economy_config" -> "guild_error_invalid_config";
            case "invalid_employer", "invalid_contract_duration" -> "guild_employment_failed";
            default -> "guild_employment_failed";
        };
    }

    private static String formatGuildEmploymentExpiry(long expiry) {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date(expiry));
    }

    private boolean hasNationAuthority(CommandSender sender, NationManager nationManager) {
        if (!(sender instanceof Player)) {
            return false;
        }

        Player player = (Player) sender;
        try {
            Resident resident = TownyUniverse.getInstance().getResident(player.getName());
            if (resident == null || !resident.hasTown()) {
                return false;
            }

            Town town = resident.getTown();
            if (town.hasNation()) {
                Nation nation = town.getNation();
                WDEnation wdeNation = nationManager.getNation(nation.getName());

                if (nationManager.hasNationExecutiveAuthority(nation.getName(), player.getName())) {
                    return true;
                }

                String playerName = player.getName();
                if (wdeNation != null) {
                    if (wdeNation.getGovernmentLeader().equalsIgnoreCase(playerName) ||
                            wdeNation.getArmyLeader().equalsIgnoreCase(playerName)) {
                        return true;
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    private String getAuthorizedNationName(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            return null;
        }

        try {
            Resident resident = TownyUniverse.getInstance().getResident(player.getName());
            if (resident == null || !resident.hasTown()) {
                return null;
            }

            Town town = resident.getTown();
            if (!town.hasNation()) {
                return null;
            }

            Nation nation = town.getNation();
            WDEnation wdeNation = nationManager.getNation(nation.getName());
            if (nationManager.hasNationExecutiveAuthority(nation.getName(), player.getName())) {
                return nation.getName();
            }

            String playerName = player.getName();
            if (wdeNation != null && (wdeNation.getGovernmentLeader().equalsIgnoreCase(playerName)
                    || wdeNation.getArmyLeader().equalsIgnoreCase(playerName))) {
                return nation.getName();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String getPlayerNationName(Player player) {
        try {
            Resident resident = TownyUniverse.getInstance().getResident(player.getUniqueId());
            return resident != null && resident.hasTown() && resident.getTown().hasNation()
                    ? resident.getTown().getNation().getName() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private String normalizeNationGovernmentType(String rawValue) {
        String normalized = rawValue.trim().toUpperCase();
        return switch (normalized) {
            case "独裁" -> "DICTATORSHIP";
            case "民主" -> "DEMOCRACY";
            case "贵族议会", "贵族", "议会" -> "NOBLE_COUNCIL";
            case "君主议会", "君主议会制", "君主立宪" -> "MONARCHIC_PARLIAMENT";
            default -> normalized;
        };
    }

    private String normalizeGovernmentPositionId(String rawValue) {
        return switch (rawValue.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "外交官" -> "diplomat";
            case "议员" -> "parliamentarian";
            case "元帅" -> "marshal";
            case "摄政" -> "regent";
            case "财务总管", "财政大臣" -> "treasurer";
            case "国教大臣" -> "state_minister";
            case "史官" -> "chronicler";
            default -> rawValue.trim().toLowerCase(java.util.Locale.ROOT);
        };
    }

    private String formatGovernmentPositionName(
            com.thatguycy.worlddynamicsengine.api.government.GovernmentPosition position) {
        String key = "government_position_" + position.id();
        String localized = msg(key);
        return key.equals(localized) ? position.displayName() : localized;
    }

    private String formatNationGovernmentType(String governmentType) {
        if (governmentType == null || governmentType.isBlank()) {
            return msg("common_none");
        }

        var registry = WorldDynamicsEngine.getInstance().getNationGovernmentRegistry();
        var definition = registry == null ? null : registry.getGovernment(governmentType);
        if (definition != null) {
            String key = "gov_type_" + definition.id().toLowerCase(java.util.Locale.ROOT);
            String localized = msg(key);
            return key.equals(localized) ? definition.displayName() : localized;
        }
        return switch (governmentType.trim().toUpperCase()) {
            case "DICTATORSHIP" -> msg("gov_type_dictatorship");
            case "DEMOCRACY" -> msg("gov_type_democracy");
            case "NOBLE_COUNCIL" -> msg("gov_type_noble_council");
            case "MONARCHIC_PARLIAMENT" -> msg("gov_type_monarchic_parliament");
            default -> governmentType;
        };
    }

    private com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection
            governmentSelection(WDEnation nation) {
        var registry = WorldDynamicsEngine.getInstance().getNationGovernmentRegistry();
        var definition = registry == null || nation == null ? null
                : registry.getGovernment(nation.getGovernmentType());
        return definition == null
                ? com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.APPROVAL_VOTE
                : definition.leaderSelection();
    }

    private boolean isScheduledElectionGovernment(WDEnation nation) {
        return governmentSelection(nation)
                == com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.SCHEDULED_ELECTION;
    }

    private String normalizeTownTaxType(String rawValue) {
        String normalized = rawValue.trim().toUpperCase();
        return switch (normalized) {
            case "FIXED", "定额", "定额税" -> "FIXED";
            default -> null;
        };
    }

    private String formatTownTaxAmount(String taxType, double amount) {
        return String.format(java.util.Locale.US, "%.2f", amount);
    }

    private String summarizeVotes(java.util.Map<String, Boolean> votes) {
        long yesVotes = votes.values().stream().filter(Boolean::booleanValue).count();
        long noVotes = votes.values().stream().filter(vote -> !vote).count();
        return msg("common_vote_summary", yesVotes, noVotes);
    }

    private String summarizeCandidateVotes(java.util.Map<String, Integer> votes) {
        if (votes == null || votes.isEmpty()) {
            return msg("common_none");
        }

        List<String> parts = new ArrayList<>();
        for (java.util.Map.Entry<String, Integer> entry : votes.entrySet()) {
            parts.add(entry.getKey() + "=" + entry.getValue());
        }
        return String.join(", ", parts);
    }

    private String formatCandidateList(List<String> candidates) {
        return candidates == null || candidates.isEmpty() ? msg("common_none") : String.join(", ", candidates);
    }

    private String findMatchingCandidate(List<String> candidates, String rawCandidate) {
        if (candidates == null || rawCandidate == null) {
            return null;
        }
        for (String candidate : candidates) {
            if (candidate.equalsIgnoreCase(rawCandidate)) {
                return candidate;
            }
        }
        return null;
    }

    private String msg(String key, Object... args) {
        return WorldDynamicsEngine.getInstance().formatLocaleMessage(key, args);
    }

    private boolean unavailable(CommandSender sender) {
        sender.sendMessage(TextColors.RED + msg("unknownsub"));
        return true;
    }


}
