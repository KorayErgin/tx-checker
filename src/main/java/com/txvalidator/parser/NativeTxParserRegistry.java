package com.txvalidator.parser;

import com.txvalidator.model.Chain;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

public final class NativeTxParserRegistry {

    private final Map<Chain, NativeTxParser> parsers = new EnumMap<>(Chain.class);

    public NativeTxParserRegistry() {
        register(UtxoNativeTxParser.bitcoin());
        register(UtxoNativeTxParser.dogecoin());
        register(EvmNativeTxParser.ethereum());
        register(EvmNativeTxParser.avalanche());
        register(new SolanaNativeTxParser());
    }

    public void register(NativeTxParser parser) {
        parsers.put(parser.chain(), parser);
    }

    public NativeTxParser require(Chain chain) {
        return Optional.ofNullable(parsers.get(chain))
                .orElseThrow(() -> new IllegalArgumentException("No parser registered for " + chain));
    }
}
