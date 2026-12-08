package com.txvalidator.rpc;

import com.txvalidator.model.Chain;

import java.util.Locale;

/**
 * Resolves network labels from chainId / endpoint — never invents mainnet blindly.
 */
public final class RpcNetwork {

    private RpcNetwork() {
    }

    public static String fromEvmChainId(Chain chain, long chainId) {
        return switch (chain) {
            case ETHEREUM -> switch ((int) chainId) {
                case 1 -> "mainnet";
                case 5 -> "goerli";
                case 11155111 -> "sepolia";
                default -> null;
            };
            case AVALANCHE -> switch ((int) chainId) {
                case 43114 -> "mainnet";
                case 43113 -> "fuji";
                default -> null;
            };
            default -> null;
        };
    }

    /**
     * Infer network from RPC URL host/path. Returns null when ambiguous.
     */
    public static String inferFromEndpoint(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) {
            return null;
        }
        String e = endpoint.toLowerCase(Locale.ROOT);
        if (e.contains("devnet")) {
            return "devnet";
        }
        if (e.contains("testnet") || e.contains("fuji") || e.contains("sepolia") || e.contains("goerli")) {
            return "testnet";
        }
        if (e.contains("mainnet")) {
            return "mainnet";
        }
        return null;
    }
}
