package com.txvalidator.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.txvalidator.model.Chain;

import java.util.List;

/**
 * Fetches ETH / AVAX tx + receipt + latest block + chainId, merged for EvmNativeTxParser.
 */
public final class EvmTxFetcher implements ChainTxFetcher {

    private final Chain chain;
    private final JsonRpcClient client;
    private final String endpoint;

    public EvmTxFetcher(Chain chain, JsonRpcClient client, String endpoint) {
        this(chain, client, endpoint, null);
    }

    public EvmTxFetcher(Chain chain, JsonRpcClient client, String endpoint, Integer ignoredTokenDecimalsOverride) {
        if (chain != Chain.ETHEREUM && chain != Chain.AVALANCHE) {
            throw new IllegalArgumentException("EvmTxFetcher only supports ETHEREUM/AVALANCHE");
        }
        this.chain = chain;
        this.client = client;
        this.endpoint = endpoint;
        // Token decimals must come from ExpectedTransaction registry — never from RPC override.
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

        JsonNode chainIdNode = client.call(endpoint, "eth_chainId", List.of());
        if (chainIdNode != null && !chainIdNode.isNull()) {
            String hex = chainIdNode.asText();
            long chainId = hex.startsWith("0x") || hex.startsWith("0X")
                    ? Long.parseLong(hex.substring(2), 16)
                    : Long.parseLong(hex);
            merged.put("_chainId", chainId);
            String network = RpcNetwork.fromEvmChainId(chain, chainId);
            if (network != null) {
                merged.put("_network", network);
            }
        }

        String blockNumber = merged.hasNonNull("blockNumber") ? merged.get("blockNumber").asText() : null;
        if (blockNumber != null) {
            JsonNode block = client.call(endpoint, "eth_getBlockByNumber", List.of(blockNumber, false));
            if (block != null && !block.isNull() && block.hasNonNull("timestamp")) {
                String tsHex = block.get("timestamp").asText();
                long ts = tsHex.startsWith("0x") || tsHex.startsWith("0X")
                        ? Long.parseLong(tsHex.substring(2), 16)
                        : Long.parseLong(tsHex);
                merged.put("_blockTime", ts);
            }
        }

        return merged;
    }
}
