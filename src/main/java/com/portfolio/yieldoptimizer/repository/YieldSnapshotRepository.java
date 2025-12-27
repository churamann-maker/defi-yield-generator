package com.portfolio.yieldoptimizer.repository;

import com.portfolio.yieldoptimizer.model.entity.Protocol;
import com.portfolio.yieldoptimizer.model.entity.YieldSnapshot;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Repository for YieldSnapshot entity operations.
 *
 * Yield snapshots are time-series data collected periodically.
 * Key queries include:
 * - Getting latest yields for current opportunities
 * - Getting historical data for trend analysis
 * - Aggregating data for averages
 *
 * Important: Indexes on (protocol_id, token, timestamp) are crucial
 * for performance as this table grows quickly.
 */
@Repository
public interface YieldSnapshotRepository extends JpaRepository<YieldSnapshot, Long> {

    /**
     * Get the most recent snapshot for a specific protocol and token.
     * This is the primary query for current yield data.
     *
     * @param protocol The protocol entity
     * @param token    Token symbol
     * @return Most recent snapshot if available
     */
    Optional<YieldSnapshot> findTopByProtocolAndTokenOrderByTimestampDesc(
            Protocol protocol, String token);

    /**
     * Get the most recent snapshots for a protocol.
     * Returns one snapshot per token, most recent.
     *
     * @param protocol The protocol entity
     * @return Latest snapshots for all tokens in the protocol
     */
    @Query("""
            SELECT ys FROM YieldSnapshot ys
            WHERE ys.protocol = :protocol
            AND ys.timestamp = (
                SELECT MAX(ys2.timestamp)
                FROM YieldSnapshot ys2
                WHERE ys2.protocol = ys.protocol
                AND ys2.token = ys.token
            )
            """)
    List<YieldSnapshot> findLatestByProtocol(@Param("protocol") Protocol protocol);

    /**
     * Get the latest snapshots for a specific token across all protocols.
     *
     * @param token Token symbol (e.g., "USDC")
     * @return Latest snapshots for the token from each protocol
     */
    @Query("""
            SELECT ys FROM YieldSnapshot ys
            WHERE ys.token = :token
            AND ys.timestamp = (
                SELECT MAX(ys2.timestamp)
                FROM YieldSnapshot ys2
                WHERE ys2.protocol = ys.protocol
                AND ys2.token = ys.token
            )
            ORDER BY ys.apy DESC
            """)
    List<YieldSnapshot> findLatestByToken(@Param("token") String token);

    /**
     * Get all latest snapshots (one per protocol-token pair).
     * Main query for the yield overview.
     *
     * @return Latest snapshot for each protocol-token combination
     */
    @Query("""
            SELECT ys FROM YieldSnapshot ys
            WHERE ys.timestamp = (
                SELECT MAX(ys2.timestamp)
                FROM YieldSnapshot ys2
                WHERE ys2.protocol = ys.protocol
                AND ys2.token = ys.token
            )
            ORDER BY ys.apy DESC
            """)
    List<YieldSnapshot> findAllLatest();

    /**
     * Get latest snapshots for specific tokens (for risk filtering).
     *
     * @param tokens List of token symbols to include
     * @return Latest snapshots for the specified tokens
     */
    @Query("""
            SELECT ys FROM YieldSnapshot ys
            WHERE ys.token IN :tokens
            AND ys.timestamp = (
                SELECT MAX(ys2.timestamp)
                FROM YieldSnapshot ys2
                WHERE ys2.protocol = ys.protocol
                AND ys2.token = ys.token
            )
            ORDER BY ys.apy DESC
            """)
    List<YieldSnapshot> findLatestByTokenIn(@Param("tokens") List<String> tokens);

    /**
     * Get historical snapshots for a protocol and token.
     * Used for trend analysis and average calculations.
     *
     * @param protocol The protocol entity
     * @param token    Token symbol
     * @param since    Start time for the query
     * @return Snapshots since the given time, ordered by timestamp
     */
    List<YieldSnapshot> findByProtocolAndTokenAndTimestampAfterOrderByTimestampAsc(
            Protocol protocol, String token, Instant since);

    /**
     * Get historical snapshots with a limit.
     * Useful for recent history without date filtering.
     *
     * @param protocol The protocol entity
     * @param token    Token symbol
     * @return Most recent snapshots, descending order
     */
    List<YieldSnapshot> findTop100ByProtocolAndTokenOrderByTimestampDesc(
            Protocol protocol, String token);

    /**
     * Calculate average APY over a time period.
     * More reliable than current rate for yield estimation.
     *
     * @param protocol The protocol entity
     * @param token    Token symbol
     * @param since    Start time for averaging
     * @return Average APY as BigDecimal, or null if no data
     */
    @Query("""
            SELECT AVG(ys.apy)
            FROM YieldSnapshot ys
            WHERE ys.protocol = :protocol
            AND ys.token = :token
            AND ys.timestamp >= :since
            """)
    Double calculateAverageApy(
            @Param("protocol") Protocol protocol,
            @Param("token") String token,
            @Param("since") Instant since);

    /**
     * Get snapshots from the last N hours.
     * Useful for data freshness checks.
     *
     * @param protocol   The protocol entity
     * @param hoursAgo   How many hours back to look
     * @return Recent snapshots
     */
    @Query("""
            SELECT ys FROM YieldSnapshot ys
            WHERE ys.protocol = :protocol
            AND ys.timestamp >= :since
            ORDER BY ys.timestamp DESC
            """)
    List<YieldSnapshot> findRecentSnapshots(
            @Param("protocol") Protocol protocol,
            @Param("since") Instant since);

    /**
     * Count snapshots for a protocol (used for statistics).
     *
     * @param protocol The protocol entity
     * @return Number of snapshots stored
     */
    long countByProtocol(Protocol protocol);

    /**
     * Delete old snapshots to manage database size.
     * Keep recent data, purge old entries.
     *
     * @param before Delete snapshots older than this timestamp
     * @return Number of deleted records
     */
    long deleteByTimestampBefore(Instant before);

    /**
     * Get snapshots for a chain (via protocol relationship).
     *
     * @param chain The blockchain network
     * @return Latest snapshots for protocols on that chain
     */
    @Query("""
            SELECT ys FROM YieldSnapshot ys
            WHERE ys.protocol.chain = :chain
            AND ys.timestamp = (
                SELECT MAX(ys2.timestamp)
                FROM YieldSnapshot ys2
                WHERE ys2.protocol = ys.protocol
                AND ys2.token = ys.token
            )
            ORDER BY ys.apy DESC
            """)
    List<YieldSnapshot> findLatestByChain(@Param("chain") Chain chain);

    /**
     * Get snapshots for a chain and specific tokens.
     *
     * @param chain  The blockchain network
     * @param tokens List of token symbols
     * @return Latest matching snapshots
     */
    @Query("""
            SELECT ys FROM YieldSnapshot ys
            WHERE ys.protocol.chain = :chain
            AND ys.token IN :tokens
            AND ys.timestamp = (
                SELECT MAX(ys2.timestamp)
                FROM YieldSnapshot ys2
                WHERE ys2.protocol = ys.protocol
                AND ys2.token = ys.token
            )
            ORDER BY ys.apy DESC
            """)
    List<YieldSnapshot> findLatestByChainAndTokenIn(
            @Param("chain") Chain chain,
            @Param("tokens") List<String> tokens);
}
