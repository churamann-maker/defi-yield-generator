package com.portfolio.yieldoptimizer.collector;

import com.portfolio.yieldoptimizer.config.BlockchainConfig;
import com.portfolio.yieldoptimizer.model.entity.GasPrice;
import com.portfolio.yieldoptimizer.model.entity.Protocol;
import com.portfolio.yieldoptimizer.model.entity.YieldSnapshot;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.repository.GasPriceRepository;
import com.portfolio.yieldoptimizer.repository.ProtocolRepository;
import com.portfolio.yieldoptimizer.repository.YieldSnapshotRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Scheduler component that orchestrates periodic data collection.
 *
 * Scheduled Tasks:
 * ================
 * 1. Yield Data Collection (hourly)
 *    - Runs all registered ProtocolDataCollector implementations
 *    - Saves YieldSnapshot entities to database
 *    - Logs collection status and errors
 *
 * 2. Gas Price Updates (every 15 minutes)
 *    - Updates gas prices for configured chains
 *    - Uses configured defaults (production would fetch from RPC/API)
 *
 * 3. Data Cleanup (daily)
 *    - Removes snapshots older than 30 days
 *    - Keeps database size manageable
 *
 * Why Hourly Collection?
 * ======================
 * - DeFi rates don't change rapidly (minutes to hours)
 * - More frequent = more API calls = more rate limit risk
 * - Hourly is sufficient for trend analysis
 * - Can increase frequency if needed (15min, 30min)
 *
 * Error Handling:
 * ===============
 * - Each collector runs independently
 * - Failures don't affect other collectors
 * - Errors are logged but don't crash the application
 * - Metrics track success/failure rates
 */
@Component
@RequiredArgsConstructor
public class DataCollectionScheduler {

    private static final Logger log = LoggerFactory.getLogger(DataCollectionScheduler.class);

    private final List<ProtocolDataCollector> collectors;
    private final YieldSnapshotRepository snapshotRepository;
    private final GasPriceRepository gasPriceRepository;
    private final ProtocolRepository protocolRepository;
    private final BlockchainConfig blockchainConfig;

    @Value("${scheduler.stale-data-threshold-hours:2}")
    private int staleDataThresholdHours;

    /**
     * Run initial data collection on application startup.
     * This ensures we have data immediately after starting.
     */
    @PostConstruct
    public void onStartup() {
        log.info("Yield Optimizer starting with {} collectors registered",
                collectors.size());
        collectors.forEach(c ->
                log.info("  - {}: {} ({})",
                        c.getCollectorId(),
                        c.getProtocolName(),
                        c.getChain()));

        // Schedule initial collection after a short delay
        // to let the application fully start
        log.info("Initial data collection will run in 10 seconds...");
    }

    /**
     * Collect yield data from all protocols.
     *
     * Runs every hour (3600000ms) as configured.
     * Initial delay of 10 seconds allows app to start up.
     */
    @Scheduled(
            fixedRateString = "${scheduler.data-collection-rate:3600000}",
            initialDelayString = "${scheduler.initial-delay:10000}")
    public void collectAllYieldData() {
        log.info("Starting scheduled yield data collection");
        Instant startTime = Instant.now();

        int totalSnapshots = 0;
        int successfulCollectors = 0;
        int failedCollectors = 0;

        for (ProtocolDataCollector collector : collectors) {
            try {
                log.debug("Running collector: {}", collector.getCollectorId());
                List<YieldSnapshot> snapshots = collector.collectYieldData();

                if (!snapshots.isEmpty()) {
                    // Save all snapshots to database
                    snapshotRepository.saveAll(snapshots);
                    totalSnapshots += snapshots.size();
                    successfulCollectors++;

                    log.info("Collector {} saved {} snapshots",
                            collector.getCollectorId(), snapshots.size());
                } else {
                    log.warn("Collector {} returned no data",
                            collector.getCollectorId());
                    failedCollectors++;
                }

            } catch (Exception e) {
                log.error("Collector {} failed: {}",
                        collector.getCollectorId(), e.getMessage(), e);
                failedCollectors++;
            }
        }

        long durationMs = Instant.now().toEpochMilli() - startTime.toEpochMilli();
        log.info("Yield collection complete in {}ms: {} snapshots from {}/{} collectors",
                durationMs, totalSnapshots, successfulCollectors,
                successfulCollectors + failedCollectors);
    }

    /**
     * Update gas prices for all configured chains.
     *
     * Runs every 15 minutes.
     * In production, this would fetch real-time gas prices from:
     * - Blockchain RPC (eth_gasPrice)
     * - Gas price oracles (Chainlink, BlockNative)
     * - Exchange APIs for ETH price
     *
     * For MVP, we use configured defaults.
     */
    @Scheduled(fixedRate = 900000, initialDelay = 5000) // 15 minutes
    public void updateGasPrices() {
        log.debug("Updating gas prices");

        try {
            // For MVP, we use configured values
            // Production would fetch real-time data
            updateGasPriceForChain(Chain.ARBITRUM);
            updateGasPriceForChain(Chain.ETHEREUM);
            updateGasPriceForChain(Chain.OPTIMISM);

            log.debug("Gas prices updated successfully");
        } catch (Exception e) {
            log.error("Failed to update gas prices: {}", e.getMessage());
        }
    }

    /**
     * Update gas price for a specific chain.
     */
    private void updateGasPriceForChain(Chain chain) {
        try {
            BlockchainConfig.ChainConfig config = blockchainConfig.getChainConfig(chain);

            GasPrice gasPrice = GasPrice.builder()
                    .chain(chain)
                    .gasPriceGwei(config.getGasPriceGwei())
                    .ethPriceUsd(config.getEthPriceUsd())
                    .timestamp(Instant.now())
                    .source("config")
                    .build();

            gasPriceRepository.save(gasPrice);
        } catch (UnsupportedOperationException e) {
            // Chain not configured, skip
        }
    }

    /**
     * Clean up old data to manage database size.
     *
     * Runs daily at 3 AM.
     * Keeps 30 days of yield snapshots and 7 days of gas prices.
     */
    @Scheduled(cron = "0 0 3 * * ?") // 3 AM daily
    public void cleanupOldData() {
        log.info("Starting scheduled data cleanup");

        try {
            // Delete yield snapshots older than 30 days
            Instant snapshotCutoff = Instant.now().minus(30, ChronoUnit.DAYS);
            long deletedSnapshots = snapshotRepository.deleteByTimestampBefore(snapshotCutoff);
            log.info("Deleted {} old yield snapshots", deletedSnapshots);

            // Delete gas prices older than 7 days
            Instant gasCutoff = Instant.now().minus(7, ChronoUnit.DAYS);
            long deletedGasPrices = gasPriceRepository.deleteByTimestampBefore(gasCutoff);
            log.info("Deleted {} old gas price records", deletedGasPrices);

        } catch (Exception e) {
            log.error("Data cleanup failed: {}", e.getMessage(), e);
        }
    }

    /**
     * Get the health status of all collectors.
     *
     * @return List of collector health statuses
     */
    public List<CollectorHealth> getCollectorHealth() {
        List<CollectorHealth> health = new ArrayList<>();

        for (ProtocolDataCollector collector : collectors) {
            health.add(new CollectorHealth(
                    collector.getCollectorId(),
                    collector.getProtocolName(),
                    collector.getChain().toString(),
                    collector.isHealthy()
            ));
        }

        return health;
    }

    /**
     * Simple record for collector health status.
     */
    public record CollectorHealth(
            String collectorId,
            String protocolName,
            String chain,
            boolean healthy
    ) {}

    /**
     * Manually trigger data collection.
     * Useful for testing or after configuration changes.
     */
    public void triggerCollection() {
        log.info("Manual data collection triggered");
        collectAllYieldData();
    }
}
