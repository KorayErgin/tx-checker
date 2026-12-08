package com.txvalidator.rpc;

import com.txvalidator.model.Chain;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RpcNetworkTest {

    @Test
    void mapsKnownEvmChainIds() {
        assertEquals("mainnet", RpcNetwork.fromEvmChainId(Chain.ETHEREUM, 1));
        assertEquals("sepolia", RpcNetwork.fromEvmChainId(Chain.ETHEREUM, 11155111));
        assertEquals("mainnet", RpcNetwork.fromEvmChainId(Chain.AVALANCHE, 43114));
        assertEquals("fuji", RpcNetwork.fromEvmChainId(Chain.AVALANCHE, 43113));
        assertNull(RpcNetwork.fromEvmChainId(Chain.ETHEREUM, 99999));
        assertNull(RpcNetwork.fromEvmChainId(Chain.SOLANA, 1));
    }

    @Test
    void infersNetworkFromEndpoint() {
        assertEquals("mainnet", RpcNetwork.inferFromEndpoint("https://api.mainnet-beta.solana.com"));
        assertEquals("devnet", RpcNetwork.inferFromEndpoint("https://api.devnet.solana.com"));
        assertEquals("testnet", RpcNetwork.inferFromEndpoint("https://rpc.ankr.com/avalanche_fuji"));
        assertNull(RpcNetwork.inferFromEndpoint("https://custom-rpc.example"));
        assertNull(RpcNetwork.inferFromEndpoint(null));
    }
}
