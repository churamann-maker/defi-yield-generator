package com.portfolio.yieldoptimizer.model.dto;

import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.model.enums.RiskTolerance;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * Request parameters for yield optimization.
 *
 * This DTO captures all the inputs needed to find the best yield
 * opportunities for a specific portfolio and risk profile.
 *
 * For a $2000 portfolio, the key considerations are:
 * 1. Gas costs matter more (proportionally higher impact)
 * 2. Layer 2 chains are almost always better than mainnet
 * 3. Lower risk tolerance is often wise for small amounts
 * 4. Longer time horizons help offset gas costs
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OptimizationRequest {

    /**
     * Amount to invest in USD.
     * Default is $2000, typical for retail DeFi users.
     *
     * Minimum $100 (below this, gas costs make DeFi impractical)
     * Maximum $1M (above this, different considerations apply)
     */
    @DecimalMin(value = "100.00", message = "Minimum amount is $100")
    @DecimalMax(value = "1000000.00", message = "Maximum amount is $1,000,000")
    @Builder.Default
    private BigDecimal amount = new BigDecimal("2000.00");

    /**
     * Investment time horizon in days.
     * Default is 30 days - typical for yield farming.
     *
     * Shorter horizons = gas costs matter more
     * Longer horizons = can tolerate higher gas for better rates
     */
    @Min(value = 1, message = "Minimum time horizon is 1 day")
    @Max(value = 365, message = "Maximum time horizon is 365 days")
    @Builder.Default
    private Integer timeHorizonDays = 30;

    /**
     * Risk tolerance level.
     * Determines which tokens and protocols are included.
     *
     * LOW: Stablecoins only (USDC, DAI, USDT) - recommended for beginners
     * MEDIUM: Add major tokens (ETH, WBTC)
     * HIGH: All tokens - includes volatile/risky assets
     */
    @Builder.Default
    private RiskTolerance riskTolerance = RiskTolerance.LOW;

    /**
     * Specific chains to consider.
     * If empty/null, considers all supported chains.
     *
     * For small portfolios, Arbitrum is usually best due to low gas.
     */
    private List<Chain> chains;

    /**
     * Specific tokens to consider.
     * If empty/null, all tokens matching risk tolerance are included.
     */
    private List<String> tokens;

    /**
     * Minimum nominal APY to consider.
     * Filters out low-yield opportunities.
     * Default: 0.5% (below this, opportunity cost is too high)
     */
    @DecimalMin(value = "0.0", message = "Minimum APY must be positive")
    @DecimalMax(value = "100.0", message = "Maximum APY filter is 100%")
    @Builder.Default
    private BigDecimal minApyFilter = new BigDecimal("0.5");

    /**
     * Maximum number of results to return.
     */
    @Min(value = 1, message = "Must return at least 1 result")
    @Max(value = 50, message = "Maximum 50 results")
    @Builder.Default
    private Integer maxResults = 10;

    /**
     * Whether to include opportunities with stale data.
     * Stale = data older than 2 hours.
     */
    @Builder.Default
    private Boolean includeStaleData = false;

    /**
     * Whether to only show opportunities where breakeven < time horizon.
     * If true, filters out opportunities that would lose money.
     */
    @Builder.Default
    private Boolean onlyProfitable = true;
}
