package com.txvalidator.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.txvalidator.model.Chain;

import java.util.List;

/**
 * Bitcoin / Dogecoin {@code getrawtransaction} verbose fetch.
 */
public final class UtxoTxFetcher implements ChainTxFetcher {

    private final Chain chain;
    private final JsonRpcClient client;
    private final String endpoint;

    public UtxoTxFetcher(Chain chain, JsonRpcClient client, String endpoint) {
        if (chain != Chain.BITCOIN && chain != Chain.DOGECOIN) {
            throw new IllegalArgumentException("UtxoTxFetcher only supports BITCOIN/DOGECOIN");
        }
        this.chain = chain;
        this.client = client;
        this.endpoint = endpoint;
    }

    @Override
    public Chain chain() {
        return chain;
    }

    @Override
    public JsonNode fetch(String txHash) {
        // verbose=true
        JsonNode tx = client.call(endpoint, "getrawtransaction", List.of(txHash, true));
        if (tx == null || tx.isNull()) {
            throw new RpcException(chain + " transaction not found: " + txHash);
        }
        return tx;
    }
}
