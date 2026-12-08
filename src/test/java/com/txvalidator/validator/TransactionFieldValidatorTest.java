package com.txvalidator.validator;

import com.txvalidator.model.AmountMatchMode;
import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ExpectedTransaction;
import com.txvalidator.model.NormalizedTransaction;
import com.txvalidator.model.ValidationResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionFieldValidatorTest {

    @Test
    void exactAmountRejectsOverpay() {
        TransactionFieldValidator validator = new TransactionFieldValidator(BigDecimal.ZERO);
        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.ETHEREUM, "0x1")
                .value("1")
                .amountMatchMode(AmountMatchMode.EXACT)
                .build();
        NormalizedTransaction actual = baseEth().value(new BigDecimal("1.1")).build();

        ValidationResult result = validator.validate(expected, actual);
        assertFalse(result.isValid());
        assertTrue(result.getFailures().stream().anyMatch(f -> f.startsWith("value:")));
    }

    @Test
    void atLeastAmountAcceptsOverpay() {
        TransactionFieldValidator validator = new TransactionFieldValidator(BigDecimal.ZERO);
        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.ETHEREUM, "0x1")
                .value("1")
                .amountMatchMode(AmountMatchMode.AT_LEAST)
                .build();
        NormalizedTransaction actual = baseEth().value(new BigDecimal("1.1")).build();

        assertTrue(validator.validate(expected, actual).isValid());
    }

    @Test
    void rejectsStaleBlockTimeAgainstMaxAge() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        TransactionFieldValidator validator = new TransactionFieldValidator(BigDecimal.ZERO, () -> now);
        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.ETHEREUM, "0x1")
                .value("1")
                .maxTxAgeSeconds(60L)
                .build();
        NormalizedTransaction actual = baseEth()
                .value(BigDecimal.ONE)
                .blockTimeEpochSeconds(now.getEpochSecond() - 120)
                .build();

        ValidationResult result = validator.validate(expected, actual);
        assertFalse(result.isValid());
        assertTrue(result.getFailures().stream().anyMatch(f -> f.startsWith("txAge:")));
    }

    @Test
    void rejectsMemoMismatch() {
        TransactionFieldValidator validator = new TransactionFieldValidator();
        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.ETHEREUM, "0x1")
                .value("1")
                .memo("invoice-9")
                .build();
        NormalizedTransaction actual = baseEth().value(BigDecimal.ONE).memo("other").build();

        ValidationResult result = validator.validate(expected, actual);
        assertFalse(result.isValid());
        assertTrue(result.getFailures().stream().anyMatch(f -> f.startsWith("memo:")));
    }

    @Test
    void rejectsChainIdMismatch() {
        TransactionFieldValidator validator = new TransactionFieldValidator();
        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.ETHEREUM, "0x1")
                .value("1")
                .chainId(1L)
                .build();
        NormalizedTransaction actual = baseEth().value(BigDecimal.ONE).chainId(5L).build();

        ValidationResult result = validator.validate(expected, actual);
        assertFalse(result.isValid());
        assertTrue(result.getFailures().stream().anyMatch(f -> f.startsWith("chainId:")));
    }

    private static NormalizedTransaction.Builder baseEth() {
        return NormalizedTransaction.builder(Chain.ETHEREUM, "0x1")
                .from("0x1111111111111111111111111111111111111111")
                .to("0x2222222222222222222222222222222222222222")
                .assetSymbol("ETH")
                .assetType(AssetType.NATIVE)
                .success(true);
    }
}
