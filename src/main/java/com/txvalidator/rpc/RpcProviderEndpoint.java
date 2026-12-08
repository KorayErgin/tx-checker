package com.txvalidator.rpc;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * One RPC node (provider) for a chain.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class RpcProviderEndpoint {

    private String id = "default";
    private String url;
    private String network;
    private RpcAuthConfig auth = RpcAuthConfig.none();
    private Map<String, String> headers = new LinkedHashMap<>();

    public String getId() {
        return id != null && !id.isBlank() ? id : "default";
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getNetwork() {
        return network;
    }

    public void setNetwork(String network) {
        this.network = network;
    }

    public RpcAuthConfig getAuth() {
        return auth != null ? auth : RpcAuthConfig.none();
    }

    public void setAuth(RpcAuthConfig auth) {
        this.auth = auth;
    }

    public Map<String, String> getHeaders() {
        return headers != null ? headers : Map.of();
    }

    public void setHeaders(Map<String, String> headers) {
        this.headers = headers != null ? new LinkedHashMap<>(headers) : new LinkedHashMap<>();
    }

    public Map<String, String> resolvedHeaders() {
        Map<String, String> merged = new LinkedHashMap<>();
        merged.putAll(getAuth().toHeaders());
        if (headers != null) {
            merged.putAll(headers);
        }
        return Collections.unmodifiableMap(merged);
    }

    public void validate() {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("RPC provider '" + getId() + "' missing url");
        }
        getAuth().toHeaders(); // fail fast on incomplete auth
    }

    public static RpcProviderEndpoint of(String id, String url) {
        RpcProviderEndpoint ep = new RpcProviderEndpoint();
        ep.setId(id);
        ep.setUrl(Objects.requireNonNull(url));
        return ep;
    }

    public static RpcProviderEndpoint of(String id, String url, String network, RpcAuthConfig auth) {
        RpcProviderEndpoint ep = of(id, url);
        ep.setNetwork(network);
        ep.setAuth(auth != null ? auth : RpcAuthConfig.none());
        return ep;
    }

    @Override
    public String toString() {
        return "RpcProviderEndpoint{id=" + getId() + ", url=" + url + ", network=" + network
                + ", auth=" + getAuth() + "}";
    }
}
