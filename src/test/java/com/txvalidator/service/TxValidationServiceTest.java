package com.txvalidator.service;

import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConfirmationStatus;
import com.txvalidator.model.ExpectedTransaction;
import com.txvalidator.model.ValidationResult;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TxValidationServiceTest {

    private final TxValidationService service = new TxValidationService();

    private ValidationResult check(ExpectedTransaction expected, String json) {
        if (expected.isStrictSecurity()) {
            return service.validateForInspection(
                    expected, json, SettlementDebug.ACKNOWLEDGE_NOT_FOR_CREDIT);
        }
        return service.validate(expected, json);
    }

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

        ValidationResult result = check(expected, json);
        assertTrue(result.isValid());
        assertEquals(13, result.getActual().getConfirmations());
        assertEquals(AssetType.NATIVE, result.getActual().getAssetType());
    }

    @Test
    void nativeIntentIgnoresIncidentalTransferLogs() {
        long now = Instant.now().getEpochSecond();
        String logTo = "0000000000000000000000002222222222222222222222222222222222222222";
        String logFrom = "0000000000000000000000001111111111111111111111111111111111111111";
        String amount = "00000000000000000000000000000000000000000000000000000000000f4240";
        String json = """
                {
                  "hash": "0xnative-with-logs",
                  "from": "0x1111111111111111111111111111111111111111",
                  "to": "0x2222222222222222222222222222222222222222",
                  "value": "0xde0b6b3a7640000",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "0x70",
                  "_chainId": 1,
                  "_network": "mainnet",
                  "_blockTime": %d,
                  "logs": [{
                    "address": "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48",
                    "topics": [
                      "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef",
                      "0x%s",
                      "0x%s"
                    ],
                    "data": "0x%s"
                  }]
                }
                """.formatted(now, logFrom, logTo, amount);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xnative-with-logs")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        ValidationResult result = check(expected, json);
        assertTrue(result.isValid(), () -> result.getFailures().toString());
        assertEquals(AssetType.NATIVE, result.getActual().getAssetType());
        assertEquals(0, new java.math.BigDecimal("1").compareTo(result.getActual().getValue()));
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

        ValidationResult result = check(expected, json);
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

        ValidationResult result = check(expected, json);
        assertFalse(result.isValid());
        assertTrue(result.getFailures().stream().anyMatch(f -> f.startsWith("to:")));
    }

    @Test
    void validatesSplTransferCheckedAgainstAtaOwner() {
        String json = """
                {
                  "signature": "spl1",
                  "confirmationStatus": "finalized",
                  "_network": "mainnet",
                  "meta": {
                    "err": null,
                    "postTokenBalances": [{
                      "accountIndex": 1,
                      "mint": "MintX",
                      "owner": "DepositWallet"
                    }]
                  },
                  "transaction": {
                    "message": {
                      "accountKeys": [
                        { "pubkey": "Sender", "signer": true },
                        { "pubkey": "DestAta", "signer": false }
                      ],
                      "instructions": [{
                        "parsed": {
                          "type": "transferChecked",
                          "info": {
                            "authority": "Sender",
                            "destination": "DestAta",
                            "mint": "MintX",
                            "tokenAmount": { "amount": "1000", "decimals": 9 }
                          }
                        }
                      }]
                    }
                  }
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.SOLANA, "spl1")
                .from("Sender")
                .to("DepositWallet")
                .value("1")
                .assetType(AssetType.TOKEN)
                .tokenAddress("MintX")
                .tokenDecimals(3)
                .build();

        ValidationResult result = check(expected, json);
        assertTrue(result.isValid(), () -> result.getFailures().toString());
        assertEquals("DepositWallet", result.getActual().getOwnerAddress());
        assertEquals("DestAta", result.getActual().getTo());
    }

    @Test
    void ignoresForgedTokenAccountOwnersInjection() {
        String json = """
                {
                  "signature": "spl-forge",
                  "confirmationStatus": "finalized",
                  "_network": "mainnet",
                  "_tokenAccountOwners": { "DestAta": "DepositWallet" },
                  "meta": {
                    "err": null,
                    "postTokenBalances": [{
                      "accountIndex": 1,
                      "mint": "MintX",
                      "owner": "AttackerWallet"
                    }]
                  },
                  "transaction": {
                    "message": {
                      "accountKeys": [
                        { "pubkey": "Sender", "signer": true },
                        { "pubkey": "DestAta", "signer": false }
                      ],
                      "instructions": [{
                        "parsed": {
                          "type": "transferChecked",
                          "info": {
                            "authority": "Sender",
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

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.SOLANA, "spl-forge")
                .assetType(AssetType.TOKEN)
                .allowDepositAddress("DepositWallet")
                .allowTokenAddress("MintX")
                .tokenDecimals(3)
                .value("1")
                .build();

        assertThrows(IllegalArgumentException.class, () -> check(expected, json));
    }

    @Test
    void sumsMultipleSolanaNativeLegsToSameDestination() {
        long now = Instant.now().getEpochSecond();
        String from = "Sender1111111111111111111111111111111";
        String to = "Deposit11111111111111111111111111111";
        String json = """
                {
                  "signature": "sig-multi",
                  "confirmationStatus": "finalized",
                  "_network": "mainnet",
                  "_blockTime": %d,
                  "slot": 100,
                  "_currentSlot": 140,
                  "meta": { "err": null },
                  "transaction": {
                    "message": {
                      "accountKeys": [{ "pubkey": "%s", "signer": true }],
                      "instructions": [
                        {
                          "parsed": {
                            "type": "transfer",
                            "info": { "source": "%s", "destination": "%s", "lamports": 400000000 }
                          }
                        },
                        {
                          "parsed": {
                            "type": "transfer",
                            "info": { "source": "%s", "destination": "%s", "lamports": 600000000 }
                          }
                        }
                      ]
                    }
                  }
                }
                """.formatted(now, from, from, to, from, to);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.SOLANA, "sig-multi")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress(to)
                .value("1")
                .build();

        ValidationResult result = check(expected, json);
        assertTrue(result.isValid(), () -> result.getFailures().toString());
        assertEquals(0, new java.math.BigDecimal("1").compareTo(result.getActual().getValue()));
    }

    @Test
    void sumsMultipleSplLegsSameMintAndAta() {
        long now = Instant.now().getEpochSecond();
        String sender = "Sender1111111111111111111111111111111";
        String ata = "DestAta111111111111111111111111111111";
        String owner = "Deposit11111111111111111111111111111";
        String mint = "MintX11111111111111111111111111111111";
        String json = """
                {
                  "signature": "spl-multi",
                  "confirmationStatus": "finalized",
                  "_network": "mainnet",
                  "_blockTime": %d,
                  "meta": {
                    "err": null,
                    "postTokenBalances": [{
                      "accountIndex": 1,
                      "mint": "%s",
                      "owner": "%s"
                    }]
                  },
                  "transaction": {
                    "message": {
                      "accountKeys": [
                        { "pubkey": "%s", "signer": true },
                        { "pubkey": "%s", "signer": false }
                      ],
                      "instructions": [
                        {
                          "parsed": {
                            "type": "transferChecked",
                            "info": {
                              "authority": "%s",
                              "destination": "%s",
                              "mint": "%s",
                              "tokenAmount": { "amount": "400", "decimals": 3 }
                            }
                          }
                        },
                        {
                          "parsed": {
                            "type": "transferChecked",
                            "info": {
                              "authority": "%s",
                              "destination": "%s",
                              "mint": "%s",
                              "tokenAmount": { "amount": "600", "decimals": 3 }
                            }
                          }
                        }
                      ]
                    }
                  }
                }
                """.formatted(now, mint, owner, sender, ata, sender, ata, mint, sender, ata, mint);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.SOLANA, "spl-multi")
                .assetType(AssetType.TOKEN)
                .allowDepositAddress(owner)
                .allowTokenAddress(mint)
                .tokenDecimals(3)
                .value("1")
                .build();

        ValidationResult result = check(expected, json);
        assertTrue(result.isValid(), () -> result.getFailures().toString());
        assertEquals(0, new java.math.BigDecimal("1").compareTo(result.getActual().getValue()));
    }

    @Test
    void solanaConfirmationsAreSlotDeltaOnlyNotInventedFromFinalized() {
        String json = """
                {
                  "signature": "sig-slots",
                  "confirmationStatus": "finalized",
                  "_network": "mainnet",
                  "slot": 100,
                  "_currentSlot": 105,
                  "meta": { "err": null },
                  "transaction": {
                    "message": {
                      "accountKeys": [{ "pubkey": "A", "signer": true }],
                      "instructions": [{
                        "parsed": {
                          "type": "transfer",
                          "info": { "source": "A", "destination": "B", "lamports": 1000000000 }
                        }
                      }]
                    }
                  }
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.SOLANA, "sig-slots")
                .to("B")
                .value("1")
                .minConfirmationStatus(ConfirmationStatus.FINALIZED)
                .build();

        ValidationResult result = check(expected, json);
        assertTrue(result.isValid(), () -> result.getFailures().toString());
        assertEquals(5, result.getActual().getConfirmations());
    }

    @Test
    void rejectsSplWhenAuthorityIsDepositButAtaOwnerIsNot() {
        String json = """
                {
                  "signature": "spl-bad",
                  "confirmationStatus": "finalized",
                  "_network": "mainnet",
                  "meta": {
                    "err": null,
                    "postTokenBalances": [{
                      "accountIndex": 1,
                      "mint": "MintX",
                      "owner": "AttackerWallet"
                    }]
                  },
                  "transaction": {
                    "message": {
                      "accountKeys": [
                        { "pubkey": "DepositWallet", "signer": true },
                        { "pubkey": "AttackerAta", "signer": false }
                      ],
                      "instructions": [{
                        "parsed": {
                          "type": "transferChecked",
                          "info": {
                            "authority": "DepositWallet",
                            "destination": "AttackerAta",
                            "mint": "MintX",
                            "tokenAmount": { "amount": "1000", "decimals": 3 }
                          }
                        }
                      }]
                    }
                  }
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.SOLANA, "spl-bad")
                .assetType(AssetType.TOKEN)
                .allowDepositAddress("DepositWallet")
                .allowTokenAddress("MintX")
                .tokenDecimals(3)
                .value("1")
                .build();

        // Fail-closed: transfer authority must not count as deposit owner
        assertThrows(IllegalArgumentException.class, () -> check(expected, json));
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

        ValidationResult result = check(expected, json);
        assertFalse(result.isValid());
        assertTrue(result.getFailures().stream().anyMatch(f -> f.startsWith("confirmations:")));
    }

    @Test
    void rejectsBitcoinZeroConfWhenRbfUnknownString() {
        String json = """
                {
                  "txid": "t-rbf",
                  "confirmations": 0,
                  "bip125-replaceable": "unknown",
                  "_network": "mainnet",
                  "vin": [{ "address": "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh" }],
                  "vout": [{ "value": 1.0, "scriptPubKey": { "address": "bc1qar0srrr7xfkvy5l643lydnw9re59gjvdpy6n7h" } }]
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.BITCOIN, "t-rbf")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("bc1qar0srrr7xfkvy5l643lydnw9re59gjvdpy6n7h")
                .value("1")
                .build();

        assertThrows(IllegalArgumentException.class, () -> check(expected, json));
    }

    @Test
    void allowsBitcoinZeroConfOnlyWhenRbfExplicitlyNo() {
        long now = Instant.now().getEpochSecond();
        String deposit = "bc1qar0srrr7xfkvy5l643lydnw9re59gjvdpy6n7h";
        String json = """
                {
                  "txid": "t-norbf",
                  "confirmations": 0,
                  "bip125-replaceable": "no",
                  "_network": "mainnet",
                  "_blockTime": %d,
                  "vin": [{ "address": "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh" }],
                  "vout": [{ "value": 1.0, "scriptPubKey": { "address": "%s" } }]
                }
                """.formatted(now, deposit);

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.BITCOIN, "t-norbf")
                .strictSecurity(true)
                .requireAddressFormat(true)
                .assetType(AssetType.NATIVE)
                .allowDepositAddress(deposit)
                .value("1")
                .network("mainnet")
                .minConfirmations(0L)
                .expectSuccess(true)
                .maxTxAgeSeconds(86_400L)
                .build();

        ValidationResult result = check(expected, json);
        assertTrue(result.isValid(), () -> result.getFailures().toString());
        assertEquals(0, result.getActual().getConfirmations());
    }

    @Test
    void rejectsBitcoinCustodyWhenMultipleAllowlistedDestinations() {
        long now = Instant.now().getEpochSecond();
        String a = "bc1qar0srrr7xfkvy5l643lydnw9re59gjvdpy6n7h";
        String b = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh";
        String json = """
                {
                  "txid": "t-multi-dest",
                  "confirmations": 6,
                  "_network": "mainnet",
                  "_blockTime": %d,
                  "vin": [{ "address": "%s" }],
                  "vout": [
                    { "value": 1.0, "scriptPubKey": { "address": "%s" } },
                    { "value": 1.0, "scriptPubKey": { "address": "%s" } }
                  ]
                }
                """.formatted(now, b, a, b);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.BITCOIN, "t-multi-dest")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress(a)
                .allowDepositAddress(b)
                .value("1")
                .build();

        assertThrows(IllegalArgumentException.class, () -> check(expected, json));
    }

    @Test
    void rejectsErc20CustodyWhenDivergentTransferLogs() {
        long now = Instant.now().getEpochSecond();
        String toA = "0000000000000000000000002222222222222222222222222222222222222222";
        String toB = "0000000000000000000000003333333333333333333333333333333333333333";
        String from = "0000000000000000000000001111111111111111111111111111111111111111";
        String amount = "00000000000000000000000000000000000000000000000000000000000f4240";
        String json = """
                {
                  "hash": "0xmulti-log",
                  "from": "0x1111111111111111111111111111111111111111",
                  "to": "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48",
                  "value": "0x0",
                  "input": "0x",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "0x70",
                  "_chainId": 1,
                  "_network": "mainnet",
                  "_blockTime": %d,
                  "logs": [
                    {
                      "address": "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48",
                      "topics": [
                        "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef",
                        "0x%s",
                        "0x%s"
                      ],
                      "data": "0x%s"
                    },
                    {
                      "address": "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48",
                      "topics": [
                        "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef",
                        "0x%s",
                        "0x%s"
                      ],
                      "data": "0x%s"
                    }
                  ]
                }
                """.formatted(now, from, toA, amount, from, toB, amount);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xmulti-log")
                .assetType(AssetType.TOKEN)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .allowDepositAddress("0x3333333333333333333333333333333333333333")
                .allowTokenAddress("0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48")
                .tokenDecimals(6)
                .value("1")
                .build();

        assertThrows(IllegalArgumentException.class, () -> check(expected, json));
    }

    @Test
    void rejectsStrictSecurityOnPublicValidate() {
        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();
        assertThrows(UnsupportedOperationException.class, () -> service.validate(expected, "{}"));
    }

    @Test
    void validatesAvalancheNativeCustodyDeposit() {
        long now = Instant.now().getEpochSecond();
        String json = """
                {
                  "hash": "0xavax1",
                  "from": "0x1111111111111111111111111111111111111111",
                  "to": "0x2222222222222222222222222222222222222222",
                  "value": "0xde0b6b3a7640000",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "0x67",
                  "_chainId": 43114,
                  "_network": "mainnet",
                  "_blockTime": %d
                }
                """.formatted(now);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.AVALANCHE, "0xavax1")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        ValidationResult result = check(expected, json);
        assertTrue(result.isValid(), () -> result.getFailures().toString());
        assertEquals(AssetType.NATIVE, result.getActual().getAssetType());
    }

    @Test
    void validatesDogecoinCustodyDeposit() {
        long now = Instant.now().getEpochSecond();
        String deposit = "DH5yaieqoZN36fDVciNyRueRGvGLR3mr7L";
        String json = """
                {
                  "txid": "doge1",
                  "confirmations": 40,
                  "_network": "mainnet",
                  "_blockTime": %d,
                  "vin": [{ "address": "DH5yaieqoZN36fDVciNyRueRGvGLR3mr7L" }],
                  "vout": [{ "value": 10.0, "scriptPubKey": { "address": "%s" } }]
                }
                """.formatted(now, deposit);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.DOGECOIN, "doge1")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress(deposit)
                .value("10")
                .build();

        ValidationResult result = check(expected, json);
        assertTrue(result.isValid(), () -> result.getFailures().toString());
    }

    @Test
    void validatesBitcoinCustodyHappyPath() {
        long now = Instant.now().getEpochSecond();
        String deposit = "bc1qar0srrr7xfkvy5l643lydnw9re59gjvdpy6n7h";
        String json = """
                {
                  "txid": "btc-ok",
                  "confirmations": 6,
                  "_network": "mainnet",
                  "_blockTime": %d,
                  "vin": [{ "address": "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh" }],
                  "vout": [
                    { "value": 0.5, "scriptPubKey": { "address": "%s" } },
                    { "value": 0.5, "scriptPubKey": { "address": "%s" } }
                  ]
                }
                """.formatted(now, deposit, deposit);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.BITCOIN, "btc-ok")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress(deposit)
                .value("1")
                .build();

        ValidationResult result = check(expected, json);
        assertTrue(result.isValid(), () -> result.getFailures().toString());
        assertEquals(0, new java.math.BigDecimal("1").compareTo(result.getActual().getValue()));
    }

    @Test
    void rejectsEthTokenCustodyWithoutTransferLogsEvenWithCalldata() {
        long now = Instant.now().getEpochSecond();
        String input = "0xa9059cbb"
                + "0000000000000000000000002222222222222222222222222222222222222222"
                + "00000000000000000000000000000000000000000000000000000000000f4240";
        String json = """
                {
                  "hash": "0xcalldata-only",
                  "from": "0x1111111111111111111111111111111111111111",
                  "to": "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48",
                  "value": "0x0",
                  "input": "%s",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "0x70",
                  "_chainId": 1,
                  "_network": "mainnet",
                  "_blockTime": %d
                }
                """.formatted(input, now);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xcalldata-only")
                .assetType(AssetType.TOKEN)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .allowTokenAddress("0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48")
                .tokenDecimals(6)
                .value("1")
                .build();

        assertThrows(IllegalArgumentException.class, () -> check(expected, json));
    }

    @Test
    void rejectsEthCustodyMissingStatusChainIdOrNetwork() {
        long now = Instant.now().getEpochSecond();
        String base = """
                {
                  "hash": "0xmiss",
                  "from": "0x1111111111111111111111111111111111111111",
                  "to": "0x2222222222222222222222222222222222222222",
                  "value": "0xde0b6b3a7640000",
                  "blockNumber": "0x64",
                  "_latestBlockNumber": "0x70",
                  "_blockTime": %d
                }
                """.formatted(now);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xmiss")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        assertThrows(IllegalArgumentException.class, () -> check(expected, base));

        String noStatus = """
                {
                  "hash": "0xmiss",
                  "from": "0x1111111111111111111111111111111111111111",
                  "to": "0x2222222222222222222222222222222222222222",
                  "value": "0xde0b6b3a7640000",
                  "blockNumber": "0x64",
                  "_latestBlockNumber": "0x70",
                  "_chainId": 1,
                  "_network": "mainnet",
                  "_blockTime": %d
                }
                """.formatted(now);
        assertThrows(IllegalArgumentException.class, () -> check(expected, noStatus));
    }

    @Test
    void rejectsSolanaNativeMultipleDepositDestinations() {
        long now = Instant.now().getEpochSecond();
        String a = "DepositA11111111111111111111111111111";
        String b = "DepositB11111111111111111111111111111";
        String sender = "Sender1111111111111111111111111111111";
        String json = """
                {
                  "signature": "sig-md",
                  "confirmationStatus": "finalized",
                  "_network": "mainnet",
                  "_blockTime": %d,
                  "meta": { "err": null },
                  "transaction": {
                    "message": {
                      "accountKeys": [{ "pubkey": "%s", "signer": true }],
                      "instructions": [
                        {
                          "parsed": {
                            "type": "transfer",
                            "info": { "source": "%s", "destination": "%s", "lamports": 500000000 }
                          }
                        },
                        {
                          "parsed": {
                            "type": "transfer",
                            "info": { "source": "%s", "destination": "%s", "lamports": 500000000 }
                          }
                        }
                      ]
                    }
                  }
                }
                """.formatted(now, sender, sender, a, sender, b);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.SOLANA, "sig-md")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress(a)
                .allowDepositAddress(b)
                .value("1")
                .build();

        assertThrows(IllegalArgumentException.class, () -> check(expected, json));
    }
}
