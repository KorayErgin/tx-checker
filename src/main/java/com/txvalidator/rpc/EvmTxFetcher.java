package com.txvalidator.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.txvalidator.model.Chain;

import java.util.List;

/**
 * Fetches ETH / AVAX tx + receipt + latest block, merged for {@link com.txvalidator.parser.EvmNativeTxParser}.
 */
public final class EvmTxFetcher implements ChainTxFetcher {

    private final Chain chain;
    private final JsonRpcClient client;
    private final String endpoint;
    private final Integer tokenDecimalsOverride;

    public EvmTxFetcher(Chain chain, JsonRpcClient client, String endpoint) {
        this(chain, client, endpoint, null);
    }

    public EvmTxFetcher(Chain chain, JsonRpcClient client, String endpoint, Integer tokenDecimalsOverride) {
        if (chain != Chain.ETHEREUM && chain != Chain.AVALANCHE) {
            throw new IllegalArgumentException("EvmTxFetcher only supports ETHEREUM/AVALANCHE");
        }
        this.chain = chain;
        this.client = client;
        this.endpoint = endpoint;
        this.tokenDecimalsOverride = tokenDecimalsOverride;
    }

    @Override
    public Chain chain() {
        return chain;
    }

    @Override
    public JsonNode fetch(String txHash) {
        JsonNode tx = client.call(endpoint, "eth_getTransactionByHash", List.of(txHash));
        if (tx == null || tx.isNull()) {
            throw new RpcException(chain + " transaction not found: " + txHash);
        }

        ObjectNode merged = (ObjectNode) tx.deepCopy();
        JsonNode receipt = client.call(endpoint, "eth_getTransactionReceipt", List.of(txHash));
        if (receipt != null && !receipt.isNull()) {
            if (receipt.has("status")) {
                merged.set("status", receipt.get("status"));
            }
            if (receipt.has("logs")) {
                merged.set("logs", receipt.get("logs"));
            }
            if (receipt.has("blockNumber") && !merged.hasNonNull("blockNumber")) {
                merged.set("blockNumber", receipt.get("blockNumber"));
            }
        }

        JsonNode latest = client.call(endpoint, "eth_blockNumber", List.of());
        if (latest != null && !latest.isNull()) {
            merged.put("_latestBlockNumber", latest.asText());
        }
        if (tokenDecimalsOverride != null) {
            merged.put("_tokenDecimals", tokenDecimalsOverride);
        }
        return merged;
    }
}
