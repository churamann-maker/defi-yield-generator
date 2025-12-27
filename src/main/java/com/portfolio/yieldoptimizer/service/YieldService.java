package com.portfolio.yieldoptimizer.service;

import com.portfolio.yieldoptimizer.calculator.GasCostCalculator;
import com.portfolio.yieldoptimizer.calculator.YieldCalculator;
import com.portfolio.yieldoptimizer.model.dto.YieldOpportunity;
import com.portfolio.yieldoptimizer.model.dto.YieldResult;
import com.portfolio.yieldoptimizer.model.entity.Protocol;
import com.portfolio.yieldoptimizer.model.entity.YieldSnapshot;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.model.enums.RiskTolerance;
import com.portfolio.yieldoptimizer.repository.ProtocolRepository;
import com.portfolio.yieldoptimizer.repository.YieldSnapshotRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Service for yield data retrieval and enrichment.
 *
 * This service provides:
 * - Current yield data from the database
 * - Historical yield data for trend analysis
 * - Enrichment with real APY calculations
 *
 * Data Flow:
 * ==========
 * 1. Collectors fetch data from protocols → saved to database
 * 2. This service retrieves snapshots from database
 * 3. Enriches with gas-adjusted calculations
 * 4. Returns to controllers for API response
 */
@Service
@RequiredArgsConstructor
public class YieldService {

    private static final Logger log = LoggerFactory.getLogger(YieldService.class);

    private final YieldSnapshotRepository snapshotRepository;
    private final ProtocolRepository protocolRepository;
    private final YieldCalculator yieldCalculator;
    private final GasCostCalculator gasCostCalculator;

    @Value("${scheduler.stale-data-threshold-hours:2}")
    private int staleDataThresholdHours;

    /**
     * Get current yields for a specific chain and optional token filter.
     *
     * @param chain Blockchain network (null for all chains)
     * @param token Token symbol filter (null for all tokens)
     * @return List of current yield snapshots
     */
    public List<YieldSnapshot> getCurrentYields(Chain chain, String token) {
        log.debug("Fetching current yields: chain={}, token={}", chain, token);

        List<YieldSnapshot> snapshots;

        if (chain != null && token != null) {
            snapshots = snapshotRepository.findLatestByChainAndTokenIn(chain, List.of(token));
        } else if (chain != null) {
            snapshots = snapshotRepository.findLatestByChain(chain);
        } else if (token != null) {
            snapshots = snapshotRepository.findLatestByToken(token);
        } else {
            snapshots = snapshotRepository.findAllLatest();
        }

        log.debug("Found {} yield snapshots", snapshots.size());
        return snapshots;
    }

    /**
     * Get historical yield data for a protocol and token.
     *
     * @param protocolName Protocol name
     * @param token        Token symbol
     * @param days         Number of days of history
     * @return List of historical snapshots
     */
    public List<YieldSnapshot> getHistoricalData(
            String protocolName,
            String token,
            int days) {

        log.debug("Fetching historical data: protocol={}, token={}, days={}",
                protocolName, token, days);

        // Find the protocol
        List<Protocol> protocols = protocolRepository.findByNameContainingIgnoreCase(protocolName);

        if (protocols.isEmpty()) {
            log.warn("Protocol not found: {}", protocolName);
            return List.of();
        }

        Protocol protocol = protocols.get(0);
        Instant since = Instant.now().minus(Duration.ofDays(days));

        return snapshotRepository
                .findByProtocolAndTokenAndTimestampAfterOrderByTimestampAsc(
                        protocol, token, since);
    }

    /**
     * Enrich yield snapshots with real APY calculations.
     *
     * This transforms raw yield data into actionable opportunities
     * by calculating what users will actually earn after gas.
     *
     * @param snapshots   Raw yield snapshots
     * @param amount      Deposit amount for calculations
     * @param timeHorizon Time horizon in days
     * @return List of enriched yield opportunities
     */
    public List<YieldOpportunity> enrichWithRealYields(
            List<YieldSnapshot> snapshots,
            BigDecimal amount,
            int timeHorizon) {

        log.debug("Enriching {} snapshots: amount=${}, days={}",
                snapshots.size(), amount, timeHorizon);

        return snapshots.stream()
                .map(snapshot -> enrichSnapshot(snapshot, amount, timeHorizon))
                .sorted(Comparator.comparing(YieldOpportunity::getRealApy).reversed())
                .collect(Collectors.toList());
    }

    /**
     * Convert and enrich a single snapshot.
     */
    private YieldOpportunity enrichSnapshot(
            YieldSnapshot snapshot,
            BigDecimal amount,
            int timeHorizon) {

        Protocol protocol = snapshot.getProtocol();
        Chain chain = protocol.getChain();

        // Calculate real yield
        YieldResult result = yieldCalculator.calculateComplete(
                snapshot.getApy(),
                amount,
                timeHorizon,
                chain,
                true // Include approval cost
        );

        // Determine risk level based on token
        RiskTolerance risk = determineRiskLevel(snapshot.getToken());

        // Check for stale data
        boolean isStale = snapshot.isStale(staleDataThresholdHours);

        // Build warning message if applicable
        String warning = buildWarning(snapshot, isStale);

        return YieldOpportunity.builder()
                .protocolName(protocol.getName())
                .protocolId(protocol.getUniqueId())
                .chain(chain)
                .token(snapshot.getToken())
                .tokenAddress(snapshot.getTokenAddress())
                .nominalApy(snapshot.getApy())
                .realApy(result.getRealApy())
                .apyDifference(yieldCalculator.calculateApyDifference(
                        snapshot.getApy(), result.getRealApy()))
                .gasCostUsd(result.getTotalGasCostUsd())
                .expectedYieldUsd(result.getExpectedYieldUsd())
                .realYieldUsd(result.getRealYieldUsd())
                .breakevenDays(result.getBreakevenDays())
                .tvlUsd(snapshot.getTvl())
                .utilizationRate(snapshot.getUtilizationRate())
                .riskLevel(risk)
                .dataTimestamp(snapshot.getTimestamp())
                .isStale(isStale)
                .warning(warning)
                .depositAmount(amount)
                .timeHorizonDays(timeHorizon)
                .build();
    }

    /**
     * Determine risk level based on token type.
     */
    private RiskTolerance determineRiskLevel(String token) {
        List<String> stablecoins = List.of("USDC", "USDC.e", "DAI", "USDT", "FRAX");
        List<String> majorTokens = List.of("ETH", "WETH", "BTC", "WBTC");

        if (stablecoins.stream().anyMatch(s -> s.equalsIgnoreCase(token))) {
            return RiskTolerance.LOW;
        } else if (majorTokens.stream().anyMatch(s -> s.equalsIgnoreCase(token))) {
            return RiskTolerance.MEDIUM;
        } else {
            return RiskTolerance.HIGH;
        }
    }

    /**
     * Build warning message based on conditions.
     */
    private String buildWarning(YieldSnapshot snapshot, boolean isStale) {
        List<String> warnings = new ArrayList<>();

        if (isStale) {
            warnings.add("Data is stale (>2 hours old)");
        }

        if (snapshot.getUtilizationRate() != null &&
                snapshot.getUtilizationRate().compareTo(new BigDecimal("80")) > 0) {
            warnings.add("High utilization - withdrawal may be delayed");
        }

        if (snapshot.getApy().compareTo(new BigDecimal("20")) > 0) {
            warnings.add("Unusually high APY - verify sustainability");
        }

        return warnings.isEmpty() ? null : String.join("; ", warnings);
    }

    /**
     * Get yield summary statistics.
     */
    public YieldSummary getYieldSummary(Chain chain) {
        List<YieldSnapshot> snapshots = chain != null ?
                snapshotRepository.findLatestByChain(chain) :
                snapshotRepository.findAllLatest();

        if (snapshots.isEmpty()) {
            return new YieldSummary(0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        BigDecimal avgApy = snapshots.stream()
                .map(YieldSnapshot::getApy)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(snapshots.size()), 4, RoundingMode.HALF_UP);

        BigDecimal maxApy = snapshots.stream()
                .map(YieldSnapshot::getApy)
                .max(Comparator.naturalOrder())
                .orElse(BigDecimal.ZERO);

        BigDecimal minApy = snapshots.stream()
                .map(YieldSnapshot::getApy)
                .min(Comparator.naturalOrder())
                .orElse(BigDecimal.ZERO);

        return new YieldSummary(snapshots.size(), avgApy, maxApy, minApy);
    }

    /**
     * Summary statistics for yields.
     */
    public record YieldSummary(
            int count,
            BigDecimal averageApy,
            BigDecimal maxApy,
            BigDecimal minApy
    ) {}

    /**
     * Get the average APY for a token over time.
     */
    public Optional<BigDecimal> getAverageApy(
            String protocolName,
            String token,
            int days) {

        List<Protocol> protocols = protocolRepository.findByNameContainingIgnoreCase(protocolName);
        if (protocols.isEmpty()) {
            return Optional.empty();
        }

        Protocol protocol = protocols.get(0);
        Instant since = Instant.now().minus(Duration.ofDays(days));

        Double avg = snapshotRepository.calculateAverageApy(protocol, token, since);
        return Optional.ofNullable(avg)
                .map(a -> BigDecimal.valueOf(a).setScale(4, RoundingMode.HALF_UP));
    }
}
