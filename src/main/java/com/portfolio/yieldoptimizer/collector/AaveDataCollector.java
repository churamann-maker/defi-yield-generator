package com.portfolio.yieldoptimizer.collector;

import com.portfolio.yieldoptimizer.exception.DataCollectionException;
import com.portfolio.yieldoptimizer.model.dto.AaveReserveData;
import com.portfolio.yieldoptimizer.model.dto.GraphQLRequest;
import com.portfolio.yieldoptimizer.model.entity.Protocol;
import com.portfolio.yieldoptimizer.model.entity.YieldSnapshot;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.model.enums.ProtocolType;
import com.portfolio.yieldoptimizer.repository.ProtocolRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Data collector for Aave V3 protocol on Arbitrum.
 *
 * Aave Overview:
 * ==============
 * Aave is the largest decentralized lending protocol by TVL (~$10B+).
 * Users can:
 * - Supply assets to earn interest from borrowers
 * - Borrow assets against collateral
 * - Flash loan for arbitrage/liquidations
 *
 * Why Aave is Good for Small Portfolios:
 * - No minimum deposit
 * - Instant liquidity (withdraw anytime if pool has liquidity)
 * - Battle-tested smart contracts (multiple audits)
 * - Stable yields from organic borrowing demand
 *
 * Data Source: The Graph
 * ======================
 * We use The Graph's Aave V3 subgraph to get reserve data.
 * This is more efficient than direct RPC calls because:
 * - Single query for all data
 * - Pre-indexed and optimized
 * - Includes calculated fields
 *
 * Note: The Graph hosted service is being deprecated.
 * In production, consider:
 * - The Graph Network (decentralized)
 * - Self-hosted Graph node
 * - Aave's official API
 */
@Component
@RequiredArgsConstructor
public class AaveDataCollector implements ProtocolDataCollector {

    private static final Logger log = LoggerFactory.getLogger(AaveDataCollector.class);

    private static final String COLLECTOR_ID = "aave-v3-arbitrum";
    private static final String PROTOCOL_NAME = "Aave V3";
    private static final Chain CHAIN = Chain.ARBITRUM;

    /**
     * Tokens we're interested in for low-risk yield.
     * These are the main stablecoins on Arbitrum.
     */
    private static final List<String> SUPPORTED_TOKENS = List.of("USDC", "USDC.e", "DAI", "USDT");

    /**
     * GraphQL query to fetch Aave reserve data.
     *
     * Fields explained:
     * - symbol: Token symbol (e.g., "USDC")
     * - liquidityRate: Supply APY in Ray units (27 decimals)
     * - variableBorrowRate: Borrow APY in Ray units
     * - totalATokenSupply: Total deposits in token units
     * - availableLiquidity: Available for withdrawal
     * - underlyingAsset: Token contract address
     *
     * The 'where' clause filters to active reserves only.
     */
    private static final String AAVE_RESERVES_QUERY = """
            {
              reserves(
                where: {
                  symbol_in: ["USDC", "USDC.e", "DAI", "USDT"],
                  isActive: true,
                  isFrozen: false
                }
              ) {
                symbol
                name
                underlyingAsset
                liquidityRate
                variableBorrowRate
                totalATokenSupply
                availableLiquidity
                totalCurrentVariableDebt
                decimals
                isActive
                isFrozen
              }
            }
            """;

    private final WebClient webClient;
    private final ProtocolRepository protocolRepository;

    @Value("${subgraph.aave-arbitrum}")
    private String subgraphUrl;

    /**
     * Last successful collection time for health checks.
     */
    private Instant lastSuccessfulCollection = null;

    @Override
    public String getCollectorId() {
        return COLLECTOR_ID;
    }

    @Override
    public Chain getChain() {
        return CHAIN;
    }

    @Override
    public String getProtocolName() {
        return PROTOCOL_NAME;
    }

    @Override
    public List<String> getSupportedTokens() {
        return SUPPORTED_TOKENS;
    }

    /**
     * Collects yield data from Aave V3 on Arbitrum.
     *
     * Process:
     * 1. Find or create the Protocol entity
     * 2. Execute GraphQL query against The Graph
     * 3. Parse response into AaveReserveData objects
     * 4. Convert to YieldSnapshot entities
     * 5. Return list of snapshots
     *
     * @return List of yield snapshots, empty on failure
     */
    @Override
    public List<YieldSnapshot> collectYieldData() {
        log.info("Starting Aave V3 Arbitrum data collection");
        Instant collectionTime = Instant.now();

        try {
            // Get or create the protocol entity
            Protocol protocol = getOrCreateProtocol();

            // Build the GraphQL request
            GraphQLRequest request = GraphQLRequest.builder()
                    .query(AAVE_RESERVES_QUERY)
                    .build();

            // Execute the query
            AaveReserveData.Response response = webClient
                    .post()
                    .uri(subgraphUrl)
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(AaveReserveData.Response.class)
                    .timeout(Duration.ofSeconds(30))
                    .block();

            if (response == null || response.getData() == null || response.getData().getReserves() == null) {
                log.warn("Empty response from Aave subgraph");
                return Collections.emptyList();
            }

            List<AaveReserveData> reserves = response.getData().getReserves();
            log.info("Received {} reserves from Aave subgraph", reserves.size());

            // Convert to YieldSnapshot entities
            List<YieldSnapshot> snapshots = new ArrayList<>();
            for (AaveReserveData reserve : reserves) {
                try {
                    YieldSnapshot snapshot = convertToSnapshot(reserve, protocol, collectionTime);
                    snapshots.add(snapshot);
                    log.debug("Created snapshot for {}: APY {}%",
                            reserve.getSymbol(),
                            snapshot.getApy());
                } catch (Exception e) {
                    log.warn("Failed to convert reserve {}: {}",
                            reserve.getSymbol(), e.getMessage());
                }
            }

            lastSuccessfulCollection = collectionTime;
            log.info("Aave collection complete: {} snapshots created", snapshots.size());
            return snapshots;

        } catch (WebClientResponseException e) {
            log.error("HTTP error from Aave subgraph: {} - {}",
                    e.getStatusCode(), e.getMessage());
            return Collections.emptyList();
        } catch (Exception e) {
            log.error("Failed to collect Aave data: {}", e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    /**
     * Check if this collector is healthy.
     * Healthy if last successful collection was within 2 hours.
     */
    @Override
    public boolean isHealthy() {
        if (lastSuccessfulCollection == null) {
            return false;
        }
        return lastSuccessfulCollection.isAfter(Instant.now().minus(Duration.ofHours(2)));
    }

    /**
     * Get or create the Aave V3 Arbitrum protocol entity.
     */
    private Protocol getOrCreateProtocol() {
        return protocolRepository
                .findByNameAndChain(PROTOCOL_NAME, CHAIN)
                .orElseGet(() -> {
                    log.info("Creating new protocol entity for {}", COLLECTOR_ID);
                    Protocol protocol = Protocol.builder()
                            .name(PROTOCOL_NAME)
                            .chain(CHAIN)
                            .type(ProtocolType.LENDING)
                            .contractAddress("0xa97684ead0e402dC232d5A977953DF7ECBaB3CDb")
                            .website("https://app.aave.com")
                            .active(true)
                            .build();
                    return protocolRepository.save(protocol);
                });
    }

    /**
     * Convert Aave reserve data to a YieldSnapshot entity.
     *
     * Key conversions:
     * - liquidityRate (Ray) → APY percentage
     * - totalATokenSupply (wei) → TVL in tokens
     * - availableLiquidity → Liquidity in tokens
     *
     * @param reserve    Raw reserve data from subgraph
     * @param protocol   Protocol entity
     * @param timestamp  Collection timestamp
     * @return Populated YieldSnapshot
     */
    private YieldSnapshot convertToSnapshot(
            AaveReserveData reserve,
            Protocol protocol,
            Instant timestamp) {

        return YieldSnapshot.builder()
                .protocol(protocol)
                .token(reserve.getSymbol())
                .tokenAddress(reserve.getUnderlyingAsset())
                .apy(reserve.getSupplyApyPercent())
                .borrowApy(reserve.getBorrowApyPercent())
                .utilizationRate(reserve.getUtilizationRatePercent())
                .liquidity(reserve.getAvailableLiquidityDecimal())
                .timestamp(timestamp)
                .source("thegraph-aave-v3-arbitrum")
                .build();
    }
}
