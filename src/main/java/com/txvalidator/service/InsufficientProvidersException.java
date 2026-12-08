package com.txvalidator.service;

import com.txvalidator.audit.ProviderAuditEvent;
import com.txvalidator.audit.ValidationErrorCode;

import java.util.List;

/**
 * Thrown when a settlement validation query is made with fewer than two independent providers.
 */
public final class InsufficientProvidersException extends RuntimeException {

    private final int providerCount;
    private final List<ProviderAuditEvent> auditEvents;

    public InsufficientProvidersException(int providerCount) {
        this(providerCount, List.of());
    }

    public InsufficientProvidersException(int providerCount, List<ProviderAuditEvent> auditEvents) {
        super("tx validation failed: " + ValidationErrorCode.INSUFFICIENT_PROVIDERS
                + " at least 2 providers required, actual=" + providerCount);
        this.providerCount = providerCount;
        this.auditEvents = auditEvents != null ? List.copyOf(auditEvents) : List.of();
    }

    public ValidationErrorCode getErrorCode() {
        return ValidationErrorCode.INSUFFICIENT_PROVIDERS;
    }

    public int getProviderCount() {
        return providerCount;
    }

    public List<ProviderAuditEvent> getAuditEvents() {
        return auditEvents;
    }
}
