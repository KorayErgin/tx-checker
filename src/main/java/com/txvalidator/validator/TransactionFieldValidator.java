package com.txvalidator.validator;

import com.txvalidator.model.AmountMatchMode;
import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConfirmationStatus;
import com.txvalidator.model.ExpectedTransaction;
import com.txvalidator.model.NormalizedTransaction;
import com.txvalidator.model.ValidationResult;
import com.txvalidator.util.AddressFormat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Security-oriented comparison of expected policy vs a normalized on-chain transaction.
 */
public final class TransactionFieldValidator {

    private static final Set<ConfirmationStatus> STATUS_ORDER = EnumSet.of(
            ConfirmationStatus.UNCONFIRMED,
            ConfirmationStatus.PROCESSED,
            ConfirmationStatus.CONFIRMED,
            ConfirmationStatus.FINALIZED
    );

    private final BigDecimal valueTolerance;
    private final java.util.function.Supplier<Instant> clock;

    public TransactionFieldValidator() {
        this(new BigDecimal("0.00000001"), Instant::now);
    }

    public TransactionFieldValidator(BigDecimal valueTolerance) {
        this(valueTolerance, Instant::now);
    }

    public TransactionFieldValidator(BigDecimal valueTolerance, java.util.function.Supplier<Instant> clock) {
        this.valueTolerance = Objects.requireNonNull(valueTolerance);
        this.clock = Objects.requireNonNull(clock);
    }

    public ValidationResult validate(ExpectedTransaction expected, NormalizedTransaction actual) {
        List<String> failures = new ArrayList<>();

        if (expected.isStrictSecurity()) {
            requireStrictFields(expected, failures);
        }

        if (expected.getChain() != actual.getChain()) {
            failures.add("chain: expected=" + expected.getChain() + ", actual=" + actual.getChain());
        }

        if (!hashEquals(expected.getTxHash(), actual.getTxHash())) {
            failures.add("txHash: expected=" + expected.getTxHash() + ", actual=" + actual.getTxHash());
        }

        if (expected.getChainId() != null) {
            if (actual.getChainId() == null) {
                failures.add("chainId: expected=" + expected.getChainId() + ", actual=null");
            } else if (!expected.getChainId().equals(actual.getChainId())) {
                failures.add("chainId: expected=" + expected.getChainId() + ", actual=" + actual.getChainId());
            }
        }

        if (expected.getNetwork() != null) {
            if (actual.getNetwork() == null
                    || !expected.getNetwork().equalsIgnoreCase(actual.getNetwork())) {
                failures.add("network: expected=" + expected.getNetwork() + ", actual=" + actual.getNetwork());
            }
        }

        if (expected.isRequireAddressFormat() || expected.isStrictSecurity()) {
            validateAddressFormats(expected.getChain(), actual, failures);
        }

        if (expected.getFrom() != null
                && !addressEquals(expected.getChain(), expected.getFrom(), actual.getFrom())) {
            failures.add("from: expected=" + expected.getFrom() + ", actual=" + actual.getFrom());
        }

        if (expected.getTo() != null) {
            boolean toMatch = addressEquals(expected.getChain(), expected.getTo(), actual.getTo());
            boolean ownerMatch = addressEquals(expected.getChain(), expected.getTo(), actual.getOwnerAddress());
            if (!toMatch && !ownerMatch) {
                failures.add("to: expected=" + expected.getTo()
                        + ", actual=" + actual.getTo()
                        + ", owner=" + actual.getOwnerAddress());
            }
        }

        if (!expected.getAllowedDepositAddresses().isEmpty()) {
            boolean toOk = actual.getTo() != null
                    && containsAddress(expected.getChain(), expected.getAllowedDepositAddresses(), actual.getTo());
            boolean ownerOk = actual.getOwnerAddress() != null
                    && containsAddress(expected.getChain(), expected.getAllowedDepositAddresses(), actual.getOwnerAddress());
            if (!toOk && !ownerOk) {
                failures.add("depositAddress: actual to=" + actual.getTo()
                        + " owner=" + actual.getOwnerAddress()
                        + " not in allowlist=" + expected.getAllowedDepositAddresses());
            }
        }

        if (expected.getValue() != null) {
            validateAmount(expected, actual, failures);
        }

        if (expected.getAssetType() != null && expected.getAssetType() != actual.getAssetType()) {
            failures.add("assetType: expected=" + expected.getAssetType() + ", actual=" + actual.getAssetType());
        }

        if (expected.isStrictSecurity() && actual.getAssetType() == AssetType.TOKEN
                && expected.getTokenAddress() == null
                && expected.getAllowedTokenAddresses().isEmpty()) {
            failures.add("tokenAddress: required for TOKEN asset in strict security mode");
        }

        if (expected.getTokenAddress() != null
                && !addressEquals(expected.getChain(), expected.getTokenAddress(), actual.getTokenAddress())) {
            failures.add("tokenAddress: expected=" + expected.getTokenAddress()
                    + ", actual=" + actual.getTokenAddress());
        }

        if (!expected.getAllowedTokenAddresses().isEmpty()) {
            if (actual.getTokenAddress() == null
                    || !containsAddress(expected.getChain(), expected.getAllowedTokenAddresses(), actual.getTokenAddress())) {
                failures.add("tokenAllowlist: actual token=" + actual.getTokenAddress()
                        + " not in allowlist=" + expected.getAllowedTokenAddresses());
            }
        }

        if (expected.getMemo() != null) {
            String actualMemo = actual.getMemo() == null ? "" : actual.getMemo();
            if (!expected.getMemo().equals(actualMemo)) {
                failures.add("memo: expected=" + expected.getMemo() + ", actual=" + actual.getMemo());
            }
        }

        if (expected.getMinConfirmations() != null
                && actual.getConfirmations() < expected.getMinConfirmations()) {
            failures.add("confirmations: expected>=" + expected.getMinConfirmations()
                    + ", actual=" + actual.getConfirmations());
        }

        if (expected.getMinConfirmationStatus() != null
                && !statusAtLeast(actual.getConfirmationStatus(), expected.getMinConfirmationStatus())) {
            failures.add("confirmationStatus: expected>=" + expected.getMinConfirmationStatus()
                    + ", actual=" + actual.getConfirmationStatus());
        }

        Boolean expectSuccess = expected.getExpectSuccess();
        if (expected.isStrictSecurity() && expectSuccess == null) {
            expectSuccess = true;
        }
        if (expectSuccess != null && expectSuccess != actual.isSuccess()) {
            failures.add("success: expected=" + expectSuccess + ", actual=" + actual.isSuccess());
        }

        if (expected.getMaxTxAgeSeconds() != null) {
            if (actual.getBlockTimeEpochSeconds() == null) {
                failures.add("blockTime: missing while maxTxAgeSeconds=" + expected.getMaxTxAgeSeconds());
            } else {
                long age = Math.max(0, clock.get().getEpochSecond() - actual.getBlockTimeEpochSeconds());
                if (age > expected.getMaxTxAgeSeconds()) {
                    failures.add("txAge: actualAgeSeconds=" + age
                            + " exceeds max=" + expected.getMaxTxAgeSeconds());
                }
            }
        }

        // Dust / zero-value rejection in strict mode when value was expected
        if (expected.isStrictSecurity()
                && expected.getValue() != null
                && actual.getValue().compareTo(BigDecimal.ZERO) <= 0) {
            failures.add("value: non-positive on-chain amount=" + actual.getValue());
        }

        return failures.isEmpty()
                ? ValidationResult.ok(actual)
                : ValidationResult.failed(actual, failures);
    }

    private static void requireStrictFields(ExpectedTransaction expected, List<String> failures) {
        if (expected.getTo() == null && expected.getAllowedDepositAddresses().isEmpty()) {
            failures.add("policy: strictSecurity requires to or allowedDepositAddresses");
        }
        if (expected.getValue() == null) {
            failures.add("policy: strictSecurity requires value");
        }
        if (expected.getMinConfirmations() == null && expected.getMinConfirmationStatus() == null) {
            failures.add("policy: strictSecurity requires minConfirmations or minConfirmationStatus");
        }
        if (expected.getChain() == Chain.ETHEREUM || expected.getChain() == Chain.AVALANCHE) {
            if (expected.getChainId() == null) {
                failures.add("policy: strictSecurity requires chainId for EVM chains");
            }
        } else if (expected.getNetwork() == null) {
            failures.add("policy: strictSecurity requires network for " + expected.getChain());
        }
    }

    private void validateAmount(ExpectedTransaction expected, NormalizedTransaction actual, List<String> failures) {
        BigDecimal expectedValue = expected.getValue();
        BigDecimal actualValue = actual.getValue();
        AmountMatchMode mode = expected.getAmountMatchMode();

        if (mode == AmountMatchMode.AT_LEAST) {
            if (actualValue.add(valueTolerance).compareTo(expectedValue) < 0) {
                failures.add("value: expected>=" + expectedValue + ", actual=" + actualValue);
            }
            return;
        }

        BigDecimal diff = expectedValue.subtract(actualValue).abs();
        if (diff.compareTo(valueTolerance) > 0) {
            failures.add("value: expected=" + expectedValue + ", actual=" + actualValue);
        }
    }

    private static void validateAddressFormats(Chain chain, NormalizedTransaction actual, List<String> failures) {
        if (actual.getFrom() != null && !AddressFormat.looksValid(chain, actual.getFrom())) {
            failures.add("fromFormat: invalid address=" + actual.getFrom());
        }
        if (actual.getTo() != null && !AddressFormat.looksValid(chain, actual.getTo())) {
            // SPL destination may be token account; still base58 — Solana regex covers it
            failures.add("toFormat: invalid address=" + actual.getTo());
        }
        if (actual.getAssetType() == AssetType.TOKEN
                && actual.getTokenAddress() != null
                && !AddressFormat.looksValid(chain, actual.getTokenAddress())) {
            failures.add("tokenFormat: invalid address=" + actual.getTokenAddress());
        }
    }

    private static boolean containsAddress(Chain chain, Set<String> allowlist, String actual) {
        String normalizedActual = AddressFormat.normalizeForCompare(chain, actual);
        for (String candidate : allowlist) {
            if (Objects.equals(normalizedActual, AddressFormat.normalizeForCompare(chain, candidate))) {
                return true;
            }
        }
        return false;
    }

    private static boolean addressEquals(Chain chain, String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        return Objects.equals(
                AddressFormat.normalizeForCompare(chain, expected),
                AddressFormat.normalizeForCompare(chain, actual)
        );
    }

    private static boolean hashEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return a.toLowerCase(Locale.ROOT).equals(b.toLowerCase(Locale.ROOT));
    }

    private static boolean statusAtLeast(ConfirmationStatus actual, ConfirmationStatus required) {
        if (actual == ConfirmationStatus.UNKNOWN) {
            return false;
        }
        if (!STATUS_ORDER.contains(actual) || !STATUS_ORDER.contains(required)) {
            return actual == required;
        }
        return rank(actual) >= rank(required);
    }

    private static int rank(ConfirmationStatus status) {
        return switch (status) {
            case UNCONFIRMED -> 0;
            case PROCESSED -> 1;
            case CONFIRMED -> 2;
            case FINALIZED -> 3;
            default -> -1;
        };
    }
}
