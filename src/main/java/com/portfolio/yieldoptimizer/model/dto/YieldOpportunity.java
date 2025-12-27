package com.portfolio.yieldoptimizer.model.dto;

import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.model.enums.RiskTolerance;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Response DTO representing a yield opportunity with calculated real yields.
 *
 * This is the main output format showing users what they can actually expect
 * to earn after accounting for gas costs. The difference between nominal APY
 * and real APY is often significant for small portfolios.
 *
 * Example for $2000 on Arbitrum at 5% APY:
 * - Nominal APY: 5.00%
 * - Gas costs: $1.00 (round trip)
 * - Expected yield (30 days): $8.22
 * - Real yield after gas: $7.22
 * - Real APY: 4.39%
 * - Breakeven: 3.65 days
 *
 * Same scenario on Ethereum mainnet with $50 gas:
 * - Nominal APY: 5.00%
 * - Expected yield (30 days): $8.22
 * - Real yield after gas: -$41.78 (LOSS!)
 * - Real APY: -25.37% (need to hold 365+ days to profit)
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class YieldOpportunity {

    /**
     * Protocol name (e.g., "Aave V3").
     */
    private String protocolName;

    /**
     * Protocol identifier (e.g., "aave-v3-arbitrum").
     */
    private String protocolId;

    /**
     * Blockchain network.
     */
    private Chain chain;

    /**
     * Token symbol (e.g., "USDC").
     */
    private String token;

    /**
     * Token contract address for verification.
     */
    private String tokenAddress;

    /**
     * The advertised/nominal APY as shown by the protocol.
     * This is what you'd earn if gas was free.
     */
    private BigDecimal nominalApy;

    /**
     * Real APY after accounting for gas costs.
     * This is what you'll actually earn (or lose) over your time horizon.
     *
     * Can be negative if gas costs exceed expected yield!
     */
    private BigDecimal realApy;

    /**
     * The difference between nominal and real APY.
     * Shows the "gas tax" on your returns.
     */
    private BigDecimal apyDifference;

    /**
     * Round-trip gas cost in USD (approve + deposit + withdraw).
     */
    private BigDecimal gasCostUsd;

    /**
     * Expected dollar yield over the time horizon (before gas).
     */
    private BigDecimal expectedYieldUsd;

    /**
     * Actual dollar yield after subtracting gas costs.
     */
    private BigDecimal realYieldUsd;

    /**
     * Days needed to hold to break even on gas costs.
     * If your time horizon is shorter than this, you'll lose money.
     */
    private BigDecimal breakevenDays;

    /**
     * Total Value Locked in USD - indicator of pool liquidity and trust.
     */
    private BigDecimal tvlUsd;

    /**
     * Current pool utilization (for lending protocols).
     */
    private BigDecimal utilizationRate;

    /**
     * Risk category based on token and protocol.
     */
    private RiskTolerance riskLevel;

    /**
     * When the underlying yield data was last updated.
     */
    private Instant dataTimestamp;

    /**
     * Whether this data is considered stale (> 2 hours old).
     */
    private Boolean isStale;

    /**
     * Warning message if any (e.g., "High utilization - withdrawal may be delayed").
     */
    private String warning;

    /**
     * Deposit amount used for calculations.
     */
    private BigDecimal depositAmount;

    /**
     * Time horizon in days used for calculations.
     */
    private Integer timeHorizonDays;

    /**
     * Checks if this opportunity is profitable for the given time horizon.
     *
     * @return true if real yield is positive
     */
    public boolean isProfitable() {
        return realYieldUsd != null && realYieldUsd.compareTo(BigDecimal.ZERO) > 0;
    }

    /**
     * Checks if the breakeven time is within the investment horizon.
     *
     * @return true if breakeven days <= time horizon days
     */
    public boolean breaksEvenInTime() {
        if (breakevenDays == null || timeHorizonDays == null) {
            return false;
        }
        return breakevenDays.compareTo(BigDecimal.valueOf(timeHorizonDays)) <= 0;
    }
}
