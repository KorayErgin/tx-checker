package com.txvalidator.parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConfirmationStatus;
import com.txvalidator.model.NormalizedTransaction;
import com.txvalidator.util.AddressFormat;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Parses Bitcoin Core / Dogecoin {@code getrawtransaction} (verbose) style responses.
 * Custody mode selects/sums outputs matching deposit allowlist (never first-vout alone).
 */
public final class UtxoNativeTxParser extends AbstractNativeTxParser {

    private final Chain chain;
    private final String assetSymbol;
    private final long finalizedThreshold;

    public UtxoNativeTxParser(Chain chain, String assetSymbol, long finalizedThreshold) {
        if (chain != Chain.BITCOIN && chain != Chain.DOGECOIN) {
            throw new IllegalArgumentException("UtxoNativeTxParser only supports BITCOIN/DOGECOIN");
        }
        this.chain = chain;
        this.assetSymbol = assetSymbol;
        this.finalizedThreshold = finalizedThreshold;
    }

    public static UtxoNativeTxParser bitcoin() {
        return new UtxoNativeTxParser(Chain.BITCOIN, "BTC", 6);
    }

    public static UtxoNativeTxParser dogecoin() {
        return new UtxoNativeTxParser(Chain.DOGECOIN, "DOGE", 40);
    }

    @Override
    public Chain chain() {
        return chain;
    }

    @Override
    public NormalizedTransaction parse(JsonNode nativeJson, ParseContext context) {
        ParseContext ctx = context != null ? context : ParseContext.empty();

        String txHash = firstNonNull(
                textOrNull(nativeJson, "txid"),
                textOrNull(nativeJson, "hash"),
                textOrNull(nativeJson, "txhash")
        );
        if (txHash == null) {
            throw new IllegalArgumentException(chain + " response missing txid");
        }
        if (ctx.getExpectedTxHash() != null && !txHash.equalsIgnoreCase(ctx.getExpectedTxHash())) {
            throw new IllegalArgumentException(chain + " txid mismatch: " + txHash);
        }

        String network = readNetwork(nativeJson);
        if (ctx.isCustodyMode() && (network == null || network.isBlank())) {
            throw new IllegalArgumentException(chain + " custody parse requires network/_network");
        }

        String from = extractFrom(nativeJson.path("vin"));
        // Custody: targets come only from policy. Never trust provider _expectedTo.
        Set<String> targets = new LinkedHashSet<>(ctx.getDepositAllowlist());
        if (ctx.getExpectedTo() != null) {
            targets.add(ctx.getExpectedTo());
        }
        if (!ctx.isCustodyMode()) {
            String preferredTo = textOrNull(nativeJson, "_expectedTo");
            if (preferredTo != null) {
                targets.add(preferredTo);
            }
        }

        VoutSelection selection = extractToAndValue(nativeJson.path("vout"), targets, ctx.isCustodyMode());

        long confirmations = nativeJson.path("confirmations").asLong(0L);
        if (ctx.isCustodyMode() && confirmations == 0 && !isExplicitlyNonRbf(nativeJson)) {
            // Bitcoin Core uses yes/no/unknown strings — missing/unknown/yes → reject 0-conf
            throw new IllegalArgumentException(
                    chain + " custody rejects unconfirmed tx (RBF yes/unknown/missing)");
        }
        ConfirmationStatus status = ConfirmationStatus.fromConfirmations(confirmations, finalizedThreshold);

        return NormalizedTransaction.builder(chain, txHash)
                .from(from)
                .to(selection.to)
                .value(selection.value)
                .assetSymbol(assetSymbol)
                .assetType(AssetType.NATIVE)
                .network(network)
                .memo(readMemo(nativeJson))
                .blockTimeEpochSeconds(readBlockTime(nativeJson))
                .confirmations(confirmations)
                .confirmationStatus(status)
                .success(true)
                .build();
    }

    private String extractFrom(JsonNode vin) {
        if (!vin.isArray() || vin.isEmpty()) {
            return null;
        }
        for (JsonNode input : vin) {
            String address = textOrNull(input, "address");
            if (address != null) {
                return address;
            }
            JsonNode prevout = input.path("prevout").path("scriptPubKey");
            address = textOrNull(prevout, "address");
            if (address != null) {
                return address;
            }
            JsonNode addresses = prevout.path("addresses");
            if (addresses.isArray() && !addresses.isEmpty()) {
                return addresses.get(0).asText();
            }
        }
        return null;
    }

    private VoutSelection extractToAndValue(JsonNode vout, Set<String> targets, boolean custodyMode) {
        if (!vout.isArray() || vout.isEmpty()) {
            if (custodyMode) {
                throw new IllegalArgumentException(chain + " custody parse requires vout");
            }
            return new VoutSelection(null, BigDecimal.ZERO);
        }

        if (!targets.isEmpty()) {
            BigDecimal sum = BigDecimal.ZERO;
            String matchedTo = null;
            String matchedKey = null;
            for (JsonNode output : vout) {
                String address = extractVoutAddress(output);
                if (address == null) {
                    continue;
                }
                boolean policyMatch = false;
                for (String target : targets) {
                    if (AddressFormat.normalizeForCompare(chain, target)
                            .equals(AddressFormat.normalizeForCompare(chain, address))) {
                        policyMatch = true;
                        break;
                    }
                }
                if (!policyMatch) {
                    continue;
                }
                String addressKey = AddressFormat.normalizeForCompare(chain, address);
                if (matchedKey == null) {
                    matchedTo = address;
                    matchedKey = addressKey;
                    sum = readAmount(output);
                } else if (matchedKey.equals(addressKey)) {
                    sum = sum.add(readAmount(output));
                } else if (custodyMode) {
                    throw new IllegalArgumentException(
                            chain + " custody rejects tx with multiple allowlisted deposit destinations");
                }
                // Non-custody: keep first destination only (do not sum across addresses)
            }
            if (matchedTo != null) {
                return new VoutSelection(matchedTo, sum.stripTrailingZeros());
            }
            if (custodyMode) {
                throw new IllegalArgumentException(chain + " custody parse: no vout matched deposit allowlist");
            }
        }

        if (custodyMode) {
            throw new IllegalArgumentException(chain + " custody parse requires deposit allowlist or expectedTo");
        }

        JsonNode first = vout.get(0);
        return new VoutSelection(extractVoutAddress(first), readAmount(first));
    }

    private static BigDecimal readAmount(JsonNode output) {
        // Prefer integer satoshis when present
        if (output.hasNonNull("valueSat")) {
            return BigDecimal.valueOf(output.get("valueSat").asLong()).movePointLeft(8).stripTrailingZeros();
        }
        JsonNode value = output.get("value");
        if (value == null || value.isNull()) {
            return BigDecimal.ZERO;
        }
        if (value.isTextual()) {
            return new BigDecimal(value.asText()).stripTrailingZeros();
        }
        if (value.isIntegralNumber()) {
            // unusual; treat as whole coins
            return BigDecimal.valueOf(value.asLong()).stripTrailingZeros();
        }
        if (value.isNumber()) {
            // Last resort: decimal string from Jackson to reduce binary float error
            return new BigDecimal(value.decimalValue().toPlainString()).stripTrailingZeros();
        }
        return BigDecimal.ZERO;
    }

    private static String extractVoutAddress(JsonNode output) {
        JsonNode script = output.path("scriptPubKey");
        String address = textOrNull(script, "address");
        if (address != null) {
            return address;
        }
        JsonNode addresses = script.path("addresses");
        if (addresses.isArray() && !addresses.isEmpty()) {
            return addresses.get(0).asText();
        }
        return null;
    }

    /**
     * Bitcoin Core {@code bip125-replaceable}: {@code yes} / {@code no} / {@code unknown}.
     * Only an explicit {@code no} (or boolean false) allows 0-conf in custody.
     */
    private static boolean isExplicitlyNonRbf(JsonNode nativeJson) {
        JsonNode flag = nativeJson.get("bip125-replaceable");
        if (flag == null || flag.isNull()) {
            return false;
        }
        if (flag.isBoolean()) {
            return !flag.asBoolean();
        }
        if (flag.isTextual()) {
            String value = flag.asText().trim().toLowerCase(Locale.ROOT);
            return "no".equals(value);
        }
        return false;
    }

    private static String firstNonNull(String... values) {
        for (String value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private record VoutSelection(String to, BigDecimal value) {
    }
}
