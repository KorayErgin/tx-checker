package com.txvalidator.rpc;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

/**
 * How to authenticate against an RPC HTTP endpoint.
 */
public enum RpcAuthType {
    NONE,
    /** Sets {@code X-Auth-Token: <token>}. */
    X_AUTH_TOKEN,
    /** Sets {@code Authorization: Basic ...}. */
    BASIC,
    /** Sets {@code Authorization: Bearer <token>}. */
    BEARER,
    /** Sets a custom header name/value. */
    HEADER;

    @JsonCreator
    public static RpcAuthType from(String raw) {
        if (raw == null || raw.isBlank()) {
            return NONE;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
        return switch (normalized) {
            case "none", "noauth", "no_auth" -> NONE;
            case "x_auth_token", "xauthtoken", "auth_token", "token" -> X_AUTH_TOKEN;
            case "basic", "basicauth", "basic_auth" -> BASIC;
            case "bearer", "bearer_token" -> BEARER;
            case "header", "custom", "custom_header" -> HEADER;
            default -> throw new IllegalArgumentException("Unknown RPC auth type: " + raw);
        };
    }
}
