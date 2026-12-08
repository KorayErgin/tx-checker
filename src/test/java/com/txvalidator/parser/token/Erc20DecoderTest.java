package com.txvalidator.parser.token;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Erc20DecoderTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void decodesTransfer() {
        String input = "0xa9059cbb"
                + "0000000000000000000000001111111111111111111111111111111111111111"
                + "00000000000000000000000000000000000000000000000000000000000f4240";

        Erc20Decoder.TokenTransfer transfer = Erc20Decoder.decodeFromInput(
                "0xusdc",
                "0xsender",
                input,
                6
        );

        assertNotNull(transfer);
        assertEquals("0xsender", transfer.from());
        assertEquals("0x1111111111111111111111111111111111111111", transfer.to());
        assertEquals(new BigDecimal("1"), transfer.value());
        assertEquals("0xusdc", transfer.tokenAddress());
        assertFalse(transfer.fromLogs());
    }

    @Test
    void decodesTransferFrom() {
        String input = "0x23b872dd"
                + "000000000000000000000000aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
                + "000000000000000000000000bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
                + "00000000000000000000000000000000000000000000000000000000000f4240";

        Erc20Decoder.TokenTransfer transfer = Erc20Decoder.decodeFromInput(
                "0xtoken",
                "0xignored",
                input,
                6
        );

        assertNotNull(transfer);
        assertEquals("0xaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", transfer.from());
        assertEquals("0xbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", transfer.to());
        assertEquals(new BigDecimal("1"), transfer.value());
    }

    @Test
    void sumsMatchingLogsAndFailsClosedOnDivergent() throws Exception {
        ArrayNode logs = mapper.createArrayNode();
        logs.add(transferLog(
                "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48",
                "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222",
                "0xf4240"));
        logs.add(transferLog(
                "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48",
                "0x1111111111111111111111111111111111111111",
                "0x2222222222222222222222222222222222222222",
                "0xf4240"));

        Erc20Decoder.TokenTransfer summed = Erc20Decoder.decodeFromLogs(
                logs, "0x1111111111111111111111111111111111111111", 6,
                "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48", Set.of(),
                null, Set.of("0x2222222222222222222222222222222222222222"),
                true);
        assertEquals(0, new BigDecimal("2").compareTo(summed.value()));

        logs.add(transferLog(
                "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48",
                "0x1111111111111111111111111111111111111111",
                "0x3333333333333333333333333333333333333333",
                "0xf4240"));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                Erc20Decoder.decodeFromLogs(
                        logs, "0x1111111111111111111111111111111111111111", 6,
                        "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48", Set.of(),
                        null,
                        Set.of(
                                "0x2222222222222222222222222222222222222222",
                                "0x3333333333333333333333333333333333333333"),
                        true));
        assertTrue(ex.getMessage().contains("divergent"));
    }

    private ObjectNode transferLog(String token, String from, String to, String amountHex) {
        ObjectNode log = mapper.createObjectNode();
        log.put("address", token);
        ArrayNode topics = log.putArray("topics");
        topics.add(Erc20Decoder.TRANSFER_TOPIC);
        topics.add("0x" + "0".repeat(24) + from.substring(2));
        topics.add("0x" + "0".repeat(24) + to.substring(2));
        log.put("data", amountHex.startsWith("0x") ? amountHex : "0x" + amountHex);
        return log;
    }
}
