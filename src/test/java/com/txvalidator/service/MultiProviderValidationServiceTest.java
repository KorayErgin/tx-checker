package com.txvalidator.service;

import com.txvalidator.model.AssetType;
import com.txvalidator.model.Chain;
import com.txvalidator.model.ConsensusValidationResult;
import com.txvalidator.model.ExpectedTransaction;
import com.txvalidator.model.ProviderResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiProviderValidationServiceTest {

    private final TxValidationService service = new TxValidationService();
    private final MultiProviderValidationService multi = service.multiProvider();

    @Test
    void requiresThreeOfThreePassingProviders() {
        String okJson = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        ConsensusValidationResult result = multi.validateAll(expected, List.of(
                new ProviderResponse("alchemy", okJson),
                new ProviderResponse("infura", okJson),
                new ProviderResponse("quicknode", okJson)
        ));

        assertTrue(result.isQuorumMet());
        assertEquals("3/3", result.getScore());
    }

    @Test
    void failsWhenOneProviderDisagreesOnValue() {
        String ok = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");
        String bad = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0x6f05b59d3b20000", "0x70"); // 0.5 ETH

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xabc")
                .to("0x2222222222222222222222222222222222222222")
                .value("1")
                .build();

        ConsensusValidationResult result = multi.validateAll(expected, List.of(
                new ProviderResponse("p1", ok),
                new ProviderResponse("p2", ok),
                new ProviderResponse("p3", bad)
        ));

        assertFalse(result.isQuorumMet());
        assertEquals("2/3", result.getScore());
    }

    @Test
    void failsConsensusWhenProvidersReturnDifferentRecipients() {
        String a = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222", "0xde0b6b3a7640000", "0x70");
        String b = ethJson("0xabc", "0x1111111111111111111111111111111111111111",
                "0x3333333333333333333333333333333333333333", "0xde0b6b3a7640000", "0x70");

        // Loose expected so both can pass policy, exposing consensus mismatch
        ExpectedTransaction expected = ExpectedTransaction.builder(Chain.ETHEREUM, "0xabc")
                .value("1")
                .minConfirmations(1)
                .expectSuccess(true)
                .build();

        ConsensusValidationResult result = multi.validateAll(expected, List.of(
                new ProviderResponse("p1", a),
                new ProviderResponse("p2", a),
                new ProviderResponse("p3", b)
        ));

        assertFalse(result.isQuorumMet());
        assertTrue(result.getConsensusFailures().stream().anyMatch(f -> f.contains("to mismatch")));
    }

    @Test
    void validatesTokenAllowlistInSecurityMode() {
        String input = "0xa9059cbb"
                + "0000000000000000000000002222222222222222222222222222222222222222"
                + "00000000000000000000000000000000000000000000000000000000000f4240";

        String json = """
                {
                  "hash": "0xerc20",
                  "from": "0x1111111111111111111111111111111111111111",
                  "to": "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48",
                  "value": "0x0",
                  "input": "%s",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "0x70",
                  "_tokenDecimals": 6,
                  "_chainId": 1,
                  "_network": "mainnet"
                }
                """.formatted(input);

        ExpectedTransaction expected = ExpectedTransaction.securityDeposit(Chain.ETHEREUM, "0xerc20")
                .allowDepositAddress("0x2222222222222222222222222222222222222222")
                .value("1")
                .assetType(AssetType.TOKEN)
                .allowTokenAddress("0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48")
                .build();

        ConsensusValidationResult result = multi.validateAll(expected, List.of(
                new ProviderResponse("p1", json),
                new ProviderResponse("p2", json),
                new ProviderResponse("p3", json)
        ));

        assertTrue(result.isQuorumMet(), () -> result.toString());
    }

    private static String ethJson(String hash, String from, String to, String value, String latest) {
        return """
                {
                  "hash": "%s",
                  "from": "%s",
                  "to": "%s",
                  "value": "%s",
                  "blockNumber": "0x64",
                  "status": "0x1",
                  "_latestBlockNumber": "%s",
                  "_chainId": 1,
                  "_network": "mainnet"
                }
                """.formatted(hash, from, to, value, latest);
    }
}
