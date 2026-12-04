package com.txvalidator.model;

/**
 * How expected value is compared to on-chain value.
 * {@link #AT_LEAST} is preferred for deposit credit safety (partial underpay rejected).
 */
public enum AmountMatchMode {
    EXACT,
    AT_LEAST
}
