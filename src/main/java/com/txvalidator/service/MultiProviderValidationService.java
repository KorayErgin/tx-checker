package com.txvalidator.service;

import com.txvalidator.model.ConsensusValidationResult;
import com.txvalidator.model.ExpectedTransaction;
import com.txvalidator.model.NormalizedTransaction;
import com.txvalidator.model.ProviderCheckResult;
import com.txvalidator.model.ProviderResponse;
import com.txvalidator.model.ValidationResult;
import com.txvalidator.util.AddressFormat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Runs the same security validation against multiple node-provider responses.
 * Proceed only when all required providers pass (default 3/3) and critical fields agree.
 */
public final class MultiProviderValidationService {

    public static final int DEFAULT_REQUIRED_PASSES = 3;

    private final TxValidationService validationService;
    private final int requiredPasses;
    private final BigDecimal consensusValueTolerance;

    public MultiProviderValidationService(TxValidationService validationService) {
        this(validationService, DEFAULT_REQUIRED_PASSES, new BigDecimal("0.00000001"));
    }

    public MultiProviderValidationService(
            TxValidationService validationService,
            int requiredPasses,
            BigDecimal consensusValueTolerance
    ) {
        if (requiredPasses < 1) {
            throw new IllegalArgumentException("requiredPasses must be >= 1");
        }
        this.validationService = Objects.requireNonNull(validationService);
        this.requiredPasses = requiredPasses;
        this.consensusValueTolerance = Objects.requireNonNull(consensusValueTolerance);
    }

    /**
     * Validates each provider response independently, then requires unanimous field consensus
     * among the providers that passed policy checks.
     */
    public ConsensusValidationResult validateAll(
            ExpectedTransaction expected,
            List<ProviderResponse> providerResponses
    ) {
        Objects.requireNonNull(expected, "expected");
        Objects.requireNonNull(providerResponses, "providerResponses");

        List<ProviderCheckResult> results = new ArrayList<>();
        List<NormalizedTransaction> passedSnapshots = new ArrayList<>();

        for (ProviderResponse response : providerResponses) {
            try {
                ValidationResult validation = validationService.validate(expected, response.getNativeJson());
                ProviderCheckResult check = ProviderCheckResult.of(response.getProviderId(), validation);
                results.add(check);
                if (check.isOk()) {
                    passedSnapshots.add(validation.getActual());
                }
            } catch (RuntimeException ex) {
                results.add(ProviderCheckResult.failed(
                        response.getProviderId(),
                        ex.getClass().getSimpleName() + ": " + ex.getMessage()
                ));
            }
        }

        int passedCount = (int) results.stream().filter(ProviderCheckResult::isOk).count();
        List<String> consensusFailures = new ArrayList<>();

        if (providerResponses.size() < requiredPasses) {
            consensusFailures.add("providers: expected>=" + requiredPasses
                    + ", actual=" + providerResponses.size());
        }

        if (passedCount < requiredPasses) {
            consensusFailures.add("quorum: score=" + passedCount + "/" + requiredPasses);
        }

        NormalizedTransaction agreed = null;
        if (passedSnapshots.size() >= requiredPasses) {
            // Use first requiredPasses successful snapshots for consensus.
            List<NormalizedTransaction> quorum = passedSnapshots.subList(0, requiredPasses);
            consensusFailures.addAll(crossCheck(quorum));
            if (consensusFailures.stream().noneMatch(f -> f.startsWith("consensus:"))) {
                agreed = quorum.get(0);
            }
        }

        return new ConsensusValidationResult(
                requiredPasses,
                passedCount,
                results,
                consensusFailures,
                agreed
        );
    }

    private List<String> crossCheck(List<NormalizedTransaction> snapshots) {
        List<String> failures = new ArrayList<>();
        NormalizedTransaction baseline = snapshots.get(0);

        for (int i = 1; i < snapshots.size(); i++) {
            NormalizedTransaction other = snapshots.get(i);
            if (baseline.getChain() != other.getChain()) {
                failures.add("consensus:chain mismatch");
            }
            if (!eqIgnoreCase(baseline.getTxHash(), other.getTxHash())) {
                failures.add("consensus:txHash mismatch");
            }
            if (!Objects.equals(
                    AddressFormat.normalizeForCompare(baseline.getChain(), baseline.getFrom()),
                    AddressFormat.normalizeForCompare(other.getChain(), other.getFrom()))) {
                failures.add("consensus:from mismatch");
            }
            if (!Objects.equals(
                    AddressFormat.normalizeForCompare(baseline.getChain(), baseline.getTo()),
                    AddressFormat.normalizeForCompare(other.getChain(), other.getTo()))) {
                failures.add("consensus:to mismatch");
            }
            if (baseline.getValue().subtract(other.getValue()).abs().compareTo(consensusValueTolerance) > 0) {
                failures.add("consensus:value mismatch");
            }
            if (baseline.getAssetType() != other.getAssetType()) {
                failures.add("consensus:assetType mismatch");
            }
            if (!Objects.equals(
                    AddressFormat.normalizeForCompare(baseline.getChain(), baseline.getTokenAddress()),
                    AddressFormat.normalizeForCompare(other.getChain(), other.getTokenAddress()))) {
                failures.add("consensus:tokenAddress mismatch");
            }
            if (baseline.isSuccess() != other.isSuccess()) {
                failures.add("consensus:success mismatch");
            }
            if (baseline.getChainId() != null || other.getChainId() != null) {
                if (!Objects.equals(baseline.getChainId(), other.getChainId())) {
                    failures.add("consensus:chainId mismatch");
                }
            }
            if (baseline.getNetwork() != null || other.getNetwork() != null) {
                if (!eqIgnoreCase(baseline.getNetwork(), other.getNetwork())) {
                    failures.add("consensus:network mismatch");
                }
            }
            if (!Objects.equals(nullToEmpty(baseline.getMemo()), nullToEmpty(other.getMemo()))) {
                failures.add("consensus:memo mismatch");
            }
        }

        return failures.stream().distinct().toList();
    }

    private static boolean eqIgnoreCase(String a, String b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.toLowerCase(Locale.ROOT).equals(b.toLowerCase(Locale.ROOT));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
