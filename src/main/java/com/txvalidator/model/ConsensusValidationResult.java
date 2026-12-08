package com.txvalidator.model;

import com.txvalidator.audit.ProviderAuditEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Multi-provider consensus outcome.
 * Default policy is strict majority (&gt;50%, e.g. 2/3).
 */
public final class ConsensusValidationResult {

    private final int providerCount;
    private final int requiredPasses;
    private final int passedCount;
    private final int agreeingCount;
    private final List<ProviderCheckResult> providerResults;
    private final List<String> consensusFailures;
    private final NormalizedTransaction agreedSnapshot;
    private final List<ProviderAuditEvent> auditEvents;

    public ConsensusValidationResult(
            int providerCount,
            int requiredPasses,
            int passedCount,
            int agreeingCount,
            List<ProviderCheckResult> providerResults,
            List<String> consensusFailures,
            NormalizedTransaction agreedSnapshot,
            List<ProviderAuditEvent> auditEvents
    ) {
        this.providerCount = providerCount;
        this.requiredPasses = requiredPasses;
        this.passedCount = passedCount;
        this.agreeingCount = agreeingCount;
        this.providerResults = Collections.unmodifiableList(new ArrayList<>(providerResults));
        this.consensusFailures = Collections.unmodifiableList(new ArrayList<>(consensusFailures));
        this.agreedSnapshot = agreedSnapshot;
        this.auditEvents = Collections.unmodifiableList(new ArrayList<>(
                auditEvents != null ? auditEvents : List.of()
        ));
    }

    public int getProviderCount() {
        return providerCount;
    }

    public int getRequiredPasses() {
        return requiredPasses;
    }

    public int getPassedCount() {
        return passedCount;
    }

    public int getAgreeingCount() {
        return agreeingCount;
    }

    /** e.g. {@code 2/3} = agreeing majority over total providers. */
    public String getScore() {
        return agreeingCount + "/" + providerCount;
    }

    public boolean isQuorumMet() {
        return agreeingCount >= requiredPasses
                && consensusFailures.isEmpty()
                && agreedSnapshot != null
                && providerCount >= requiredPasses;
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

    /** Providers that returned missing / erroneous / divergent data (with payloads). */
    public List<ProviderAuditEvent> getAuditEvents() {
        return auditEvents;
    }

    public boolean hasAuditFindings() {
        return !auditEvents.isEmpty();
    }

    @Override
    public String toString() {
        return "ConsensusValidationResult{score=" + getScore()
                + ", required>=" + requiredPasses
                + ", quorumMet=" + isQuorumMet()
                + ", auditEvents=" + auditEvents.size()
                + ", consensusFailures=" + consensusFailures
                + '}';
    }
}
