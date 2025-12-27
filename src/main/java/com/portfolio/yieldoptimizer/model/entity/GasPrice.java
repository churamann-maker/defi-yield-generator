package com.portfolio.yieldoptimizer.model.entity;

import com.portfolio.yieldoptimizer.model.enums.Chain;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Tracks gas prices for each blockchain.
 *
 * Understanding Gas:
 * =================
 * Gas is the computational cost unit in Ethereum and compatible chains.
 * You pay: (Gas Units × Gas Price) in the chain's native token.
 *
 * Components:
 * - Gas Units: Fixed cost for each operation (approve ≈ 50k, deposit ≈ 150k)
 * - Gas Price: Market rate in Gwei (1 Gwei = 10^-9 ETH)
 * - ETH Price: Converts gas cost to USD
 *
 * Example on Ethereum mainnet:
 * - Deposit gas: 150,000 units
 * - Gas price: 30 Gwei
 * - ETH price: $3,000
 * - Cost = 150,000 × 30 × 10^-9 × 3,000 = $13.50
 *
 * On Arbitrum (L2):
 * - Same deposit: 150,000 units
 * - Gas price: 0.1 Gwei
 * - ETH price: $3,000
 * - Cost = 150,000 × 0.1 × 10^-9 × 3,000 = $0.045
 *
 * This 300x difference is why L2s are essential for small portfolios!
 *
 * Gas Price Types:
 * - Base Fee: Algorithmically determined, gets burned (EIP-1559)
 * - Priority Fee (Tip): Extra payment for faster inclusion
 * - Total = Base Fee + Priority Fee
 *
 * We track the total gas price for simplicity.
 */
@Entity
@Table(name = "gas_prices",
        indexes = @Index(name = "idx_gas_chain_time", columnList = "chain, timestamp"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GasPrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Which blockchain this gas price is for.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Chain chain;

    /**
     * Current gas price in Gwei.
     *
     * Typical ranges:
     * - Ethereum: 10-200 Gwei (volatile, spikes during congestion)
     * - Arbitrum: 0.01-0.5 Gwei
     * - Optimism: 0.001-0.01 Gwei
     *
     * Using BigDecimal for precision with small L2 gas prices.
     */
    @Column(name = "gas_price_gwei", nullable = false, precision = 20, scale = 9)
    private BigDecimal gasPriceGwei;

    /**
     * Current ETH price in USD.
     *
     * Needed to convert gas costs to USD.
     * In production, this should be fetched from a price oracle
     * like Chainlink or from exchanges.
     */
    @Column(name = "eth_price_usd", nullable = false, precision = 15, scale = 2)
    private BigDecimal ethPriceUsd;

    /**
     * Base fee component (for EIP-1559 chains).
     * Optional - used for more accurate estimates.
     */
    @Column(name = "base_fee_gwei", precision = 20, scale = 9)
    private BigDecimal baseFeeGwei;

    /**
     * Priority fee (tip) component.
     * Optional - used for more accurate estimates.
     */
    @Column(name = "priority_fee_gwei", precision = 20, scale = 9)
    private BigDecimal priorityFeeGwei;

    /**
     * When this gas price was recorded.
     */
    @Column(nullable = false)
    private Instant timestamp;

    /**
     * Source of gas price data.
     * Could be: "rpc", "etherscan", "blocknative", etc.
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
     * Calculate gas cost in USD for a given number of gas units.
     *
     * Formula: gasUnits × gasPriceGwei × 10^-9 × ethPriceUSD
     *
     * @param gasUnits Number of gas units for the operation
     * @return Cost in USD
     */
    public BigDecimal calculateCostUsd(long gasUnits) {
        // gasUnits × gasPriceGwei × 10^-9 × ethPriceUSD
        BigDecimal gweiToEth = new BigDecimal("0.000000001"); // 10^-9
        return BigDecimal.valueOf(gasUnits)
                .multiply(gasPriceGwei)
                .multiply(gweiToEth)
                .multiply(ethPriceUsd);
    }

    /**
     * Check if this gas price data is considered fresh.
     *
     * @param maxAgeMinutes Maximum age in minutes
     * @return true if data is newer than maxAgeMinutes
     */
    public boolean isFresh(int maxAgeMinutes) {
        return timestamp.plusSeconds(maxAgeMinutes * 60L).isAfter(Instant.now());
    }
}
