package com.txvalidator.parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConfirmationStatus;
import com.txvalidator.model.NormalizedTransaction;

import java.math.BigDecimal;

/**
 * Parses Bitcoin Core / Dogecoin {@code getrawtransaction} (verbose) style responses.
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
    public NormalizedTransaction parse(JsonNode nativeJson) {
        String txHash = firstNonNull(
                textOrNull(nativeJson, "txid"),
                textOrNull(nativeJson, "hash"),
                textOrNull(nativeJson, "txhash")
        );
        if (txHash == null) {
            throw new IllegalArgumentException(chain + " response missing txid");
        }

        String from = extractFrom(nativeJson.path("vin"));
        String preferredTo = textOrNull(nativeJson, "_expectedTo");
        VoutSelection toSelection = extractToAndValue(nativeJson.path("vout"), preferredTo);

        long confirmations = nativeJson.path("confirmations").asLong(0L);
        ConfirmationStatus status = ConfirmationStatus.fromConfirmations(confirmations, finalizedThreshold);

        String network = readNetwork(nativeJson);
        if (network == null) {
            network = "mainnet";
        }

        return NormalizedTransaction.builder(chain, txHash)
                .from(from)
                .to(toSelection.to)
                .value(toSelection.value)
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

    private static String extractFrom(JsonNode vin) {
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

    private static VoutSelection extractToAndValue(JsonNode vout, String preferredTo) {
        if (!vout.isArray() || vout.isEmpty()) {
            return new VoutSelection(null, BigDecimal.ZERO);
        }

        if (preferredTo != null) {
            BigDecimal sum = BigDecimal.ZERO;
            for (JsonNode output : vout) {
                String address = extractVoutAddress(output);
                if (preferredTo.equalsIgnoreCase(address)) {
                    sum = sum.add(BigDecimal.valueOf(output.path("value").asDouble(0)));
                }
            }
            if (sum.signum() > 0) {
                return new VoutSelection(preferredTo, sum.stripTrailingZeros());
            }
        }

        JsonNode first = vout.get(0);
        return new VoutSelection(
                extractVoutAddress(first),
                BigDecimal.valueOf(first.path("value").asDouble(0)).stripTrailingZeros()
        );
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
