package com.txvalidator.model;

public final class ChainSecurityDefaults {

    private ChainSecurityDefaults() {
    }

    public static long minConfirmations(Chain chain) {
        return switch (chain) {
            case BITCOIN -> 3;
            case DOGECOIN -> 40;
            case ETHEREUM -> 12;
            case AVALANCHE -> 1;
            case SOLANA -> 32;
        };
    }

    public static ConfirmationStatus minConfirmationStatus(Chain chain) {
        return switch (chain) {
            case SOLANA -> ConfirmationStatus.FINALIZED;
            case BITCOIN, DOGECOIN, ETHEREUM, AVALANCHE -> ConfirmationStatus.CONFIRMED;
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
}
