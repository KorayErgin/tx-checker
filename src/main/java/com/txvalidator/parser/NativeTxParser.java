package com.txvalidator.parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.txvalidator.model.Chain;
import com.txvalidator.model.NormalizedTransaction;

/**
 * Parses a chain-native JSON response into {@link NormalizedTransaction}.
 */
public interface NativeTxParser {

    Chain chain();

    /**
     * @param nativeJson raw node from the chain's typical get-tx API response
     *                   (already the "result" object when wrapped in JSON-RPC)
     */
    default NormalizedTransaction parse(JsonNode nativeJson) {
        return parse(nativeJson, ParseContext.empty());
    }

    NormalizedTransaction parse(JsonNode nativeJson, ParseContext context);
}
