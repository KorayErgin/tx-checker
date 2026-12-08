package com.txvalidator.service;

import com.txvalidator.audit.CollectingProviderAuditLogger;
import com.txvalidator.audit.ProviderAuditEvent;
import com.txvalidator.audit.ProviderAuditReason;
import com.txvalidator.audit.ValidationErrorCode;
import com.txvalidator.model.CreditIdempotencyKey;
import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConsensusValidationResult;
import com.txvalidator.model.ExpectedTransaction;
import com.txvalidator.model.ProviderResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiProviderValidationServiceTest {

    private final TxValidationService service = new TxValidationService();
    private final CollectingProviderAuditLogger auditLogger = new CollectingProviderAuditLogger();
    private MultiProviderValidationService multi;

    @BeforeEach
    void setUp() {
        auditLogger.clear();
        multi = new MultiProviderValidationService(
                service, null, BigDecimal.ZERO, auditLogger
        );
    }

    @Test
    void acceptsUnanimousThreeOfThree() {
        String okJson = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        ConsensusValidationResult result = multi.validateAll(expected, List.of(
                new ProviderResponse("alchemy", okJson),
                new ProviderResponse("infura", okJson),
                new ProviderResponse("quicknode", okJson)
        ));

        assertTrue(result.isQuorumMet(), () -> result.toString());
        assertEquals("3/3", result.getScore());
        assertEquals(2, result.getRequiredPasses());
        assertTrue(result.getAuditEvents().stream()
                .anyMatch(e -> e.getReason() == ProviderAuditReason.CONSENSUS_ACCEPT));
    }

    @Test
    void acceptsMajorityTwoOfThreeWhenOneProviderFailsPolicy() {
        String ok = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");
        String bad = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0x6f05b59d3b20000", "0x70");

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .assetType(AssetType.NATIVE)
                .to("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        ConsensusValidationResult result = multi.validateAll(expected, List.of(
                new ProviderResponse("p1", ok),
                new ProviderResponse("p2", ok),
                new ProviderResponse("p3", bad)
        ));

        assertTrue(result.isQuorumMet(), () -> result.toString());
        assertEquals("2/3", result.getScore());
        assertEquals(1, result.getAuditEvents().stream()
                .filter(e -> e.getReason() == ProviderAuditReason.POLICY_FAIL).count());
        ProviderAuditEvent audit = result.getAuditEvents().stream()
                .filter(e -> e.getReason() == ProviderAuditReason.POLICY_FAIL).findFirst().orElseThrow();
        assertEquals("p3", audit.getProviderId());
        assertTrue(audit.getNativeJson().contains("0x6f05b59d3b20000"));
    }

    @Test
    void acceptsMajorityWhenTwoProvidersAgreeOnRecipient() {
        String a = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");
        String b = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x3333333333333333333333333333333333333333", "0xde0b6b3a7640000", "0x70");

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        ConsensusValidationResult result = multi.validateAll(expected, List.of(
                new ProviderResponse("p1", a),
                new ProviderResponse("p2", a),
                new ProviderResponse("p3", b)
        ));

        assertTrue(result.isQuorumMet(), () -> result.toString());
        assertEquals("2/3", result.getScore());
        assertEquals(
                "0x2222222222222222222222222222222222222222",
                result.getAgreedSnapshot().getTo().toLowerCase()
        );
        assertTrue(result.getAuditEvents().stream()
                .anyMatch(e -> e.getReason() == ProviderAuditReason.POLICY_FAIL
                        && "p3".equals(e.getProviderId())));
    }

    @Test
    void rejectsFewerThanTwoProviders() {
        String ok = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        InsufficientProvidersException ex = assertThrows(
                InsufficientProvidersException.class,
                () -> multi.validateAll(expected, List.of(new ProviderResponse("only", ok)), "corr-n1")
        );
        assertEquals(1, ex.getProviderCount());
        assertEquals(ValidationErrorCode.INSUFFICIENT_PROVIDERS, ex.getErrorCode());
        assertEquals(1, ex.getAuditEvents().size());
        assertEquals(ProviderAuditReason.INSUFFICIENT_PROVIDERS, ex.getAuditEvents().get(0).getReason());
        assertEquals("corr-n1", ex.getAuditEvents().get(0).getCorrelationId());
        assertEquals(Chain.ETHEREUM, ex.getAuditEvents().get(0).getChain());
        assertTrue(auditLogger.getEvents().stream()
                .anyMatch(e -> e.getReason() == ProviderAuditReason.INSUFFICIENT_PROVIDERS));
    }

    @Test
    void recordsCreditCasOutcomeForErrorReporting() {
        String okJson = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        ConsensusValidationResult result = multi.validateAll(expected, List.of(
                new ProviderResponse("alchemy", okJson),
                new ProviderResponse("infura", okJson),
                new ProviderResponse("quicknode", okJson)
        ), "corr-credit");

        CreditIdempotencyKey key = CreditIdempotencyKey.from(expected, result.getAgreedSnapshot());
        ProviderAuditEvent applied = multi.recordCreditCas(expected, key, true, "corr-credit");
        ProviderAuditEvent dup = multi.recordCreditCas(expected, key, false, "corr-credit");

        assertEquals(ValidationErrorCode.CREDIT_CAS_APPLIED, applied.getErrorCode());
        assertEquals(ValidationErrorCode.CREDIT_CAS_DUPLICATE, dup.getErrorCode());
        assertEquals(key.asKey(), applied.getCreditIdempotencyKey());
        assertTrue(result.getAuditEvents().stream()
                .anyMatch(e -> e.getReason() == ProviderAuditReason.CONSENSUS_ACCEPT
                        && e.getCreditIdempotencyKey() != null));
    }

    @Test
    void failsWhenNoMajorityClusterExists() {
        String a = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");
        String b = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x3333333333333333333333333333333333333333", "0xde0b6b3a7640000", "0x70");
        String c = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x4444444444444444444444444444444444444444", "0xde0b6b3a7640000", "0x70");

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        List<ProviderResponse> responses = List.of(
                new ProviderResponse("p1", a),
                new ProviderResponse("p2", b),
                new ProviderResponse("p3", c)
        );

        QuorumNotMetException ex = assertThrows(
                QuorumNotMetException.class,
                () -> multi.validateAll(expected, responses)
        );
        ConsensusValidationResult result = ex.getResult();
        assertFalse(result.isQuorumMet());
        assertEquals("1/3", result.getScore());
        assertTrue(result.getAuditEvents().stream()
                .anyMatch(e -> e.getReason() == ProviderAuditReason.CONSENSUS_REJECT));
    }

    @Test
    void rejectsDuplicateProviderIds() {
        String ok = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        QuorumNotMetException ex = assertThrows(
                QuorumNotMetException.class,
                () -> multi.validateAll(expected, List.of(
                        new ProviderResponse("same", ok),
                        new ProviderResponse("same", ok)
                ))
        );
        ConsensusValidationResult result = ex.getResult();
        assertFalse(result.isQuorumMet());
        assertTrue(result.getConsensusFailures().stream().anyMatch(f -> f.contains("duplicate")));
    }

    @Test
    void acceptsUnanimousTwoOfTwo() {
        String ok = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        ConsensusValidationResult result = multi.validateAll(expected, List.of(
                new ProviderResponse("p1", ok),
                new ProviderResponse("p2", ok)
        ));

        assertTrue(result.isQuorumMet());
        assertEquals("2/2", result.getScore());
        assertEquals(2, result.getRequiredPasses());
    }

    @Test
    void auditsEmptyAndParseErrorsThenRejectsQuorum() {
        String ok = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        QuorumNotMetException ex = assertThrows(
                QuorumNotMetException.class,
                () -> multi.validateAll(expected, List.of(
                        new ProviderResponse("ok", ok),
                        new ProviderResponse("empty", "  "),
                        new ProviderResponse("bad", "{not-json")
                ), "corr-parse")
        );

        assertTrue(ex.getAuditEvents().stream()
                .anyMatch(e -> e.getReason() == ProviderAuditReason.MISSING_OR_EMPTY));
        assertTrue(ex.getAuditEvents().stream()
                .anyMatch(e -> e.getReason() == ProviderAuditReason.PARSE_OR_RUNTIME_ERROR));
        assertTrue(ex.getAuditEvents().stream()
                .anyMatch(e -> e.getReason() == ProviderAuditReason.CONSENSUS_REJECT
                        && "corr-parse".equals(e.getCorrelationId())));
        assertEquals(ValidationErrorCode.QUORUM_NOT_MET, ex.getErrorCode());
    }

    @Test
    void validatesTokenAllowlistWithTransferLogs() {
        String logTo = "0000000000000000000000002222222222222222222222222222222222222222";
        String logFrom = "0000000000000000000000001111111111111111111111111111111111111111";
        String amount = "00000000000000000000000000000000000000000000000000000000000f4240";

        String json = """
                {
                  "hash": "0xerc20",
                  "from": "0x1111111111111111111111111111111111111111",
                  "to": "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48",
                  "value": "0x0",
                  "input": "0x",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "0x70",
                  "_tokenDecimals": 6,
                  "_chainId": 1,
                  "_network": "mainnet",
                  "_blockTime": %d,
                  "logs": [{
                    "address": "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48",
                    "topics": [
                      "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef",
                      "0x%s",
                      "0x%s"
                    ],
                    "data": "0x%s"
                  }]
                }
                """.formatted(Instant.now().getEpochSecond(), logFrom, logTo, amount);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xerc20")
                .assetType(AssetType.TOKEN)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .allowTokenAddress("0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48")
                .tokenDecimals(6)
                .build();

        ConsensusValidationResult result = multi.validateAll(expected, List.of(
                new ProviderResponse("p1", json),
                new ProviderResponse("p2", json),
                new ProviderResponse("p3", json)
        ));

        assertTrue(result.isQuorumMet(), () -> result.toString());
    }

    private static String ethJson(String hash, String from, String to, String value, String latest) {
        return """
                {
                  "hash": "%s",
                  "from": "%s",
                  "to": "%s",
                  "value": "%s",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "%s",
                  "_chainId": 1,
                  "_network": "mainnet",
                  "_blockTime": %d
                }
                """.formatted(hash, from, to, value, latest, Instant.now().getEpochSecond());
    }
}
