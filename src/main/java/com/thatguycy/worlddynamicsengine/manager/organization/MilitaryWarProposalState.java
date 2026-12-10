package com.thatguycy.worlddynamicsengine.manager.organization;

import com.thatguycy.worlddynamicsengine.model.war.WarReason;
import java.util.LinkedHashMap;
import java.util.Map;

public final class MilitaryWarProposalState {
    WarReason reason = WarReason.CONQUEST;
    private final String targetNationName;
    private final String proposerNationName;
    private final String goalTownName;
    private final String goalOrganizationName;
    private final Map<String, Boolean> votes;
    private final long createdAt;

    public MilitaryWarProposalState(String targetNationName, String proposerNationName) {
        this(targetNationName, proposerNationName, null, null, new LinkedHashMap<>(), System.currentTimeMillis());
    }

    public MilitaryWarProposalState(String targetNationName, String proposerNationName, Map<String, Boolean> votes, long createdAt) {
        this(targetNationName, proposerNationName, null, null, votes, createdAt);
    }

    public MilitaryWarProposalState(String targetNationName, String proposerNationName,
            String goalTownName, String goalOrganizationName) {
        this(targetNationName, proposerNationName, goalTownName, goalOrganizationName,
                new LinkedHashMap<>(), System.currentTimeMillis());
    }

    private MilitaryWarProposalState(String targetNationName, String proposerNationName,
            String goalTownName, String goalOrganizationName, Map<String, Boolean> votes, long createdAt) {
        this.targetNationName = targetNationName;
        this.proposerNationName = proposerNationName;
        this.goalTownName = goalTownName == null ? "" : goalTownName;
        this.goalOrganizationName = goalOrganizationName == null ? "" : goalOrganizationName;
        this.votes = votes == null ? new LinkedHashMap<>() : new LinkedHashMap<>(votes);
        this.createdAt = createdAt;
    }

    public static MilitaryWarProposalState fromMap(String targetNationName, Map<?, ?> map) {
        Object rawProposerNationName = map.containsKey("proposerNationName") ? map.get("proposerNationName") : "None";
        String proposerNationName = String.valueOf(rawProposerNationName);
        Map<String, Boolean> votes = new LinkedHashMap<>();
        Object rawVotes = map.get("votes");
        if (rawVotes instanceof Map<?, ?> voteMap) {
            for (Map.Entry<?, ?> entry : voteMap.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    Object value = entry.getValue();
                    boolean parsed = value instanceof Boolean ? (Boolean) value : Boolean.parseBoolean(String.valueOf(value));
                    votes.put(String.valueOf(entry.getKey()), parsed);
                }
            }
        }
        long createdAt = map.get("createdAt") instanceof Number number ? number.longValue() : System.currentTimeMillis();
        Object rawGoalTown = map.get("goalTownName");
        Object rawGoalOrganization = map.get("goalOrganizationName");
        MilitaryWarProposalState state = new MilitaryWarProposalState(targetNationName, proposerNationName,
                rawGoalTown == null ? null : String.valueOf(rawGoalTown),
                rawGoalOrganization == null ? null : String.valueOf(rawGoalOrganization), votes, createdAt);
        WarReason reason = WarReason.parse(String.valueOf(map.get("reason")));
        if (reason != null) state.reason = reason;
        return state;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("proposerNationName", proposerNationName);
        map.put("votes", new LinkedHashMap<>(votes));
        map.put("createdAt", createdAt);
        map.put("reason", reason.name());
        map.put("goalTownName", goalTownName);
        map.put("goalOrganizationName", goalOrganizationName);
        return map;
    }

    public WarReason getReason() { return reason; }

    public String getTargetNationName() {
        return targetNationName;
    }

    public String getProposerNationName() {
        return proposerNationName;
    }

    public String getGoalTownName() {
        return goalTownName;
    }

    public String getGoalOrganizationName() {
        return goalOrganizationName;
    }

    public Map<String, Boolean> getVotes() {
        return votes;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
