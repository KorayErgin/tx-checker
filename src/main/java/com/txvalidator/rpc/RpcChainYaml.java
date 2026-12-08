package com.txvalidator.rpc;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConfirmationStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * YAML block for one chain (single {@code url} or {@code providers} list) + finality policy.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class RpcChainYaml {

    private String network;
    private Long minConfirmations;
    private String minConfirmationStatus;
    private Long chainId;
    private Long maxTxAgeSeconds;
    private String url;
    private RpcAuthConfig auth;
    private Map<String, String> headers;
    private List<RpcProviderEndpoint> providers;

    public String getNetwork() {
        return network;
    }

    public void setNetwork(String network) {
        this.network = network;
    }

    public Long getMinConfirmations() {
        return minConfirmations;
    }

    public void setMinConfirmations(Long minConfirmations) {
        this.minConfirmations = minConfirmations;
    }

    public String getMinConfirmationStatus() {
        return minConfirmationStatus;
    }

    public void setMinConfirmationStatus(String minConfirmationStatus) {
        this.minConfirmationStatus = minConfirmationStatus;
    }

    public Long getChainId() {
        return chainId;
    }

    public void setChainId(Long chainId) {
        this.chainId = chainId;
    }

    public Long getMaxTxAgeSeconds() {
        return maxTxAgeSeconds;
    }

    public void setMaxTxAgeSeconds(Long maxTxAgeSeconds) {
        this.maxTxAgeSeconds = maxTxAgeSeconds;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public RpcAuthConfig getAuth() {
        return auth;
    }

    public void setAuth(RpcAuthConfig auth) {
        this.auth = auth;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public void setHeaders(Map<String, String> headers) {
        this.headers = headers;
    }

    public List<RpcProviderEndpoint> getProviders() {
        return providers;
    }

    public void setProviders(List<RpcProviderEndpoint> providers) {
        this.providers = providers;
    }

    public ChainRpcPolicy toPolicy(Chain chain) {
        ConfirmationStatus status = null;
        if (minConfirmationStatus != null && !minConfirmationStatus.isBlank()) {
            status = ConfirmationStatus.valueOf(minConfirmationStatus.trim().toUpperCase(Locale.ROOT));
        }
        return new ChainRpcPolicy(chain, network, minConfirmations, status, chainId, maxTxAgeSeconds);
    }

    public List<RpcProviderEndpoint> resolveProviders() {
        List<RpcProviderEndpoint> resolved = new ArrayList<>();
        if (providers != null && !providers.isEmpty()) {
            for (RpcProviderEndpoint provider : providers) {
                if (provider.getNetwork() == null || provider.getNetwork().isBlank()) {
                    provider.setNetwork(network);
                }
                if ((provider.getAuth() == null || provider.getAuth().getType() == RpcAuthType.NONE)
                        && auth != null) {
                    provider.setAuth(auth);
                }
                if ((provider.getHeaders() == null || provider.getHeaders().isEmpty())
                        && headers != null && !headers.isEmpty()) {
                    provider.setHeaders(headers);
                }
                provider.validate();
                resolved.add(provider);
            }
            return resolved;
        }
        if (url != null && !url.isBlank()) {
            RpcProviderEndpoint single = RpcProviderEndpoint.of("default", url, network, auth);
            if (headers != null) {
                single.setHeaders(headers);
            }
            single.validate();
            resolved.add(single);
            return resolved;
        }
        throw new IllegalArgumentException("Chain RPC config requires url or providers[]");
    }
}
