package com.portfolio.yieldoptimizer.model.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Risk tolerance levels for yield optimization.
 *
 * In DeFi, risk comes from multiple sources:
 *
 * 1. SMART CONTRACT RISK: Code bugs could lead to fund loss.
 *    Mitigated by using established, audited protocols.
 *
 * 2. ECONOMIC RISK: Token price volatility affects real returns.
 *    Stablecoins minimize this risk.
 *
 * 3. PROTOCOL RISK: Governance attacks, oracle manipulation.
 *    Major protocols have better security.
 *
 * 4. LIQUIDITY RISK: Can you exit your position when needed?
 *    High TVL pools have better liquidity.
 *
 * Risk/Reward Tradeoff:
 * - LOW risk strategies typically yield 2-5% APY on stablecoins
 * - MEDIUM risk might yield 5-15% on major tokens
 * - HIGH risk can yield 20%+ but with significant downside potential
 */
@Getter
@RequiredArgsConstructor
public enum RiskTolerance {

    /**
     * LOW: Stablecoins only on established protocols.
     *
     * Suitable for: Conservative investors, emergency funds.
     * Expected APY: 2-5%
     * Token volatility: Near zero (pegged to USD)
     * Protocol risk: Minimal (Aave, Compound only)
     */
    LOW("Conservative - Stablecoins only on established protocols"),

    /**
     * MEDIUM: Major tokens on established protocols.
     *
     * Suitable for: Balanced investors, longer time horizons.
     * Expected APY: 5-15%
     * Token volatility: Moderate (ETH, BTC can move 10-20% weekly)
     * Protocol risk: Low to moderate
     */
    MEDIUM("Balanced - Major tokens on established protocols"),

    /**
     * HIGH: All tokens and protocols allowed.
     *
     * Suitable for: Risk-tolerant investors, small allocations.
     * Expected APY: 10-50%+ (but unsustainable long-term)
     * Token volatility: High (altcoins can move 50%+ weekly)
     * Protocol risk: High (newer, less audited protocols)
     *
     * WARNING: High yields often indicate:
     * - Unsustainable token emissions
     * - New protocol seeking TVL
     * - Hidden risks not yet discovered
     */
    HIGH("Aggressive - All opportunities considered");

    /**
     * Human-readable description for API responses.
     */
    private final String description;
}
