package com.txvalidator.parser;

import com.txvalidator.model.AssetType;
import com.txvalidator.model.ExpectedTransaction;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Custody-aware hints passed into native parsers.
 */
public final class ParseContext {

    private final String expectedTxHash;
    private final AssetType expectedAssetType;
    private final String expectedTo;
    private final Set<String> depositAllowlist;
    private final String expectedToken;
    private final Set<String> tokenAllowlist;
    private final Integer tokenDecimals;
    private final boolean custodyMode;

    private ParseContext(Builder builder) {
        this.expectedTxHash = builder.expectedTxHash;
        this.expectedAssetType = builder.expectedAssetType;
        this.expectedTo = builder.expectedTo;
        this.depositAllowlist = Collections.unmodifiableSet(new LinkedHashSet<>(builder.depositAllowlist));
        this.expectedToken = builder.expectedToken;
        this.tokenAllowlist = Collections.unmodifiableSet(new LinkedHashSet<>(builder.tokenAllowlist));
        this.tokenDecimals = builder.tokenDecimals;
        this.custodyMode = builder.custodyMode;
    }

    public static ParseContext empty() {
        return builder().build();
    }

    public static ParseContext from(ExpectedTransaction expected) {
        Objects.requireNonNull(expected, "expected");
        Builder b = builder()
                .expectedTxHash(expected.getTxHash())
                .expectedAssetType(expected.getAssetType())
                .expectedTo(expected.getTo())
                .depositAllowlist(expected.getAllowedDepositAddresses())
                .expectedToken(expected.getTokenAddress())
                .tokenAllowlist(expected.getAllowedTokenAddresses())
                .tokenDecimals(expected.getTokenDecimals())
                .custodyMode(expected.isStrictSecurity());
        return b.build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getExpectedTxHash() {
        return expectedTxHash;
    }

    public AssetType getExpectedAssetType() {
        return expectedAssetType;
    }

    public String getExpectedTo() {
        return expectedTo;
    }

    public Set<String> getDepositAllowlist() {
        return depositAllowlist;
    }

    public String getExpectedToken() {
        return expectedToken;
    }

    public Set<String> getTokenAllowlist() {
        return tokenAllowlist;
    }

    public Integer getTokenDecimals() {
        return tokenDecimals;
    }

    public boolean isCustodyMode() {
        return custodyMode;
    }

    public static final class Builder {
        private String expectedTxHash;
        private AssetType expectedAssetType;
        private String expectedTo;
        private Set<String> depositAllowlist = new LinkedHashSet<>();
        private String expectedToken;
        private Set<String> tokenAllowlist = new LinkedHashSet<>();
        private Integer tokenDecimals;
        private boolean custodyMode;

        public Builder expectedTxHash(String expectedTxHash) {
            this.expectedTxHash = expectedTxHash;
            return this;
        }

        public Builder expectedAssetType(AssetType expectedAssetType) {
            this.expectedAssetType = expectedAssetType;
            return this;
        }

        public Builder expectedTo(String expectedTo) {
            this.expectedTo = expectedTo;
            return this;
        }

        public Builder depositAllowlist(Set<String> depositAllowlist) {
            this.depositAllowlist = depositAllowlist != null
                    ? new LinkedHashSet<>(depositAllowlist)
                    : new LinkedHashSet<>();
            return this;
        }

        public Builder expectedToken(String expectedToken) {
            this.expectedToken = expectedToken;
            return this;
        }

        public Builder tokenAllowlist(Set<String> tokenAllowlist) {
            this.tokenAllowlist = tokenAllowlist != null
                    ? new LinkedHashSet<>(tokenAllowlist)
                    : new LinkedHashSet<>();
            return this;
        }

        public Builder tokenDecimals(Integer tokenDecimals) {
            this.tokenDecimals = tokenDecimals;
            return this;
        }

        public Builder custodyMode(boolean custodyMode) {
            this.custodyMode = custodyMode;
            return this;
        }

        public ParseContext build() {
            return new ParseContext(this);
        }
    }
}
