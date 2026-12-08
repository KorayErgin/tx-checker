package com.txvalidator.audit;

/**
 * Stable machine codes for settlement failures / audit rows (alerting & DB queries).
 */
public enum ValidationErrorCode {
    OK,
    INSUFFICIENT_PROVIDERS,
    QUORUM_NOT_MET,
    DUPLICATE_PROVIDER_ID,
    POLICY_FAIL,
    PARSE_OR_RUNTIME_ERROR,
    MISSING_OR_EMPTY,
    DIVERGENT_FROM_MAJORITY,
    STRICT_SECURITY_REQUIRED,
    CREDIT_CAS_APPLIED,
    CREDIT_CAS_DUPLICATE,
    UNKNOWN
}
