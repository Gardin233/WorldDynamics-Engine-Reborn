package com.thatguycy.worlddynamicsengine.manager.organization;

import com.thatguycy.worlddynamicsengine.manager.organization.WarManager.MilitaryWarResult;

public final class MilitaryWarVoteResult {
    public enum Status { INVALID, ALREADY_PENDING, NOT_FOUND, PEACE_PROTECTED, ACTIVE_WAR, TRUCE, PENDING, APPROVED, REJECTED }

    private final Status status;
    private final MilitaryWarProposalState proposal;
    private final MilitaryWarResult warResult;
    private final String failureMessageKey;
    private final Object[] failureMessageArgs;

    private MilitaryWarVoteResult(Status status, MilitaryWarProposalState proposal, MilitaryWarResult warResult,
                                  String failureMessageKey, Object... failureMessageArgs) {
        this.status = status;
        this.proposal = proposal;
        this.warResult = warResult;
        this.failureMessageKey = failureMessageKey;
        this.failureMessageArgs = failureMessageArgs.clone();
    }

    static MilitaryWarVoteResult ballot(Status status, MilitaryWarProposalState proposal) {
        return new MilitaryWarVoteResult(status, proposal, null, null);
    }

    static MilitaryWarVoteResult invalid(String key, Object... args) {
        return new MilitaryWarVoteResult(Status.INVALID, null, null, key, args);
    }

    static MilitaryWarVoteResult approved(MilitaryWarResult result, MilitaryWarProposalState proposal) {
        return new MilitaryWarVoteResult(Status.APPROVED, proposal, result, null);
    }

    public Status getStatus() { return status; }
    public MilitaryWarProposalState getProposal() { return proposal; }
    public MilitaryWarResult getWarResult() { return warResult; }
    public String getFailureMessageKey() { return failureMessageKey; }
    public Object[] getFailureMessageArgs() { return failureMessageArgs.clone(); }
}
