package com.txvalidator.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Multi-provider consensus outcome. Proceed only when {@link #isQuorumMet()} is true (e.g. 3/3).
 */
public final class ConsensusValidationResult {

    private final int requiredPasses;
    private final int passedCount;
    private final List<ProviderCheckResult> providerResults;
    private final List<String> consensusFailures;
    private final NormalizedTransaction agreedSnapshot;

    public ConsensusValidationResult(
            int requiredPasses,
            int passedCount,
            List<ProviderCheckResult> providerResults,
            List<String> consensusFailures,
            NormalizedTransaction agreedSnapshot
    ) {
        this.requiredPasses = requiredPasses;
        this.passedCount = passedCount;
        this.providerResults = Collections.unmodifiableList(new ArrayList<>(providerResults));
        this.consensusFailures = Collections.unmodifiableList(new ArrayList<>(consensusFailures));
        this.agreedSnapshot = agreedSnapshot;
    }

    public int getRequiredPasses() {
        return requiredPasses;
    }

    public int getPassedCount() {
        return passedCount;
    }

    public String getScore() {
        return passedCount + "/" + requiredPasses;
    }

    public boolean isQuorumMet() {
        return passedCount >= requiredPasses
                && consensusFailures.isEmpty()
                && providerResults.size() >= requiredPasses;
    }

    public List<ProviderCheckResult> getProviderResults() {
        return providerResults;
    }

    public List<String> getConsensusFailures() {
        return consensusFailures;
    }

    public NormalizedTransaction getAgreedSnapshot() {
        return agreedSnapshot;
    }

    @Override
    public String toString() {
        return "ConsensusValidationResult{score=" + getScore()
                + ", quorumMet=" + isQuorumMet()
                + ", consensusFailures=" + consensusFailures
                + '}';
    }
}
