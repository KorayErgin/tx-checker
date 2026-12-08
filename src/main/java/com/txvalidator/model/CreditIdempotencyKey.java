package com.txvalidator.model;

import com.txvalidator.util.AddressFormat;

import java.util.Locale;
import java.util.Objects;

/**
 * Durable unique key for inbound credit CAS: {@code (chain, txHash, deposit, asset)}.
 * Ledger must compare-and-set this key before applying balance — the library never credits.
 */
public final class CreditIdempotencyKey {

    private final Chain chain;
    private final String txHash;
    private final String depositAddress;
    private final String assetKey;

    public CreditIdempotencyKey(Chain chain, String txHash, String depositAddress, String assetKey) {
        this.chain = Objects.requireNonNull(chain, "chain");
        this.txHash = Objects.requireNonNull(txHash, "txHash").toLowerCase(Locale.ROOT);
        this.depositAddress = Objects.requireNonNull(depositAddress, "depositAddress");
        this.assetKey = Objects.requireNonNull(assetKey, "assetKey");
    }

    /**
     * Builds a key from agreed on-chain snapshot + policy.
     * Deposit must be the observed recipient (or SPL owner) and must match policy.
     */
    public static CreditIdempotencyKey from(ExpectedTransaction expected, NormalizedTransaction actual) {
        Objects.requireNonNull(expected, "expected");
        Objects.requireNonNull(actual, "actual");

        String deposit = resolveDepositAddress(expected, actual);
        String normalizedDeposit = AddressFormat.normalizeForCompare(actual.getChain(), deposit);
        if (normalizedDeposit == null || normalizedDeposit.isBlank()) {
            throw new IllegalArgumentException("deposit address required for idempotency key");
        }

        String asset;
        if (actual.getAssetType() == AssetType.TOKEN) {
            if (actual.getTokenAddress() == null) {
                throw new IllegalArgumentException("token address required for TOKEN idempotency key");
            }
            asset = "token:" + AddressFormat.normalizeForCompare(actual.getChain(), actual.getTokenAddress());
        } else {
            asset = "native:" + (actual.getAssetSymbol() != null
                    ? actual.getAssetSymbol().toUpperCase(Locale.ROOT)
                    : actual.getChain().name());
        }
        return new CreditIdempotencyKey(actual.getChain(), actual.getTxHash(), normalizedDeposit, asset);
    }

    private static String resolveDepositAddress(ExpectedTransaction expected, NormalizedTransaction actual) {
        // Prefer owner wallet for SPL ATA deposits when it matches policy.
        if (actual.getOwnerAddress() != null && matchesPolicy(expected, actual.getChain(), actual.getOwnerAddress())) {
            return actual.getOwnerAddress();
        }
        if (actual.getTo() != null && matchesPolicy(expected, actual.getChain(), actual.getTo())) {
            return actual.getTo();
        }
        throw new IllegalArgumentException(
                "idempotency deposit must be observed to/ownerAddress matching policy; no allowlist fallback");
    }

    private static boolean matchesPolicy(ExpectedTransaction expected, Chain chain, String address) {
        if (expected.getTo() != null
                && Objects.equals(
                AddressFormat.normalizeForCompare(chain, expected.getTo()),
                AddressFormat.normalizeForCompare(chain, address))) {
            return true;
        }
        for (String allowed : expected.getAllowedDepositAddresses()) {
            if (Objects.equals(
                    AddressFormat.normalizeForCompare(chain, allowed),
                    AddressFormat.normalizeForCompare(chain, address))) {
                return true;
            }
        }
        // Non-strict / empty policy: still bind to observed address
        return expected.getTo() == null && expected.getAllowedDepositAddresses().isEmpty();
    }

    public Chain getChain() {
        return chain;
    }

    public String getTxHash() {
        return txHash;
    }

    public String getDepositAddress() {
        return depositAddress;
    }

    public String getAssetKey() {
        return assetKey;
    }

    public String asKey() {
        return chain.name() + "|" + txHash + "|" + depositAddress + "|" + assetKey;
    }

    @Override
    public String toString() {
        return asKey();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CreditIdempotencyKey that)) {
            return false;
        }
        return chain == that.chain
                && txHash.equals(that.txHash)
                && depositAddress.equals(that.depositAddress)
                && assetKey.equals(that.assetKey);
    }

    @Override
    public int hashCode() {
        return Objects.hash(chain, txHash, depositAddress, assetKey);
    }
}
