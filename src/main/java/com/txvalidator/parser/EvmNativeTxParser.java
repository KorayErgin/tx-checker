package com.txvalidator.parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConfirmationStatus;
import com.txvalidator.model.NormalizedTransaction;
import com.txvalidator.parser.token.Erc20Decoder;

import java.math.BigDecimal;

/**
 * Parses Ethereum / Avalanche C-Chain native and ERC-20 transfer responses.
 *
 * <pre>
 * {
 *   "hash": "0x...",
 *   "from": "0x...",
 *   "to": "0x...",          // recipient OR token contract
 *   "value": "0x0",
 *   "input": "0xa9059cbb...",
 *   "blockNumber": "0x10d4f",
 *   "status": "0x1",
 *   "logs": [ ... ],         // optional receipt logs
 *   "_latestBlockNumber": "0x10d55",
 *   "_tokenDecimals": 6      // optional; default 18
 * }
 * </pre>
 */
public final class EvmNativeTxParser extends AbstractNativeTxParser {

    private final Chain chain;
    private final String nativeSymbol;
    private final long finalizedThreshold;

    public EvmNativeTxParser(Chain chain, String nativeSymbol, long finalizedThreshold) {
        if (chain != Chain.ETHEREUM && chain != Chain.AVALANCHE) {
            throw new IllegalArgumentException("EvmNativeTxParser only supports ETHEREUM/AVALANCHE");
        }
        this.chain = chain;
        this.nativeSymbol = nativeSymbol;
        this.finalizedThreshold = finalizedThreshold;
    }

    public static EvmNativeTxParser ethereum() {
        return new EvmNativeTxParser(Chain.ETHEREUM, "ETH", 12);
    }

    public static EvmNativeTxParser avalanche() {
        return new EvmNativeTxParser(Chain.AVALANCHE, "AVAX", 1);
    }

    @Override
    public Chain chain() {
        return chain;
    }

    @Override
    public NormalizedTransaction parse(JsonNode nativeJson) {
        String txHash = firstNonNull(
                textOrNull(nativeJson, "hash"),
                textOrNull(nativeJson, "transactionHash")
        );
        if (txHash == null) {
            throw new IllegalArgumentException(chain + " response missing hash");
        }

        int tokenDecimals = nativeJson.path("_tokenDecimals").asInt(18);
        String txFrom = textOrNull(nativeJson, "from");
        String txTo = textOrNull(nativeJson, "to");
        String input = textOrNull(nativeJson, "input");
        BigDecimal nativeValue = weiOrHexToEther(textOrNull(nativeJson, "value"), 18);

        Erc20Decoder.TokenTransfer token = Erc20Decoder.decodeFromInput(txTo, txFrom, input, tokenDecimals);
        if (token == null) {
            token = Erc20Decoder.decodeFromLogs(nativeJson.path("logs"), txFrom, tokenDecimals);
        }

        long confirmations = computeConfirmations(nativeJson);
        boolean success = resolveSuccess(nativeJson);
        ConfirmationStatus confirmationStatus =
                ConfirmationStatus.fromConfirmations(confirmations, finalizedThreshold);

        Long chainId = readChainId(nativeJson);
        if (chainId == null) {
            chainId = chain == Chain.ETHEREUM ? 1L : 43114L;
        }
        String network = readNetwork(nativeJson);
        if (network == null) {
            network = "mainnet";
        }

        NormalizedTransaction.Builder builder = NormalizedTransaction.builder(chain, txHash)
                .chainId(chainId)
                .network(network)
                .memo(readMemo(nativeJson))
                .blockTimeEpochSeconds(readBlockTime(nativeJson))
                .confirmations(confirmations)
                .confirmationStatus(confirmationStatus)
                .success(success);

        if (token != null) {
            return builder
                    .from(token.from())
                    .to(token.to())
                    .value(token.value())
                    .assetSymbol(textOrNull(nativeJson, "_tokenSymbol") != null
                            ? textOrNull(nativeJson, "_tokenSymbol")
                            : "ERC20")
                    .assetType(AssetType.TOKEN)
                    .tokenAddress(token.tokenAddress())
                    .tokenDecimals(token.decimals())
                    .build();
        }

        return builder
                .from(txFrom)
                .to(txTo)
                .value(nativeValue)
                .assetSymbol(nativeSymbol)
                .assetType(AssetType.NATIVE)
                .build();
    }

    private static long computeConfirmations(JsonNode nativeJson) {
        long txBlock = hexToLong(textOrNull(nativeJson, "blockNumber"));
        long latestBlock = hexToLong(textOrNull(nativeJson, "_latestBlockNumber"));
        if (txBlock >= 0 && latestBlock >= txBlock) {
            return latestBlock - txBlock + 1;
        }
        if (nativeJson.has("confirmations")) {
            return nativeJson.path("confirmations").asLong(0);
        }
        return 0;
    }

    private static boolean resolveSuccess(JsonNode nativeJson) {
        if (nativeJson.has("status") && !nativeJson.get("status").isNull()) {
            String status = nativeJson.get("status").asText();
            return "0x1".equalsIgnoreCase(status) || "1".equals(status) || "true".equalsIgnoreCase(status);
        }
        return true;
    }

    private static String firstNonNull(String... values) {
        for (String value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }
}
