package com.txvalidator.service;

import com.txvalidator.audit.ProviderAuditEvent;
import com.txvalidator.audit.ProviderAuditLogger;
import com.txvalidator.audit.ProviderAuditReason;
import com.txvalidator.audit.ValidationErrorCode;
import com.txvalidator.model.ConsensusValidationResult;
import com.txvalidator.model.CreditIdempotencyKey;
import com.txvalidator.model.ExpectedTransaction;
import com.txvalidator.model.NormalizedTransaction;
import com.txvalidator.model.ProviderCheckResult;
import com.txvalidator.model.ProviderResponse;
import com.txvalidator.model.ValidationResult;
import com.txvalidator.util.AddressFormat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Multi-provider inbound deposit consensus.
 * Default quorum is strict majority ({@code floor(n/2)+1}); for 2 providers that is 2/2.
 */
public final class MultiProviderValidationService {

    private final TxValidationService validationService;
    private final Integer fixedRequiredPasses;
    private final BigDecimal consensusValueTolerance;
    private final ProviderAuditLogger auditLogger;

    public MultiProviderValidationService(TxValidationService validationService) {
        this(validationService, null, BigDecimal.ZERO, ProviderAuditLogger.stderr());
    }

    public MultiProviderValidationService(
            TxValidationService validationService,
            int requiredPasses,
            BigDecimal consensusValueTolerance
    ) {
        this(validationService, Integer.valueOf(requiredPasses), consensusValueTolerance, ProviderAuditLogger.stderr());
    }

    public MultiProviderValidationService(
            TxValidationService validationService,
            Integer fixedRequiredPasses,
            BigDecimal consensusValueTolerance,
            ProviderAuditLogger auditLogger
    ) {
        this.validationService = Objects.requireNonNull(validationService);
        this.fixedRequiredPasses = fixedRequiredPasses;
        this.consensusValueTolerance = Objects.requireNonNull(consensusValueTolerance);
        this.auditLogger = Objects.requireNonNull(auditLogger);
    }

    public static final int MIN_PROVIDERS = 2;

    public static int majorityThreshold(int providerCount) {
        if (providerCount < MIN_PROVIDERS) {
            throw new IllegalArgumentException("providerCount must be >= " + MIN_PROVIDERS);
        }
        return (providerCount / 2) + 1;
    }

    /**
     * Settlement query entry: requires strict security policy, ≥2 providers, and majority quorum (≥51%).
     * Throws {@link InsufficientProvidersException} or {@link QuorumNotMetException} on failure.
     * This is the only settlement-safe multi-provider API — credit only after CAS on CreditIdempotencyKey.
     */
    public ConsensusValidationResult validateAll(
            ExpectedTransaction expected,
            List<ProviderResponse> providerResponses
    ) {
        return validateAll(expected, providerResponses, null);
    }

    public ConsensusValidationResult validateAll(
            ExpectedTransaction expected,
            List<ProviderResponse> providerResponses,
            String correlationId
    ) {
        Objects.requireNonNull(expected, "expected");
        if (!expected.isStrictSecurity()) {
            throw new IllegalArgumentException(
                    "tx validation failed: " + ValidationErrorCode.STRICT_SECURITY_REQUIRED
                            + " settlement validateAll requires ExpectedTransaction.securityDeposit / strictSecurity");
        }
        ConsensusValidationResult result = evaluateAll(expected, providerResponses, correlationId);
        if (!result.isQuorumMet()) {
            throw new QuorumNotMetException(result);
        }
        return result;
    }

    /**
     * Record integrator ledger CAS outcome after a successful {@link #validateAll}.
     */
    public ProviderAuditEvent recordCreditCas(
            ExpectedTransaction expected,
            CreditIdempotencyKey key,
            boolean applied,
            String correlationId
    ) {
        Objects.requireNonNull(expected, "expected");
        Objects.requireNonNull(key, "key");
        ProviderAuditReason reason = applied
                ? ProviderAuditReason.CREDIT_CAS_APPLIED
                : ProviderAuditReason.CREDIT_CAS_DUPLICATE;
        ProviderAuditEvent event = baseAudit(expected, "ledger", reason, correlationId)
                .creditIdempotencyKey(key.asKey())
                .detail(applied ? "CAS applied" : "CAS duplicate — already credited")
                .quorumMet(true)
                .score("credit")
                .build();
        auditLogger.log(event);
        return event;
    }

    /**
     * Package-internal soft evaluation (tests / validateAll). Not a settlement credit signal.
     * Throws {@link InsufficientProvidersException} for N&lt;2 (after emitting audit).
     */
    ConsensusValidationResult evaluateAll(
            ExpectedTransaction expected,
            List<ProviderResponse> providerResponses
    ) {
        return evaluateAll(expected, providerResponses, null);
    }

    ConsensusValidationResult evaluateAll(
            ExpectedTransaction expected,
            List<ProviderResponse> providerResponses,
            String correlationId
    ) {
        Objects.requireNonNull(expected, "expected");
        Objects.requireNonNull(providerResponses, "providerResponses");

        int providerCount = providerResponses.size();
        if (providerCount < MIN_PROVIDERS) {
            ProviderAuditEvent event = baseAudit(
                    expected, "consensus", ProviderAuditReason.INSUFFICIENT_PROVIDERS, correlationId)
                    .errorCode(ValidationErrorCode.INSUFFICIENT_PROVIDERS)
                    .detail("at least 2 providers required, actual=" + providerCount)
                    .score("0/" + providerCount)
                    .quorumMet(false)
                    .fieldMismatches(List.of("providers: expected>=" + MIN_PROVIDERS + ", actual=" + providerCount))
                    .build();
            auditLogger.log(event);
            throw new InsufficientProvidersException(providerCount, List.of(event));
        }

        int majority = majorityThreshold(providerCount);
        int requiredPasses = fixedRequiredPasses != null
                ? Math.max(fixedRequiredPasses, majority)
                : majority;

        List<String> consensusFailures = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        for (ProviderResponse response : providerResponses) {
            if (!seenIds.add(response.getProviderId())) {
                consensusFailures.add("providers: duplicate providerId=" + response.getProviderId());
            }
        }

        List<ProviderCheckResult> results = new ArrayList<>();
        List<ProviderObservation> observations = new ArrayList<>();

        for (ProviderResponse response : providerResponses) {
            String providerId = response.getProviderId();
            String nativeJson = response.getNativeJson();

            if (nativeJson == null || nativeJson.isBlank()) {
                results.add(ProviderCheckResult.failed(providerId, "empty nativeJson"));
                observations.add(ProviderObservation.failed(
                        providerId, nativeJson, ProviderAuditReason.MISSING_OR_EMPTY, "empty nativeJson", null));
                continue;
            }

            try {
                ValidationResult validation = validationService.validateProviderPayload(expected, nativeJson);
                ProviderCheckResult check = ProviderCheckResult.of(providerId, validation);
                results.add(check);
                if (check.isOk()) {
                    observations.add(ProviderObservation.passed(providerId, nativeJson, validation.getActual()));
                } else {
                    observations.add(ProviderObservation.policyFail(
                            providerId, nativeJson, validation.getActual(), validation.getFailures()));
                }
            } catch (RuntimeException ex) {
                String detail = ex.getClass().getSimpleName() + ": " + ex.getMessage();
                results.add(ProviderCheckResult.failed(providerId, detail));
                observations.add(ProviderObservation.failed(
                        providerId, nativeJson, ProviderAuditReason.PARSE_OR_RUNTIME_ERROR, detail, null));
            }
        }

        int passedCount = (int) results.stream().filter(ProviderCheckResult::isOk).count();

        if (providerCount < requiredPasses) {
            consensusFailures.add("providers: expected>=" + requiredPasses + ", actual=" + providerCount);
        }

        List<ProviderObservation> passed = observations.stream()
                .filter(ProviderObservation::passedPolicy)
                .toList();

        Cluster majorityCluster = largestClique(passed);
        int agreeingCount = majorityCluster.size();
        NormalizedTransaction agreed = null;

        if (agreeingCount < requiredPasses) {
            consensusFailures.add("quorum: agreeing=" + agreeingCount
                    + "/" + providerCount + " required>=" + requiredPasses);
        } else if (!majorityCluster.members().isEmpty()) {
            agreed = majorityCluster.members().get(0).actual();
        }

        // Duplicate-id failures already make quorum false
        boolean quorumMet = consensusFailures.isEmpty()
                && agreeingCount >= requiredPasses
                && agreed != null
                && providerCount >= requiredPasses;

        String score = agreeingCount + "/" + providerCount;

        List<ProviderAuditEvent> auditEvents = buildAndEmitAudits(
                expected,
                correlationId,
                score,
                quorumMet,
                agreed,
                majorityCluster,
                observations,
                consensusFailures
        );

        return new ConsensusValidationResult(
                providerCount,
                requiredPasses,
                passedCount,
                agreeingCount,
                results,
                consensusFailures,
                agreed,
                auditEvents
        );
    }

    private List<ProviderAuditEvent> buildAndEmitAudits(
            ExpectedTransaction expected,
            String correlationId,
            String score,
            boolean quorumMet,
            NormalizedTransaction majoritySnapshot,
            Cluster majority,
            List<ProviderObservation> observations,
            List<String> consensusFailures
    ) {
        Set<String> majorityProviders = new HashSet<>();
        for (ProviderObservation member : majority.members()) {
            majorityProviders.add(member.providerId());
        }

        boolean duplicateProviders = consensusFailures.stream().anyMatch(f -> f.contains("duplicate"));

        List<ProviderAuditEvent> events = new ArrayList<>();
        for (ProviderObservation obs : observations) {
            if (obs.passedPolicy() && majorityProviders.contains(obs.providerId())) {
                continue;
            }

            ProviderAuditReason reason = obs.reason();
            List<String> mismatches = List.of();
            if (obs.passedPolicy() && majoritySnapshot != null && obs.actual() != null) {
                reason = ProviderAuditReason.DIVERGENT_FROM_MAJORITY;
                mismatches = crossCheck(List.of(majoritySnapshot, obs.actual()));
            } else if (obs.passedPolicy() && majoritySnapshot == null) {
                reason = ProviderAuditReason.DIVERGENT_FROM_MAJORITY;
                mismatches = List.of("no majority cluster formed");
            }

            ProviderAuditEvent.Builder builder = baseAudit(expected, obs.providerId(), reason, correlationId)
                    .detail(obs.detail())
                    .nativeJson(obs.nativeJson())
                    .actual(obs.actual())
                    .majoritySnapshot(majoritySnapshot)
                    .validationFailures(obs.validationFailures())
                    .fieldMismatches(mismatches)
                    .score(score)
                    .quorumMet(quorumMet);
            if (duplicateProviders && reason != ProviderAuditReason.PARSE_OR_RUNTIME_ERROR) {
                builder.errorCode(ValidationErrorCode.DUPLICATE_PROVIDER_ID);
            }
            ProviderAuditEvent event = builder.build();
            events.add(event);
            auditLogger.log(event);
        }

        ProviderAuditReason decisionReason = quorumMet
                ? ProviderAuditReason.CONSENSUS_ACCEPT
                : ProviderAuditReason.CONSENSUS_REJECT;
        String creditKey = null;
        String detail;
        if (quorumMet) {
            creditKey = CreditIdempotencyKey.from(expected, majoritySnapshot).asKey();
            detail = "creditIdempotencyKey=" + creditKey;
        } else {
            detail = "rejectReasons=" + consensusFailures;
        }
        ProviderAuditEvent.Builder decisionBuilder = baseAudit(expected, "consensus", decisionReason, correlationId)
                .detail(detail)
                .majoritySnapshot(majoritySnapshot)
                .actual(majoritySnapshot)
                .score(score)
                .quorumMet(quorumMet)
                .fieldMismatches(consensusFailures)
                .creditIdempotencyKey(creditKey);
        if (!quorumMet && duplicateProviders) {
            decisionBuilder.errorCode(ValidationErrorCode.DUPLICATE_PROVIDER_ID);
        }
        ProviderAuditEvent decision = decisionBuilder.build();
        events.add(decision);
        auditLogger.log(decision);

        return events;
    }

    private static ProviderAuditEvent.Builder baseAudit(
            ExpectedTransaction expected,
            String providerId,
            ProviderAuditReason reason,
            String correlationId
    ) {
        String deposit = expected.getTo() != null
                ? expected.getTo()
                : (expected.getAllowedDepositAddresses().isEmpty()
                ? null
                : expected.getAllowedDepositAddresses().iterator().next());
        return ProviderAuditEvent.builder(expected.getTxHash(), providerId, reason)
                .correlationId(correlationId)
                .chain(expected.getChain())
                .assetType(expected.getAssetType())
                .depositAddress(deposit);
    }

    /** Largest clique under pairwise critical-field equality (exact for small N). */
    private Cluster largestClique(List<ProviderObservation> snapshots) {
        if (snapshots.isEmpty()) {
            return Cluster.empty();
        }
        int n = snapshots.size();
        List<ProviderObservation> best = List.of(snapshots.get(0));

        int combinations = 1 << n;
        for (int mask = 1; mask < combinations; mask++) {
            List<ProviderObservation> subset = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if ((mask & (1 << i)) != 0) {
                    subset.add(snapshots.get(i));
                }
            }
            if (subset.size() <= best.size()) {
                continue;
            }
            if (isClique(subset)) {
                best = subset;
            }
        }
        return new Cluster(best);
    }

    private boolean isClique(List<ProviderObservation> subset) {
        for (int i = 0; i < subset.size(); i++) {
            for (int j = i + 1; j < subset.size(); j++) {
                if (!sameCriticalFields(subset.get(i).actual(), subset.get(j).actual())) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean sameCriticalFields(NormalizedTransaction a, NormalizedTransaction b) {
        return crossCheck(List.of(a, b)).isEmpty();
    }

    private List<String> crossCheck(List<NormalizedTransaction> snapshots) {
        List<String> failures = new ArrayList<>();
        if (snapshots.isEmpty()) {
            return failures;
        }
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
            if (!Objects.equals(baseline.getChainId(), other.getChainId())) {
                failures.add("consensus:chainId mismatch");
            }
            if (!eqIgnoreCase(baseline.getNetwork(), other.getNetwork())) {
                failures.add("consensus:network mismatch");
            }
            if (!Objects.equals(nullToEmpty(baseline.getMemo()), nullToEmpty(other.getMemo()))) {
                failures.add("consensus:memo mismatch");
            }
            if (baseline.getConfirmations() != other.getConfirmations()) {
                failures.add("consensus:confirmations mismatch");
            }
            if (baseline.getConfirmationStatus() != other.getConfirmationStatus()) {
                failures.add("consensus:confirmationStatus mismatch");
            }
            if (!Objects.equals(baseline.getBlockTimeEpochSeconds(), other.getBlockTimeEpochSeconds())) {
                failures.add("consensus:blockTime mismatch");
            }
            if (!Objects.equals(
                    AddressFormat.normalizeForCompare(baseline.getChain(), baseline.getOwnerAddress()),
                    AddressFormat.normalizeForCompare(other.getChain(), other.getOwnerAddress()))) {
                failures.add("consensus:ownerAddress mismatch");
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

    private record ProviderObservation(
            String providerId,
            String nativeJson,
            boolean passedPolicy,
            ProviderAuditReason reason,
            String detail,
            NormalizedTransaction actual,
            List<String> validationFailures
    ) {
        static ProviderObservation passed(String providerId, String nativeJson, NormalizedTransaction actual) {
            return new ProviderObservation(providerId, nativeJson, true, null, null, actual, List.of());
        }

        static ProviderObservation policyFail(
                String providerId,
                String nativeJson,
                NormalizedTransaction actual,
                List<String> failures
        ) {
            return new ProviderObservation(
                    providerId, nativeJson, false, ProviderAuditReason.POLICY_FAIL,
                    "policy validation failed", actual, failures != null ? failures : List.of()
            );
        }

        static ProviderObservation failed(
                String providerId,
                String nativeJson,
                ProviderAuditReason reason,
                String detail,
                NormalizedTransaction actual
        ) {
            return new ProviderObservation(providerId, nativeJson, false, reason, detail, actual, List.of());
        }
    }

    private record Cluster(List<ProviderObservation> members) {
        static Cluster empty() {
            return new Cluster(List.of());
        }

        int size() {
            return members.size();
        }
    }
}
