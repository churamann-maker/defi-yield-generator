package com.portfolio.yieldoptimizer.model.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Point-in-time snapshot of yield data for a specific token in a protocol.
 *
 * DeFi yields are highly variable - they change based on:
 * - Supply/demand for borrowing (lending protocols)
 * - Trading volume (DEXs)
 * - Token emission schedules (farming rewards)
 *
 * We collect snapshots hourly to:
 * 1. Show current rates
 * 2. Calculate historical averages (more reliable than current rate)
 * 3. Identify trends (is yield increasing or decreasing?)
 *
 * APY vs APR:
 * - APR (Annual Percentage Rate): Simple interest, no compounding
 * - APY (Annual Percentage Yield): Includes compounding
 *
 * For lending protocols like Aave, rates are typically expressed as APY
 * with continuous compounding. Formula:
 * APY = (1 + APR/n)^n - 1, where n = compounding periods per year
 *
 * Aave uses per-second compounding, so APY ≈ e^APR - 1
 */
@Entity
@Table(name = "yield_snapshots",
        indexes = {
                @Index(name = "idx_yield_protocol_token_time",
                        columnList = "protocol_id, token, timestamp"),
                @Index(name = "idx_yield_timestamp", columnList = "timestamp")
        })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class YieldSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * The protocol this yield data belongs to.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "protocol_id", nullable = false)
    private Protocol protocol;

    /**
     * Token symbol (e.g., "USDC", "DAI", "ETH").
     * This is the asset you would deposit to earn this yield.
     */
    @Column(nullable = false, length = 20)
    private String token;

    /**
     * Token contract address for verification.
     * Important because there can be multiple tokens with same symbol.
     */
    @Column(name = "token_address", length = 42)
    private String tokenAddress;

    /**
     * Current Annual Percentage Yield.
     *
     * Stored as percentage (e.g., 5.25 means 5.25% APY).
     * Using BigDecimal for financial precision - never use double for money!
     *
     * Scale of 4 allows for precision like 5.1234%
     */
    @Column(nullable = false, precision = 10, scale = 4)
    private BigDecimal apy;

    /**
     * Total Value Locked in this specific pool (in USD).
     *
     * Higher TVL indicates:
     * - More user trust
     * - Better liquidity (easier to enter/exit)
     * - Lower slippage for large deposits
     *
     * For $2000 portfolio, any pool with TVL > $1M is sufficient.
     */
    @Column(precision = 20, scale = 2)
    private BigDecimal tvl;

    /**
     * Available liquidity for withdrawal (in token units).
     *
     * For lending protocols, this is the amount available to borrow.
     * If utilization is high (low liquidity), you might not be able
     * to withdraw immediately.
     *
     * Utilization Rate = (Total Borrowed) / (Total Supplied)
     * High utilization (>80%) often means higher yields but liquidity risk.
     */
    @Column(precision = 30, scale = 8)
    private BigDecimal liquidity;

    /**
     * Utilization rate as a percentage (0-100).
     * Shows what percentage of deposits are currently borrowed.
     */
    @Column(name = "utilization_rate", precision = 5, scale = 2)
    private BigDecimal utilizationRate;

    /**
     * Borrow APY (for lending protocols).
     * The rate borrowers pay - always higher than supply APY.
     * The spread is protocol revenue + reserve factor.
     */
    @Column(name = "borrow_apy", precision = 10, scale = 4)
    private BigDecimal borrowApy;

    /**
     * Additional token rewards APY (optional).
     *
     * Many protocols distribute governance tokens to users.
     * This APY is the value of those rewards.
     *
     * WARNING: Reward APY can be misleading because:
     * - Reward tokens are volatile
     * - Programs can end suddenly
     * - Selling pressure from farming can tank token price
     */
    @Column(name = "reward_apy", precision = 10, scale = 4)
    private BigDecimal rewardApy;

    /**
     * When this snapshot was taken.
     */
    @Column(nullable = false)
    private Instant timestamp;

    /**
     * Source of this data (e.g., "thegraph-aave-v3", "direct-rpc").
     * Useful for debugging data discrepancies.
     */
    @Column(length = 50)
    private String source;

    @PrePersist
    protected void onCreate() {
        if (timestamp == null) {
            timestamp = Instant.now();
        }
    }

    /**
     * Returns the total APY including rewards.
     * Use with caution - reward APY may not be sustainable.
     */
    public BigDecimal getTotalApy() {
        if (rewardApy != null) {
            return apy.add(rewardApy);
        }
        return apy;
    }

    /**
     * Checks if this snapshot is considered stale.
     *
     * @param maxAgeHours Maximum age in hours before data is stale
     * @return true if snapshot is older than maxAgeHours
     */
    public boolean isStale(int maxAgeHours) {
        return timestamp.plusSeconds(maxAgeHours * 3600L).isBefore(Instant.now());
    }
}
