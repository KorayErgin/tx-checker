package com.txvalidator.rpc;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Auth block for a single RPC provider endpoint.
 * <p>
 * YAML examples:
 * <pre>
 * auth:
 *   xAuthToken: secret          # → header X-Auth-Token: secret
 * auth:
 *   basicAuth:
 *     username: rpc
 *     password: secret          # → Authorization: Basic base64(user:pass)
 * </pre>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class RpcAuthConfig {

    private RpcAuthType type = RpcAuthType.NONE;
    private String token;
    private String username;
    private String password;
    /** Used when {@link RpcAuthType#HEADER}. */
    private String header;
    private String value;

    /** Convenience: sets {@code X-Auth-Token} when present. */
    private String xAuthToken;

    /** Convenience nested basic auth. */
    private RpcBasicAuth basicAuth;

    public RpcAuthType getType() {
        return resolveType();
    }

    public void setType(RpcAuthType type) {
        this.type = type;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getHeader() {
        return header;
    }

    public void setHeader(String header) {
        this.header = header;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }

    @JsonProperty("xAuthToken")
    public String getXAuthToken() {
        return xAuthToken;
    }

    @JsonProperty("xAuthToken")
    @JsonAlias({"x-auth-token", "X-Auth-Token", "x_auth_token"})
    public void setXAuthToken(String xAuthToken) {
        this.xAuthToken = xAuthToken;
    }

    @JsonProperty("basicAuth")
    public RpcBasicAuth getBasicAuth() {
        return basicAuth;
    }

    @JsonProperty("basicAuth")
    @JsonAlias({"basic_auth", "basic"})
    public void setBasicAuth(RpcBasicAuth basicAuth) {
        this.basicAuth = basicAuth;
    }

    /**
     * Headers that must be attached to the outbound RPC HTTP request.
     */
    public Map<String, String> toHeaders() {
        RpcAuthType effective = resolveType();
        Map<String, String> headers = new LinkedHashMap<>();
        switch (effective) {
            case NONE -> {
            }
            case X_AUTH_TOKEN -> {
                String t = firstNonBlank(xAuthToken, token, value);
                require(t, "xAuthToken / auth.token required for X-Auth-Token");
                headers.put("X-Auth-Token", t);
            }
            case BASIC -> {
                String user = firstNonBlank(username, basicAuth != null ? basicAuth.getUsername() : null);
                String pass = firstNonBlank(password, basicAuth != null ? basicAuth.getPassword() : null);
                require(user, "basicAuth.username required");
                require(pass, "basicAuth.password required");
                String raw = user + ":" + pass;
                headers.put(
                        "Authorization",
                        "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8))
                );
            }
            case BEARER -> {
                String t = firstNonBlank(token, value, xAuthToken);
                require(t, "auth.token required for bearer");
                headers.put("Authorization", "Bearer " + t);
            }
            case HEADER -> {
                require(header, "auth.header required for header auth");
                String v = firstNonBlank(value, token, xAuthToken);
                require(v, "auth.value required for header auth");
                headers.put(header, v);
            }
            default -> throw new IllegalStateException("Unhandled auth type: " + effective);
        }
        return headers;
    }

    private RpcAuthType resolveType() {
        if (type != null && type != RpcAuthType.NONE) {
            return type;
        }
        if (xAuthToken != null && !xAuthToken.isBlank()) {
            return RpcAuthType.X_AUTH_TOKEN;
        }
        if (basicAuth != null && basicAuth.isSet()) {
            return RpcAuthType.BASIC;
        }
        if (username != null && !username.isBlank() && password != null && !password.isBlank()) {
            return RpcAuthType.BASIC;
        }
        return type != null ? type : RpcAuthType.NONE;
    }

    public static RpcAuthConfig none() {
        RpcAuthConfig auth = new RpcAuthConfig();
        auth.setType(RpcAuthType.NONE);
        return auth;
    }

    public static RpcAuthConfig xAuthToken(String token) {
        RpcAuthConfig auth = new RpcAuthConfig();
        auth.setType(RpcAuthType.X_AUTH_TOKEN);
        auth.setXAuthToken(Objects.requireNonNull(token));
        return auth;
    }

    public static RpcAuthConfig basic(String username, String password) {
        RpcAuthConfig auth = new RpcAuthConfig();
        auth.setType(RpcAuthType.BASIC);
        RpcBasicAuth basic = new RpcBasicAuth();
        basic.setUsername(Objects.requireNonNull(username));
        basic.setPassword(Objects.requireNonNull(password));
        auth.setBasicAuth(basic);
        return auth;
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static void require(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }

    @Override
    public String toString() {
        return "RpcAuthConfig{type=" + resolveType().name().toLowerCase(Locale.ROOT) + "}";
    }
}
