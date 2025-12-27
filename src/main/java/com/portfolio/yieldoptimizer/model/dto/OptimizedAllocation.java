package com.portfolio.yieldoptimizer.model.dto;

import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.model.enums.RiskTolerance;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

/**
 * Represents an optimized allocation suggestion for a portfolio.
 *
 * This DTO is returned by the optimization endpoint and includes:
 * - Ranked opportunities sorted by real APY
 * - Suggested allocation percentages
 * - Total portfolio metrics
 *
 * Portfolio Diversification:
 * ==========================
 * Even with yield optimization, diversification is important:
 * - Smart contract risk: Don't put 100% in one protocol
 * - Stablecoin risk: Different stablecoins have different risks
 * - Chain risk: Consider spreading across L2s
 *
 * For $2000 portfolio, 2-3 positions is usually sufficient.
 * More positions = more gas costs eating into returns.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OptimizedAllocation {

    /**
     * Summary of the optimization request.
     */
    private OptimizationSummary summary;

    /**
     * Ranked list of opportunities with suggested allocations.
     */
    private List<AllocationItem> allocations;

    /**
     * Portfolio-level metrics.
     */
    private PortfolioMetrics portfolioMetrics;

    /**
     * Warnings or important notes.
     */
    private List<String> warnings;

    /**
     * When this optimization was calculated.
     */
    private Instant calculatedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OptimizationSummary {
        private BigDecimal totalAmount;
        private Integer timeHorizonDays;
        private RiskTolerance riskTolerance;
        private Integer opportunitiesConsidered;
        private Integer opportunitiesReturned;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AllocationItem {
        /**
         * Rank (1 = best opportunity).
         */
        private Integer rank;

        /**
         * The underlying yield opportunity.
         */
        private YieldOpportunity opportunity;

        /**
         * Suggested allocation percentage (0-100).
         * Based on risk-adjusted returns.
         */
        private BigDecimal allocationPercent;

        /**
         * Dollar amount to allocate based on percentage.
         */
        private BigDecimal allocationAmount;

        /**
         * Expected dollar return for this allocation.
         */
        private BigDecimal expectedReturnUsd;

        /**
         * Score used for ranking (higher = better).
         * Combines real APY, risk, and liquidity factors.
         */
        private BigDecimal score;

        /**
         * Why this opportunity ranked where it did.
         */
        private String rationale;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PortfolioMetrics {
        /**
         * Weighted average nominal APY across allocations.
         */
        private BigDecimal weightedNominalApy;

        /**
         * Weighted average real APY (after gas).
         */
        private BigDecimal weightedRealApy;

        /**
         * Total gas costs for all positions.
         */
        private BigDecimal totalGasCost;

        /**
         * Total expected return in USD.
         */
        private BigDecimal totalExpectedReturn;

        /**
         * Total real return after gas costs.
         */
        private BigDecimal totalRealReturn;

        /**
         * Number of positions (protocols to deposit into).
         */
        private Integer numberOfPositions;

        /**
         * Number of unique chains used.
         */
        private Integer numberOfChains;

        /**
         * Longest breakeven days across all positions.
         */
        private BigDecimal maxBreakevenDays;

        /**
         * Overall portfolio efficiency (real return / expected return).
         */
        private BigDecimal gasEfficiencyPercent;
    }

    /**
     * Creates a simple allocation where 100% goes to the best opportunity.
     * This is often optimal for small portfolios to minimize gas costs.
     */
    public static OptimizedAllocation singleAllocation(
            YieldOpportunity opportunity,
            BigDecimal amount,
            int timeHorizonDays,
            RiskTolerance risk) {

        AllocationItem item = AllocationItem.builder()
                .rank(1)
                .opportunity(opportunity)
                .allocationPercent(new BigDecimal("100"))
                .allocationAmount(amount)
                .expectedReturnUsd(opportunity.getRealYieldUsd())
                .score(opportunity.getRealApy())
                .rationale("Best real APY after gas costs for your portfolio size")
                .build();

        PortfolioMetrics metrics = PortfolioMetrics.builder()
                .weightedNominalApy(opportunity.getNominalApy())
                .weightedRealApy(opportunity.getRealApy())
                .totalGasCost(opportunity.getGasCostUsd())
                .totalExpectedReturn(opportunity.getExpectedYieldUsd())
                .totalRealReturn(opportunity.getRealYieldUsd())
                .numberOfPositions(1)
                .numberOfChains(1)
                .maxBreakevenDays(opportunity.getBreakevenDays())
                .gasEfficiencyPercent(
                        opportunity.getExpectedYieldUsd().compareTo(BigDecimal.ZERO) > 0 ?
                                opportunity.getRealYieldUsd()
                                        .divide(opportunity.getExpectedYieldUsd(), 4, RoundingMode.HALF_UP)
                                        .multiply(new BigDecimal("100")) :
                                BigDecimal.ZERO)
                .build();

        return OptimizedAllocation.builder()
                .summary(OptimizationSummary.builder()
                        .totalAmount(amount)
                        .timeHorizonDays(timeHorizonDays)
                        .riskTolerance(risk)
                        .opportunitiesConsidered(1)
                        .opportunitiesReturned(1)
                        .build())
                .allocations(List.of(item))
                .portfolioMetrics(metrics)
                .warnings(List.of(
                        "Single position allocation minimizes gas costs for small portfolios",
                        "Consider diversification for larger amounts (>$10,000)"))
                .calculatedAt(Instant.now())
                .build();
    }
}
