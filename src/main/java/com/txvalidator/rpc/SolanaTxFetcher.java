package com.txvalidator.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.txvalidator.model.Chain;

import java.util.List;
import java.util.Map;

/**
 * Solana {@code getTransaction} (jsonParsed) + slot + signature status.
 * Network comes from config/endpoint inference — never hardcoded mainnet.
 */
public final class SolanaTxFetcher implements ChainTxFetcher {

    private final JsonRpcClient client;
    private final String endpoint;
    private final String network;

    public SolanaTxFetcher(JsonRpcClient client, String endpoint) {
        this(client, endpoint, RpcNetwork.inferFromEndpoint(endpoint));
    }

    public SolanaTxFetcher(JsonRpcClient client, String endpoint, String network) {
        this.client = client;
        this.endpoint = endpoint;
        this.network = network;
    }

    @Override
    public Chain chain() {
        return Chain.SOLANA;
    }

    @Override
    public JsonNode fetch(String txHash) {
        Map<String, Object> config = Map.of(
                "encoding", "jsonParsed",
                "maxSupportedTransactionVersion", 0,
                "commitment", "finalized"
        );
        JsonNode tx = client.call(endpoint, "getTransaction", List.of(txHash, config));
        if (tx == null || tx.isNull()) {
            throw new RpcException("SOLANA transaction not found: " + txHash);
        }

        ObjectNode merged = (ObjectNode) tx.deepCopy();
        merged.put("signature", txHash);
        if (network != null && !network.isBlank()) {
            merged.put("_network", network);
        }

        if (tx.has("blockTime") && !tx.get("blockTime").isNull()) {
            merged.put("_blockTime", tx.get("blockTime").asLong());
        }

        JsonNode slot = client.call(endpoint, "getSlot", List.of(Map.of("commitment", "finalized")));
        if (slot != null && !slot.isNull()) {
            merged.put("_currentSlot", slot.asLong());
        }

        // Prefer real confirmationStatus from getSignatureStatuses — do not invent "finalized".
        JsonNode statuses = client.call(
                endpoint,
                "getSignatureStatuses",
                List.of(List.of(txHash), Map.of("searchTransactionHistory", true))
        );
        if (statuses != null && statuses.isArray() && !statuses.isEmpty()) {
            JsonNode status = statuses.get(0);
            if (status != null && !status.isNull() && status.hasNonNull("confirmationStatus")) {
                merged.put("confirmationStatus", status.get("confirmationStatus").asText());
            }
            if (status != null && !status.isNull() && status.has("confirmations")
                    && !status.get("confirmations").isNull()) {
                merged.put("_signatureConfirmations", status.get("confirmations").asLong());
            }
        }

        return merged;
    }
}
