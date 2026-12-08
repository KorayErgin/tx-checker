package com.txvalidator.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ProviderResponse;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class ChainTxFetcherRegistry {

    private final Map<Chain, ChainTxFetcher> primaryFetchers = new EnumMap<>(Chain.class);
    private final Map<Chain, List<NamedFetcher>> allFetchers = new EnumMap<>(Chain.class);
    private final JsonRpcClient client;

    public ChainTxFetcherRegistry(JsonRpcClient client, RpcEndpoints endpoints) {
        this(client, endpoints.config());
    }

    public ChainTxFetcherRegistry(JsonRpcClient client, RpcConfig config) {
        this.client = client;
        for (Map.Entry<Chain, List<RpcProviderEndpoint>> entry : config.asMap().entrySet()) {
            Chain chain = entry.getKey();
            List<NamedFetcher> named = new ArrayList<>();
            for (RpcProviderEndpoint endpoint : entry.getValue()) {
                ChainTxFetcher fetcher = createFetcher(chain, endpoint);
                named.add(new NamedFetcher(endpoint.getId(), fetcher));
            }
            allFetchers.put(chain, List.copyOf(named));
            if (!named.isEmpty()) {
                primaryFetchers.put(chain, named.get(0).fetcher());
            }
        }
    }

    private ChainTxFetcher createFetcher(Chain chain, RpcProviderEndpoint endpoint) {
        return switch (chain) {
            case ETHEREUM, AVALANCHE -> new EvmTxFetcher(chain, client, endpoint);
            case SOLANA -> new SolanaTxFetcher(client, endpoint);
            case BITCOIN, DOGECOIN -> new UtxoTxFetcher(chain, client, endpoint);
        };
    }

    public void register(ChainTxFetcher fetcher) {
        primaryFetchers.put(fetcher.chain(), fetcher);
        allFetchers.put(fetcher.chain(), List.of(new NamedFetcher("custom", fetcher)));
    }

    public ChainTxFetcher require(Chain chain) {
        return Optional.ofNullable(primaryFetchers.get(chain))
                .orElseThrow(() -> new RpcException("No fetcher registered for " + chain));
    }

    /**
     * Fetches the same tx from every configured provider for the chain (majority input).
     */
    public List<ProviderResponse> fetchAllProviders(Chain chain, String txHash) {
        List<NamedFetcher> named = allFetchers.get(chain);
        if (named == null || named.isEmpty()) {
            throw new RpcException("No RPC providers configured for " + chain);
        }
        List<ProviderResponse> responses = new ArrayList<>();
        for (NamedFetcher entry : named) {
            JsonNode json = entry.fetcher().fetch(txHash);
            responses.add(new ProviderResponse(entry.id(), json.toString()));
        }
        return responses;
    }

    private record NamedFetcher(String id, ChainTxFetcher fetcher) {
    }
}
