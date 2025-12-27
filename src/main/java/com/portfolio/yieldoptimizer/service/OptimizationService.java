package com.portfolio.yieldoptimizer.service;

import com.portfolio.yieldoptimizer.model.dto.OptimizationRequest;
import com.portfolio.yieldoptimizer.model.dto.OptimizedAllocation;
import com.portfolio.yieldoptimizer.model.dto.YieldOpportunity;
import com.portfolio.yieldoptimizer.model.entity.YieldSnapshot;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.model.enums.RiskTolerance;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Service for optimizing yield allocations.
 *
 * Optimization Strategy:
 * ======================
 * For small portfolios ($2,000), the strategy is simple:
 * 1. Filter by risk tolerance (stablecoins for LOW)
 * 2. Calculate real APY after gas costs
 * 3. Rank by real APY
 * 4. Usually recommend single position (gas savings > diversification)
 *
 * For larger portfolios ($50,000+), diversification becomes important:
 * - Spread across protocols (smart contract risk)
 * - Spread across tokens (depegging risk)
 * - Consider TVL and liquidity
 *
 * Allocation Logic:
 * =================
 * For $2,000:
 * - Single best opportunity (100% allocation)
 * - Gas costs for 2+ positions would eat too much yield
 *
 * For $10,000:
 * - Top 2-3 opportunities
 * - 50%/30%/20% or similar splits
 *
 * For $50,000+:
 * - Top 3-5 opportunities
 * - Consider TVL constraints
 * - Balance yield vs. risk
 */
@Service
@RequiredArgsConstructor
public class OptimizationService {

    private static final Logger log = LoggerFactory.getLogger(OptimizationService.class);

    private final YieldService yieldService;

    // Tokens allowed for each risk level
    private static final List<String> LOW_RISK_TOKENS = List.of(
            "USDC", "USDC.e", "DAI", "USDT", "FRAX"
    );

    private static final List<String> MEDIUM_RISK_TOKENS = List.of(
            "USDC", "USDC.e", "DAI", "USDT", "FRAX",
            "ETH", "WETH", "WBTC", "BTC"
    );

    // Threshold for when to recommend multiple positions
    private static final BigDecimal MULTI_POSITION_THRESHOLD = new BigDecimal("10000");

    /**
     * Optimize allocation based on request parameters.
     *
     * @param request Optimization parameters
     * @return Optimized allocation recommendation
     */
    public OptimizedAllocation optimizeAllocation(OptimizationRequest request) {
        log.info("Optimizing allocation: amount=${}, days={}, risk={}",
                request.getAmount(), request.getTimeHorizonDays(), request.getRiskTolerance());

        // Get applicable chains
        List<Chain> chains = request.getChains() != null && !request.getChains().isEmpty() ?
                request.getChains() : List.of(Chain.ARBITRUM); // Default to Arbitrum

        // Get all current yields
        List<YieldSnapshot> allSnapshots = new ArrayList<>();
        for (Chain chain : chains) {
            allSnapshots.addAll(yieldService.getCurrentYields(chain, null));
        }

        // Filter by risk tolerance
        List<YieldSnapshot> filteredSnapshots = filterByRisk(
                allSnapshots, request.getRiskTolerance());

        // Filter by specific tokens if requested
        if (request.getTokens() != null && !request.getTokens().isEmpty()) {
            filteredSnapshots = filteredSnapshots.stream()
                    .filter(s -> request.getTokens().contains(s.getToken()))
                    .collect(Collectors.toList());
        }

        // Enrich with real yields
        List<YieldOpportunity> opportunities = yieldService.enrichWithRealYields(
                filteredSnapshots,
                request.getAmount(),
                request.getTimeHorizonDays()
        );

        // Filter by minimum APY
        if (request.getMinApyFilter() != null) {
            opportunities = opportunities.stream()
                    .filter(o -> o.getNominalApy().compareTo(request.getMinApyFilter()) >= 0)
                    .collect(Collectors.toList());
        }

        // Filter out unprofitable if requested
        if (Boolean.TRUE.equals(request.getOnlyProfitable())) {
            opportunities = opportunities.stream()
                    .filter(YieldOpportunity::isProfitable)
                    .collect(Collectors.toList());
        }

        // Filter out stale data if requested
        if (!Boolean.TRUE.equals(request.getIncludeStaleData())) {
            opportunities = opportunities.stream()
                    .filter(o -> !Boolean.TRUE.equals(o.getIsStale()))
                    .collect(Collectors.toList());
        }

        // Sort by real APY (already sorted, but ensure)
        opportunities.sort(Comparator.comparing(YieldOpportunity::getRealApy).reversed());

        // Limit results
        int maxResults = request.getMaxResults() != null ? request.getMaxResults() : 10;
        if (opportunities.size() > maxResults) {
            opportunities = opportunities.subList(0, maxResults);
        }

        // Build allocation
        return buildAllocation(
                opportunities,
                request.getAmount(),
                request.getTimeHorizonDays(),
                request.getRiskTolerance()
        );
    }

    /**
     * Filter snapshots by risk tolerance.
     */
    private List<YieldSnapshot> filterByRisk(
            List<YieldSnapshot> snapshots,
            RiskTolerance risk) {

        if (risk == RiskTolerance.HIGH) {
            return snapshots; // All tokens allowed
        }

        List<String> allowedTokens = risk == RiskTolerance.LOW ?
                LOW_RISK_TOKENS : MEDIUM_RISK_TOKENS;

        return snapshots.stream()
                .filter(s -> allowedTokens.stream()
                        .anyMatch(t -> t.equalsIgnoreCase(s.getToken())))
                .collect(Collectors.toList());
    }

    /**
     * Build the allocation recommendation.
     */
    private OptimizedAllocation buildAllocation(
            List<YieldOpportunity> opportunities,
            BigDecimal amount,
            int timeHorizonDays,
            RiskTolerance risk) {

        if (opportunities.isEmpty()) {
            return buildEmptyAllocation(amount, timeHorizonDays, risk);
        }

        // For small amounts, single position is usually best
        if (amount.compareTo(MULTI_POSITION_THRESHOLD) < 0) {
            return OptimizedAllocation.singleAllocation(
                    opportunities.get(0), amount, timeHorizonDays, risk);
        }

        // For larger amounts, diversify across top opportunities
        return buildDiversifiedAllocation(opportunities, amount, timeHorizonDays, risk);
    }

    /**
     * Build diversified allocation for larger portfolios.
     */
    private OptimizedAllocation buildDiversifiedAllocation(
            List<YieldOpportunity> opportunities,
            BigDecimal amount,
            int timeHorizonDays,
            RiskTolerance risk) {

        // Take top 3 opportunities
        int numPositions = Math.min(3, opportunities.size());
        List<YieldOpportunity> topOpportunities = opportunities.subList(0, numPositions);

        // Calculate allocation percentages (weighted by real APY)
        BigDecimal totalApy = topOpportunities.stream()
                .map(o -> o.getRealApy().max(BigDecimal.ZERO)) // Use max to handle negative APY
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<OptimizedAllocation.AllocationItem> items = new ArrayList<>();
        int rank = 1;

        for (YieldOpportunity opp : topOpportunities) {
            BigDecimal weight = totalApy.compareTo(BigDecimal.ZERO) > 0 ?
                    opp.getRealApy().max(BigDecimal.ZERO)
                            .divide(totalApy, 4, RoundingMode.HALF_UP) :
                    BigDecimal.ONE.divide(BigDecimal.valueOf(numPositions), 4, RoundingMode.HALF_UP);

            BigDecimal allocationPct = weight.multiply(new BigDecimal("100"))
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal allocationAmt = amount.multiply(weight)
                    .setScale(2, RoundingMode.HALF_UP);

            items.add(OptimizedAllocation.AllocationItem.builder()
                    .rank(rank++)
                    .opportunity(opp)
                    .allocationPercent(allocationPct)
                    .allocationAmount(allocationAmt)
                    .expectedReturnUsd(opp.getRealYieldUsd()
                            .multiply(weight)
                            .setScale(4, RoundingMode.HALF_UP))
                    .score(opp.getRealApy())
                    .rationale(generateRationale(opp, rank - 1))
                    .build());
        }

        // Calculate portfolio metrics
        OptimizedAllocation.PortfolioMetrics metrics = calculateMetrics(items, amount);

        // Generate warnings
        List<String> warnings = generateWarnings(items, risk);

        return OptimizedAllocation.builder()
                .summary(OptimizedAllocation.OptimizationSummary.builder()
                        .totalAmount(amount)
                        .timeHorizonDays(timeHorizonDays)
                        .riskTolerance(risk)
                        .opportunitiesConsidered(opportunities.size())
                        .opportunitiesReturned(items.size())
                        .build())
                .allocations(items)
                .portfolioMetrics(metrics)
                .warnings(warnings)
                .calculatedAt(Instant.now())
                .build();
    }

    /**
     * Calculate portfolio-level metrics.
     */
    private OptimizedAllocation.PortfolioMetrics calculateMetrics(
            List<OptimizedAllocation.AllocationItem> items,
            BigDecimal totalAmount) {

        BigDecimal weightedNominalApy = BigDecimal.ZERO;
        BigDecimal weightedRealApy = BigDecimal.ZERO;
        BigDecimal totalGasCost = BigDecimal.ZERO;
        BigDecimal totalExpected = BigDecimal.ZERO;
        BigDecimal totalReal = BigDecimal.ZERO;
        BigDecimal maxBreakeven = BigDecimal.ZERO;
        long uniqueChains = 0;

        for (OptimizedAllocation.AllocationItem item : items) {
            YieldOpportunity opp = item.getOpportunity();
            BigDecimal weight = item.getAllocationPercent()
                    .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);

            weightedNominalApy = weightedNominalApy.add(
                    opp.getNominalApy().multiply(weight));
            weightedRealApy = weightedRealApy.add(
                    opp.getRealApy().multiply(weight));
            totalGasCost = totalGasCost.add(opp.getGasCostUsd());
            totalExpected = totalExpected.add(
                    opp.getExpectedYieldUsd().multiply(weight));
            totalReal = totalReal.add(
                    opp.getRealYieldUsd().multiply(weight));

            if (opp.getBreakevenDays().compareTo(maxBreakeven) > 0) {
                maxBreakeven = opp.getBreakevenDays();
            }
        }

        uniqueChains = items.stream()
                .map(i -> i.getOpportunity().getChain())
                .distinct()
                .count();

        BigDecimal efficiency = totalExpected.compareTo(BigDecimal.ZERO) > 0 ?
                totalReal.divide(totalExpected, 4, RoundingMode.HALF_UP)
                        .multiply(new BigDecimal("100")) :
                BigDecimal.ZERO;

        return OptimizedAllocation.PortfolioMetrics.builder()
                .weightedNominalApy(weightedNominalApy.setScale(4, RoundingMode.HALF_UP))
                .weightedRealApy(weightedRealApy.setScale(4, RoundingMode.HALF_UP))
                .totalGasCost(totalGasCost)
                .totalExpectedReturn(totalExpected.setScale(4, RoundingMode.HALF_UP))
                .totalRealReturn(totalReal.setScale(4, RoundingMode.HALF_UP))
                .numberOfPositions(items.size())
                .numberOfChains((int) uniqueChains)
                .maxBreakevenDays(maxBreakeven)
                .gasEfficiencyPercent(efficiency.setScale(2, RoundingMode.HALF_UP))
                .build();
    }

    /**
     * Generate rationale for ranking.
     */
    private String generateRationale(YieldOpportunity opp, int rank) {
        if (rank == 1) {
            return String.format("Highest real APY (%.2f%%) after gas costs",
                    opp.getRealApy());
        } else if (opp.getRiskLevel() == RiskTolerance.LOW) {
            return String.format("Stablecoin position with %.2f%% real APY",
                    opp.getRealApy());
        } else {
            return String.format("%.2f%% real APY on %s",
                    opp.getRealApy(), opp.getToken());
        }
    }

    /**
     * Generate warning messages.
     */
    private List<String> generateWarnings(
            List<OptimizedAllocation.AllocationItem> items,
            RiskTolerance risk) {

        List<String> warnings = new ArrayList<>();

        // Multiple positions = multiple gas costs
        if (items.size() > 1) {
            warnings.add(String.format(
                    "Multiple positions incur %d× gas costs - ensure portfolio size justifies this",
                    items.size()));
        }

        // Check for stale data
        boolean hasStale = items.stream()
                .anyMatch(i -> Boolean.TRUE.equals(i.getOpportunity().getIsStale()));
        if (hasStale) {
            warnings.add("Some opportunities have stale data (>2 hours old)");
        }

        // High utilization warning
        boolean hasHighUtil = items.stream()
                .anyMatch(i -> i.getOpportunity().getUtilizationRate() != null &&
                        i.getOpportunity().getUtilizationRate().compareTo(new BigDecimal("80")) > 0);
        if (hasHighUtil) {
            warnings.add("Some positions have high utilization - withdrawal may be delayed");
        }

        return warnings;
    }

    /**
     * Build empty allocation when no opportunities found.
     */
    private OptimizedAllocation buildEmptyAllocation(
            BigDecimal amount,
            int timeHorizonDays,
            RiskTolerance risk) {

        return OptimizedAllocation.builder()
                .summary(OptimizedAllocation.OptimizationSummary.builder()
                        .totalAmount(amount)
                        .timeHorizonDays(timeHorizonDays)
                        .riskTolerance(risk)
                        .opportunitiesConsidered(0)
                        .opportunitiesReturned(0)
                        .build())
                .allocations(List.of())
                .portfolioMetrics(OptimizedAllocation.PortfolioMetrics.builder()
                        .weightedNominalApy(BigDecimal.ZERO)
                        .weightedRealApy(BigDecimal.ZERO)
                        .totalGasCost(BigDecimal.ZERO)
                        .totalExpectedReturn(BigDecimal.ZERO)
                        .totalRealReturn(BigDecimal.ZERO)
                        .numberOfPositions(0)
                        .numberOfChains(0)
                        .maxBreakevenDays(BigDecimal.ZERO)
                        .gasEfficiencyPercent(BigDecimal.ZERO)
                        .build())
                .warnings(List.of("No matching opportunities found - try different filters"))
                .calculatedAt(Instant.now())
                .build();
    }

    /**
     * Quick optimization with defaults.
     */
    public OptimizedAllocation optimizeWithDefaults() {
        return optimizeAllocation(OptimizationRequest.builder().build());
    }
}
