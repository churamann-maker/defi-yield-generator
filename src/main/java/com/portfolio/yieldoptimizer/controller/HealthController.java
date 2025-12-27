package com.portfolio.yieldoptimizer.controller;

import com.portfolio.yieldoptimizer.calculator.GasCostCalculator;
import com.portfolio.yieldoptimizer.collector.DataCollectionScheduler;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.repository.ProtocolRepository;
import com.portfolio.yieldoptimizer.repository.YieldSnapshotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Health and status endpoints for the yield optimizer.
 *
 * Endpoints:
 * ==========
 * GET /api/health         - Basic health check
 * GET /api/health/details - Detailed system status
 * GET /api/gas/compare    - Compare gas costs across chains
 * POST /api/admin/collect - Manually trigger data collection
 */
@RestController
@RequiredArgsConstructor
public class HealthController {

    private final DataCollectionScheduler collectionScheduler;
    private final ProtocolRepository protocolRepository;
    private final YieldSnapshotRepository snapshotRepository;
    private final GasCostCalculator gasCostCalculator;

    /**
     * Basic health check endpoint.
     *
     * Returns 200 OK if the application is running.
     * Used by load balancers and monitoring systems.
     */
    @GetMapping("/api/health")
    public ResponseEntity<Map<String, Object>> healthCheck() {
        Map<String, Object> health = new HashMap<>();
        health.put("status", "UP");
        health.put("timestamp", Instant.now().toString());
        health.put("application", "DeFi Yield Optimizer");
        return ResponseEntity.ok(health);
    }

    /**
     * Detailed health check with system status.
     *
     * Includes:
     * - Database connection status
     * - Number of protocols and snapshots
     * - Collector health status
     * - Gas prices for each chain
     */
    @GetMapping("/api/health/details")
    public ResponseEntity<Map<String, Object>> detailedHealth() {
        Map<String, Object> details = new HashMap<>();

        // Basic info
        details.put("status", "UP");
        details.put("timestamp", Instant.now().toString());

        // Database stats
        Map<String, Object> database = new HashMap<>();
        try {
            database.put("status", "CONNECTED");
            database.put("protocolCount", protocolRepository.count());
            database.put("snapshotCount", snapshotRepository.count());
        } catch (Exception e) {
            database.put("status", "ERROR");
            database.put("error", e.getMessage());
        }
        details.put("database", database);

        // Collector status
        List<DataCollectionScheduler.CollectorHealth> collectors =
                collectionScheduler.getCollectorHealth();
        details.put("collectors", collectors);

        // Gas prices
        Map<String, Object> gasPrices = new HashMap<>();
        for (Chain chain : List.of(Chain.ARBITRUM, Chain.ETHEREUM, Chain.OPTIMISM)) {
            try {
                GasCostCalculator.GasCostBreakdown breakdown =
                        gasCostCalculator.calculateGasCostBreakdown(chain);
                gasPrices.put(chain.getId(), Map.of(
                        "roundTripCostUsd", breakdown.totalCost(),
                        "gasPriceGwei", breakdown.gasPriceGwei()
                ));
            } catch (Exception e) {
                gasPrices.put(chain.getId(), Map.of("error", e.getMessage()));
            }
        }
        details.put("gasPrices", gasPrices);

        return ResponseEntity.ok(details);
    }

    /**
     * Compare gas costs across all chains.
     *
     * Helps users understand why L2s are better for small portfolios.
     *
     * Example response:
     * {
     *   "arbitrum": { "roundTripCostUsd": 0.54 },
     *   "ethereum": { "roundTripCostUsd": 54.00 },
     *   "comparison": "Ethereum is 100x more expensive than Arbitrum"
     * }
     */
    @GetMapping("/api/gas/compare")
    public ResponseEntity<Map<String, Object>> compareGasCosts() {
        Map<String, Object> comparison = new HashMap<>();

        // Get costs for each chain
        BigDecimal arbitrumCost = BigDecimal.ZERO;
        BigDecimal ethereumCost = BigDecimal.ZERO;

        for (Chain chain : List.of(Chain.ARBITRUM, Chain.ETHEREUM, Chain.OPTIMISM)) {
            try {
                GasCostCalculator.GasCostBreakdown breakdown =
                        gasCostCalculator.calculateGasCostBreakdown(chain);

                comparison.put(chain.getId(), Map.of(
                        "roundTripCostUsd", breakdown.totalCost(),
                        "approvalCost", breakdown.approvalCost(),
                        "depositCost", breakdown.depositCost(),
                        "withdrawalCost", breakdown.withdrawalCost(),
                        "gasPriceGwei", breakdown.gasPriceGwei(),
                        "ethPriceUsd", breakdown.ethPriceUsd()
                ));

                if (chain == Chain.ARBITRUM) {
                    arbitrumCost = breakdown.totalCost();
                } else if (chain == Chain.ETHEREUM) {
                    ethereumCost = breakdown.totalCost();
                }
            } catch (Exception e) {
                comparison.put(chain.getId(), Map.of("error", e.getMessage()));
            }
        }

        // Add comparison insight
        if (arbitrumCost.compareTo(BigDecimal.ZERO) > 0) {
            int ratio = ethereumCost.divide(arbitrumCost, 0, RoundingMode.HALF_UP).intValue();
            comparison.put("insight", String.format(
                    "Ethereum is approximately %dx more expensive than Arbitrum for gas", ratio));
        }

        // Add recommendation
        comparison.put("recommendation",
                "For portfolios under $50,000, Layer 2 networks (Arbitrum, Optimism) " +
                        "are strongly recommended to minimize gas costs");

        return ResponseEntity.ok(comparison);
    }

    /**
     * Get gas cost for a specific operation.
     *
     * @param chain     Blockchain network
     * @param operation Operation type: "approve", "deposit", "withdraw", "roundtrip"
     * @return Gas cost in USD
     */
    @GetMapping("/api/gas/{chain}/{operation}")
    public ResponseEntity<Map<String, Object>> getGasCost(
            @PathVariable String chain,
            @PathVariable String operation) {

        Chain chainEnum;
        try {
            chainEnum = Chain.fromId(chain);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Unknown chain: " + chain,
                    "validChains", List.of("arbitrum", "ethereum", "optimism")
            ));
        }

        GasCostCalculator.GasCostBreakdown breakdown =
                gasCostCalculator.calculateGasCostBreakdown(chainEnum);

        BigDecimal cost = switch (operation.toLowerCase()) {
            case "approve" -> breakdown.approvalCost();
            case "deposit" -> breakdown.depositCost();
            case "withdraw", "withdrawal" -> breakdown.withdrawalCost();
            case "roundtrip", "round-trip", "total" -> breakdown.totalCost();
            default -> null;
        };

        if (cost == null) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Unknown operation: " + operation,
                    "validOperations", List.of("approve", "deposit", "withdraw", "roundtrip")
            ));
        }

        return ResponseEntity.ok(Map.of(
                "chain", chain,
                "operation", operation,
                "costUsd", cost,
                "gasPriceGwei", breakdown.gasPriceGwei(),
                "ethPriceUsd", breakdown.ethPriceUsd()
        ));
    }

    /**
     * Manually trigger data collection.
     *
     * Admin endpoint for testing or after configuration changes.
     * In production, should be protected by authentication.
     */
    @PostMapping("/api/admin/collect")
    public ResponseEntity<Map<String, Object>> triggerCollection() {
        Map<String, Object> response = new HashMap<>();

        try {
            collectionScheduler.triggerCollection();
            response.put("status", "Collection triggered");
            response.put("timestamp", Instant.now().toString());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            response.put("status", "Error");
            response.put("error", e.getMessage());
            return ResponseEntity.internalServerError().body(response);
        }
    }
}
