package com.txvalidator.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.txvalidator.model.Chain;

/**
 * Fetches a chain-native transaction JSON payload ready for parsers.
 */
public interface ChainTxFetcher {

    Chain chain();

    /**
     * Returns a combined native JSON object (already unwrapped from JSON-RPC result).
     * May include helper fields such as {@code _latestBlockNumber} / {@code _currentSlot}.
     */
    JsonNode fetch(String txHash);
}
