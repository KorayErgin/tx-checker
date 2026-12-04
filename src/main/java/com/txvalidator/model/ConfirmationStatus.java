package com.txvalidator.model;

/**
 * Cross-chain confirmation semantics.
 * Solana uses processed/confirmed/finalized; UTXO/EVM use confirmation counts.
 */
public enum ConfirmationStatus {
    UNKNOWN,
    UNCONFIRMED,
    PROCESSED,
    CONFIRMED,
    FINALIZED;

    public static ConfirmationStatus fromSolana(String status) {
        if (status == null) {
            return UNKNOWN;
        }
        return switch (status.toLowerCase()) {
            case "processed" -> PROCESSED;
            case "confirmed" -> CONFIRMED;
            case "finalized" -> FINALIZED;
            default -> UNKNOWN;
        };
    }

    public static ConfirmationStatus fromConfirmations(long confirmations, long finalizedThreshold) {
        if (confirmations <= 0) {
            return UNCONFIRMED;
        }
        if (confirmations >= finalizedThreshold) {
            return FINALIZED;
        }
        return CONFIRMED;
    }
}
