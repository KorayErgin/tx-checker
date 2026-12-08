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
 * Custody mode: no chainId/network defaults; receipt status required; Transfer logs preferred.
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
        return new EvmNativeTxParser(Chain.AVALANCHE, "AVAX", 3);
    }

    @Override
    public Chain chain() {
        return chain;
    }

    @Override
    public NormalizedTransaction parse(JsonNode nativeJson, ParseContext context) {
        ParseContext ctx = context != null ? context : ParseContext.empty();

        String txHash = firstNonNull(
                textOrNull(nativeJson, "hash"),
                textOrNull(nativeJson, "transactionHash")
        );
        if (txHash == null) {
            throw new IllegalArgumentException(chain + " response missing hash");
        }
        if (ctx.getExpectedTxHash() != null && !txHash.equalsIgnoreCase(ctx.getExpectedTxHash())) {
            throw new IllegalArgumentException(chain + " hash mismatch: " + txHash);
        }

        Long chainId = readChainId(nativeJson);
        String network = readNetwork(nativeJson);
        if (ctx.isCustodyMode()) {
            if (chainId == null) {
                throw new IllegalArgumentException(chain + " custody parse requires chainId/_chainId");
            }
            if (network == null || network.isBlank()) {
                throw new IllegalArgumentException(chain + " custody parse requires network/_network");
            }
        }

        int tokenDecimals;
        if (ctx.isCustodyMode() && ctx.getExpectedAssetType() == AssetType.TOKEN) {
            if (ctx.getTokenDecimals() == null) {
                throw new IllegalArgumentException(chain + " TOKEN custody requires trusted tokenDecimals registry");
            }
            tokenDecimals = ctx.getTokenDecimals();
            // Provider-supplied _tokenDecimals is ignored in custody (cannot rescale credit).
        } else {
            tokenDecimals = ctx.getTokenDecimals() != null
                    ? ctx.getTokenDecimals()
                    : (nativeJson.has("_tokenDecimals") ? nativeJson.path("_tokenDecimals").asInt(18) : 18);
        }

        String txFrom = textOrNull(nativeJson, "from");
        String txTo = textOrNull(nativeJson, "to");
        String input = textOrNull(nativeJson, "input");
        BigDecimal nativeValue = weiOrHexToEther(textOrNull(nativeJson, "value"), 18);

        boolean success = resolveSuccess(nativeJson, ctx.isCustodyMode());
        long confirmations = computeConfirmations(nativeJson);
        ConfirmationStatus confirmationStatus =
                ConfirmationStatus.fromConfirmations(confirmations, finalizedThreshold);

        Erc20Decoder.TokenTransfer token;
        if (ctx.getExpectedAssetType() == AssetType.NATIVE) {
            // Native intent: never reinterpret as ERC-20 even if Transfer logs exist (router/bundled txs).
            token = null;
        } else if (ctx.getExpectedAssetType() == AssetType.TOKEN) {
            token = Erc20Decoder.decodeFromLogs(
                    nativeJson.path("logs"),
                    txFrom,
                    tokenDecimals,
                    ctx.getExpectedToken(),
                    ctx.getTokenAllowlist(),
                    ctx.getExpectedTo(),
                    ctx.getDepositAllowlist(),
                    ctx.isCustodyMode()
            );
            if (token == null && ctx.isCustodyMode()) {
                throw new IllegalArgumentException(chain + " TOKEN custody requires Transfer log match");
            }
            if (token == null) {
                token = Erc20Decoder.decodeFromInput(txTo, txFrom, input, tokenDecimals);
            }
        } else {
            // Unspecified asset: prefer logs, else calldata
            token = Erc20Decoder.decodeFromLogs(
                    nativeJson.path("logs"),
                    txFrom,
                    tokenDecimals,
                    ctx.getExpectedToken(),
                    ctx.getTokenAllowlist(),
                    ctx.getExpectedTo(),
                    ctx.getDepositAllowlist(),
                    ctx.isCustodyMode()
            );
            if (token == null) {
                token = Erc20Decoder.decodeFromInput(txTo, txFrom, input, tokenDecimals);
            }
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

    private static boolean resolveSuccess(JsonNode nativeJson, boolean custodyMode) {
        if (!nativeJson.has("status") || nativeJson.get("status").isNull()) {
            if (custodyMode) {
                throw new IllegalArgumentException("EVM custody parse requires receipt status");
            }
            return false;
        }
        String status = nativeJson.get("status").asText();
        return "0x1".equalsIgnoreCase(status) || "1".equals(status) || "true".equalsIgnoreCase(status);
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
