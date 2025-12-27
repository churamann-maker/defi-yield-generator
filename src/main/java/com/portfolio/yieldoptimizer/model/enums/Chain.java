package com.portfolio.yieldoptimizer.model.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Supported blockchain networks.
 *
 * Each chain has different characteristics that affect yield farming viability:
 *
 * - ARBITRUM: Layer 2 rollup with very low gas costs (~$0.01-0.50 per tx).
 *   Best for small portfolios. Uses ETH for gas but at 1/100th the cost.
 *
 * - ETHEREUM: Mainnet with highest gas costs ($5-100+ per tx).
 *   Only viable for large portfolios ($50k+) or long holding periods.
 *
 * - OPTIMISM: Layer 2 with low gas costs, similar to Arbitrum.
 *   Good alternative, slightly different protocol ecosystem.
 *
 * - POLYGON: Sidechain with near-zero gas costs (~$0.001 per tx).
 *   Different security model than Ethereum L2s.
 */
@Getter
@RequiredArgsConstructor
public enum Chain {

    ARBITRUM("arbitrum", 42161, "Arbitrum One"),
    ETHEREUM("ethereum", 1, "Ethereum Mainnet"),
    OPTIMISM("optimism", 10, "Optimism"),
    POLYGON("polygon", 137, "Polygon PoS");

    /**
     * Internal identifier used in configuration and API.
     */
    private final String id;

    /**
     * EIP-155 chain ID used for transaction signing.
     * This prevents replay attacks across different networks.
     */
    private final int chainId;

    /**
     * Human-readable name for display purposes.
     */
    private final String displayName;

    /**
     * Find a Chain by its string identifier.
     *
     * @param id The chain identifier (e.g., "arbitrum")
     * @return The matching Chain enum value
     * @throws IllegalArgumentException if no matching chain is found
     */
    public static Chain fromId(String id) {
        for (Chain chain : values()) {
            if (chain.id.equalsIgnoreCase(id)) {
                return chain;
            }
        }
        throw new IllegalArgumentException("Unknown chain: " + id);
    }

    /**
     * Find a Chain by its numeric chain ID.
     *
     * @param chainId The EIP-155 chain ID
     * @return The matching Chain enum value
     * @throws IllegalArgumentException if no matching chain is found
     */
    public static Chain fromChainId(int chainId) {
        for (Chain chain : values()) {
            if (chain.chainId == chainId) {
                return chain;
            }
        }
        throw new IllegalArgumentException("Unknown chain ID: " + chainId);
    }
}
