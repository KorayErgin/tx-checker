package com.txvalidator.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.txvalidator.model.Chain;

import java.util.List;
import java.util.Objects;

/**
 * Bitcoin / Dogecoin {@code getrawtransaction} verbose fetch with custody helper fields.
 */
public final class UtxoTxFetcher implements ChainTxFetcher {

    private final Chain chain;
    private final JsonRpcClient client;
    private final RpcProviderEndpoint endpoint;

    public UtxoTxFetcher(Chain chain, JsonRpcClient client, String endpointUrl) {
        this(chain, client, RpcProviderEndpoint.of(
                "default",
                endpointUrl,
                RpcNetwork.inferFromEndpoint(endpointUrl),
                null));
    }

    public UtxoTxFetcher(Chain chain, JsonRpcClient client, RpcProviderEndpoint endpoint) {
        if (chain != Chain.BITCOIN && chain != Chain.DOGECOIN) {
            throw new IllegalArgumentException("UtxoTxFetcher only supports BITCOIN/DOGECOIN");
        }
        this.chain = chain;
        this.client = Objects.requireNonNull(client);
        this.endpoint = Objects.requireNonNull(endpoint);
        if (this.endpoint.getNetwork() == null || this.endpoint.getNetwork().isBlank()) {
            String inferred = RpcNetwork.inferFromEndpoint(this.endpoint.getUrl());
            if (inferred != null) {
                this.endpoint.setNetwork(inferred);
            }
        }
    }

    @Override
    public Chain chain() {
        return chain;
    }

    public String providerId() {
        return endpoint.getId();
    }

    @Override
    public JsonNode fetch(String txHash) {
        JsonNode tx = client.call(endpoint, "getrawtransaction", List.of(txHash, true));
        if (tx == null || tx.isNull()) {
            throw new RpcException(chain + " transaction not found: " + txHash);
        }
        ObjectNode merged = (ObjectNode) tx.deepCopy();
        if (endpoint.getNetwork() != null && !endpoint.getNetwork().isBlank()) {
            merged.put("_network", endpoint.getNetwork());
        }
        if (tx.has("time") && !tx.get("time").isNull()) {
            merged.put("_blockTime", tx.get("time").asLong());
        } else if (tx.has("blocktime") && !tx.get("blocktime").isNull()) {
            merged.put("_blockTime", tx.get("blocktime").asLong());
        }
        return merged;
    }
}
