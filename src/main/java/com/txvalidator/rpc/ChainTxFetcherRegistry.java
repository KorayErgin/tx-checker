package com.txvalidator.rpc;

import com.txvalidator.model.Chain;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

public final class ChainTxFetcherRegistry {

    private final Map<Chain, ChainTxFetcher> fetchers = new EnumMap<>(Chain.class);

    public ChainTxFetcherRegistry(JsonRpcClient client, RpcEndpoints endpoints) {
        register(new EvmTxFetcher(Chain.ETHEREUM, client, endpoints.require(Chain.ETHEREUM)));
        register(new EvmTxFetcher(Chain.AVALANCHE, client, endpoints.require(Chain.AVALANCHE)));
        register(new SolanaTxFetcher(client, endpoints.require(Chain.SOLANA)));
        register(new UtxoTxFetcher(Chain.BITCOIN, client, endpoints.require(Chain.BITCOIN)));
        register(new UtxoTxFetcher(Chain.DOGECOIN, client, endpoints.require(Chain.DOGECOIN)));
    }

    public void register(ChainTxFetcher fetcher) {
        fetchers.put(fetcher.chain(), fetcher);
    }

    public ChainTxFetcher require(Chain chain) {
        return Optional.ofNullable(fetchers.get(chain))
                .orElseThrow(() -> new RpcException("No fetcher registered for " + chain));
    }
}
