package com.txvalidator.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.txvalidator.model.Chain;

import java.util.List;

/**
 * Bitcoin / Dogecoin {@code getrawtransaction} verbose fetch with custody helper fields.
 */
public final class UtxoTxFetcher implements ChainTxFetcher {

    private final Chain chain;
    private final JsonRpcClient client;
    private final String endpoint;
    private final String network;

    public UtxoTxFetcher(Chain chain, JsonRpcClient client, String endpoint) {
        this(chain, client, endpoint, RpcNetwork.inferFromEndpoint(endpoint));
    }

    public UtxoTxFetcher(Chain chain, JsonRpcClient client, String endpoint, String network) {
        if (chain != Chain.BITCOIN && chain != Chain.DOGECOIN) {
            throw new IllegalArgumentException("UtxoTxFetcher only supports BITCOIN/DOGECOIN");
        }
        this.chain = chain;
        this.client = client;
        this.endpoint = endpoint;
        this.network = network;
    }

    @Override
    public Chain chain() {
        return chain;
    }

    @Override
    public JsonNode fetch(String txHash) {
        JsonNode tx = client.call(endpoint, "getrawtransaction", List.of(txHash, true));
        if (tx == null || tx.isNull()) {
            throw new RpcException(chain + " transaction not found: " + txHash);
        }
        ObjectNode merged = (ObjectNode) tx.deepCopy();
        if (network != null && !network.isBlank()) {
            merged.put("_network", network);
        }
        if (tx.has("time") && !tx.get("time").isNull()) {
            merged.put("_blockTime", tx.get("time").asLong());
        } else if (tx.has("blocktime") && !tx.get("blocktime").isNull()) {
            merged.put("_blockTime", tx.get("blocktime").asLong());
        }
        // bip125-replaceable is passed through as returned by the node (yes/no/unknown).
        return merged;
    }
}
