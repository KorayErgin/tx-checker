package com.txvalidator.parser.token;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Locale;

/**
 * Decodes ERC-20 {@code transfer} / {@code transferFrom} calldata and Transfer logs.
 */
public final class Erc20Decoder {

    public static final String TRANSFER_SELECTOR = "a9059cbb";
    public static final String TRANSFER_FROM_SELECTOR = "23b872dd";
    /** keccak256("Transfer(address,address,uint256)") */
    public static final String TRANSFER_TOPIC =
            "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";

    private Erc20Decoder() {
    }

    public static TokenTransfer decodeFromInput(String contractAddress, String from, String input, int decimals) {
        if (input == null || input.length() < 10) {
            return null;
        }
        String data = strip0x(input).toLowerCase(Locale.ROOT);
        if (data.length() < 8) {
            return null;
        }
        String selector = data.substring(0, 8);
        String payload = data.substring(8);

        if (TRANSFER_SELECTOR.equals(selector) && payload.length() >= 128) {
            String to = "0x" + payload.substring(24, 64);
            BigInteger amount = new BigInteger(payload.substring(64, 128), 16);
            return new TokenTransfer(
                    contractAddress,
                    from,
                    to,
                    toHuman(amount, decimals),
                    decimals
            );
        }

        if (TRANSFER_FROM_SELECTOR.equals(selector) && payload.length() >= 192) {
            String source = "0x" + payload.substring(24, 64);
            String to = "0x" + payload.substring(88, 128);
            BigInteger amount = new BigInteger(payload.substring(128, 192), 16);
            return new TokenTransfer(
                    contractAddress,
                    source,
                    to,
                    toHuman(amount, decimals),
                    decimals
            );
        }
        return null;
    }

    /**
     * Prefers a Transfer log matching optional expected token / to address.
     */
    public static TokenTransfer decodeFromLogs(JsonNode logs, String fallbackFrom, int decimals) {
        if (logs == null || !logs.isArray()) {
            return null;
        }
        for (JsonNode log : logs) {
            JsonNode topics = log.path("topics");
            if (!topics.isArray() || topics.size() < 3) {
                continue;
            }
            String topic0 = topics.get(0).asText("").toLowerCase(Locale.ROOT);
            if (!TRANSFER_TOPIC.equalsIgnoreCase(topic0)) {
                continue;
            }
            String from = topicToAddress(topics.get(1).asText());
            String to = topicToAddress(topics.get(2).asText());
            String data = log.path("data").asText("0x0");
            BigInteger amount = new BigInteger(strip0x(data), 16);
            String contract = text(log, "address");
            if (from == null) {
                from = fallbackFrom;
            }
            return new TokenTransfer(contract, from, to, toHuman(amount, decimals), decimals);
        }
        return null;
    }

    private static String topicToAddress(String topic) {
        if (topic == null) {
            return null;
        }
        String hex = strip0x(topic);
        if (hex.length() < 40) {
            return null;
        }
        return "0x" + hex.substring(hex.length() - 40);
    }

    private static BigDecimal toHuman(BigInteger raw, int decimals) {
        return new BigDecimal(raw).movePointLeft(decimals).stripTrailingZeros();
    }

    private static String strip0x(String hex) {
        if (hex == null) {
            return "";
        }
        return hex.startsWith("0x") || hex.startsWith("0X") ? hex.substring(2) : hex;
    }

    private static String text(JsonNode node, String field) {
        JsonNode child = node.get(field);
        return child == null || child.isNull() ? null : child.asText();
    }

    public record TokenTransfer(
            String tokenAddress,
            String from,
            String to,
            BigDecimal value,
            int decimals
    ) {
    }
}
