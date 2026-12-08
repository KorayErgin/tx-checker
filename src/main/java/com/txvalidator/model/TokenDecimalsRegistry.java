package com.txvalidator.model;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Trusted token decimals registry. Custody credit must use this — never provider-supplied decimals.
 */
public final class TokenDecimalsRegistry {

    private final Map<String, Integer> decimalsByTokenKey = new ConcurrentHashMap<>();

    public TokenDecimalsRegistry register(Chain chain, String tokenAddress, int decimals) {
        if (decimals < 0 || decimals > 36) {
            throw new IllegalArgumentException("invalid decimals: " + decimals);
        }
        decimalsByTokenKey.put(key(chain, tokenAddress), decimals);
        return this;
    }

    public Integer find(Chain chain, String tokenAddress) {
        if (tokenAddress == null) {
            return null;
        }
        return decimalsByTokenKey.get(key(chain, tokenAddress));
    }

    public int require(Chain chain, String tokenAddress) {
        Integer decimals = find(chain, tokenAddress);
        if (decimals == null) {
            throw new IllegalArgumentException(
                    "token decimals not registered for " + chain + ":" + tokenAddress);
        }
        return decimals;
    }

    private static String key(Chain chain, String tokenAddress) {
        return Objects.requireNonNull(chain).name() + "|"
                + Objects.requireNonNull(tokenAddress).trim().toLowerCase();
    }
}
