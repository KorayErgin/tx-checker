package com.txvalidator.rpc;

import com.txvalidator.model.Chain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Runtime RPC configuration: providers + per-chain finality policy from YAML.
 */
public final class RpcConfig {

    private final Map<Chain, List<RpcProviderEndpoint>> providersByChain;
    private final Map<Chain, ChainRpcPolicy> policiesByChain;

    public RpcConfig(Map<Chain, List<RpcProviderEndpoint>> providersByChain) {
        this(providersByChain, Map.of());
    }

    public RpcConfig(
            Map<Chain, List<RpcProviderEndpoint>> providersByChain,
            Map<Chain, ChainRpcPolicy> policiesByChain
    ) {
        this.providersByChain = new EnumMap<>(Chain.class);
        for (Map.Entry<Chain, List<RpcProviderEndpoint>> entry : Objects.requireNonNull(providersByChain).entrySet()) {
            this.providersByChain.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.policiesByChain = new EnumMap<>(Chain.class);
        if (policiesByChain != null) {
            this.policiesByChain.putAll(policiesByChain);
        }
        for (Chain chain : this.providersByChain.keySet()) {
            this.policiesByChain.putIfAbsent(chain, ChainRpcPolicy.builtin(chain));
        }
    }

    public List<RpcProviderEndpoint> providers(Chain chain) {
        List<RpcProviderEndpoint> list = providersByChain.get(chain);
        if (list == null || list.isEmpty()) {
            throw new RpcException("No RPC providers configured for " + chain);
        }
        return list;
    }

    public RpcProviderEndpoint primary(Chain chain) {
        return providers(chain).get(0);
    }

    public ChainRpcPolicy policy(Chain chain) {
        ChainRpcPolicy policy = policiesByChain.get(chain);
        return policy != null ? policy : ChainRpcPolicy.builtin(chain);
    }

    public Map<Chain, List<RpcProviderEndpoint>> asMap() {
        return Collections.unmodifiableMap(providersByChain);
    }

    public Map<Chain, ChainRpcPolicy> policies() {
        return Collections.unmodifiableMap(policiesByChain);
    }

    public static RpcConfig defaults() {
        Map<Chain, List<RpcProviderEndpoint>> map = new EnumMap<>(Chain.class);
        Map<Chain, ChainRpcPolicy> policies = new EnumMap<>(Chain.class);
        for (Chain chain : Chain.values()) {
            policies.put(chain, ChainRpcPolicy.builtin(chain));
        }
        map.put(Chain.ETHEREUM, List.of(RpcProviderEndpoint.of(
                "publicnode", "https://ethereum.publicnode.com", "mainnet", RpcAuthConfig.none())));
        map.put(Chain.AVALANCHE, List.of(RpcProviderEndpoint.of(
                "avax-public", "https://api.avax.network/ext/bc/C/rpc", "mainnet", RpcAuthConfig.none())));
        map.put(Chain.SOLANA, List.of(RpcProviderEndpoint.of(
                "solana-public", "https://api.mainnet-beta.solana.com", "mainnet", RpcAuthConfig.none())));
        map.put(Chain.BITCOIN, List.of(RpcProviderEndpoint.of(
                "btc-placeholder", "https://bitcoin-rpc.example.invalid", "mainnet", RpcAuthConfig.none())));
        map.put(Chain.DOGECOIN, List.of(RpcProviderEndpoint.of(
                "doge-placeholder", "https://dogecoin-rpc.example.invalid", "mainnet", RpcAuthConfig.none())));
        return new RpcConfig(map, policies);
    }

    static Chain parseChainKey(String key) {
        String normalized = key.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        return switch (normalized) {
            case "ETH", "ETHEREUM" -> Chain.ETHEREUM;
            case "AVAX", "AVALANCHE" -> Chain.AVALANCHE;
            case "SOL", "SOLANA" -> Chain.SOLANA;
            case "BTC", "BITCOIN" -> Chain.BITCOIN;
            case "DOGE", "DOGECOIN" -> Chain.DOGECOIN;
            default -> Chain.valueOf(normalized);
        };
    }

    static RpcConfig fromYamlRoot(RpcYamlRoot root) {
        if (root.getChains() == null || root.getChains().isEmpty()) {
            throw new IllegalArgumentException("YAML rpc config requires non-empty chains: map");
        }
        Map<Chain, List<RpcProviderEndpoint>> map = new EnumMap<>(Chain.class);
        Map<Chain, ChainRpcPolicy> policies = new EnumMap<>(Chain.class);
        for (Map.Entry<String, RpcChainYaml> entry : root.getChains().entrySet()) {
            Chain chain = parseChainKey(entry.getKey());
            RpcChainYaml yaml = entry.getValue();
            map.put(chain, new ArrayList<>(yaml.resolveProviders()));
            policies.put(chain, yaml.toPolicy(chain));
        }
        return new RpcConfig(map, policies);
    }
}
