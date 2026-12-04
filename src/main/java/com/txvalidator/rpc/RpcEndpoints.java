package com.txvalidator.rpc;

import com.txvalidator.model.Chain;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * JSON-RPC endpoint map. Override per environment / provider.
 */
public final class RpcEndpoints {

    private final Map<Chain, String> endpoints;

    public RpcEndpoints(Map<Chain, String> endpoints) {
        this.endpoints = new EnumMap<>(Chain.class);
        this.endpoints.putAll(Objects.requireNonNull(endpoints));
    }

    public static RpcEndpoints defaults() {
        Map<Chain, String> map = new EnumMap<>(Chain.class);
        map.put(Chain.ETHEREUM, "https://ethereum.publicnode.com");
        map.put(Chain.AVALANCHE, "https://api.avax.network/ext/bc/C/rpc");
        map.put(Chain.SOLANA, "https://api.mainnet-beta.solana.com");
        map.put(Chain.BITCOIN, "https://bitcoin-rpc.example.invalid");
        map.put(Chain.DOGECOIN, "https://dogecoin-rpc.example.invalid");
        return new RpcEndpoints(map);
    }

    public String require(Chain chain) {
        String endpoint = endpoints.get(chain);
        if (endpoint == null || endpoint.isBlank()) {
            throw new RpcException("No RPC endpoint configured for " + chain);
        }
        return endpoint;
    }

    public RpcEndpoints with(Chain chain, String endpoint) {
        Map<Chain, String> copy = new EnumMap<>(endpoints);
        copy.put(chain, endpoint);
        return new RpcEndpoints(copy);
    }
}
