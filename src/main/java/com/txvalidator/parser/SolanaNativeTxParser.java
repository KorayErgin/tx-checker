package com.txvalidator.parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConfirmationStatus;
import com.txvalidator.model.NormalizedTransaction;
import com.txvalidator.util.AddressFormat;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Parses Solana {@code getTransaction} (jsonParsed) native SOL and SPL token transfers.
 * <p>
 * SPL destination owner is resolved from {@code meta.postTokenBalances}/{@code preTokenBalances}
 * (token-account owner), never from transfer {@code authority} (sender).
 */
public final class SolanaNativeTxParser extends AbstractNativeTxParser {

    private static final int LAMPORTS_DECIMALS = 9;

    @Override
    public Chain chain() {
        return Chain.SOLANA;
    }

    @Override
    public NormalizedTransaction parse(JsonNode nativeJson, ParseContext context) {
        ParseContext ctx = context != null ? context : ParseContext.empty();

        JsonNode message = nativeJson.path("transaction").path("message");
        if (message.isMissingNode()) {
            message = nativeJson.path("message");
        }

        String feePayer = extractFeePayer(message.path("accountKeys"));
        List<JsonNode> instructions = collectInstructions(nativeJson, message);
        Map<String, String> tokenAccountOwners = buildTokenAccountOwnerIndex(nativeJson, message.path("accountKeys"));

        String txHash = firstNonNull(
                textOrNull(nativeJson, "signature"),
                textOrNull(nativeJson, "txid"),
                extractFirstSignature(nativeJson)
        );
        if (txHash == null) {
            throw new IllegalArgumentException("SOLANA response missing signature");
        }
        if (ctx.getExpectedTxHash() != null && !txHash.equals(ctx.getExpectedTxHash())) {
            throw new IllegalArgumentException("SOLANA signature mismatch: " + txHash);
        }

        String network = readNetwork(nativeJson);
        if (ctx.isCustodyMode() && (network == null || network.isBlank())) {
            throw new IllegalArgumentException("SOLANA custody parse requires network/_network");
        }

        String confirmationStatusRaw = textOrNull(nativeJson, "confirmationStatus");
        ConfirmationStatus status = ConfirmationStatus.fromSolana(confirmationStatusRaw);
        long confirmations = computeConfirmations(nativeJson);

        boolean success = nativeJson.path("meta").path("err").isNull()
                || nativeJson.path("meta").path("err").isMissingNode();

        NormalizedTransaction.Builder meta = NormalizedTransaction.builder(Chain.SOLANA, txHash)
                .network(network)
                .memo(readMemo(nativeJson))
                .blockTimeEpochSeconds(readBlockTime(nativeJson))
                .confirmations(confirmations)
                .confirmationStatus(status)
                .success(success);

        if (ctx.getExpectedAssetType() == AssetType.NATIVE) {
            NativeTransfer nativeTransfer = extractNativeTransfer(instructions, ctx);
            if (nativeTransfer == null && ctx.isCustodyMode()) {
                throw new IllegalArgumentException("SOLANA custody NATIVE transfer not found for deposit target");
            }
            if (nativeTransfer != null) {
                return meta
                        .from(firstNonNull(nativeTransfer.source, feePayer))
                        .to(nativeTransfer.destination)
                        .value(lamportsToSol(nativeTransfer.lamports))
                        .assetSymbol("SOL")
                        .assetType(AssetType.NATIVE)
                        .build();
            }
        }

        SplTransfer spl = extractSplTransfer(instructions, ctx, tokenAccountOwners);
        if (spl != null && ctx.getExpectedAssetType() != AssetType.NATIVE) {
            if (ctx.isCustodyMode() && ctx.getExpectedAssetType() == AssetType.TOKEN
                    && (ctx.getExpectedToken() == null && ctx.getTokenAllowlist().isEmpty())) {
                throw new IllegalArgumentException("SOLANA TOKEN custody requires mint allowlist");
            }

            int decimals = resolveDecimals(ctx, spl);
            String from = firstNonNull(spl.authority, feePayer, spl.source);
            return meta
                    .from(from)
                    .to(spl.destination)
                    .ownerAddress(spl.destinationOwner) // ATA owner from token balances — NOT authority
                    .value(tokenAmountToDecimal(spl.amount, decimals))
                    .assetSymbol(textOrNull(nativeJson, "_tokenSymbol") != null
                            ? textOrNull(nativeJson, "_tokenSymbol")
                            : "SPL")
                    .assetType(AssetType.TOKEN)
                    .tokenAddress(spl.mint)
                    .tokenDecimals(decimals)
                    .build();
        }

        if (ctx.isCustodyMode() && ctx.getExpectedAssetType() == AssetType.TOKEN) {
            throw new IllegalArgumentException("SOLANA custody TOKEN transfer not found");
        }

        if (spl != null) {
            int decimals = resolveDecimals(ctx, spl);
            String from = firstNonNull(spl.authority, feePayer, spl.source);
            return meta
                    .from(from)
                    .to(spl.destination)
                    .ownerAddress(spl.destinationOwner)
                    .value(tokenAmountToDecimal(spl.amount, decimals))
                    .assetSymbol("SPL")
                    .assetType(AssetType.TOKEN)
                    .tokenAddress(spl.mint)
                    .tokenDecimals(decimals)
                    .build();
        }

        NativeTransfer nativeTransfer = extractNativeTransfer(instructions, ctx);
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

    private static int resolveDecimals(ParseContext ctx, SplTransfer spl) {
        if (ctx.isCustodyMode() && ctx.getExpectedAssetType() == AssetType.TOKEN) {
            if (ctx.getTokenDecimals() == null) {
                throw new IllegalArgumentException("SOLANA TOKEN custody requires trusted tokenDecimals registry");
            }
            return ctx.getTokenDecimals();
        }
        if (ctx.getTokenDecimals() != null) {
            return ctx.getTokenDecimals();
        }
        return spl.decimals;
    }

    /**
     * Maps token-account pubkey → owner wallet using pre/post token balances only.
     * Provider-injected {@code _tokenAccountOwners} is ignored (forgeable).
     */
    private static Map<String, String> buildTokenAccountOwnerIndex(JsonNode nativeJson, JsonNode accountKeys) {
        Map<String, String> owners = new HashMap<>();
        indexTokenBalances(owners, accountKeys, nativeJson.path("meta").path("postTokenBalances"));
        indexTokenBalances(owners, accountKeys, nativeJson.path("meta").path("preTokenBalances"));
        return owners;
    }

    private static void indexTokenBalances(Map<String, String> owners, JsonNode accountKeys, JsonNode balances) {
        if (!balances.isArray()) {
            return;
        }
        for (JsonNode balance : balances) {
            String owner = textOrNull(balance, "owner");
            if (owner == null) {
                continue;
            }
            int idx = balance.path("accountIndex").asInt(-1);
            String account = accountPubkeyAt(accountKeys, idx);
            if (account != null) {
                owners.putIfAbsent(account, owner);
            }
        }
    }

    private static String accountPubkeyAt(JsonNode accountKeys, int index) {
        if (!accountKeys.isArray() || index < 0 || index >= accountKeys.size()) {
            return null;
        }
        JsonNode key = accountKeys.get(index);
        return key.isTextual() ? key.asText() : textOrNull(key, "pubkey");
    }

    /**
     * Slot-delta confirmations only. Never invent counts from confirmationStatus
     * (finalized ≠ fabricated 32).
     */
    private static long computeConfirmations(JsonNode nativeJson) {
        long txSlot = nativeJson.path("slot").asLong(-1);
        long currentSlot = nativeJson.path("_currentSlot").asLong(-1);
        if (txSlot >= 0 && currentSlot >= txSlot) {
            return currentSlot - txSlot;
        }
        return 0;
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

    /**
     * Sums all policy-matching native legs to one destination.
     * Distinct matching destinations → fail closed in custody.
     */
    private static NativeTransfer extractNativeTransfer(List<JsonNode> instructions, ParseContext ctx) {
        String chosenDest = null;
        String chosenSource = null;
        long totalLamports = 0;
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
            if (source == null || destination == null || lamports < 0) {
                continue;
            }
            if (!matchesDepositPolicy(destination, null, ctx)) {
                continue;
            }
            String destKey = AddressFormat.normalizeForCompare(Chain.SOLANA, destination);
            if (chosenDest == null) {
                chosenDest = destination;
                chosenSource = source;
                totalLamports = lamports;
            } else if (destKey.equals(AddressFormat.normalizeForCompare(Chain.SOLANA, chosenDest))) {
                totalLamports = Math.addExact(totalLamports, lamports);
            } else if (ctx.isCustodyMode()) {
                throw new IllegalArgumentException(
                        "SOLANA custody NATIVE: multiple deposit destinations in one tx");
            }
        }
        if (chosenDest == null) {
            return null;
        }
        return new NativeTransfer(chosenSource, chosenDest, totalLamports);
    }

    /**
     * Sums all policy-matching SPL legs for the same mint + destination ATA.
     * Distinct mint/destination pairs → fail closed in custody.
     */
    private static SplTransfer extractSplTransfer(
            List<JsonNode> instructions,
            ParseContext ctx,
            Map<String, String> tokenAccountOwners
    ) {
        String chosenMint = null;
        String chosenSource = null;
        String chosenDest = null;
        String chosenAuthority = null;
        String chosenOwner = null;
        int chosenDecimals = 0;
        BigInteger totalAmount = null;

        for (JsonNode ix : instructions) {
            JsonNode parsed = ix.path("parsed");
            String type = textOrNull(parsed, "type");
            if (!"transfer".equalsIgnoreCase(type) && !"transferChecked".equalsIgnoreCase(type)) {
                continue;
            }
            JsonNode info = parsed.path("info");
            boolean hasMint = info.hasNonNull("mint");
            boolean hasTokenAmount = info.has("tokenAmount") || (info.has("amount") && !info.has("lamports"));
            if (!hasMint && !hasTokenAmount) {
                continue;
            }

            String mint = textOrNull(info, "mint");
            if (!mintMatches(mint, ctx)) {
                continue;
            }

            String source = firstNonNull(
                    textOrNull(info, "source"),
                    textOrNull(info.path("tokenAmount"), "source")
            );
            String destination = textOrNull(info, "destination");
            String authority = textOrNull(info, "authority");
            String destinationOwner = destination != null ? tokenAccountOwners.get(destination) : null;

            if (ctx.isCustodyMode() && destinationOwner == null && destination != null) {
                // Fail closed: cannot safely bind ATA → wallet without owner attestation
                continue;
            }
            if (!matchesDepositPolicy(destination, destinationOwner, ctx)) {
                continue;
            }

            int providerDecimals = 0;
            String amountRaw = null;
            JsonNode tokenAmount = info.path("tokenAmount");
            if (!tokenAmount.isMissingNode()) {
                amountRaw = textOrNull(tokenAmount, "amount");
                if (tokenAmount.has("decimals")) {
                    providerDecimals = tokenAmount.path("decimals").asInt(0);
                }
            }
            if (amountRaw == null) {
                amountRaw = textOrNull(info, "amount");
            }
            if (info.has("decimals")) {
                providerDecimals = info.path("decimals").asInt(providerDecimals);
            }
            if (amountRaw == null) {
                continue;
            }

            BigInteger legAmount = new BigInteger(amountRaw);
            String mintKey = mint != null ? AddressFormat.normalizeForCompare(Chain.SOLANA, mint) : null;
            String destKey = destination != null
                    ? AddressFormat.normalizeForCompare(Chain.SOLANA, destination) : null;

            if (chosenDest == null) {
                chosenMint = mint;
                chosenSource = source;
                chosenDest = destination;
                chosenAuthority = authority;
                chosenOwner = destinationOwner;
                chosenDecimals = providerDecimals;
                totalAmount = legAmount;
            } else {
                String chosenMintKey = chosenMint != null
                        ? AddressFormat.normalizeForCompare(Chain.SOLANA, chosenMint) : null;
                String chosenDestKey = AddressFormat.normalizeForCompare(Chain.SOLANA, chosenDest);
                boolean sameLeg = Objects.equals(mintKey, chosenMintKey) && Objects.equals(destKey, chosenDestKey);
                if (sameLeg) {
                    totalAmount = totalAmount.add(legAmount);
                } else if (ctx.isCustodyMode()) {
                    throw new IllegalArgumentException(
                            "SOLANA custody TOKEN: multiple mint/destination legs in one tx");
                }
            }
        }
        if (chosenDest == null || totalAmount == null) {
            return null;
        }
        return new SplTransfer(
                chosenMint,
                chosenSource,
                chosenDest,
                chosenAuthority,
                chosenOwner,
                totalAmount.toString(),
                chosenDecimals
        );
    }

    /**
     * Deposit match: destination ATA itself <b>or</b> destination token-account owner wallet.
     * Never matches transfer authority (sender).
     */
    private static boolean matchesDepositPolicy(String destination, String destinationOwner, ParseContext ctx) {
        if (ctx.getExpectedTo() == null && ctx.getDepositAllowlist().isEmpty()) {
            return destination != null;
        }
        return policyContains(destination, ctx) || policyContains(destinationOwner, ctx);
    }

    private static boolean policyContains(String address, ParseContext ctx) {
        if (address == null) {
            return false;
        }
        String normalized = AddressFormat.normalizeForCompare(Chain.SOLANA, address);
        if (ctx.getExpectedTo() != null
                && normalized.equals(AddressFormat.normalizeForCompare(Chain.SOLANA, ctx.getExpectedTo()))) {
            return true;
        }
        for (String allowed : ctx.getDepositAllowlist()) {
            if (normalized.equals(AddressFormat.normalizeForCompare(Chain.SOLANA, allowed))) {
                return true;
            }
        }
        return false;
    }

    private static boolean mintMatches(String mint, ParseContext ctx) {
        if (ctx.getExpectedToken() == null && ctx.getTokenAllowlist().isEmpty()) {
            return true;
        }
        if (mint == null) {
            return false;
        }
        String normalized = AddressFormat.normalizeForCompare(Chain.SOLANA, mint);
        if (ctx.getExpectedToken() != null
                && normalized.equals(AddressFormat.normalizeForCompare(Chain.SOLANA, ctx.getExpectedToken()))) {
            return true;
        }
        for (String allowed : ctx.getTokenAllowlist()) {
            if (normalized.equals(AddressFormat.normalizeForCompare(Chain.SOLANA, allowed))) {
                return true;
            }
        }
        return false;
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
            String destinationOwner,
            String amount,
            int decimals
    ) {
    }
}
