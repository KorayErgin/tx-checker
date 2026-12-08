package com.txvalidator.rpc;

import com.txvalidator.model.Chain;
import com.txvalidator.model.ChainSecurityDefaults;
import com.txvalidator.model.ConfirmationStatus;

import java.util.Objects;

/**
 * Per-chain security / finality policy loaded from YAML (or defaults).
 */
public final class ChainRpcPolicy {

    private final Chain chain;
    private final String network;
    private final Long minConfirmations;
    private final ConfirmationStatus minConfirmationStatus;
    private final Long chainId;
    private final Long maxTxAgeSeconds;

    public ChainRpcPolicy(
            Chain chain,
            String network,
            Long minConfirmations,
            ConfirmationStatus minConfirmationStatus,
            Long chainId,
            Long maxTxAgeSeconds
    ) {
        this.chain = Objects.requireNonNull(chain, "chain");
        this.network = network;
        this.minConfirmations = minConfirmations;
        this.minConfirmationStatus = minConfirmationStatus;
        this.chainId = chainId;
        this.maxTxAgeSeconds = maxTxAgeSeconds;
    }

    public static ChainRpcPolicy builtin(Chain chain) {
        return new ChainRpcPolicy(
                chain,
                ChainSecurityDefaults.mainnetNetwork(chain),
                chain == Chain.SOLANA ? null : ChainSecurityDefaults.minConfirmations(chain),
                ChainSecurityDefaults.minConfirmationStatus(chain),
                ChainSecurityDefaults.mainnetChainId(chain),
                ChainSecurityDefaults.maxTxAgeSeconds()
        );
    }

    public Chain getChain() {
        return chain;
    }

    public String getNetwork() {
        return network != null && !network.isBlank()
                ? network
                : ChainSecurityDefaults.mainnetNetwork(chain);
    }

    /**
     * Effective min confirmations. YAML override wins; otherwise builtin
     * (Solana stays null unless YAML sets a value — status-based finality).
     */
    public Long getMinConfirmations() {
        if (minConfirmations != null) {
            return minConfirmations;
        }
        return chain == Chain.SOLANA ? null : ChainSecurityDefaults.minConfirmations(chain);
    }

    public ConfirmationStatus getMinConfirmationStatus() {
        return minConfirmationStatus != null
                ? minConfirmationStatus
                : ChainSecurityDefaults.minConfirmationStatus(chain);
    }

    public Long getChainId() {
        return chainId != null ? chainId : ChainSecurityDefaults.mainnetChainId(chain);
    }

    public long getMaxTxAgeSeconds() {
        return maxTxAgeSeconds != null ? maxTxAgeSeconds : ChainSecurityDefaults.maxTxAgeSeconds();
    }
}
