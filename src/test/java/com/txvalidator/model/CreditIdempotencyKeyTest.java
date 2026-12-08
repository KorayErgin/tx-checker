package com.txvalidator.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreditIdempotencyKeyTest {

    @Test
    void buildsNativeKeyFromObservedDepositMatchingPolicy() {
        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xAbC")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        NormalizedTransaction actual = NormalizedTransaction.builder(Chain.ETHEREUM, "0xAbC")
                .to("0x2222222222222222222222222222222222222222")
                .value(new BigDecimal("1"))
                .assetSymbol("ETH")
                .assetType(AssetType.NATIVE)
                .build();

        CreditIdempotencyKey key = CreditIdempotencyKey.from(expected, actual);
        assertEquals("ETHEREUM|0xabc|0x2222222222222222222222222222222222222222|native:ETH", key.asKey());
    }

    @Test
    void buildsTokenKeyPreferringOwnerWhenPolicyMatches() {
        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.SOLANA, "sig1")
                .assetType(AssetType.TOKEN)
                .allowDepositAddress("Deposit11111111111111111111111111111")
                .allowTokenAddress("MintX11111111111111111111111111111111")
                .tokenDecimals(6)
                .value("1")
                .build();

        NormalizedTransaction actual = NormalizedTransaction.builder(Chain.SOLANA, "sig1")
                .to("DestAta111111111111111111111111111111")
                .ownerAddress("Deposit11111111111111111111111111111")
                .value(new BigDecimal("1"))
                .assetType(AssetType.TOKEN)
                .tokenAddress("MintX11111111111111111111111111111111")
                .build();

        CreditIdempotencyKey key = CreditIdempotencyKey.from(expected, actual);
        assertTrue(key.asKey().startsWith("SOLANA|sig1|Deposit11111111111111111111111111111|token:"));
        assertTrue(key.getAssetKey().contains("MintX"));
    }

    @Test
    void rejectsAllowlistOnlyFallbackWithoutObservedMatch() {
        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0x1")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        NormalizedTransaction actual = NormalizedTransaction.builder(Chain.ETHEREUM, "0x1")
                .to("0x3333333333333333333333333333333333333333")
                .value(new BigDecimal("1"))
                .assetSymbol("ETH")
                .assetType(AssetType.NATIVE)
                .build();

        assertThrows(IllegalArgumentException.class, () -> CreditIdempotencyKey.from(expected, actual));
    }

    @Test
    void equalityIgnoresTxHashCase() {
        CreditIdempotencyKey a = new CreditIdempotencyKey(
                Chain.ETHEREUM, "0xABC", "0xdep", "native:ETH");
        CreditIdempotencyKey b = new CreditIdempotencyKey(
                Chain.ETHEREUM, "0xabc", "0xdep", "native:ETH");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, new CreditIdempotencyKey(Chain.ETHEREUM, "0xabc", "0xother", "native:ETH"));
    }
}
