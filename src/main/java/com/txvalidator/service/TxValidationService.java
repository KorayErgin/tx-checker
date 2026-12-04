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
        return parser.parse(payload);
    }

    /** Fetch via configured RPC and normalize. */
    public NormalizedTransaction fetchAndNormalize(ExpectedTransaction expected) {
        requireFetchers();
        JsonNode nativeJson = fetchers.require(expected.getChain()).fetch(expected.getTxHash());
        return normalize(expected, nativeJson);
    }

    public ValidationResult validate(ExpectedTransaction expected, String nativeJson) {
        NormalizedTransaction actual = normalize(expected, nativeJson);
        return validator.validate(expected, actual);
    }

    public ValidationResult validate(ExpectedTransaction expected, JsonNode nativeJson) {
        NormalizedTransaction actual = normalize(expected, nativeJson);
        return validator.validate(expected, actual);
    }

    /** Fetch via RPC then validate expected fields. */
    public ValidationResult fetchAndValidate(ExpectedTransaction expected) {
        NormalizedTransaction actual = fetchAndNormalize(expected);
        return validator.validate(expected, actual);
    }

    public MultiProviderValidationService multiProvider() {
        return new MultiProviderValidationService(this);
    }

    public MultiProviderValidationService multiProvider(int requiredPasses) {
        return new MultiProviderValidationService(this, requiredPasses, new java.math.BigDecimal("0.00000001"));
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
