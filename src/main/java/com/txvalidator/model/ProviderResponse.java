package com.txvalidator.model;

import java.util.Objects;

/**
 * One node provider's native JSON payload for the same transaction.
 */
public final class ProviderResponse {

    private final String providerId;
    private final String nativeJson;

    public ProviderResponse(String providerId, String nativeJson) {
        this.providerId = Objects.requireNonNull(providerId, "providerId");
        this.nativeJson = Objects.requireNonNull(nativeJson, "nativeJson");
    }

    public String getProviderId() {
        return providerId;
    }

    public String getNativeJson() {
        return nativeJson;
    }
}
