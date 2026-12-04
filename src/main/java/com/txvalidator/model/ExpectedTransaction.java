package com.txvalidator.model;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Expected values to validate against a normalized on-chain transaction.
 * Null fields are skipped (not checked).
 */
public final class ExpectedTransaction {

    private final Chain chain;
    private final String txHash;
    private final String from;
    private final String to;
    private final BigDecimal value;
    private final AssetType assetType;
    private final String tokenAddress;
    private final Long minConfirmations;
    private final ConfirmationStatus minConfirmationStatus;
    private final Boolean expectSuccess;

    private ExpectedTransaction(Builder builder) {
        this.chain = Objects.requireNonNull(builder.chain, "chain");
        this.txHash = Objects.requireNonNull(builder.txHash, "txHash");
        this.from = builder.from;
        this.to = builder.to;
        this.value = builder.value;
        this.assetType = builder.assetType;
        this.tokenAddress = builder.tokenAddress;
        this.minConfirmations = builder.minConfirmations;
        this.minConfirmationStatus = builder.minConfirmationStatus;
        this.expectSuccess = builder.expectSuccess;
    }

    public static Builder builder(Chain chain, String txHash) {
        return new Builder(chain, txHash);
    }

    public Chain getChain() {
        return chain;
    }

    public String getTxHash() {
        return txHash;
    }

    public String getFrom() {
        return from;
    }

    public String getTo() {
        return to;
    }

    public BigDecimal getValue() {
        return value;
    }

    public AssetType getAssetType() {
        return assetType;
    }

    public String getTokenAddress() {
        return tokenAddress;
    }

    public Long getMinConfirmations() {
        return minConfirmations;
    }

    public ConfirmationStatus getMinConfirmationStatus() {
        return minConfirmationStatus;
    }

    public Boolean getExpectSuccess() {
        return expectSuccess;
    }

    public static final class Builder {
        private final Chain chain;
        private final String txHash;
        private String from;
        private String to;
        private BigDecimal value;
        private AssetType assetType;
        private String tokenAddress;
        private Long minConfirmations;
        private ConfirmationStatus minConfirmationStatus;
        private Boolean expectSuccess;

        private Builder(Chain chain, String txHash) {
            this.chain = chain;
            this.txHash = txHash;
        }

        public Builder from(String from) {
            this.from = from;
            return this;
        }

        public Builder to(String to) {
            this.to = to;
            return this;
        }

        public Builder value(BigDecimal value) {
            this.value = value;
            return this;
        }

        public Builder value(String value) {
            this.value = new BigDecimal(value);
            return this;
        }

        public Builder assetType(AssetType assetType) {
            this.assetType = assetType;
            return this;
        }

        /** ERC-20 contract or SPL mint. */
        public Builder tokenAddress(String tokenAddress) {
            this.tokenAddress = tokenAddress;
            return this;
        }

        public Builder minConfirmations(long minConfirmations) {
            this.minConfirmations = minConfirmations;
            return this;
        }

        public Builder minConfirmationStatus(ConfirmationStatus status) {
            this.minConfirmationStatus = status;
            return this;
        }

        public Builder expectSuccess(boolean expectSuccess) {
            this.expectSuccess = expectSuccess;
            return this;
        }

        public ExpectedTransaction build() {
            return new ExpectedTransaction(this);
        }
    }
}
