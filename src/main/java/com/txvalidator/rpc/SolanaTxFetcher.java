package com.txvalidator.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.txvalidator.model.Chain;

import java.util.List;
import java.util.Map;

/**
 * Solana {@code getTransaction} (jsonParsed) + current slot for confirmation depth.
 */
public final class SolanaTxFetcher implements ChainTxFetcher {

    private final JsonRpcClient client;
    private final String endpoint;

    public SolanaTxFetcher(JsonRpcClient client, String endpoint) {
        this.client = client;
        this.endpoint = endpoint;
    }

    @Override
    public Chain chain() {
        return Chain.SOLANA;
    }

    @Override
    public JsonNode fetch(String txHash) {
        Map<String, Object> config = Map.of(
                "encoding", "jsonParsed",
                "maxSupportedTransactionVersion", 0
        );
        JsonNode tx = client.call(endpoint, "getTransaction", List.of(txHash, config));
        if (tx == null || tx.isNull()) {
            throw new RpcException("SOLANA transaction not found: " + txHash);
        }

        ObjectNode merged = (ObjectNode) tx.deepCopy();
        merged.put("signature", txHash);

        JsonNode slot = client.call(endpoint, "getSlot", List.of());
        if (slot != null && !slot.isNull()) {
            merged.put("_currentSlot", slot.asLong());
        }
        return merged;
    }
}
