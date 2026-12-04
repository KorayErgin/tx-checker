package com.txvalidator.util;

import com.txvalidator.model.Chain;

import java.util.Locale;
import java.util.regex.Pattern;

public final class AddressFormat {

    private static final Pattern EVM = Pattern.compile("^0x[0-9a-fA-F]{40}$");
    private static final Pattern BTC_BECH32 = Pattern.compile("^(bc1)[0-9a-z]{6,87}$");
    private static final Pattern BTC_BASE58 = Pattern.compile("^[13][a-km-zA-HJ-NP-Z1-9]{25,34}$");
    private static final Pattern DOGE = Pattern.compile("^D[5-9A-HJ-NP-U][1-9A-HJ-NP-Za-km-z]{32}$");
    private static final Pattern SOLANA = Pattern.compile("^[1-9A-HJ-NP-Za-km-z]{32,44}$");

    private AddressFormat() {
    }

    public static boolean looksValid(Chain chain, String address) {
        if (address == null || address.isBlank()) {
            return false;
        }
        return switch (chain) {
            case ETHEREUM, AVALANCHE -> EVM.matcher(address).matches();
            case BITCOIN -> BTC_BECH32.matcher(address.toLowerCase(Locale.ROOT)).matches()
                    || BTC_BASE58.matcher(address).matches();
            case DOGECOIN -> DOGE.matcher(address).matches() || BTC_BASE58.matcher(address).matches();
            case SOLANA -> SOLANA.matcher(address).matches();
        };
    }

    public static String normalizeForCompare(Chain chain, String address) {
        if (address == null) {
            return null;
        }
        if (chain == Chain.ETHEREUM || chain == Chain.AVALANCHE) {
            return address.toLowerCase(Locale.ROOT);
        }
        return address;
    }
}
