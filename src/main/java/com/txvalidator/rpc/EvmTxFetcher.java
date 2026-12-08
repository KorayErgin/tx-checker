package com.txvalidator.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.txvalidator.model.Chain;

import java.util.List;
import java.util.Objects;

/**
 * Fetches ETH / AVAX tx + receipt + latest block + chainId, merged for EvmNativeTxParser.
 */
public final class EvmTxFetcher implements ChainTxFetcher {

    private final Chain chain;
    private final JsonRpcClient client;
    private final RpcProviderEndpoint endpoint;

    public EvmTxFetcher(Chain chain, JsonRpcClient client, String endpointUrl) {
        this(chain, client, RpcProviderEndpoint.of("default", endpointUrl));
    }

    public EvmTxFetcher(Chain chain, JsonRpcClient client, RpcProviderEndpoint endpoint) {
        if (chain != Chain.ETHEREUM && chain != Chain.AVALANCHE) {
            throw new IllegalArgumentException("EvmTxFetcher only supports ETHEREUM/AVALANCHE");
        }
        this.chain = chain;
        this.client = client;
        this.endpoint = Objects.requireNonNull(endpoint, "endpoint");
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
            String network = endpoint.getNetwork() != null && !endpoint.getNetwork().isBlank()
                    ? endpoint.getNetwork()
                    : RpcNetwork.fromEvmChainId(chain, chainId);
            if (network != null) {
                merged.put("_network", network);
            }
        } else if (endpoint.getNetwork() != null && !endpoint.getNetwork().isBlank()) {
            merged.put("_network", endpoint.getNetwork());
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
