package com.txvalidator;

import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConfirmationStatus;
import com.txvalidator.model.ConsensusValidationResult;
import com.txvalidator.model.ExpectedTransaction;
import com.txvalidator.model.ProviderResponse;
import com.txvalidator.model.ValidationResult;
import com.txvalidator.service.MultiProviderValidationService;
import com.txvalidator.service.TxValidationService;

import java.util.List;

/**
 * Offline demos for native + ERC-20 / SPL checks and majority (2/3) provider consensus.
 */
public final class Demo {

    public static void main(String[] args) {
        TxValidationService service = new TxValidationService();

        validateBitcoin(service);
        validateEthereum(service);
        validateErc20(service);
        validateSolana(service);
        validateSpl(service);
        validateAvalanche(service);
        validateDogecoin(service);
        validateThreeProviders(service);
    }

    private static void validateBitcoin(TxValidationService service) {
        String nativeJson = """
                {
                  "txid": "btc-tx-1",
                  "confirmations": 6,
                  "vin": [{ "address": "bc1qfrom" }],
                  "vout": [{
                    "value": 0.5,
                    "scriptPubKey": { "address": "bc1qto" }
                  }]
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.BITCOIN, "btc-tx-1")
                .from("bc1qfrom")
                .to("bc1qto")
                .value("0.5")
                .minConfirmations(3)
                .build();

        print("BITCOIN", service.validate(expected, nativeJson));
    }

    private static void validateEthereum(TxValidationService service) {
        String nativeJson = """
                {
                  "hash": "0xeth1",
                  "from": "0xFrom",
                  "to": "0xTo",
                  "value": "0xde0b6b3a7640000",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "0x70"
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.ETHEREUM, "0xeth1")
                .from("0xfrom")
                .to("0xto")
                .value("1")
                .minConfirmations(12)
                .expectSuccess(true)
                .build();

        print("ETHEREUM", service.validate(expected, nativeJson));
    }

    private static void validateErc20(TxValidationService service) {
        // transfer(0x00000000000000000000000000000000000000bb, 1000000) USDC-like 6 decimals
        String input = "0xa9059cbb"
                + "00000000000000000000000000000000000000000000000000000000000000bb"
                + "00000000000000000000000000000000000000000000000000000000000f4240";

        String nativeJson = """
                {
                  "hash": "0xerc20",
                  "from": "0xAAAA",
                  "to": "0xTokenContract",
                  "value": "0x0",
                  "input": "%s",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "0x70",
                  "_tokenDecimals": 6,
                  "_tokenSymbol": "USDC"
                }
                """.formatted(input);

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.ETHEREUM, "0xerc20")
                .from("0xaaaa")
                .to("0x00000000000000000000000000000000000000bb")
                .value("1")
                .assetType(AssetType.TOKEN)
                .tokenAddress("0xTokenContract")
                .minConfirmations(12)
                .build();

        print("ERC20", service.validate(expected, nativeJson));
    }

    private static void validateSolana(TxValidationService service) {
        String nativeJson = """
                {
                  "signature": "sol-sig-1",
                  "slot": 100,
                  "_currentSlot": 140,
                  "confirmationStatus": "finalized",
                  "meta": { "err": null },
                  "transaction": {
                    "message": {
                      "accountKeys": [{ "pubkey": "SolFrom", "signer": true }],
                      "instructions": [{
                        "parsed": {
                          "type": "transfer",
                          "info": {
                            "source": "SolFrom",
                            "destination": "SolTo",
                            "lamports": 1500000000
                          }
                        }
                      }]
                    }
                  }
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.SOLANA, "sol-sig-1")
                .from("SolFrom")
                .to("SolTo")
                .value("1.5")
                .minConfirmationStatus(ConfirmationStatus.FINALIZED)
                .expectSuccess(true)
                .build();

        print("SOLANA", service.validate(expected, nativeJson));
    }

    private static void validateSpl(TxValidationService service) {
        String nativeJson = """
                {
                  "signature": "spl-sig-1",
                  "slot": 200,
                  "_currentSlot": 250,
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
                            "source": "TokenAccountA",
                            "destination": "TokenAccountB",
                            "mint": "MintUSDC",
                            "tokenAmount": {
                              "amount": "2500000",
                              "decimals": 6,
                              "uiAmountString": "2.5"
                            }
                          }
                        }
                      }]
                    }
                  }
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.SOLANA, "spl-sig-1")
                .from("Owner")
                .to("TokenAccountB")
                .value("2.5")
                .assetType(AssetType.TOKEN)
                .tokenAddress("MintUSDC")
                .minConfirmationStatus(ConfirmationStatus.FINALIZED)
                .build();

        print("SPL", service.validate(expected, nativeJson));
    }

    private static void validateAvalanche(TxValidationService service) {
        String nativeJson = """
                {
                  "hash": "0xavax1",
                  "from": "0xSender",
                  "to": "0xReceiver",
                  "value": "0x8ac7230489e80000",
                  "blockNumber": "0x10",
                  "status": "0x1",
                  "_latestBlockNumber": "0x12"
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.AVALANCHE, "0xavax1")
                .from("0xsender")
                .to("0xreceiver")
                .value("10")
                .minConfirmations(1)
                .build();

        print("AVALANCHE", service.validate(expected, nativeJson));
    }

    private static void validateDogecoin(TxValidationService service) {
        String nativeJson = """
                {
                  "txid": "doge-tx-1",
                  "confirmations": 50,
                  "vin": [{ "address": "DFrom" }],
                  "vout": [{
                    "value": 100.0,
                    "scriptPubKey": { "address": "DTo" }
                  }]
                }
                """;

        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.DOGECOIN, "doge-tx-1")
                .from("DFrom")
                .to("DTo")
                .value("100")
                .minConfirmations(40)
                .build();

        print("DOGECOIN", service.validate(expected, nativeJson));
    }

    private static void validateThreeProviders(TxValidationService service) {
        long now = System.currentTimeMillis() / 1000L;
        String json = """
                {
                  "hash": "0xdeposit1",
                  "from": "0x1111111111111111111111111111111111111111",
                  "to": "0x2222222222222222222222222222222222222222",
                  "value": "0xde0b6b3a7640000",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "0x70",
                  "_chainId": 1,
                  "_network": "mainnet",
                  "_blockTime": %d
                }
                """.formatted(now);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xdeposit1")
                .assetType(AssetType.NATIVE)
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        MultiProviderValidationService multi = service.multiProvider();
        ConsensusValidationResult consensus = multi.validateAll(expected, List.of(
                new ProviderResponse("alchemy", json),
                new ProviderResponse("infura", json),
                new ProviderResponse("quicknode", json)
        ));

        System.out.println("=== PROVIDER MAJORITY CONSENSUS ===");
        System.out.println(consensus.getScore()
                + " required>=" + consensus.getRequiredPasses()
                + " quorumMet=" + consensus.isQuorumMet());
        consensus.getProviderResults().forEach(r ->
                System.out.println(" - " + r.getProviderId() + ": " + (r.isOk() ? "OK" : "FAIL")));
        if (!consensus.getConsensusFailures().isEmpty()) {
            consensus.getConsensusFailures().forEach(f -> System.out.println(" ! " + f));
        }
        if (consensus.hasAuditFindings()) {
            System.out.println("audit:");
            consensus.getAuditEvents().forEach(e -> System.out.println("  " + e.toAuditLogLine()));
        }
        System.out.println();
    }

    private static void print(String label, ValidationResult result) {
        System.out.println("=== " + label + " ===");
        System.out.println(result.isValid() ? "VALID" : "INVALID");
        if (!result.isValid()) {
            result.getFailures().forEach(f -> System.out.println(" - " + f));
        }
        System.out.println(result.getActual());
        System.out.println();
    }
}
