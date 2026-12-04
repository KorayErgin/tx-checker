package com.txvalidator.validator;

import com.txvalidator.model.ConfirmationStatus;
import com.txvalidator.model.ExpectedTransaction;
import com.txvalidator.model.NormalizedTransaction;
import com.txvalidator.model.ValidationResult;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Compares expected from/to/value/token/confirmation fields against a normalized tx.
 */
public final class TransactionFieldValidator {

    private static final Set<ConfirmationStatus> STATUS_ORDER = EnumSet.of(
            ConfirmationStatus.UNCONFIRMED,
            ConfirmationStatus.PROCESSED,
            ConfirmationStatus.CONFIRMED,
            ConfirmationStatus.FINALIZED
    );

    private final BigDecimal valueTolerance;

    public TransactionFieldValidator() {
        this(new BigDecimal("0.00000001"));
    }

    public TransactionFieldValidator(BigDecimal valueTolerance) {
        this.valueTolerance = Objects.requireNonNull(valueTolerance);
    }

    public ValidationResult validate(ExpectedTransaction expected, NormalizedTransaction actual) {
        List<String> failures = new ArrayList<>();

        if (expected.getChain() != actual.getChain()) {
            failures.add("chain: expected=" + expected.getChain() + ", actual=" + actual.getChain());
        }

        if (!equalsIgnoreCase(expected.getTxHash(), actual.getTxHash())) {
            failures.add("txHash: expected=" + expected.getTxHash() + ", actual=" + actual.getTxHash());
        }

        if (expected.getFrom() != null
                && !addressEquals(expected.getChain().name(), expected.getFrom(), actual.getFrom())) {
            failures.add("from: expected=" + expected.getFrom() + ", actual=" + actual.getFrom());
        }

        if (expected.getTo() != null
                && !addressEquals(expected.getChain().name(), expected.getTo(), actual.getTo())) {
            failures.add("to: expected=" + expected.getTo() + ", actual=" + actual.getTo());
        }

        if (expected.getValue() != null) {
            BigDecimal diff = expected.getValue().subtract(actual.getValue()).abs();
            if (diff.compareTo(valueTolerance) > 0) {
                failures.add("value: expected=" + expected.getValue() + ", actual=" + actual.getValue());
            }
        }

        if (expected.getAssetType() != null && expected.getAssetType() != actual.getAssetType()) {
            failures.add("assetType: expected=" + expected.getAssetType() + ", actual=" + actual.getAssetType());
        }

        if (expected.getTokenAddress() != null
                && !addressEquals(expected.getChain().name(), expected.getTokenAddress(), actual.getTokenAddress())) {
            failures.add("tokenAddress: expected=" + expected.getTokenAddress()
                    + ", actual=" + actual.getTokenAddress());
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

        if (expected.getExpectSuccess() != null
                && expected.getExpectSuccess() != actual.isSuccess()) {
            failures.add("success: expected=" + expected.getExpectSuccess() + ", actual=" + actual.isSuccess());
        }

        return failures.isEmpty()
                ? ValidationResult.ok(actual)
                : ValidationResult.failed(actual, failures);
    }

    private static boolean addressEquals(String chainName, String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        if ("ETHEREUM".equals(chainName) || "AVALANCHE".equals(chainName)) {
            return expected.equalsIgnoreCase(actual);
        }
        return expected.equals(actual);
    }

    private static boolean equalsIgnoreCase(String a, String b) {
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
