package com.txvalidator.model;

public final class ChainSecurityDefaults {

    private ChainSecurityDefaults() {
    }

    public static long minConfirmations(Chain chain) {
        return switch (chain) {
            case BITCOIN -> 6;
            case DOGECOIN -> 40;
            case ETHEREUM -> 12;
            case AVALANCHE -> 3;
            case SOLANA -> 32;
        };
    }

    public static ConfirmationStatus minConfirmationStatus(Chain chain) {
        return switch (chain) {
            case SOLANA -> ConfirmationStatus.FINALIZED;
            case ETHEREUM -> ConfirmationStatus.FINALIZED;
            case BITCOIN, DOGECOIN, AVALANCHE -> ConfirmationStatus.CONFIRMED;
        };
    }

    public static Long mainnetChainId(Chain chain) {
        return switch (chain) {
            case ETHEREUM -> 1L;
            case AVALANCHE -> 43114L;
            default -> null;
        };
    }

    public static String mainnetNetwork(Chain chain) {
        return switch (chain) {
            case BITCOIN, DOGECOIN, SOLANA, ETHEREUM, AVALANCHE -> "mainnet";
        };
    }

    /** Default max age for inbound deposit acceptance (7 days). */
    public static long maxTxAgeSeconds() {
        return 7L * 24 * 60 * 60;
    }
}
