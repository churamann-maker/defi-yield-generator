package com.portfolio.yieldoptimizer.controller;

import com.portfolio.yieldoptimizer.calculator.YieldCalculator;
import com.portfolio.yieldoptimizer.model.dto.*;
import com.portfolio.yieldoptimizer.model.entity.YieldSnapshot;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.model.enums.RiskTolerance;
import com.portfolio.yieldoptimizer.service.OptimizationService;
import com.portfolio.yieldoptimizer.service.YieldService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * REST controller for yield data and optimization endpoints.
 *
 * API Overview:
 * =============
 * GET  /api/yields/current     - Get current yield opportunities
 * GET  /api/yields/optimize    - Get optimized allocation suggestions
 * GET  /api/yields/historical  - Get historical yield data
 * POST /api/yields/calculate   - Calculate real yield for specific inputs
 *
 * All endpoints return JSON and include proper error handling.
 *
 * Example Requests:
 * ================
 * Get current yields:
 *   GET /api/yields/current?chain=arbitrum&token=USDC
 *
 * Optimize for $2000 over 30 days:
 *   GET /api/yields/optimize?amount=2000&timeHorizon=30&riskTolerance=LOW
 *
 * Calculate specific scenario:
 *   POST /api/yields/calculate
 *   {
 *     "nominalApy": 5.0,
 *     "depositAmount": 2000,
 *     "timeHorizonDays": 30,
 *     "chain": "arbitrum"
 *   }
 */
@RestController
@RequestMapping("/api/yields")
@RequiredArgsConstructor
public class YieldController {

    private static final Logger log = LoggerFactory.getLogger(YieldController.class);

    private final YieldService yieldService;
    private final OptimizationService optimizationService;
    private final YieldCalculator yieldCalculator;

    /**
     * Get current yield opportunities.
     *
     * Returns the latest yield data from all tracked protocols,
     * enriched with real APY calculations for the given parameters.
     *
     * @param token       Token symbol filter (e.g., "USDC") - optional
     * @param chain       Chain filter (e.g., "arbitrum") - optional
     * @param amount      Deposit amount for calculations (default: 2000)
     * @param timeHorizon Time horizon in days (default: 30)
     * @return List of yield opportunities sorted by real APY
     */
    @GetMapping("/current")
    public ResponseEntity<List<YieldOpportunity>> getCurrentYields(
            @RequestParam(required = false) String token,
            @RequestParam(required = false) String chain,
            @RequestParam(defaultValue = "2000") BigDecimal amount,
            @RequestParam(defaultValue = "30") int timeHorizon) {

        log.info("GET /current: token={}, chain={}, amount={}, days={}",
                token, chain, amount, timeHorizon);

        // Parse chain if provided
        Chain chainEnum = null;
        if (chain != null && !chain.isEmpty()) {
            try {
                chainEnum = Chain.fromId(chain);
            } catch (IllegalArgumentException e) {
                log.warn("Unknown chain: {}", chain);
            }
        }

        // Get current yields
        List<YieldSnapshot> snapshots = yieldService.getCurrentYields(chainEnum, token);

        // Enrich with real APY calculations
        List<YieldOpportunity> opportunities = yieldService.enrichWithRealYields(
                snapshots, amount, timeHorizon);

        log.info("Returning {} yield opportunities", opportunities.size());
        return ResponseEntity.ok(opportunities);
    }

    /**
     * Get optimized allocation suggestions.
     *
     * Returns ranked yield opportunities with suggested allocation
     * percentages based on the given parameters.
     *
     * For small portfolios ($2000), typically recommends single position.
     * For larger portfolios, suggests diversification.
     *
     * @param amount        Investment amount (default: 2000)
     * @param timeHorizon   Time horizon in days (default: 30)
     * @param riskTolerance Risk level: LOW, MEDIUM, HIGH (default: LOW)
     * @return Optimized allocation with portfolio metrics
     */
    @GetMapping("/optimize")
    public ResponseEntity<OptimizedAllocation> optimizeAllocation(
            @RequestParam(defaultValue = "2000") BigDecimal amount,
            @RequestParam(defaultValue = "30") int timeHorizon,
            @RequestParam(defaultValue = "LOW") RiskTolerance riskTolerance) {

        log.info("GET /optimize: amount={}, days={}, risk={}",
                amount, timeHorizon, riskTolerance);

        OptimizationRequest request = OptimizationRequest.builder()
                .amount(amount)
                .timeHorizonDays(timeHorizon)
                .riskTolerance(riskTolerance)
                .build();

        OptimizedAllocation allocation = optimizationService.optimizeAllocation(request);

        log.info("Returning optimization with {} allocations",
                allocation.getAllocations().size());
        return ResponseEntity.ok(allocation);
    }

    /**
     * Get optimized allocation with full request body.
     *
     * Allows specifying all optimization parameters including
     * specific chains, tokens, and filter options.
     *
     * @param request Full optimization request
     * @return Optimized allocation
     */
    @PostMapping("/optimize")
    public ResponseEntity<OptimizedAllocation> optimizeAllocationAdvanced(
            @Valid @RequestBody OptimizationRequest request) {

        log.info("POST /optimize: amount={}, days={}, risk={}",
                request.getAmount(), request.getTimeHorizonDays(), request.getRiskTolerance());

        OptimizedAllocation allocation = optimizationService.optimizeAllocation(request);
        return ResponseEntity.ok(allocation);
    }

    /**
     * Get historical yield data for a protocol and token.
     *
     * Useful for analyzing yield trends and calculating averages.
     *
     * @param protocol Protocol name (e.g., "Aave V3")
     * @param token    Token symbol (e.g., "USDC")
     * @param days     Number of days of history (default: 7)
     * @return List of historical snapshots
     */
    @GetMapping("/historical/{protocol}/{token}")
    public ResponseEntity<List<YieldSnapshot>> getHistoricalData(
            @PathVariable String protocol,
            @PathVariable String token,
            @RequestParam(defaultValue = "7") int days) {

        log.info("GET /historical: protocol={}, token={}, days={}",
                protocol, token, days);

        List<YieldSnapshot> history = yieldService.getHistoricalData(protocol, token, days);

        log.info("Returning {} historical snapshots", history.size());
        return ResponseEntity.ok(history);
    }

    /**
     * Calculate real yield for specific inputs.
     *
     * Allows users to input specific APY and parameters to see
     * detailed calculations including breakeven days, gas costs,
     * and minimum deposit requirements.
     *
     * Example request:
     * {
     *   "nominalApy": 5.0,
     *   "depositAmount": 2000,
     *   "timeHorizonDays": 30,
     *   "chain": "arbitrum",
     *   "includeApprovalCost": true
     * }
     *
     * @param request Calculation parameters
     * @return Detailed yield calculation result
     */
    @PostMapping("/calculate")
    public ResponseEntity<YieldResult> calculateYield(
            @Valid @RequestBody CalculationRequest request) {

        log.info("POST /calculate: apy={}, amount={}, days={}, chain={}",
                request.getNominalApy(), request.getDepositAmount(),
                request.getTimeHorizonDays(), request.getChain());

        // Parse chain
        Chain chain;
        try {
            chain = Chain.fromId(request.getChain());
        } catch (IllegalArgumentException e) {
            chain = Chain.ARBITRUM; // Default to Arbitrum
        }

        // Calculate
        YieldResult result = yieldCalculator.calculateComplete(
                request.getNominalApy(),
                request.getDepositAmount(),
                request.getTimeHorizonDays(),
                chain,
                request.getIncludeApprovalCost() != null ?
                        request.getIncludeApprovalCost() : true
        );

        log.info("Calculated: realAPY={}%, breakeven={} days",
                result.getRealApy(), result.getBreakevenDays());
        return ResponseEntity.ok(result);
    }

    /**
     * Get yield summary statistics.
     *
     * @param chain Chain filter (optional)
     * @return Summary with average, min, max APY
     */
    @GetMapping("/summary")
    public ResponseEntity<YieldService.YieldSummary> getYieldSummary(
            @RequestParam(required = false) String chain) {

        Chain chainEnum = null;
        if (chain != null && !chain.isEmpty()) {
            try {
                chainEnum = Chain.fromId(chain);
            } catch (IllegalArgumentException e) {
                log.warn("Unknown chain: {}", chain);
            }
        }

        YieldService.YieldSummary summary = yieldService.getYieldSummary(chainEnum);
        return ResponseEntity.ok(summary);
    }

    /**
     * Get average APY for a specific protocol/token combination.
     *
     * @param protocol Protocol name
     * @param token    Token symbol
     * @param days     Number of days to average (default: 7)
     * @return Average APY
     */
    @GetMapping("/average/{protocol}/{token}")
    public ResponseEntity<BigDecimal> getAverageApy(
            @PathVariable String protocol,
            @PathVariable String token,
            @RequestParam(defaultValue = "7") int days) {

        return yieldService.getAverageApy(protocol, token, days)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
