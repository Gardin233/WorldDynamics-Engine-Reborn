package com.thatguycy.worlddynamicsengine.manager.governance;

import com.palmergames.bukkit.towny.exceptions.TownyException;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.thatguycy.worlddynamicsengine.manager.storage.DataStorageManager;
import com.thatguycy.worlddynamicsengine.manager.war.WarTruceClock;
import com.thatguycy.worlddynamicsengine.api.government.NationGovernment;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.model.WDEtown;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 维护国家治理档案、政体与选举，并在领袖变更时同步 Towny 国王及符合规则的首都。
 */
public class NationManager {
    private static final String STORAGE_CATEGORY = "nations";
    private static final String POSITION_ELECTIONS_SETTING = "governmentPositionElections";

    /** 政府职位选举的处理结果。 */
    public enum GovernmentPositionElectionStatus {
        INVALID,
        STARTED,
        ALREADY_ACTIVE,
        RECORDED,
        ELECTED,
        REJECTED,
        EXPIRED
    }

    /**
     * 政府职位选举操作结果。
     *
     * @param status 选举状态
     * @param candidateName 候选人名称
     */
    public record GovernmentPositionElectionResult(GovernmentPositionElectionStatus status,
                                                    String candidateName) {}

    private final JavaPlugin plugin;
    private final TownManager townManager;
    private final DataStorageManager dataStorageManager;
    private final Map<String, WDEnation> nations;

    public NationManager(JavaPlugin plugin, TownManager townManager) {
        this.plugin = plugin;
        this.townManager = townManager;
        this.dataStorageManager = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin).getDataStorageManager();
        this.nations = new LinkedHashMap<>();
        loadNations();
    }

    public void loadNations() {
        nations.clear();
        nations.putAll(dataStorageManager.loadStringKeyed(STORAGE_CATEGORY, WDEnation.class));
        plugin.getLogger().info("Total nations loaded: " + nations.size());
    }

    public void saveNations() {
        dataStorageManager.saveStringKeyed(STORAGE_CATEGORY, nations);
        var positionRegistry = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                .getGovernmentPositionRegistry();
        if (positionRegistry instanceof GovernmentPositionRegistryImpl registry) {
            registry.refreshAllOnlinePermissions();
        }
        var history = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin).getNationHistoryManager();
        if (history != null) nations.values().forEach(history::observe);
        var ideologyHistory = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                .getIdeologyHistoryManager();
        if (ideologyHistory != null) ideologyHistory.refreshAffiliations();
    }

    public void updateNation(WDEnation nation) {
        if (nation != null && nations.containsKey(nation.getNationName())) {
            nations.put(nation.getNationName(), nation);
            saveNations();
        }
    }

    public void importExistingTownyNations() {
        for (Nation nation : new ArrayList<>(TownyUniverse.getInstance().getNations())) {
            registerNation(nation);
        }
        refreshTownHierarchy();
    }

    public void registerNation(Nation townyNation) {
        if (nations.containsKey(townyNation.getName())) {
            return;
        }
        WDEnation nation = new WDEnation(townyNation.getName());
        if (townyNation.hasKing()) {
            nation.setGovernmentLeader(townyNation.getKing().getName());
        }
        nation.setElectionIntervalDays(getDefaultNationElectionIntervalDays());
        nations.put(townyNation.getName(), nation);
    }

    public void removeNation(String name) {
        var history = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin).getNationHistoryManager();
        if (history != null) history.archive(name);
        nations.remove(name);
        for (WDEnation remaining : nations.values()) {
            Set<String> passage = readNationStringSet(remaining, "unconditionalPassageTargets");
            passage.removeIf(target -> name.equalsIgnoreCase(target));
            if (passage.isEmpty()) remaining.getSettings().remove("unconditionalPassageTargets");
            else remaining.setSetting("unconditionalPassageTargets", new ArrayList<>(passage));
            List<Map<String, Object>> tributes = readNationMapList(remaining, "peaceTreatyTributes");
            tributes.removeIf(entry -> name.equalsIgnoreCase(String.valueOf(entry.get("beneficiaryNation"))));
            if (tributes.isEmpty()) remaining.getSettings().remove("peaceTreatyTributes");
            else remaining.setSetting("peaceTreatyTributes", tributes);
        }
        for (WDEtown town : townManager.getAllTowns()) {
            if (name.equalsIgnoreCase(town.getNationName())) townManager.updateTownNation(town.getTownName(), "None");
        }
        townManager.saveTowns();
        refreshTownHierarchy();
    }

    public void renameNation(String oldName, String newName) {
        var history = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin).getNationHistoryManager();
        if (history != null) history.rename(oldName, newName);
        WDEnation nation = nations.remove(oldName);
        if (nation != null) {
            nation.setNationName(newName);
            nations.put(newName, nation);
        }
        for (WDEtown town : townManager.getAllTowns()) {
            com.thatguycy.worlddynamicsengine.manager.war.TownOwnershipHistory.renameNation(town, oldName, newName);
            if (oldName.equalsIgnoreCase(town.getNationName())) town.setNationName(newName);
        }
        townManager.saveTowns();
        refreshTownHierarchy();
    }

    public void refreshTownHierarchy() {
        rebuildTownHierarchy();
        saveNations();
    }

    public void addNation(String name, WDEnation nation) {
        nations.put(name, nation);
        saveNations();
    }

    public WDEnation getNation(String name) {
        return nations.get(name);
    }

    public Nation getTownyNation(String nationName) {
        if (nationName == null || nationName.isBlank()) {
            return null;
        }

        try {
            return TownyUniverse.getInstance().getNation(nationName);
        } catch (Exception ignored) {
            return null;
        }
    }

    public boolean isNationPeaceProtected(String nationName) {
        Nation townyNation = getTownyNation(nationName);
        return townyNation != null && townyNation.isNeutral();
    }

    public boolean hasUnconditionalPassage(String ownerNationName, String visitorNationName) {
        WDEnation ownerNation = getNation(ownerNationName);
        if (ownerNation == null || visitorNationName == null || visitorNationName.isBlank()) {
            return false;
        }

        for (String entry : readNationStringSet(ownerNation, "unconditionalPassageTargets")) {
            if (entry.equalsIgnoreCase(visitorNationName)) {
                return true;
            }
        }
        return false;
    }

    public void setUnconditionalPassage(String ownerNationName, String visitorNationName, boolean enabled) {
        WDEnation ownerNation = getNation(ownerNationName);
        if (ownerNation == null || visitorNationName == null || visitorNationName.isBlank()) {
            return;
        }

        Set<String> targets = readNationStringSet(ownerNation, "unconditionalPassageTargets");
        if (enabled) {
            targets.add(visitorNationName);
        } else {
            targets.removeIf(existing -> existing.equalsIgnoreCase(visitorNationName));
        }

        if (targets.isEmpty()) {
            ownerNation.getSettings().remove("unconditionalPassageTargets");
        } else {
            ownerNation.setSetting("unconditionalPassageTargets", new ArrayList<>(targets));
        }
        saveNations();
    }

    public void addNationHumiliation(String nationName, String sourceNationName) {
        WDEnation nation = getNation(nationName);
        if (nation == null || sourceNationName == null || sourceNationName.isBlank()) {
            return;
        }

        List<Map<String, Object>> humiliations = readNationMapList(nation, "humiliations");
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("sourceNation", sourceNationName);
        entry.put("appliedAt", System.currentTimeMillis());
        humiliations.add(entry);
        nation.setSetting("humiliations", humiliations);
        saveNations();
    }

    public boolean hasActiveWarTruce(String firstNationName, String secondNationName) {
        return getWarTruceEndAt(firstNationName, secondNationName) > System.currentTimeMillis();
    }

    public long getWarTruceEndAt(String firstNationName, String secondNationName) {
        WDEnation firstNation = getNation(firstNationName);
        if (firstNation == null || secondNationName == null || secondNationName.isBlank()) {
            return 0L;
        }

        WarTruceClock clock = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin).getWarTruceClock();
        long endAt = 0L;
        List<Map<String, Object>> truceEntries = readNationMapList(firstNation, "warTruces");
        List<Map<String, Object>> retainedEntries = new ArrayList<>();
        boolean changed = false;
        for (Map<String, Object> entry : truceEntries) {
            String targetNation = String.valueOf(entry.getOrDefault("targetNation", ""));
            long targetEndAt = clock.estimatedEndAt(entry);
            if (targetEndAt > System.currentTimeMillis()) {
                retainedEntries.add(entry);
                if (targetNation.equalsIgnoreCase(secondNationName)) {
                    endAt = Math.max(endAt, targetEndAt);
                }
            } else {
                changed = true;
            }
        }

        if (changed) {
            if (retainedEntries.isEmpty()) {
                firstNation.getSettings().remove("warTruces");
            } else {
                firstNation.setSetting("warTruces", retainedEntries);
            }
            saveNations();
        }
        return endAt;
    }

    public void setWarTruce(String firstNationName, String secondNationName, long endAt) {
        setWarTruce(firstNationName, secondNationName, Map.of("clock", "REAL_TIME", "endAt", endAt));
    }

    public void setWarTruce(String firstNationName, String secondNationName, Map<String, Object> deadline) {
        if (firstNationName == null || secondNationName == null
                || firstNationName.isBlank() || secondNationName.isBlank()
                || firstNationName.equalsIgnoreCase(secondNationName)) {
            return;
        }

        upsertWarTruceEntry(firstNationName, secondNationName, deadline);
        upsertWarTruceEntry(secondNationName, firstNationName, deadline);
        saveNations();
    }

    public void purgeExpiredWarTruces() {
        WarTruceClock clock = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin).getWarTruceClock();
        boolean changed = false;
        for (WDEnation nation : nations.values()) {
            List<Map<String, Object>> entries = readNationMapList(nation, "warTruces");
            if (entries.isEmpty()) {
                continue;
            }

            List<Map<String, Object>> retained = new ArrayList<>();
            for (Map<String, Object> entry : entries) {
                if (clock.isActive(entry)) {
                    retained.add(entry);
                }
            }

            if (retained.size() != entries.size()) {
                changed = true;
                if (retained.isEmpty()) {
                    nation.getSettings().remove("warTruces");
                } else {
                    nation.setSetting("warTruces", retained);
                }
            }
        }

        if (changed) {
            saveNations();
        }
    }

    public List<WDEnation> getAllNations() {
        return nations.values().stream().toList();
    }

    public int getNationPopulation(String nationName) {
        WDEnation nation = nations.get(nationName);
        if (nation == null) {
            return 0;
        }

        int residentCount = 0;
        for (String townName : nation.getTownNames()) {
            try {
                Town town = TownyUniverse.getInstance().getTown(townName);
                if (town != null) {
                    residentCount += town.getResidents().size();
                }
            } catch (Exception ignored) {
            }
        }
        return residentCount;
    }

    public int countEligibleNationVoters(WDEnation nation) {
        if (nation == null) {
            return 0;
        }

        NationGovernment government = getNationGovernment(nation);
        if (government != null) {
            return switch (government.voterEligibility()) {
                case ALL_NATION_RESIDENTS -> getNationPopulation(nation.getNationName());
                case TOWN_LEADERS -> countTownLeaderVoters(nation);
                case POSITION_HOLDERS -> countPositionVoters(nation, government.voterPositionId());
            };
        }

        return getNationPopulation(nation.getNationName());
    }

    public boolean isEligibleNationVoter(WDEnation nation, UUID playerUuid) {
        if (nation == null) {
            return false;
        }

        NationGovernment government = getNationGovernment(nation);
        if (government != null) {
            try {
                Resident resident = TownyUniverse.getInstance().getResident(playerUuid);
                if (resident == null || !isNationResidentCandidate(nation, resident.getName())) {
                    return false;
                }
                return switch (government.voterEligibility()) {
                    case ALL_NATION_RESIDENTS -> true;
                    case TOWN_LEADERS -> isTownLeaderVoter(nation, resident);
                    case POSITION_HOLDERS -> isNationLeader(nation.getNationName(), resident.getName())
                            || hasGovernmentPosition(nation.getNationName(), resident.getName(),
                                    government.voterPositionId())
                            && hasGovernmentPositionCapability(nation.getNationName(), resident.getName(),
                                    com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry
                                            .CAPABILITY_PARLIAMENT_VOTE);
                };
            } catch (Exception ignored) {
                return false;
            }
        }

        for (String townName : nation.getTownNames()) {
            try {
                Town town = TownyUniverse.getInstance().getTown(townName);
                if (town != null && town.getResidents().stream()
                        .anyMatch(resident -> playerUuid.equals(resident.getUUID()))) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }

        return false;
    }

    /**
     * 判断当前政体是否要求政府职位通过选举产生。
     *
     * @param nation 国家
     * @return 独裁制和君主议会制之外的政体返回 true
     */
    public boolean requiresGovernmentPositionElection(WDEnation nation) {
        if (nation == null || nation.getGovernmentType() == null) {
            return false;
        }
        String governmentType = nation.getGovernmentType();
        return !"DICTATORSHIP".equalsIgnoreCase(governmentType)
                && !"MONARCHIC_PARLIAMENT".equalsIgnoreCase(governmentType);
    }

    /**
     * 发起政府职位候选人的赞成/反对选举。
     *
     * @param nation 国家
     * @param positionId 职位 ID
     * @param candidateName 候选人名称
     * @return 本次选举状态
     */
    public GovernmentPositionElectionResult startGovernmentPositionElection(
            WDEnation nation, String positionId, String candidateName) {
        if (!requiresGovernmentPositionElection(nation) || positionId == null || candidateName == null
                || candidateName.isBlank()) {
            return new GovernmentPositionElectionResult(GovernmentPositionElectionStatus.INVALID, candidateName);
        }
        var positions = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                .getGovernmentPositionRegistry();
        String normalizedId = positionId.trim().toLowerCase(java.util.Locale.ROOT);
        if (positions == null || positions.getPosition(normalizedId) == null
                || !isNationResidentCandidate(nation, candidateName)
                || positions.hasPosition(nation.getNationName(), candidateName, normalizedId)
                || positions.getMembers(nation.getNationName(), normalizedId).size()
                        >= positions.getMaximumMembers(nation.getNationName(), normalizedId)) {
            return new GovernmentPositionElectionResult(GovernmentPositionElectionStatus.INVALID, candidateName);
        }

        Map<String, Map<String, Object>> elections = readGovernmentPositionElections(nation);
        Map<String, Object> current = elections.get(normalizedId);
        if (current != null && readElectionEndAt(current) > System.currentTimeMillis()) {
            return new GovernmentPositionElectionResult(GovernmentPositionElectionStatus.ALREADY_ACTIVE,
                    String.valueOf(current.getOrDefault("candidate", candidateName)));
        }

        Map<String, Object> election = new LinkedHashMap<>();
        election.put("candidate", candidateName);
        election.put("endAt", System.currentTimeMillis() + getNationElectionDurationMillis());
        election.put("votes", new LinkedHashMap<String, Boolean>());
        elections.put(normalizedId, election);
        writeGovernmentPositionElections(nation, elections);
        saveNations();
        return new GovernmentPositionElectionResult(GovernmentPositionElectionStatus.STARTED, candidateName);
    }

    /**
     * 为正在进行的政府职位选举记录一票，并在达到多数时任命候选人。
     *
     * @param nation 国家
     * @param positionId 职位 ID
     * @param voterUuid 投票者 UUID
     * @param support 是否赞成
     * @return 本次投票状态
     */
    public GovernmentPositionElectionResult castGovernmentPositionVote(
            WDEnation nation, String positionId, UUID voterUuid, boolean support) {
        if (!requiresGovernmentPositionElection(nation) || positionId == null || voterUuid == null
                || !isEligibleNationVoter(nation, voterUuid)) {
            return new GovernmentPositionElectionResult(GovernmentPositionElectionStatus.INVALID, null);
        }

        String normalizedId = positionId.trim().toLowerCase(java.util.Locale.ROOT);
        Map<String, Map<String, Object>> elections = readGovernmentPositionElections(nation);
        Map<String, Object> election = elections.get(normalizedId);
        if (election == null) {
            return new GovernmentPositionElectionResult(GovernmentPositionElectionStatus.INVALID, null);
        }
        String candidateName = String.valueOf(election.getOrDefault("candidate", ""));
        if (candidateName.isBlank() || readElectionEndAt(election) <= System.currentTimeMillis()) {
            elections.remove(normalizedId);
            writeGovernmentPositionElections(nation, elections);
            saveNations();
            return new GovernmentPositionElectionResult(GovernmentPositionElectionStatus.EXPIRED, candidateName);
        }

        Map<String, Boolean> votes = readElectionVotes(election);
        votes.put(voterUuid.toString(), support);
        election.put("votes", votes);
        elections.put(normalizedId, election);

        int eligibleVoters = countEligibleNationVoters(nation);
        int requiredVotes = eligibleVoters / 2 + 1;
        long yesVotes = votes.values().stream().filter(Boolean::booleanValue).count();
        long noVotes = votes.values().stream().filter(vote -> !vote).count();
        GovernmentPositionElectionStatus status = GovernmentPositionElectionStatus.RECORDED;
        if (eligibleVoters > 0 && yesVotes >= requiredVotes) {
            var positions = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                    .getGovernmentPositionRegistry();
            boolean elected = positions instanceof GovernmentPositionRegistryImpl registry
                    && registry.appointAfterElection(nation.getNationName(), normalizedId, candidateName);
            elections.remove(normalizedId);
            status = elected ? GovernmentPositionElectionStatus.ELECTED
                    : GovernmentPositionElectionStatus.REJECTED;
        } else if (eligibleVoters > 0 && noVotes >= requiredVotes) {
            elections.remove(normalizedId);
            status = GovernmentPositionElectionStatus.REJECTED;
        }

        writeGovernmentPositionElections(nation, elections);
        saveNations();
        return new GovernmentPositionElectionResult(status, candidateName);
    }

    /**
     * 获取当前职位选举的候选人。
     *
     * @param nation 国家
     * @param positionId 职位 ID
     * @return 候选人名称；没有有效选举时返回 null
     */
    public String getGovernmentPositionElectionCandidate(WDEnation nation, String positionId) {
        if (nation == null || positionId == null) {
            return null;
        }
        Map<String, Object> election = readGovernmentPositionElections(nation)
                .get(positionId.trim().toLowerCase(java.util.Locale.ROOT));
        if (election == null || readElectionEndAt(election) <= System.currentTimeMillis()) {
            return null;
        }
        String candidate = String.valueOf(election.getOrDefault("candidate", ""));
        return candidate.isBlank() ? null : candidate;
    }

    /**
     * 取消国家全部职位选举，供政体切换等流程清理旧选民规则下的投票。
     *
     * @param nation 国家
     */
    public void cancelGovernmentPositionElections(WDEnation nation) {
        if (nation == null || nation.getSetting(POSITION_ELECTIONS_SETTING) == null) {
            return;
        }
        nation.getSettings().remove(POSITION_ELECTIONS_SETTING);
    }

    /**
     * 取消指定职位正在进行的选举。
     *
     * @param nation 国家
     * @param positionId 职位 ID
     */
    public void cancelGovernmentPositionElection(WDEnation nation, String positionId) {
        if (nation == null || positionId == null) {
            return;
        }
        Map<String, Map<String, Object>> elections = readGovernmentPositionElections(nation);
        if (elections.remove(positionId.trim().toLowerCase(java.util.Locale.ROOT)) != null) {
            writeGovernmentPositionElections(nation, elections);
        }
    }

    private boolean expireGovernmentPositionElections(WDEnation nation, long now) {
        Map<String, Map<String, Object>> elections = readGovernmentPositionElections(nation);
        boolean changed = elections.entrySet().removeIf(entry ->
                readElectionEndAt(entry.getValue()) <= now
                        || !isNationResidentCandidate(nation,
                                String.valueOf(entry.getValue().getOrDefault("candidate", ""))));
        if (changed) {
            writeGovernmentPositionElections(nation, elections);
        }
        return changed;
    }

    private Map<String, Map<String, Object>> readGovernmentPositionElections(WDEnation nation) {
        Map<String, Map<String, Object>> elections = new LinkedHashMap<>();
        Object raw = nation == null ? null : nation.getSetting(POSITION_ELECTIONS_SETTING);
        if (!(raw instanceof Map<?, ?> rawElections)) {
            return elections;
        }
        for (Map.Entry<?, ?> entry : rawElections.entrySet()) {
            if (!(entry.getKey() instanceof String positionId) || !(entry.getValue() instanceof Map<?, ?> rawState)) {
                continue;
            }
            Map<String, Object> state = new LinkedHashMap<>();
            Object candidate = rawState.get("candidate");
            if (candidate != null) {
                state.put("candidate", String.valueOf(candidate));
            }
            Object endAt = rawState.get("endAt");
            if (endAt instanceof Number number) {
                state.put("endAt", number.longValue());
            }
            Object rawVotes = rawState.get("votes");
            Map<String, Boolean> votes = new LinkedHashMap<>();
            if (rawVotes instanceof Map<?, ?> voteEntries) {
                for (Map.Entry<?, ?> vote : voteEntries.entrySet()) {
                    if (vote.getKey() != null && vote.getValue() instanceof Boolean value) {
                        votes.put(String.valueOf(vote.getKey()), value);
                    }
                }
            }
            state.put("votes", votes);
            elections.put(positionId, state);
        }
        return elections;
    }

    private Map<String, Boolean> readElectionVotes(Map<String, Object> election) {
        Map<String, Boolean> votes = new LinkedHashMap<>();
        Object rawVotes = election.get("votes");
        if (rawVotes instanceof Map<?, ?> entries) {
            for (Map.Entry<?, ?> entry : entries.entrySet()) {
                if (entry.getKey() != null && entry.getValue() instanceof Boolean value) {
                    votes.put(String.valueOf(entry.getKey()), value);
                }
            }
        }
        return votes;
    }

    private long readElectionEndAt(Map<String, Object> election) {
        Object value = election.get("endAt");
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private void writeGovernmentPositionElections(
            WDEnation nation, Map<String, Map<String, Object>> elections) {
        if (elections.isEmpty()) {
            nation.getSettings().remove(POSITION_ELECTIONS_SETTING);
        } else {
            nation.setSetting(POSITION_ELECTIONS_SETTING, elections);
        }
    }

    private NationGovernment getNationGovernment(WDEnation nation) {
        if (nation == null) {
            return null;
        }
        var registry = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                .getNationGovernmentRegistry();
        return registry == null ? null : registry.getGovernment(nation.getGovernmentType());
    }

    private int countTownLeaderVoters(WDEnation nation) {
        int count = 0;
        for (String townName : nation.getTownNames()) {
            WDEtown town = townManager.getTown(townName);
            if (town != null && town.getTownLeader() != null
                    && !town.getTownLeader().equalsIgnoreCase("None")
                    && isNationResidentCandidate(nation, town.getTownLeader())) {
                count++;
            }
        }
        return count;
    }

    private int countPositionVoters(WDEnation nation, String positionId) {
        Set<String> eligible = new LinkedHashSet<>();
        var positions = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                .getGovernmentPositionRegistry();
        if (positions != null) {
            positions.getMembers(nation.getNationName(), positionId)
                    .stream()
                    .filter(member -> hasGovernmentPositionCapability(nation.getNationName(), member,
                            com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry
                                    .CAPABILITY_PARLIAMENT_VOTE))
                    .forEach(member -> eligible.add(member.toLowerCase(java.util.Locale.ROOT)));
        }
        if (nation.getGovernmentLeader() != null
                && isNationResidentCandidate(nation, nation.getGovernmentLeader())) {
            eligible.add(nation.getGovernmentLeader().toLowerCase(java.util.Locale.ROOT));
        }
        Nation townyNation = getTownyNation(nation.getNationName());
        if (townyNation != null && townyNation.hasKing()
                && isNationResidentCandidate(nation, townyNation.getKing().getName())) {
            eligible.add(townyNation.getKing().getName().toLowerCase(java.util.Locale.ROOT));
        }
        return eligible.size();
    }

    private boolean isTownLeaderVoter(WDEnation nation, Resident resident) {
        for (String townName : nation.getTownNames()) {
            WDEtown town = townManager.getTown(townName);
            if (town != null && town.getTownLeader() != null
                    && town.getTownLeader().equalsIgnoreCase(resident.getName())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasGovernmentPosition(String nationName, String playerName, String positionId) {
        var positions = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                .getGovernmentPositionRegistry();
        return positions != null && positions.hasPosition(nationName, playerName, positionId);
    }

    private boolean hasGovernmentPositionCapability(String nationName, String playerName, String capability) {
        var positions = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                .getGovernmentPositionRegistry();
        return positions != null && positions.hasCapability(nationName, playerName, capability);
    }

    public void startNationLeadershipVote(WDEnation nation, String candidateName) {
        if (nation == null) {
            return;
        }
        NationGovernment government = getNationGovernment(nation);
        if (government != null && government.leaderSelection() == NationGovernment.LeaderSelection.SCHEDULED_ELECTION) {
            startDemocracyLeadershipElection(nation, null);
            return;
        }
        if (government != null && government.leaderSelection() != NationGovernment.LeaderSelection.APPROVAL_VOTE) {
            return;
        }

        nation.setPendingGovernmentLeader(candidateName);
        nation.setGovernmentLeaderVotes(new HashMap<>());
        nation.setGovernmentLeaderCandidates(new ArrayList<>());
        nation.setGovernmentLeaderBallots(new HashMap<>());
        nation.setElectionEndAt(0L);
        saveNations();
    }

    public void startArmyCommanderVote(WDEnation nation, String candidateName) {
        if (nation == null) {
            return;
        }

        NationGovernment government = getNationGovernment(nation);
        if (government != null
                && government.leaderSelection() == NationGovernment.LeaderSelection.SCHEDULED_ELECTION) {
            if (!nation.hasActiveArmyCommanderVote()) {
                nation.setPendingArmyCommander("None");
                nation.setArmyCommanderVotes(new HashMap<>());
                nation.setArmyCommanderCandidates(new ArrayList<>());
                nation.setArmyCommanderBallots(new HashMap<>());
                nation.setArmyElectionEndAt(System.currentTimeMillis() + getNationElectionDurationMillis());
            }
            if (candidateName != null && !candidateName.isBlank()
                    && nation.getArmyCommanderCandidates().stream().noneMatch(existing -> existing.equalsIgnoreCase(candidateName))) {
                nation.getArmyCommanderCandidates().add(candidateName);
            }
            saveNations();
            return;
        }

        nation.setPendingArmyCommander(candidateName);
        nation.setArmyCommanderVotes(new HashMap<>());
        nation.setArmyCommanderCandidates(new ArrayList<>());
        nation.setArmyCommanderBallots(new HashMap<>());
        nation.setArmyElectionEndAt(0L);
        saveNations();
    }

    public boolean castNationLeaderVote(WDEnation nation, String voterKey, boolean support) {
        nation.getGovernmentLeaderVotes().put(voterKey, support);
        boolean applied = tryResolveNationLeadershipVote(nation);
        saveNations();
        return applied;
    }

    public boolean castNationLeaderVote(WDEnation nation, String voterKey, String candidateName) {
        if (nation == null || candidateName == null || candidateName.isBlank()) {
            return false;
        }
        nation.getGovernmentLeaderBallots().put(voterKey, candidateName);
        boolean applied = tryResolveNationLeadershipVote(nation);
        saveNations();
        return applied;
    }

    public boolean castArmyCommanderVote(WDEnation nation, String voterKey, boolean support) {
        nation.getArmyCommanderVotes().put(voterKey, support);
        boolean applied = tryResolveArmyCommanderVote(nation);
        saveNations();
        return applied;
    }

    public boolean castArmyCommanderVote(WDEnation nation, String voterKey, String candidateName) {
        if (nation == null || candidateName == null || candidateName.isBlank()) {
            return false;
        }
        nation.getArmyCommanderBallots().put(voterKey, candidateName);
        boolean applied = tryResolveArmyCommanderVote(nation);
        saveNations();
        return applied;
    }

    public boolean tryResolveNationLeadershipVote(WDEnation nation) {
        if (nation == null) {
            return false;
        }
        NationGovernment government = getNationGovernment(nation);
        if (government != null && (government.leaderSelection() == NationGovernment.LeaderSelection.LIFELONG
                || government.leaderSelection() == NationGovernment.LeaderSelection.DIRECT_APPOINTMENT)) {
            return false;
        }

        if (government != null && government.leaderSelection() == NationGovernment.LeaderSelection.SCHEDULED_ELECTION
                && nation.getGovernmentLeaderCandidates() != null
                && !nation.getGovernmentLeaderCandidates().isEmpty()) {
            return tryResolveDemocracyLeadershipElection(nation);
        }

        if (nation.getPendingGovernmentLeader() == null || nation.getPendingGovernmentLeader().equalsIgnoreCase("None")) {
            return false;
        }

        int eligibleVoters = countEligibleNationVoters(nation);
        if (eligibleVoters <= 0) {
            return false;
        }

        long yesVotes = nation.getGovernmentLeaderVotes().values().stream().filter(Boolean::booleanValue).count();
        long noVotes = nation.getGovernmentLeaderVotes().values().stream().filter(vote -> !vote).count();
        int requiredVotes = (eligibleVoters / 2) + 1;

        if (yesVotes >= requiredVotes) {
            nation.setGovernmentLeader(nation.getPendingGovernmentLeader());
            if (government != null && government.leaderSelection() == NationGovernment.LeaderSelection.SCHEDULED_ELECTION) {
                applyDemocracyLeadershipToTowny(nation, nation.getPendingGovernmentLeader());
                nation.setLastElectionAt(System.currentTimeMillis());
                nation.setElectionEndAt(0L);
            }
            nation.setPendingGovernmentLeader("None");
            nation.setGovernmentLeaderVotes(new HashMap<>());
            return true;
        }

        if (noVotes >= requiredVotes || isDemocracyVoteExpired(nation)) {
            nation.setPendingGovernmentLeader("None");
            nation.setGovernmentLeaderVotes(new HashMap<>());
            if (government != null && government.leaderSelection() == NationGovernment.LeaderSelection.SCHEDULED_ELECTION) {
                nation.setLastElectionAt(System.currentTimeMillis());
                nation.setElectionEndAt(0L);
            }
        }

        return false;
    }

    public boolean tryResolveArmyCommanderVote(WDEnation nation) {
        if (nation == null) {
            return false;
        }

        NationGovernment government = getNationGovernment(nation);
        if (government != null
                && government.leaderSelection() == NationGovernment.LeaderSelection.SCHEDULED_ELECTION
                && nation.getArmyCommanderCandidates() != null
                && !nation.getArmyCommanderCandidates().isEmpty()) {
            return tryResolveDemocracyArmyCommanderElection(nation);
        }

        if (nation.getPendingArmyCommander() == null || nation.getPendingArmyCommander().equalsIgnoreCase("None")) {
            return false;
        }

        int eligibleVoters = countEligibleNationVoters(nation);
        if (eligibleVoters <= 0) {
            return false;
        }

        long yesVotes = nation.getArmyCommanderVotes().values().stream().filter(Boolean::booleanValue).count();
        long noVotes = nation.getArmyCommanderVotes().values().stream().filter(vote -> !vote).count();
        int requiredVotes = (eligibleVoters / 2) + 1;

        if (yesVotes >= requiredVotes) {
            nation.setArmyCommander(nation.getPendingArmyCommander());
            nation.setPendingArmyCommander("None");
            nation.setArmyCommanderVotes(new HashMap<>());
            return true;
        }

        if (noVotes >= requiredVotes) {
            nation.setPendingArmyCommander("None");
            nation.setArmyCommanderVotes(new HashMap<>());
        }

        return false;
    }

    public Location getCapitalSpawnLocation(WDEnation destinationNation) {
        try {
            TownyUniverse townyUniverse = TownyUniverse.getInstance();
            com.palmergames.bukkit.towny.object.Nation townyNation = townyUniverse.getNation(destinationNation.getNationName());

            if (townyNation != null) {
                Town capitalTown = townyNation.getCapital();
                if (capitalTown.hasSpawn()) {
                    return capitalTown.getSpawn();
                } else {
                    plugin.getLogger().warning("The capital town of " + destinationNation.getNationName() + " does not have a spawn location set.");
                }
            } else {
                plugin.getLogger().warning("Nation not found in Towny: " + destinationNation.getNationName());
            }
        } catch (TownyException e) {
            plugin.getLogger().warning("Error getting capital spawn location for " + destinationNation.getNationName() + ": " + e.getMessage());
        } catch (Exception e) {
            plugin.getLogger().warning("Unexpected error while getting capital spawn location: " + e.getMessage());
        }
        return null;
    }

    public void enableAutoSave() {
        plugin.getServer().getScheduler().scheduleSyncRepeatingTask(plugin, this::saveNations, 12000L, 12000L);
        plugin.getServer().getScheduler().scheduleSyncRepeatingTask(plugin, this::processDemocracyElections, 6000L, 6000L);
    }

    public boolean isNationResidentCandidate(WDEnation nation, String candidateName) {
        return findResidentTownName(nation, candidateName) != null;
    }

    /**
     * 判断玩家是否为国家领袖或该国 Towny 国王。
     *
     * @param nationName 国家名称
     * @param playerName 玩家名称
     * @return 是领袖时返回 true
     */
    public boolean isNationLeader(String nationName, String playerName) {
        if (nationName == null || playerName == null) {
            return false;
        }
        WDEnation nation = getNation(nationName);
        if (nation != null && nation.getGovernmentLeader() != null
                && nation.getGovernmentLeader().equalsIgnoreCase(playerName)) {
            return true;
        }
        Nation townyNation = getTownyNation(nationName);
        try {
            Resident resident = TownyUniverse.getInstance().getResident(playerName);
            return townyNation != null && resident != null && townyNation.isKing(resident);
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * 判断玩家是否拥有国家领袖级的国家管理权限，但不包含更替国家领袖的权限。
     *
     * @param nationName 国家名称
     * @param playerName 玩家名称
     * @return 玩家为国家领袖或拥有全权摄政职位时返回 true
     */
    public boolean hasNationExecutiveAuthority(String nationName, String playerName) {
        if (nationName == null || playerName == null) {
            return false;
        }
        if (isNationLeader(nationName, playerName)) {
            return true;
        }
        var positions = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                .getGovernmentPositionRegistry();
        return positions != null && positions.hasCapability(nationName, playerName,
                com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry
                        .CAPABILITY_ALL_EXCEPT_LEADER_CHANGE);
    }

    /**
     * 判断玩家是否拥有国家领袖更替权限；摄政职位不授予此权限。
     *
     * @param nationName 国家名称
     * @param playerName 玩家名称
     * @return 当前国家领袖可更替领袖时返回 true
     */
    public boolean hasNationLeaderChangeAuthority(String nationName, String playerName) {
        if (nationName == null || playerName == null) {
            return false;
        }
        if (isNationLeader(nationName, playerName)) {
            return true;
        }
        var positions = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                .getGovernmentPositionRegistry();
        return positions != null && positions.hasCapability(nationName, playerName,
                com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry
                        .CAPABILITY_LEADER_CHANGE);
    }

    /**
     * 判断玩家是否拥有切换国家政体的权限节点。
     *
     * @param nationName 国家名称
     * @param playerName 玩家名称
     * @return 国家领袖或被授予政体管理节点时返回 true
     */
    public boolean hasNationGovernmentChangeAuthority(String nationName, String playerName) {
        if (nationName == null || playerName == null) {
            return false;
        }
        if (isNationLeader(nationName, playerName)) {
            return true;
        }
        var positions = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                .getGovernmentPositionRegistry();
        return positions != null && positions.hasCapability(nationName, playerName,
                com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry
                        .PERMISSION_GOVERNMENT_CHANGE);
    }

    public String findTownLedByCandidate(WDEnation nation, String candidateName) {
        if (nation == null || candidateName == null || candidateName.isBlank()) {
            return null;
        }

        for (String townName : nation.getTownNames()) {
            WDEtown town = townManager.getTown(townName);
            if (town != null && town.getTownLeader() != null && town.getTownLeader().equalsIgnoreCase(candidateName)) {
                return town.getTownName();
            }
        }

        return null;
    }

    public String findResidentTownName(WDEnation nation, String candidateName) {
        if (nation == null || candidateName == null || candidateName.isBlank()) {
            return null;
        }

        for (String townName : nation.getTownNames()) {
            try {
                Town town = TownyUniverse.getInstance().getTown(townName);
                Resident resident = TownyUniverse.getInstance().getResident(candidateName);
                if (town != null && resident != null && town.hasResident(resident)) {
                    return town.getName();
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    public void processDemocracyElections() {
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (WDEnation nation : nations.values()) {
            if (expireGovernmentPositionElections(nation, now)) {
                changed = true;
            }
            NationGovernment government = getNationGovernment(nation);
            if (government == null
                    || government.leaderSelection() != NationGovernment.LeaderSelection.SCHEDULED_ELECTION) {
                continue;
            }

            if (nation.hasActiveArmyCommanderVote()) {
                boolean hadActiveArmyVote = nation.hasActiveArmyCommanderVote();
                if (tryResolveArmyCommanderVote(nation)) {
                    changed = true;
                } else if (nation.getArmyElectionEndAt() > 0L && System.currentTimeMillis() > nation.getArmyElectionEndAt()) {
                    clearDemocracyArmyCommanderElection(nation);
                    changed = true;
                } else if (hadActiveArmyVote && !nation.hasActiveArmyCommanderVote()) {
                    changed = true;
                }
            }

            if (nation.hasActiveElection()) {
                boolean hadActiveLeadershipVote = nation.hasActiveElection();
                if (tryResolveNationLeadershipVote(nation)) {
                    changed = true;
                } else if (isDemocracyVoteExpired(nation)) {
                    clearDemocracyLeadershipElection(nation);
                    nation.setLastElectionAt(now);
                    changed = true;
                } else if (hadActiveLeadershipVote && !nation.hasActiveElection()) {
                    changed = true;
                }
                continue;
            }

            long nextElectionAt = nation.getLastElectionAt() + (Math.max(1, nation.getElectionIntervalDays()) * 86400000L);
            if (now < nextElectionAt) {
                continue;
            }

            List<String> candidates = getDemocracyLeadershipCandidates(nation, null);
            if (candidates.isEmpty()) {
                nation.setLastElectionAt(now);
                changed = true;
                continue;
            }

            nation.setPendingGovernmentLeader("None");
            nation.setGovernmentLeaderVotes(new HashMap<>());
            nation.setGovernmentLeaderCandidates(candidates);
            nation.setGovernmentLeaderBallots(new HashMap<>());
            nation.setElectionEndAt(now + getNationElectionDurationMillis());
            changed = true;
        }

        if (changed) {
            saveNations();
        }
    }

    private void rebuildTownHierarchy() {
        for (WDEnation nation : nations.values()) {
            nation.setTownNames(new ArrayList<>());
        }

        for (WDEtown town : townManager.getAllTowns()) {
            if (town.getNationName() == null || town.getNationName().equalsIgnoreCase("None")) {
                continue;
            }

            WDEnation nation = nations.get(town.getNationName());
            if (nation != null && !nation.getTownNames().contains(town.getTownName())) {
                nation.getTownNames().add(town.getTownName());
            }
        }
    }

    private boolean isDemocracyVoteExpired(WDEnation nation) {
        NationGovernment government = getNationGovernment(nation);
        return government != null
                && government.leaderSelection() == NationGovernment.LeaderSelection.SCHEDULED_ELECTION
                && nation.getElectionEndAt() > 0L
                && System.currentTimeMillis() > nation.getElectionEndAt();
    }

    private Set<String> readNationStringSet(WDEnation nation, String key) {
        Set<String> values = new LinkedHashSet<>();
        if (nation == null) {
            return values;
        }

        Object rawValue = nation.getSetting(key);
        if (rawValue instanceof Collection<?> collection) {
            for (Object entry : collection) {
                if (entry != null) {
                    values.add(String.valueOf(entry));
                }
            }
        }
        return values;
    }

    private void upsertWarTruceEntry(String ownerNationName, String targetNationName, Map<String, Object> deadline) {
        WDEnation ownerNation = getNation(ownerNationName);
        if (ownerNation == null) {
            return;
        }

        List<Map<String, Object>> entries = readNationMapList(ownerNation, "warTruces");
        boolean updated = false;
        for (Map<String, Object> entry : entries) {
            String existingTarget = String.valueOf(entry.getOrDefault("targetNation", ""));
            if (existingTarget.equalsIgnoreCase(targetNationName)) {
                entry.clear();
                entry.putAll(deadline);
                entry.put("targetNation", targetNationName);
                updated = true;
                break;
            }
        }

        if (!updated) {
            Map<String, Object> entry = new LinkedHashMap<>(deadline);
            entry.put("targetNation", targetNationName);
            entries.add(entry);
        }

        ownerNation.setSetting("warTruces", entries);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> readNationMapList(WDEnation nation, String key) {
        List<Map<String, Object>> values = new ArrayList<>();
        if (nation == null) {
            return values;
        }

        Object rawValue = nation.getSetting(key);
        if (!(rawValue instanceof Collection<?> collection)) {
            return values;
        }

        for (Object entry : collection) {
            if (entry instanceof Map<?, ?> map) {
                values.add(new LinkedHashMap<>((Map<String, Object>) map));
            }
        }
        return values;
    }

    private long getNationElectionDurationMillis() {
        int days = 2;
        try {
            org.bukkit.configuration.file.FileConfiguration nationConfig = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin).getNationConfig();
            if (nationConfig != null) {
                days = Math.max(1, nationConfig.getInt("nationElectionDurationDays", 2));
            }
        } catch (Exception ignored) {
        }
        return days * 86400000L;
    }

    public int getDefaultNationElectionIntervalDays() {
        try {
            org.bukkit.configuration.file.FileConfiguration nationConfig = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin).getNationConfig();
            if (nationConfig != null) {
                return Math.max(1, nationConfig.getInt("nationElectionIntervalDays", 7));
            }
        } catch (Exception ignored) {
        }
        return 7;
    }

    public boolean applyDemocracyLeadershipToTowny(WDEnation nation, String leaderName) {
        try {
            Nation townyNation = TownyUniverse.getInstance().getNation(nation.getNationName());
            Resident newKing = TownyUniverse.getInstance().getResident(leaderName);
            String leaderTownName = findResidentTownName(nation, leaderName);
            WDEtown leaderTownData = leaderTownName == null ? null : townManager.getTown(leaderTownName);
            Town leaderTown = leaderTownName == null ? null : TownyUniverse.getInstance().getTown(leaderTownName);
            if (townyNation == null || newKing == null || leaderTown == null || leaderTownData == null) {
                return false;
            }
            if (townyNation.getKing() != null && townyNation.getKing().getName().equalsIgnoreCase(leaderName)) {
                return false;
            }

            leaderTownData.setTownLeader(leaderName);
            townManager.applyTownLeaderToTowny(leaderTownData);
            if (!leaderTown.hasResident(newKing) || !leaderTown.isMayor(newKing)) {
                return false;
            }

            townyNation.setCapital(leaderTown);
            townyNation.setKing(newKing);
            townManager.saveTowns();
            return true;
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to apply democratic nation leadership to Towny for " + nation.getNationName() + ": " + e.getMessage());
            return false;
        }
    }

    public boolean forceNationDemocracyPresident(WDEnation nation, String leaderName,
            long durationDays, String clockName, String worldName) {
        if (nation == null || leaderName == null || leaderName.isBlank()) return false;
        if (!applyDemocracyLeadershipToTowny(nation, leaderName)) return false;
        cancelGovernmentPositionElections(nation);
        nation.setGovernmentType("DEMOCRACY");
        nation.setGovernmentLeader(leaderName);
        nation.setPendingGovernmentLeader("None");
        nation.setGovernmentLeaderVotes(new HashMap<>());
        nation.setGovernmentLeaderCandidates(new ArrayList<>());
        nation.setGovernmentLeaderBallots(new HashMap<>());
        nation.setElectionIntervalDays(getDefaultNationElectionIntervalDays());
        nation.setLastElectionAt(System.currentTimeMillis());
        nation.setElectionEndAt(0L);
        setNationRegimeLock(nation, durationDays, clockName, worldName);
        saveNations();
        return true;
    }

    public void setNationRegimeLock(WDEnation nation, long durationDays, String clockName, String worldName) {
        if (nation == null) return;
        long days = Math.max(0L, durationDays);
        long now = System.currentTimeMillis();
        long dayMillis = 86_400_000L;
        Map<String, Object> lock = new LinkedHashMap<>();
        lock.put("endAt", now + days * dayMillis);
        String world = worldName == null || worldName.isBlank() ? "world" : worldName;
        var clock = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin).getWarTruceClock();
        var date = "REALISTIC_SEASONS".equalsIgnoreCase(clockName) ? clock.currentDate(world) : null;
        if (date != null) {
            lock.put("clock", "REALISTIC_SEASONS");
            lock.put("world", world);
            lock.put("calendarSignature", date.calendarSignature());
            lock.put("endDay", date.dayNumber() + days);
        } else {
            lock.put("clock", "REAL_TIME");
        }
        nation.setSetting("forcedRegimeLock", lock);
    }

    public boolean isNationRegimeLocked(WDEnation nation) {
        if (nation == null || !(nation.getSetting("forcedRegimeLock") instanceof Map<?, ?> lock)) return false;
        long now = System.currentTimeMillis();
        if ("REALISTIC_SEASONS".equals(String.valueOf(lock.get("clock")))) {
            Object rawWorld = lock.get("world");
            String world = rawWorld == null ? "world" : String.valueOf(rawWorld);
            var date = ((com.thatguycy.worlddynamicsengine.WorldDynamicsEngine) plugin)
                    .getWarTruceClock().currentDate(world);
            if (date != null && date.calendarSignature().equals(lock.get("calendarSignature"))
                    && lock.get("endDay") instanceof Number endDay) {
                return date.dayNumber() < endDay.longValue();
            }
        }
        return lock.get("endAt") instanceof Number endAt && endAt.longValue() > now;
    }

    public boolean forceNationLeader(WDEnation nation, String leaderName) {
        if (nation == null || leaderName == null || leaderName.isBlank()) {
            return false;
        }

        try {
            Nation townyNation = TownyUniverse.getInstance().getNation(nation.getNationName());
            Resident newKing = TownyUniverse.getInstance().getResident(leaderName);
            String leaderTownName = findResidentTownName(nation, leaderName);
            WDEtown leaderTownData = leaderTownName == null ? null : townManager.getTown(leaderTownName);
            Town leaderTown = leaderTownName == null ? null : TownyUniverse.getInstance().getTown(leaderTownName);
            if (townyNation == null || newKing == null || leaderTown == null || leaderTownData == null) {
                return false;
            }

            leaderTownData.setTownLeader(leaderName);
            townManager.applyTownLeaderToTowny(leaderTownData);
            if (!leaderTown.hasResident(newKing) || !leaderTown.isMayor(newKing)) {
                return false;
            }

            townyNation.setCapital(leaderTown);
            townyNation.setKing(newKing);
            nation.setGovernmentLeader(leaderName);
            nation.setPendingGovernmentLeader("None");
            nation.setGovernmentLeaderVotes(new HashMap<>());
            nation.setGovernmentLeaderCandidates(new ArrayList<>());
            nation.setGovernmentLeaderBallots(new HashMap<>());
            townManager.saveTowns();
            saveNations();
            return true;
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to force nation leadership for " + nation.getNationName() + ": " + e.getMessage());
            return false;
        }
    }

    public List<String> getDemocracyLeadershipCandidates(WDEnation nation) {
        return getDemocracyLeadershipCandidates(nation, null);
    }

    public List<String> getDemocracyLeadershipCandidates(WDEnation nation, String excludedCandidate) {
        List<String> candidates = new ArrayList<>();
        if (nation == null) {
            return candidates;
        }

        for (String townName : nation.getTownNames()) {
            WDEtown town = townManager.getTown(townName);
            if (town == null || town.getTownLeader() == null || town.getTownLeader().equalsIgnoreCase("None")) {
                continue;
            }
            if (excludedCandidate != null && town.getTownLeader().equalsIgnoreCase(excludedCandidate)) {
                continue;
            }
            if (candidates.stream().noneMatch(existing -> existing.equalsIgnoreCase(town.getTownLeader()))) {
                candidates.add(town.getTownLeader());
            }
        }
        return candidates;
    }

    public Map<String, Integer> countGovernmentLeaderBallots(WDEnation nation) {
        return countCandidateVotes(nation == null ? List.of() : nation.getGovernmentLeaderCandidates(),
                nation == null ? null : nation.getGovernmentLeaderBallots());
    }

    public Map<String, Integer> countArmyCommanderBallots(WDEnation nation) {
        return countCandidateVotes(nation == null ? List.of() : nation.getArmyCommanderCandidates(),
                nation == null ? null : nation.getArmyCommanderBallots());
    }

    public boolean startEarlyDemocracyLeadershipElection(WDEnation nation, String excludedCandidate) {
        return startDemocracyLeadershipElection(nation, excludedCandidate);
    }

    private boolean startDemocracyLeadershipElection(WDEnation nation, String excludedCandidate) {
        List<String> candidates = getDemocracyLeadershipCandidates(nation, excludedCandidate);
        if (candidates.isEmpty()) {
            return false;
        }

        nation.setPendingGovernmentLeader("None");
        nation.setGovernmentLeaderVotes(new HashMap<>());
        nation.setGovernmentLeaderCandidates(candidates);
        nation.setGovernmentLeaderBallots(new HashMap<>());
        nation.setElectionEndAt(System.currentTimeMillis() + getNationElectionDurationMillis());
        saveNations();
        return true;
    }

    private boolean tryResolveDemocracyLeadershipElection(WDEnation nation) {
        int eligibleVoters = countEligibleNationVoters(nation);
        if (eligibleVoters <= 0) {
            return false;
        }

        Map<String, Integer> counts = countGovernmentLeaderBallots(nation);
        int requiredVotes = (eligibleVoters / 2) + 1;
        String majorityWinner = findMajorityWinner(counts, requiredVotes);
        if (majorityWinner != null) {
            nation.setGovernmentLeader(majorityWinner);
            applyDemocracyLeadershipToTowny(nation, majorityWinner);
            clearDemocracyLeadershipElection(nation);
            nation.setLastElectionAt(System.currentTimeMillis());
            return true;
        }

        if (System.currentTimeMillis() <= nation.getElectionEndAt()) {
            return false;
        }

        String topCandidate = findTopCandidate(counts);
        if (topCandidate != null) {
            nation.setGovernmentLeader(topCandidate);
            applyDemocracyLeadershipToTowny(nation, topCandidate);
            clearDemocracyLeadershipElection(nation);
            nation.setLastElectionAt(System.currentTimeMillis());
            return true;
        }

        clearDemocracyLeadershipElection(nation);
        nation.setLastElectionAt(System.currentTimeMillis());
        return false;
    }

    private boolean tryResolveDemocracyArmyCommanderElection(WDEnation nation) {
        int eligibleVoters = countEligibleNationVoters(nation);
        if (eligibleVoters <= 0) {
            return false;
        }

        Map<String, Integer> counts = countArmyCommanderBallots(nation);
        int requiredVotes = (eligibleVoters / 2) + 1;
        String majorityWinner = findMajorityWinner(counts, requiredVotes);
        if (majorityWinner != null) {
            nation.setArmyCommander(majorityWinner);
            clearDemocracyArmyCommanderElection(nation);
            return true;
        }

        if (System.currentTimeMillis() <= nation.getArmyElectionEndAt()) {
            return false;
        }

        String topCandidate = findTopCandidate(counts);
        if (topCandidate != null) {
            nation.setArmyCommander(topCandidate);
            clearDemocracyArmyCommanderElection(nation);
            return true;
        }

        clearDemocracyArmyCommanderElection(nation);
        return false;
    }

    private void clearDemocracyLeadershipElection(WDEnation nation) {
        nation.setPendingGovernmentLeader("None");
        nation.setGovernmentLeaderVotes(new HashMap<>());
        nation.setGovernmentLeaderCandidates(new ArrayList<>());
        nation.setGovernmentLeaderBallots(new HashMap<>());
        nation.setElectionEndAt(0L);
    }

    private void clearDemocracyArmyCommanderElection(WDEnation nation) {
        nation.setPendingArmyCommander("None");
        nation.setArmyCommanderVotes(new HashMap<>());
        nation.setArmyCommanderCandidates(new ArrayList<>());
        nation.setArmyCommanderBallots(new HashMap<>());
        nation.setArmyElectionEndAt(0L);
    }

    private Map<String, Integer> countCandidateVotes(List<String> candidates, Map<String, String> ballots) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        if (candidates != null) {
            for (String candidate : candidates) {
                counts.put(candidate, 0);
            }
        }

        if (ballots != null) {
            for (String votedCandidate : ballots.values()) {
                if (votedCandidate == null || votedCandidate.isBlank()) {
                    continue;
                }
                String matchedKey = counts.keySet().stream()
                        .filter(existing -> existing.equalsIgnoreCase(votedCandidate))
                        .findFirst()
                        .orElse(votedCandidate);
                counts.put(matchedKey, counts.getOrDefault(matchedKey, 0) + 1);
            }
        }
        return counts;
    }

    private String findMajorityWinner(Map<String, Integer> counts, int requiredVotes) {
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getValue() >= requiredVotes) {
                return entry.getKey();
            }
        }
        return null;
    }

    private String findTopCandidate(Map<String, Integer> counts) {
        String topCandidate = null;
        int topVotes = -1;
        boolean tied = false;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > topVotes) {
                topCandidate = entry.getKey();
                topVotes = entry.getValue();
                tied = false;
            } else if (entry.getValue() == topVotes) {
                tied = true;
            }
        }
        return tied || topVotes <= 0 ? null : topCandidate;
    }

}
