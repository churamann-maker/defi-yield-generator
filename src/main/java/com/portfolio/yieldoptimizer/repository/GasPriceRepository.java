package com.portfolio.yieldoptimizer.repository;

import com.portfolio.yieldoptimizer.model.entity.GasPrice;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Repository for GasPrice entity operations.
 *
 * Gas prices are critical for calculating real yields.
 * We track them over time because:
 * 1. Gas prices fluctuate significantly (especially on mainnet)
 * 2. Historical averages help with planning
 * 3. Users can see if current gas is high/low compared to normal
 *
 * For Arbitrum, gas is relatively stable and low.
 * For Ethereum mainnet, gas can vary 10x throughout the day.
 */
@Repository
public interface GasPriceRepository extends JpaRepository<GasPrice, Long> {

    /**
     * Get the most recent gas price for a chain.
     * Primary query for current gas cost calculations.
     *
     * @param chain Blockchain network
     * @return Most recent gas price record
     */
    Optional<GasPrice> findTopByChainOrderByTimestampDesc(Chain chain);

    /**
     * Get gas price history for a chain.
     * Useful for showing gas trends.
     *
     * @param chain Blockchain network
     * @param since Start time
     * @return Gas prices since the given time
     */
    List<GasPrice> findByChainAndTimestampAfterOrderByTimestampAsc(
            Chain chain, Instant since);

    /**
     * Get recent gas prices (limited).
     *
     * @param chain Blockchain network
     * @return Last 100 gas price records
     */
    List<GasPrice> findTop100ByChainOrderByTimestampDesc(Chain chain);

    /**
     * Calculate average gas price over a period.
     * More reliable for planning than current price.
     *
     * @param chain Blockchain network
     * @param since Start time for averaging
     * @return Average gas price in Gwei
     */
    @Query("""
            SELECT AVG(gp.gasPriceGwei)
            FROM GasPrice gp
            WHERE gp.chain = :chain
            AND gp.timestamp >= :since
            """)
    Double calculateAverageGasPrice(
            @Param("chain") Chain chain,
            @Param("since") Instant since);

    /**
     * Get min and max gas prices over a period.
     * Shows the range of gas costs to expect.
     *
     * @param chain Blockchain network
     * @param since Start time
     * @return Object array: [minGas, maxGas]
     */
    @Query("""
            SELECT MIN(gp.gasPriceGwei), MAX(gp.gasPriceGwei)
            FROM GasPrice gp
            WHERE gp.chain = :chain
            AND gp.timestamp >= :since
            """)
    Object[] findGasPriceRange(
            @Param("chain") Chain chain,
            @Param("since") Instant since);

    /**
     * Get the most recent ETH price.
     * Used for converting gas costs to USD.
     *
     * @param chain Blockchain network (all use ETH for gas)
     * @return Most recent ETH price in USD
     */
    @Query("""
            SELECT gp.ethPriceUsd
            FROM GasPrice gp
            WHERE gp.chain = :chain
            ORDER BY gp.timestamp DESC
            LIMIT 1
            """)
    Double findLatestEthPrice(@Param("chain") Chain chain);

    /**
     * Check if we have recent gas data for a chain.
     *
     * @param chain       Blockchain network
     * @param freshnessMinutes How recent data must be
     * @return true if fresh data exists
     */
    @Query("""
            SELECT CASE WHEN COUNT(gp) > 0 THEN true ELSE false END
            FROM GasPrice gp
            WHERE gp.chain = :chain
            AND gp.timestamp >= :since
            """)
    boolean hasRecentData(
            @Param("chain") Chain chain,
            @Param("since") Instant since);

    /**
     * Delete old gas price records.
     * Gas prices older than a week are typically not needed.
     *
     * @param before Delete records older than this
     * @return Number of deleted records
     */
    long deleteByTimestampBefore(Instant before);

    /**
     * Get gas prices for all chains (most recent each).
     *
     * @return Latest gas price for each supported chain
     */
    @Query("""
            SELECT gp FROM GasPrice gp
            WHERE gp.timestamp = (
                SELECT MAX(gp2.timestamp)
                FROM GasPrice gp2
                WHERE gp2.chain = gp.chain
            )
            """)
    List<GasPrice> findLatestForAllChains();
}
