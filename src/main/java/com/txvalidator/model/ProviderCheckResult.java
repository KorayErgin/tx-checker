package com.txvalidator.model;

import java.util.Objects;

public final class ProviderCheckResult {

    private final String providerId;
    private final ValidationResult validationResult;
    private final String error;

    private ProviderCheckResult(String providerId, ValidationResult validationResult, String error) {
        this.providerId = Objects.requireNonNull(providerId);
        this.validationResult = validationResult;
        this.error = error;
    }

    public static ProviderCheckResult of(String providerId, ValidationResult result) {
        return new ProviderCheckResult(providerId, result, null);
    }

    public static ProviderCheckResult failed(String providerId, String error) {
        return new ProviderCheckResult(providerId, null, error);
    }

    public String getProviderId() {
        return providerId;
    }

    public ValidationResult getValidationResult() {
        return validationResult;
    }

    public String getError() {
        return error;
    }

    public boolean isOk() {
        return error == null && validationResult != null && validationResult.isValid();
    }

    public NormalizedTransaction getActualOrNull() {
        return validationResult == null ? null : validationResult.getActual();
    }
}
