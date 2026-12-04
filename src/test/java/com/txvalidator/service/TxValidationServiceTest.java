package com.txvalidator.service;

import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConfirmationStatus;
import com.txvalidator.model.ExpectedTransaction;
import com.txvalidator.model.ValidationResult;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TxValidationServiceTest {

    private final TxValidationService service = new TxValidationService();

    @Test
    void validatesEthereumFromToValueAndConfirmations() {
        String json = """
                {
                  "result": {
                    "hash": "0xabc",
                    "from": "0xAAA",
                    "to": "0xBBB",
                    "value": "0xde0b6b3a7640000",
                    "blockNumber": "0x64",
                    "status": "0x1",
                    "_latestBlockNumber": "0x70"
                  }
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.ETHEREUM, "0xabc")
                .from("0xaaa")
                .to("0xbbb")
                .value("1")
                .minConfirmations(12)
                .expectSuccess(true)
                .build();

        ValidationResult result = service.validate(expected, json);
        assertTrue(result.isValid());
        assertEquals(13, result.getActual().getConfirmations());
        assertEquals(AssetType.NATIVE, result.getActual().getAssetType());
    }

    @Test
    void validatesErc20TransferCalldata() {
        String input = "0xa9059cbb"
                + "00000000000000000000000000000000000000000000000000000000000000bb"
                + "00000000000000000000000000000000000000000000000000000000000f4240";

        String json = """
                {
                  "hash": "0xerc20",
                  "from": "0xAAAA",
                  "to": "0xToken",
                  "value": "0x0",
                  "input": "%s",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "0x70",
                  "_tokenDecimals": 6
                }
                """.formatted(input);

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.ETHEREUM, "0xerc20")
                .from("0xaaaa")
                .to("0x00000000000000000000000000000000000000bb")
                .value("1")
                .assetType(AssetType.TOKEN)
                .tokenAddress("0xToken")
                .build();

        ValidationResult result = service.validate(expected, json);
        assertTrue(result.isValid(), () -> result.getFailures().toString());
        assertEquals(AssetType.TOKEN, result.getActual().getAssetType());
        assertEquals("0xToken", result.getActual().getTokenAddress());
    }

    @Test
    void failsWhenSolanaDestinationMismatch() {
        String json = """
                {
                  "signature": "sig",
                  "confirmationStatus": "confirmed",
                  "meta": { "err": null },
                  "transaction": {
                    "message": {
                      "accountKeys": [{ "pubkey": "A", "signer": true }],
                      "instructions": [{
                        "parsed": {
                          "type": "transfer",
                          "info": { "source": "A", "destination": "B", "lamports": 1000 }
                        }
                      }]
                    }
                  }
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.SOLANA, "sig")
                .to("C")
                .minConfirmationStatus(ConfirmationStatus.CONFIRMED)
                .build();

        ValidationResult result = service.validate(expected, json);
        assertFalse(result.isValid());
        assertTrue(result.getFailures().stream().anyMatch(f -> f.startsWith("to:")));
    }

    @Test
    void validatesSplTransferChecked() {
        String json = """
                {
                  "signature": "spl1",
                  "confirmationStatus": "finalized",
                  "meta": { "err": null },
                  "transaction": {
                    "message": {
                      "accountKeys": [{ "pubkey": "Owner", "signer": true }],
                      "instructions": [{
                        "parsed": {
                          "type": "transferChecked",
                          "info": {
                            "authority": "Owner",
                            "destination": "DestAta",
                            "mint": "MintX",
                            "tokenAmount": { "amount": "1000", "decimals": 3 }
                          }
                        }
                      }]
                    }
                  }
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.SOLANA, "spl1")
                .from("Owner")
                .to("DestAta")
                .value("1")
                .assetType(AssetType.TOKEN)
                .tokenAddress("MintX")
                .build();

        ValidationResult result = service.validate(expected, json);
        assertTrue(result.isValid(), () -> result.getFailures().toString());
    }

    @Test
    void validatesBitcoinConfirmations() {
        String json = """
                {
                  "txid": "t1",
                  "confirmations": 2,
                  "vin": [{ "address": "from1" }],
                  "vout": [{ "value": 1.0, "scriptPubKey": { "address": "to1" } }]
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.BITCOIN, "t1")
                .from("from1")
                .to("to1")
                .value("1")
                .minConfirmations(3)
                .build();

        ValidationResult result = service.validate(expected, json);
        assertFalse(result.isValid());
        assertTrue(result.getFailures().stream().anyMatch(f -> f.startsWith("confirmations:")));
    }
}
