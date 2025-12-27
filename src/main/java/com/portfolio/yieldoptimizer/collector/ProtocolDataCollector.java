package com.portfolio.yieldoptimizer.collector;

import com.portfolio.yieldoptimizer.model.entity.YieldSnapshot;
import com.portfolio.yieldoptimizer.model.enums.Chain;

import java.util.List;

/**
 * Interface for protocol-specific data collectors.
 *
 * Each DeFi protocol has its own data format and API:
 * - Aave: The Graph subgraph with reserve data
 * - Compound: Direct on-chain calls or Compound API
 * - Uniswap: The Graph for pool data
 *
 * Implementing this interface allows us to:
 * 1. Add new protocols easily
 * 2. Run collectors in parallel
 * 3. Handle protocol-specific parsing
 *
 * Implementation Requirements:
 * ============================
 * - Return empty list on failure (don't throw)
 * - Log errors for debugging
 * - Include data source in snapshot
 * - Handle rate limiting gracefully
 */
public interface ProtocolDataCollector {

    /**
     * Unique identifier for this collector.
     * Used for logging and error tracking.
     *
     * @return Collector ID (e.g., "aave-v3-arbitrum")
     */
    String getCollectorId();

    /**
     * The blockchain this collector targets.
     *
     * @return Chain enum value
     */
    Chain getChain();

    /**
     * Protocol name for display purposes.
     *
     * @return Human-readable protocol name
     */
    String getProtocolName();

    /**
     * Collect current yield data from the protocol.
     *
     * This method should:
     * 1. Query the protocol's data source (subgraph, API, or chain)
     * 2. Parse the response into YieldSnapshot entities
     * 3. Handle errors gracefully (return empty list on failure)
     * 4. Log collection status for monitoring
     *
     * @return List of yield snapshots, empty if collection fails
     */
    List<YieldSnapshot> collectYieldData();

    /**
     * Check if this collector is healthy and can collect data.
     *
     * Used for:
     * - Health check endpoints
     * - Alerting when collectors fail
     * - Skipping unhealthy collectors
     *
     * @return true if collector can successfully fetch data
     */
    boolean isHealthy();

    /**
     * Get the tokens this collector provides data for.
     *
     * @return List of token symbols
     */
    List<String> getSupportedTokens();
}
