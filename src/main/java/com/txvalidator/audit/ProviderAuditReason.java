package com.txvalidator.audit;

/**
 * Why a provider observation was flagged for audit during multi-provider validation.
 */
public enum ProviderAuditReason {
    /** Native payload blank / null. */
    MISSING_OR_EMPTY,
    /** Parser / unexpected runtime failure. */
    PARSE_OR_RUNTIME_ERROR,
    /** Parsed but failed ExpectedTransaction security/policy checks. */
    POLICY_FAIL,
    /** Policy OK but critical fields diverge from majority cluster. */
    DIVERGENT_FROM_MAJORITY,
    /** Fewer than two independent providers. */
    INSUFFICIENT_PROVIDERS,
    /** Final consensus accept decision (settlement audit trail). */
    CONSENSUS_ACCEPT,
    /** Final consensus reject decision. */
    CONSENSUS_REJECT,
    /** Integrator reported CAS applied (first credit). */
    CREDIT_CAS_APPLIED,
    /** Integrator reported CAS no-op (duplicate / already credited). */
    CREDIT_CAS_DUPLICATE
}
