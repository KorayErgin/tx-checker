package com.txvalidator.rpc;

import com.txvalidator.model.Chain;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Facade over {@link RpcConfig}. Prefer YAML via {@link #fromYaml(Path)} / {@link #fromYamlResource(String)}.
 */
public final class RpcEndpoints {

    private final RpcConfig config;

    public RpcEndpoints(RpcConfig config) {
        this.config = Objects.requireNonNull(config);
    }

    /** Legacy map of chain → URL (no auth). */
    public RpcEndpoints(Map<Chain, String> endpoints) {
        Map<Chain, List<RpcProviderEndpoint>> map = new EnumMap<>(Chain.class);
        for (Map.Entry<Chain, String> entry : Objects.requireNonNull(endpoints).entrySet()) {
            map.put(entry.getKey(), List.of(RpcProviderEndpoint.of(
                    "default", entry.getValue(), null, RpcAuthConfig.none())));
        }
        this.config = new RpcConfig(map);
    }

    public static RpcEndpoints defaults() {
        return new RpcEndpoints(RpcConfig.defaults());
    }

    public static RpcEndpoints fromYaml(Path path) {
        return new RpcEndpoints(new RpcConfigLoader().load(path));
    }

    public static RpcEndpoints fromYamlResource(String classpathResource) {
        return new RpcEndpoints(new RpcConfigLoader().loadClasspath(classpathResource));
    }

    public static RpcEndpoints fromYamlString(String yaml) {
        return new RpcEndpoints(new RpcConfigLoader().parse(yaml));
    }

    public RpcConfig config() {
        return config;
    }

    public String require(Chain chain) {
        return config.primary(chain).getUrl();
    }

    public RpcProviderEndpoint requireEndpoint(Chain chain) {
        return config.primary(chain);
    }

    public List<RpcProviderEndpoint> providers(Chain chain) {
        return config.providers(chain);
    }

    public ChainRpcPolicy policy(Chain chain) {
        return config.policy(chain);
    }

    public RpcEndpoints with(Chain chain, String endpoint) {
        return with(chain, RpcProviderEndpoint.of("default", endpoint));
    }

    public RpcEndpoints with(Chain chain, RpcProviderEndpoint endpoint) {
        Map<Chain, List<RpcProviderEndpoint>> copy = new EnumMap<>(config.asMap());
        copy.put(chain, List.of(Objects.requireNonNull(endpoint)));
        Map<Chain, ChainRpcPolicy> policies = new EnumMap<>(config.policies());
        policies.putIfAbsent(chain, ChainRpcPolicy.builtin(chain));
        return new RpcEndpoints(new RpcConfig(copy, policies));
    }

    public RpcEndpoints withProviders(Chain chain, List<RpcProviderEndpoint> providers) {
        Map<Chain, List<RpcProviderEndpoint>> copy = new EnumMap<>(config.asMap());
        copy.put(chain, List.copyOf(providers));
        Map<Chain, ChainRpcPolicy> policies = new EnumMap<>(config.policies());
        policies.putIfAbsent(chain, ChainRpcPolicy.builtin(chain));
        return new RpcEndpoints(new RpcConfig(copy, policies));
    }

    public RpcEndpoints withPolicy(Chain chain, ChainRpcPolicy policy) {
        Map<Chain, List<RpcProviderEndpoint>> copy = new EnumMap<>(config.asMap());
        Map<Chain, ChainRpcPolicy> policies = new EnumMap<>(config.policies());
        policies.put(chain, Objects.requireNonNull(policy));
        return new RpcEndpoints(new RpcConfig(copy, policies));
    }
}
