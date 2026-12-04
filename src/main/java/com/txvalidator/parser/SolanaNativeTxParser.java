package com.txvalidator.parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConfirmationStatus;
import com.txvalidator.model.NormalizedTransaction;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses Solana {@code getTransaction} (jsonParsed) native SOL and SPL token transfers.
 */
public final class SolanaNativeTxParser extends AbstractNativeTxParser {

    private static final int LAMPORTS_DECIMALS = 9;

    @Override
    public Chain chain() {
        return Chain.SOLANA;
    }

    @Override
    public NormalizedTransaction parse(JsonNode nativeJson) {
        JsonNode message = nativeJson.path("transaction").path("message");
        if (message.isMissingNode()) {
            message = nativeJson.path("message");
        }

        String feePayer = extractFeePayer(message.path("accountKeys"));
        List<JsonNode> instructions = collectInstructions(nativeJson, message);

        SplTransfer spl = extractSplTransfer(instructions);
        NativeTransfer nativeTransfer = spl == null ? extractNativeTransfer(instructions) : null;

        String txHash = firstNonNull(
                textOrNull(nativeJson, "signature"),
                textOrNull(nativeJson, "txid"),
                extractFirstSignature(nativeJson)
        );
        if (txHash == null) {
            txHash = "unknown";
        }

        String confirmationStatusRaw = textOrNull(nativeJson, "confirmationStatus");
        ConfirmationStatus status = ConfirmationStatus.fromSolana(confirmationStatusRaw);
        long confirmations = computeConfirmations(nativeJson, status);

        boolean success = nativeJson.path("meta").path("err").isNull()
                || nativeJson.path("meta").path("err").isMissingNode();

        String network = readNetwork(nativeJson);
        if (network == null) {
            network = "mainnet";
        }

        NormalizedTransaction.Builder meta = NormalizedTransaction.builder(Chain.SOLANA, txHash)
                .network(network)
                .memo(readMemo(nativeJson))
                .blockTimeEpochSeconds(readBlockTime(nativeJson))
                .confirmations(confirmations)
                .confirmationStatus(status)
                .success(success);

        if (spl != null) {
            String from = firstNonNull(spl.authority, feePayer, spl.source);
            return meta
                    .from(from)
                    .to(spl.destination)
                    .value(tokenAmountToDecimal(spl.amount, spl.decimals))
                    .assetSymbol(textOrNull(nativeJson, "_tokenSymbol") != null
                            ? textOrNull(nativeJson, "_tokenSymbol")
                            : "SPL")
                    .assetType(AssetType.TOKEN)
                    .tokenAddress(spl.mint)
                    .tokenDecimals(spl.decimals)
                    .build();
        }

        String from = feePayer;
        String to = null;
        BigDecimal value = BigDecimal.ZERO;
        if (nativeTransfer != null) {
            from = firstNonNull(nativeTransfer.source, feePayer);
            to = nativeTransfer.destination;
            value = lamportsToSol(nativeTransfer.lamports);
        }

        return meta
                .from(from)
                .to(to)
                .value(value)
                .assetSymbol("SOL")
                .assetType(AssetType.NATIVE)
                .build();
    }

    private static long computeConfirmations(JsonNode nativeJson, ConfirmationStatus status) {
        long txSlot = nativeJson.path("slot").asLong(-1);
        long currentSlot = nativeJson.path("_currentSlot").asLong(-1);
        long confirmations = 0;
        if (txSlot >= 0 && currentSlot >= txSlot) {
            confirmations = currentSlot - txSlot;
        }
        if (confirmations == 0 && status == ConfirmationStatus.FINALIZED) {
            return 32;
        }
        if (confirmations == 0 && status == ConfirmationStatus.CONFIRMED) {
            return 1;
        }
        return confirmations;
    }

    private static List<JsonNode> collectInstructions(JsonNode nativeJson, JsonNode message) {
        List<JsonNode> all = new ArrayList<>();
        JsonNode top = message.path("instructions");
        if (top.isArray()) {
            top.forEach(all::add);
        }
        JsonNode inner = nativeJson.path("meta").path("innerInstructions");
        if (inner.isArray()) {
            for (JsonNode group : inner) {
                JsonNode instructions = group.path("instructions");
                if (instructions.isArray()) {
                    instructions.forEach(all::add);
                }
            }
        }
        return all;
    }

    private static String extractFeePayer(JsonNode accountKeys) {
        if (!accountKeys.isArray()) {
            return null;
        }
        for (JsonNode key : accountKeys) {
            if (key.isTextual()) {
                return key.asText();
            }
            if (key.path("signer").asBoolean(false)) {
                return textOrNull(key, "pubkey");
            }
        }
        if (!accountKeys.isEmpty()) {
            JsonNode first = accountKeys.get(0);
            return first.isTextual() ? first.asText() : textOrNull(first, "pubkey");
        }
        return null;
    }

    private static NativeTransfer extractNativeTransfer(List<JsonNode> instructions) {
        for (JsonNode ix : instructions) {
            JsonNode parsed = ix.path("parsed");
            String type = textOrNull(parsed, "type");
            if (type != null && !"transfer".equalsIgnoreCase(type)) {
                continue;
            }
            JsonNode info = parsed.path("info");
            if (!info.has("lamports")) {
                continue;
            }
            String source = firstNonNull(textOrNull(info, "source"), textOrNull(info, "authority"));
            String destination = textOrNull(info, "destination");
            long lamports = info.path("lamports").asLong(-1);
            if (source != null && destination != null && lamports >= 0) {
                return new NativeTransfer(source, destination, lamports);
            }
        }
        return null;
    }

    private static SplTransfer extractSplTransfer(List<JsonNode> instructions) {
        for (JsonNode ix : instructions) {
            JsonNode parsed = ix.path("parsed");
            String type = textOrNull(parsed, "type");
            if (!"transfer".equalsIgnoreCase(type) && !"transferChecked".equalsIgnoreCase(type)) {
                continue;
            }
            JsonNode info = parsed.path("info");
            // SPL transfers have mint and/or token amount (string), not lamports-only system transfers
            boolean hasMint = info.hasNonNull("mint");
            boolean hasTokenAmount = info.has("tokenAmount") || (info.has("amount") && !info.has("lamports"));
            if (!hasMint && !hasTokenAmount) {
                continue;
            }

            String mint = textOrNull(info, "mint");
            String source = firstNonNull(
                    textOrNull(info, "source"),
                    textOrNull(info.path("tokenAmount"), "source")
            );
            String destination = textOrNull(info, "destination");
            String authority = textOrNull(info, "authority");

            int decimals = 0;
            String amountRaw = null;
            JsonNode tokenAmount = info.path("tokenAmount");
            if (!tokenAmount.isMissingNode()) {
                amountRaw = textOrNull(tokenAmount, "amount");
                if (tokenAmount.has("decimals")) {
                    decimals = tokenAmount.path("decimals").asInt(0);
                }
            }
            if (amountRaw == null) {
                amountRaw = textOrNull(info, "amount");
            }
            if (info.has("decimals")) {
                decimals = info.path("decimals").asInt(decimals);
            }
            if (amountRaw == null) {
                continue;
            }
            return new SplTransfer(mint, source, destination, authority, amountRaw, decimals);
        }
        return null;
    }

    private static String extractFirstSignature(JsonNode nativeJson) {
        JsonNode signatures = nativeJson.path("transaction").path("signatures");
        if (signatures.isArray() && !signatures.isEmpty()) {
            return signatures.get(0).asText();
        }
        return null;
    }

    private static BigDecimal lamportsToSol(long lamports) {
        return new BigDecimal(BigInteger.valueOf(lamports))
                .movePointLeft(LAMPORTS_DECIMALS)
                .stripTrailingZeros();
    }

    private static BigDecimal tokenAmountToDecimal(String amount, int decimals) {
        return new BigDecimal(amount).movePointLeft(decimals).stripTrailingZeros();
    }

    private static String firstNonNull(String... values) {
        for (String value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private record NativeTransfer(String source, String destination, long lamports) {
    }

    private record SplTransfer(
            String mint,
            String source,
            String destination,
            String authority,
            String amount,
            int decimals
    ) {
    }
}
