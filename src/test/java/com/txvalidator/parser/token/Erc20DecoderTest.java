package com.txvalidator.parser.token;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class Erc20DecoderTest {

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
    }
}
