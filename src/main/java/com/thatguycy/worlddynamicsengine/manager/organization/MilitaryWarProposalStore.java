package com.thatguycy.worlddynamicsengine.manager.organization;

import com.thatguycy.worlddynamicsengine.model.WDEorg;
import java.util.LinkedHashMap;
import java.util.Map;

/** 在集团档案中读写待决宣战提案，保留原有存档格式。 */
final class MilitaryWarProposalStore {
    private static final String SETTING = "militaryWarProposals";

    private MilitaryWarProposalStore() {}

    static Map<String, MilitaryWarProposalState> read(WDEorg org) {
        Map<String, MilitaryWarProposalState> proposals = new LinkedHashMap<>();
        if (org == null || !(org.getSetting(SETTING) instanceof Map<?, ?> stored)) return proposals;
        for (Map.Entry<?, ?> entry : stored.entrySet()) {
            if (entry.getKey() == null || !(entry.getValue() instanceof Map<?, ?> data)) continue;
            MilitaryWarProposalState proposal = MilitaryWarProposalState.fromMap(entry.getKey().toString(), data);
            proposals.put(proposal.getTargetNationName(), proposal);
        }
        return proposals;
    }

    static void write(WDEorg org, Map<String, MilitaryWarProposalState> proposals) {
        if (org == null) return;
        if (proposals.isEmpty()) {
            org.getSettings().remove(SETTING);
            return;
        }
        Map<String, Object> serialized = new LinkedHashMap<>();
        proposals.forEach((target, proposal) -> serialized.put(target, proposal.toMap()));
        org.setSetting(SETTING, serialized);
    }

    static String findKey(Map<String, MilitaryWarProposalState> proposals, String target) {
        return proposals.keySet().stream().filter(key -> key != null && key.equalsIgnoreCase(target))
                .findFirst().orElse(null);
    }

    static void clearForNeutralNation(WDEorg org, String nationName) {
        var proposals = read(org);
        proposals.values().removeIf(proposal -> nationName.equalsIgnoreCase(proposal.getProposerNationName())
                || nationName.equalsIgnoreCase(proposal.getTargetNationName()));
        proposals.values().forEach(proposal -> proposal.getVotes().keySet().removeIf(nationName::equalsIgnoreCase));
        write(org, proposals);
    }
}
