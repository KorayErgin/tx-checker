package com.txvalidator.model;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Expected values / security policy for validating a normalized on-chain transaction.
 * Null optional fields are skipped unless {@link #isStrictSecurity()} is enabled
 * (strict mode requires deposit essentials).
 */
public final class ExpectedTransaction {

    private final Chain chain;
    private final String txHash;
    private final String from;
    private final String to;
    private final Set<String> allowedDepositAddresses;
    private final BigDecimal value;
    private final AmountMatchMode amountMatchMode;
    private final AssetType assetType;
    private final String tokenAddress;
    private final Set<String> allowedTokenAddresses;
    /** Trusted registry decimals for TOKEN; never taken from provider JSON in custody. */
    private final Integer tokenDecimals;
    private final Long chainId;
    private final String network;
    private final String memo;
    private final Long minConfirmations;
    private final ConfirmationStatus minConfirmationStatus;
    private final Boolean expectSuccess;
    private final Long maxTxAgeSeconds;
    private final boolean strictSecurity;
    private final boolean requireAddressFormat;

    private ExpectedTransaction(Builder builder) {
        this.chain = Objects.requireNonNull(builder.chain, "chain");
        this.txHash = Objects.requireNonNull(builder.txHash, "txHash");
        this.from = builder.from;
        this.to = builder.to;
        this.allowedDepositAddresses = immutable(builder.allowedDepositAddresses);
        this.value = builder.value;
        this.amountMatchMode = builder.amountMatchMode != null
                ? builder.amountMatchMode
                : AmountMatchMode.EXACT;
        this.assetType = builder.assetType;
        this.tokenAddress = builder.tokenAddress;
        this.allowedTokenAddresses = immutable(builder.allowedTokenAddresses);
        this.tokenDecimals = builder.tokenDecimals;
        this.chainId = builder.chainId;
        this.network = builder.network;
        this.memo = builder.memo;
        this.minConfirmations = builder.minConfirmations;
        this.minConfirmationStatus = builder.minConfirmationStatus;
        this.expectSuccess = builder.expectSuccess;
        this.maxTxAgeSeconds = builder.maxTxAgeSeconds;
        this.strictSecurity = builder.strictSecurity;
        this.requireAddressFormat = builder.requireAddressFormat;
    }

    public static Builder builder(Chain chain, String txHash) {
        return new Builder(chain, txHash);
    }

    /**
     * Deposit-oriented defaults: success required, amount {@code >=}, confirmations by chain,
     * address format + strict required fields.
     */
    /**
     * Deposit-oriented defaults. Caller <b>must</b> set {@link Builder#assetType(AssetType)}
     * and deposit target; TOKEN also requires token allowlist / tokenAddress.
     */
    public static Builder securityDeposit(Chain chain, String txHash) {
        return securityDeposit(chain, txHash, com.txvalidator.rpc.ChainRpcPolicy.builtin(chain));
    }

    /**
     * Deposit defaults using YAML / {@link com.txvalidator.rpc.RpcConfig} chain policy
     * ({@code minConfirmations}, network, status, …).
     */
    public static Builder securityDeposit(Chain chain, String txHash, com.txvalidator.rpc.RpcConfig rpcConfig) {
        Objects.requireNonNull(rpcConfig, "rpcConfig");
        return securityDeposit(chain, txHash, rpcConfig.policy(chain));
    }

    public static Builder securityDeposit(Chain chain, String txHash, com.txvalidator.rpc.ChainRpcPolicy policy) {
        Objects.requireNonNull(policy, "policy");
        Builder b = builder(chain, txHash)
                .strictSecurity(true)
                .requireAddressFormat(true)
                .expectSuccess(true)
                .amountMatchMode(AmountMatchMode.AT_LEAST)
                .minConfirmationStatus(policy.getMinConfirmationStatus())
                .chainId(policy.getChainId())
                .network(policy.getNetwork())
                .maxTxAgeSeconds(policy.getMaxTxAgeSeconds());
        Long minConf = policy.getMinConfirmations();
        if (minConf != null) {
            b.minConfirmations(minConf);
        }
        return b;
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

    public Set<String> getAllowedDepositAddresses() {
        return allowedDepositAddresses;
    }

    public BigDecimal getValue() {
        return value;
    }

    public AmountMatchMode getAmountMatchMode() {
        return amountMatchMode;
    }

    public AssetType getAssetType() {
        return assetType;
    }

    public String getTokenAddress() {
        return tokenAddress;
    }

    public Set<String> getAllowedTokenAddresses() {
        return allowedTokenAddresses;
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

    public Long getMinConfirmations() {
        return minConfirmations;
    }

    public ConfirmationStatus getMinConfirmationStatus() {
        return minConfirmationStatus;
    }

    public Boolean getExpectSuccess() {
        return expectSuccess;
    }

    public Long getMaxTxAgeSeconds() {
        return maxTxAgeSeconds;
    }

    public boolean isStrictSecurity() {
        return strictSecurity;
    }

    public boolean isRequireAddressFormat() {
        return requireAddressFormat;
    }

    private static Set<String> immutable(Set<String> source) {
        if (source == null || source.isEmpty()) {
            return Set.of();
        }
        return Collections.unmodifiableSet(new LinkedHashSet<>(source));
    }

    public static final class Builder {
        private final Chain chain;
        private final String txHash;
        private String from;
        private String to;
        private Set<String> allowedDepositAddresses = new LinkedHashSet<>();
        private BigDecimal value;
        private AmountMatchMode amountMatchMode = AmountMatchMode.EXACT;
        private AssetType assetType;
        private String tokenAddress;
        private Set<String> allowedTokenAddresses = new LinkedHashSet<>();
        private Integer tokenDecimals;
        private Long chainId;
        private String network;
        private String memo;
        private Long minConfirmations;
        private ConfirmationStatus minConfirmationStatus;
        private Boolean expectSuccess;
        private Long maxTxAgeSeconds;
        private boolean strictSecurity;
        private boolean requireAddressFormat;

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

        public Builder allowedDepositAddresses(Collection<String> addresses) {
            this.allowedDepositAddresses = new LinkedHashSet<>(addresses);
            return this;
        }

        public Builder allowDepositAddress(String address) {
            this.allowedDepositAddresses.add(address);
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

        public Builder amountMatchMode(AmountMatchMode amountMatchMode) {
            this.amountMatchMode = amountMatchMode;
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

        public Builder allowedTokenAddresses(Collection<String> tokens) {
            this.allowedTokenAddresses = new LinkedHashSet<>(tokens);
            return this;
        }

        public Builder allowTokenAddress(String tokenAddress) {
            this.allowedTokenAddresses.add(tokenAddress);
            return this;
        }

        /** Trusted decimals from your token registry (required for TOKEN custody). */
        public Builder tokenDecimals(int tokenDecimals) {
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

        public Builder maxTxAgeSeconds(long maxTxAgeSeconds) {
            this.maxTxAgeSeconds = maxTxAgeSeconds;
            return this;
        }

        public Builder strictSecurity(boolean strictSecurity) {
            this.strictSecurity = strictSecurity;
            return this;
        }

        public Builder requireAddressFormat(boolean requireAddressFormat) {
            this.requireAddressFormat = requireAddressFormat;
            return this;
        }

        public ExpectedTransaction build() {
            if (strictSecurity) {
                if (assetType == null) {
                    throw new IllegalStateException("strictSecurity requires assetType (NATIVE or TOKEN)");
                }
                if (assetType == AssetType.TOKEN
                        && tokenAddress == null
                        && allowedTokenAddresses.isEmpty()) {
                    throw new IllegalStateException("strictSecurity TOKEN requires tokenAddress or allowlist");
                }
                if (assetType == AssetType.TOKEN && tokenDecimals == null) {
                    throw new IllegalStateException("strictSecurity TOKEN requires trusted tokenDecimals from registry");
                }
                if (to == null && allowedDepositAddresses.isEmpty()) {
                    throw new IllegalStateException("strictSecurity requires to or allowedDepositAddresses");
                }
                if (value == null) {
                    throw new IllegalStateException("strictSecurity requires value");
                }
                if (maxTxAgeSeconds == null) {
                    maxTxAgeSeconds = ChainSecurityDefaults.maxTxAgeSeconds();
                }
            }
            return new ExpectedTransaction(this);
        }
    }
}
