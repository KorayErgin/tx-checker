package com.txvalidator.model;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Chain-agnostic view of a transaction after native response parsing.
 */
public final class NormalizedTransaction {

    private final Chain chain;
    private final String txHash;
    private final String from;
    private final String to;
    /** Wallet owner when {@code to} is an SPL ATA (or equivalent). */
    private final String ownerAddress;
    private final BigDecimal value;
    private final String assetSymbol;
    private final AssetType assetType;
    /** ERC-20 contract or SPL mint; null for native transfers. */
    private final String tokenAddress;
    private final Integer tokenDecimals;
    private final Long chainId;
    private final String network;
    private final String memo;
    private final Long blockTimeEpochSeconds;
    private final long confirmations;
    private final ConfirmationStatus confirmationStatus;
    private final boolean success;

    private NormalizedTransaction(Builder builder) {
        this.chain = Objects.requireNonNull(builder.chain, "chain");
        this.txHash = Objects.requireNonNull(builder.txHash, "txHash");
        this.from = builder.from;
        this.to = builder.to;
        this.ownerAddress = builder.ownerAddress;
        this.value = builder.value != null ? builder.value : BigDecimal.ZERO;
        this.assetSymbol = builder.assetSymbol;
        this.assetType = builder.assetType != null ? builder.assetType : AssetType.NATIVE;
        this.tokenAddress = builder.tokenAddress;
        this.tokenDecimals = builder.tokenDecimals;
        this.chainId = builder.chainId;
        this.network = builder.network;
        this.memo = builder.memo;
        this.blockTimeEpochSeconds = builder.blockTimeEpochSeconds;
        this.confirmations = Math.max(builder.confirmations, 0);
        this.confirmationStatus = builder.confirmationStatus != null
                ? builder.confirmationStatus
                : ConfirmationStatus.UNKNOWN;
        this.success = builder.success;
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

    public String getOwnerAddress() {
        return ownerAddress;
    }

    public BigDecimal getValue() {
        return value;
    }

    public String getAssetSymbol() {
        return assetSymbol;
    }

    public AssetType getAssetType() {
        return assetType;
    }

    public String getTokenAddress() {
        return tokenAddress;
    }

    public Integer getTokenDecimals() {
        return tokenDecimals;
    }

    public Long getChainId() {
        return chainId;
    }

    public String getNetwork() {
        return network;
    }

    public String getMemo() {
        return memo;
    }

    public Long getBlockTimeEpochSeconds() {
        return blockTimeEpochSeconds;
    }

    public long getConfirmations() {
        return confirmations;
    }

    public ConfirmationStatus getConfirmationStatus() {
        return confirmationStatus;
    }

    public boolean isSuccess() {
        return success;
    }

    @Override
    public String toString() {
        return "NormalizedTransaction{" +
                "chain=" + chain +
                ", txHash='" + txHash + '\'' +
                ", from='" + from + '\'' +
                ", to='" + to + '\'' +
                ", ownerAddress='" + ownerAddress + '\'' +
                ", value=" + value +
                ", assetSymbol='" + assetSymbol + '\'' +
                ", assetType=" + assetType +
                ", tokenAddress='" + tokenAddress + '\'' +
                ", tokenDecimals=" + tokenDecimals +
                ", chainId=" + chainId +
                ", network='" + network + '\'' +
                ", memo='" + memo + '\'' +
                ", blockTimeEpochSeconds=" + blockTimeEpochSeconds +
                ", confirmations=" + confirmations +
                ", confirmationStatus=" + confirmationStatus +
                ", success=" + success +
                '}';
    }

    public static final class Builder {
        private final Chain chain;
        private final String txHash;
        private String from;
        private String to;
        private String ownerAddress;
        private BigDecimal value;
        private String assetSymbol;
        private AssetType assetType = AssetType.NATIVE;
        private String tokenAddress;
        private Integer tokenDecimals;
        private Long chainId;
        private String network;
        private String memo;
        private Long blockTimeEpochSeconds;
        private long confirmations;
        private ConfirmationStatus confirmationStatus;
        private boolean success = true;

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

        public Builder ownerAddress(String ownerAddress) {
            this.ownerAddress = ownerAddress;
            return this;
        }

        public Builder value(BigDecimal value) {
            this.value = value;
            return this;
        }

        public Builder assetSymbol(String assetSymbol) {
            this.assetSymbol = assetSymbol;
            return this;
        }

        public Builder assetType(AssetType assetType) {
            this.assetType = assetType;
            return this;
        }

        public Builder tokenAddress(String tokenAddress) {
            this.tokenAddress = tokenAddress;
            return this;
        }

        public Builder tokenDecimals(Integer tokenDecimals) {
            this.tokenDecimals = tokenDecimals;
            return this;
        }

        public Builder chainId(Long chainId) {
            this.chainId = chainId;
            return this;
        }

        public Builder network(String network) {
            this.network = network;
            return this;
        }

        public Builder memo(String memo) {
            this.memo = memo;
            return this;
        }

        public Builder blockTimeEpochSeconds(Long blockTimeEpochSeconds) {
            this.blockTimeEpochSeconds = blockTimeEpochSeconds;
            return this;
        }

        public Builder confirmations(long confirmations) {
            this.confirmations = confirmations;
            return this;
        }

        public Builder confirmationStatus(ConfirmationStatus confirmationStatus) {
            this.confirmationStatus = confirmationStatus;
            return this;
        }

        public Builder success(boolean success) {
            this.success = success;
            return this;
        }

        public NormalizedTransaction build() {
            return new NormalizedTransaction(this);
        }
    }
}
