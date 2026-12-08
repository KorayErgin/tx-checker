package com.txvalidator.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.txvalidator.model.ExpectedTransaction;
import com.txvalidator.model.NormalizedTransaction;
import com.txvalidator.model.ValidationResult;
import com.txvalidator.parser.NativeTxParser;
import com.txvalidator.parser.NativeTxParserRegistry;
import com.txvalidator.rpc.ChainTxFetcherRegistry;
import com.txvalidator.rpc.JsonRpcClient;
import com.txvalidator.rpc.RpcEndpoints;
import com.txvalidator.validator.TransactionFieldValidator;

/**
 * Entry point: native JSON or live RPC fetch → normalize → validate.
 * Settlement credit must use {@link #multiProvider()}{@code .validateAll} only.
 */
public final class TxValidationService {

    private final NativeTxParserRegistry registry;
    private final TransactionFieldValidator validator;
    private final ObjectMapper objectMapper;
    private final ChainTxFetcherRegistry fetchers;

    public TxValidationService() {
        this(new NativeTxParserRegistry(), new TransactionFieldValidator(), new ObjectMapper(), null);
    }

    public TxValidationService(RpcEndpoints endpoints) {
        JsonRpcClient client = new JsonRpcClient();
        this.registry = new NativeTxParserRegistry();
        this.validator = new TransactionFieldValidator();
        this.objectMapper = client.objectMapper();
        this.fetchers = new ChainTxFetcherRegistry(client, endpoints);
    }

    public TxValidationService(
            NativeTxParserRegistry registry,
            TransactionFieldValidator validator,
            ObjectMapper objectMapper,
            ChainTxFetcherRegistry fetchers
    ) {
        this.registry = registry;
        this.validator = validator;
        this.objectMapper = objectMapper;
        this.fetchers = fetchers;
    }

    public NormalizedTransaction normalize(ExpectedTransaction expected, String nativeJson) {
        try {
            return normalize(expected, objectMapper.readTree(nativeJson));
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid native JSON for " + expected.getChain(), e);
        }
    }

    public NormalizedTransaction normalize(ExpectedTransaction expected, JsonNode nativeJson) {
        NativeTxParser parser = registry.require(expected.getChain());
        JsonNode payload = unwrapJsonRpcResult(nativeJson);
        return parser.parse(payload, com.txvalidator.parser.ParseContext.from(expected));
    }

    /** Fetch via configured RPC and normalize (debug). Not a settlement signal. */
    public NormalizedTransaction fetchAndNormalize(ExpectedTransaction expected) {
        requireFetchers();
        JsonNode nativeJson = fetchers.require(expected.getChain()).fetch(expected.getTxHash());
        return normalize(expected, nativeJson);
    }

    /**
     * Fetches the tx from every YAML-configured provider for the chain.
     * Pass the result into {@code multiProvider().validateAll(...)} for settlement.
     */
    public java.util.List<com.txvalidator.model.ProviderResponse> fetchAllProviderResponses(
            ExpectedTransaction expected
    ) {
        requireFetchers();
        return fetchers.fetchAllProviders(expected.getChain(), expected.getTxHash());
    }

    /**
     * Single-payload policy check for <b>non-custody</b> / unit exploration.
     * Rejects {@code strictSecurity} policies — those require {@code multiProvider().validateAll}.
     */
    public ValidationResult validate(ExpectedTransaction expected, String nativeJson) {
        rejectStrictAsSettlement(expected);
        return validateProviderPayload(expected, nativeJson);
    }

    /**
     * Single-payload policy check for <b>non-custody</b> / unit exploration.
     */
    public ValidationResult validate(ExpectedTransaction expected, JsonNode nativeJson) {
        rejectStrictAsSettlement(expected);
        NormalizedTransaction actual = normalize(expected, nativeJson);
        return validator.validate(expected, actual);
    }

    /**
     * Inspect a custody ({@code strictSecurity}) policy against one payload.
     * Requires explicit {@link SettlementDebug} — never use the result to credit.
     */
    public ValidationResult validateForInspection(
            ExpectedTransaction expected,
            String nativeJson,
            SettlementDebug acknowledgement
    ) {
        requireDebugAck(acknowledgement);
        return validateProviderPayload(expected, nativeJson);
    }

    /**
     * Package API for multi-provider consensus — not a public credit signal.
     */
    ValidationResult validateProviderPayload(ExpectedTransaction expected, String nativeJson) {
        NormalizedTransaction actual = normalize(expected, nativeJson);
        return validator.validate(expected, actual);
    }

    /**
     * @deprecated Single-provider fetch is not custody-safe. Use {@link #multiProvider()}.
     */
    @Deprecated
    public ValidationResult fetchAndValidate(ExpectedTransaction expected) {
        throw new UnsupportedOperationException(
                "Single-provider fetchAndValidate is blocked for settlement. "
                        + "Assemble ≥2 independent ProviderResponse payloads and call multiProvider().validateAll(...).");
    }

    /**
     * Blocked without explicit {@link SettlementDebug} ack — prevents accidental credit on soft API.
     */
    public ValidationResult fetchAndValidateForDebug(ExpectedTransaction expected) {
        throw new UnsupportedOperationException(
                "fetchAndValidateForDebug requires SettlementDebug.ACKNOWLEDGE_NOT_FOR_CREDIT; "
                        + "settlement credit must use multiProvider().validateAll(...).");
    }

    /**
     * Debug-only single-provider validate after fetch. Never use the result to credit.
     */
    public ValidationResult fetchAndValidateForDebug(
            ExpectedTransaction expected,
            SettlementDebug acknowledgement
    ) {
        requireDebugAck(acknowledgement);
        NormalizedTransaction actual = fetchAndNormalize(expected);
        return validator.validate(expected, actual);
    }

    public MultiProviderValidationService multiProvider() {
        return new MultiProviderValidationService(this);
    }

    public MultiProviderValidationService multiProvider(int requiredPasses) {
        return new MultiProviderValidationService(this, requiredPasses, java.math.BigDecimal.ZERO);
    }

    public MultiProviderValidationService multiProvider(com.txvalidator.audit.ProviderAuditLogger auditLogger) {
        return new MultiProviderValidationService(
                this, null, java.math.BigDecimal.ZERO, auditLogger);
    }

    private static void rejectStrictAsSettlement(ExpectedTransaction expected) {
        if (expected != null && expected.isStrictSecurity()) {
            throw new UnsupportedOperationException(
                    "strictSecurity / securityDeposit policies cannot use validate(); "
                            + "settlement requires multiProvider().validateAll(...), "
                            + "inspection requires validateForInspection(..., SettlementDebug.ACKNOWLEDGE_NOT_FOR_CREDIT)");
        }
    }

    private static void requireDebugAck(SettlementDebug acknowledgement) {
        if (acknowledgement != SettlementDebug.ACKNOWLEDGE_NOT_FOR_CREDIT) {
            throw new IllegalArgumentException("SettlementDebug acknowledgement required");
        }
    }

    private void requireFetchers() {
        if (fetchers == null) {
            throw new IllegalStateException(
                    "RPC fetchers not configured. Construct TxValidationService with RpcEndpoints.");
        }
    }

    private static JsonNode unwrapJsonRpcResult(JsonNode node) {
        if (node != null && node.has("result") && !node.get("result").isNull()) {
            return node.get("result");
        }
        return node;
    }
}
