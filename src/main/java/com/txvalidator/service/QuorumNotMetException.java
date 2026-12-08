package com.txvalidator.service;

import com.txvalidator.audit.ProviderAuditEvent;
import com.txvalidator.audit.ValidationErrorCode;
import com.txvalidator.model.ConsensusValidationResult;

import java.util.List;

/**
 * Thrown when multi-provider validation is queried and majority (&gt;=51% / quorum) is not met.
 * Callers must treat this as a hard validation failure — do not credit.
 */
public final class QuorumNotMetException extends RuntimeException {

    private final ConsensusValidationResult result;

    public QuorumNotMetException(ConsensusValidationResult result) {
        super(buildMessage(result));
        this.result = result;
    }

    public ValidationErrorCode getErrorCode() {
        return ValidationErrorCode.QUORUM_NOT_MET;
    }

    public ConsensusValidationResult getResult() {
        return result;
    }

    public List<ProviderAuditEvent> getAuditEvents() {
        return result.getAuditEvents();
    }

    private static String buildMessage(ConsensusValidationResult result) {
        return "tx validation failed: " + ValidationErrorCode.QUORUM_NOT_MET
                + " (score=" + result.getScore()
                + ", required>=" + result.getRequiredPasses()
                + ", failures=" + result.getConsensusFailures() + ")";
    }
}
