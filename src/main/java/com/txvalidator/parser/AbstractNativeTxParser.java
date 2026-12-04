package com.txvalidator.parser;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

abstract class AbstractNativeTxParser implements NativeTxParser {

    protected static String textOrNull(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || child.isNull()) {
            return null;
        }
        String value = child.asText();
        return value.isBlank() ? null : value;
    }

    protected static BigDecimal weiOrHexToEther(String hexOrDecimal, int decimals) {
        if (hexOrDecimal == null || hexOrDecimal.isBlank()) {
            return BigDecimal.ZERO;
        }
        BigInteger raw = hexOrDecimal.startsWith("0x") || hexOrDecimal.startsWith("0X")
                ? new BigInteger(hexOrDecimal.substring(2), 16)
                : new BigInteger(hexOrDecimal);
        return new BigDecimal(raw).movePointLeft(decimals).stripTrailingZeros();
    }

    protected static BigDecimal satoshiToCoin(long satoshis) {
        return BigDecimal.valueOf(satoshis)
                .movePointLeft(8)
                .setScale(8, RoundingMode.UNNECESSARY)
                .stripTrailingZeros();
    }

    protected static long hexToLong(String hex) {
        if (hex == null || hex.isBlank() || "null".equalsIgnoreCase(hex)) {
            return -1L;
        }
        if (hex.startsWith("0x") || hex.startsWith("0X")) {
            return Long.parseLong(hex.substring(2), 16);
        }
        return Long.parseLong(hex);
    }

    protected static boolean equalsIgnoreCase(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return a.equalsIgnoreCase(b);
    }
}
