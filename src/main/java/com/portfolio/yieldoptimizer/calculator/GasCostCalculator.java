package com.portfolio.yieldoptimizer.calculator;

import com.portfolio.yieldoptimizer.config.BlockchainConfig;
import com.portfolio.yieldoptimizer.model.entity.GasPrice;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.repository.GasPriceRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Calculator for blockchain gas costs.
 *
 * Understanding Gas Costs:
 * ========================
 * Every blockchain transaction requires "gas" - computational resources.
 * The cost formula is:
 *
 *   Gas Cost (USD) = Gas Units × Gas Price (Gwei) × 10^-9 × ETH Price (USD)
 *
 * Components:
 * - Gas Units: Fixed cost for the operation type
 * - Gas Price: Market rate (varies by congestion)
 * - ETH Price: Native token price in USD
 *
 * Why Gas Costs Matter for Small Portfolios:
 * ==========================================
 * For a $2000 portfolio at 5% APY:
 *
 * On Ethereum Mainnet (gas ~$50 round trip):
 * - Expected yield (30 days): $8.22
 * - After gas: -$41.78 LOSS!
 * - Breakeven: 365+ days
 *
 * On Arbitrum (gas ~$0.50 round trip):
 * - Expected yield (30 days): $8.22
 * - After gas: $7.72 profit
 * - Breakeven: ~4 days
 *
 * This is a 100x difference in gas costs!
 *
 * Gas Unit Constants:
 * ==================
 * These are approximate values for common DeFi operations.
 *
 * ERC20 Approve: ~50,000 gas
 * - Grants protocol permission to spend your tokens
 * - One-time per token-protocol pair
 * - Can be infinite approval (saves gas) or exact amount
 *
 * Aave Deposit: ~150,000-300,000 gas
 * - Transfers tokens to protocol
 * - Mints aTokens representing your deposit
 * - More complex = more gas
 *
 * Aave Withdraw: ~150,000-300,000 gas
 * - Burns aTokens
 * - Returns underlying tokens
 * - May include harvesting rewards
 */
@Service
@RequiredArgsConstructor
public class GasCostCalculator {

    private static final Logger log = LoggerFactory.getLogger(GasCostCalculator.class);

    private final BlockchainConfig blockchainConfig;
    private final GasPriceRepository gasPriceRepository;

    // Gas units for different operations
    public static final long APPROVE_GAS = 50_000L;
    public static final long DEPOSIT_GAS = 200_000L;
    public static final long WITHDRAW_GAS = 200_000L;

    // Gwei to ETH conversion: 1 Gwei = 10^-9 ETH
    private static final BigDecimal GWEI_TO_ETH = new BigDecimal("0.000000001");

    // Scale for financial calculations
    private static final int CALCULATION_SCALE = 10;
    private static final int DISPLAY_SCALE = 4;

    /**
     * Calculate gas cost in USD for a specific operation.
     *
     * @param chain    Blockchain network
     * @param gasUnits Number of gas units
     * @return Cost in USD
     */
    public BigDecimal calculateGasCostUsd(Chain chain, long gasUnits) {
        GasPriceData priceData = getGasPriceData(chain);

        BigDecimal cost = BigDecimal.valueOf(gasUnits)
                .multiply(priceData.gasPriceGwei())
                .multiply(GWEI_TO_ETH)
                .multiply(priceData.ethPriceUsd())
                .setScale(DISPLAY_SCALE, RoundingMode.HALF_UP);

        log.debug("Gas cost for {} units on {}: ${} ({}Gwei × ${})",
                gasUnits, chain, cost, priceData.gasPriceGwei(), priceData.ethPriceUsd());

        return cost;
    }

    /**
     * Calculate total round-trip gas cost for a complete DeFi operation.
     * Includes: approve + deposit + withdraw
     *
     * @param chain Blockchain network
     * @return Total round-trip cost in USD
     */
    public BigDecimal calculateTotalGasCost(Chain chain) {
        long totalGasUnits = APPROVE_GAS + DEPOSIT_GAS + WITHDRAW_GAS;
        return calculateGasCostUsd(chain, totalGasUnits);
    }

    /**
     * Calculate gas cost breakdown for a round-trip operation.
     *
     * @param chain Blockchain network
     * @return Breakdown of gas costs
     */
    public GasCostBreakdown calculateGasCostBreakdown(Chain chain) {
        GasPriceData priceData = getGasPriceData(chain);

        return new GasCostBreakdown(
                calculateGasCostUsd(chain, APPROVE_GAS),
                calculateGasCostUsd(chain, DEPOSIT_GAS),
                calculateGasCostUsd(chain, WITHDRAW_GAS),
                calculateTotalGasCost(chain),
                priceData.gasPriceGwei(),
                priceData.ethPriceUsd(),
                chain
        );
    }

    /**
     * Calculate round-trip cost without approval (for subsequent deposits).
     * If you've already approved the protocol, you can skip this step.
     *
     * @param chain Blockchain network
     * @return Cost without approval
     */
    public BigDecimal calculateRoundTripWithoutApproval(Chain chain) {
        long gasUnits = DEPOSIT_GAS + WITHDRAW_GAS;
        return calculateGasCostUsd(chain, gasUnits);
    }

    /**
     * Calculate the maximum gas cost (for worst-case scenarios).
     * Uses 2x the current gas price to account for spikes.
     *
     * @param chain Blockchain network
     * @return Maximum expected round-trip cost
     */
    public BigDecimal calculateMaxGasCost(Chain chain) {
        return calculateTotalGasCost(chain)
                .multiply(new BigDecimal("2"))
                .setScale(DISPLAY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Calculate the cost per day for a given deposit.
     * Useful for understanding the daily drag on returns.
     *
     * @param chain          Blockchain network
     * @param holdingDays    Expected holding period in days
     * @return Daily gas cost
     */
    public BigDecimal calculateDailyGasCost(Chain chain, int holdingDays) {
        if (holdingDays <= 0) {
            return BigDecimal.ZERO;
        }
        return calculateTotalGasCost(chain)
                .divide(BigDecimal.valueOf(holdingDays), DISPLAY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Get current gas price data for a chain.
     * First tries database (real-time), falls back to config.
     *
     * @param chain Blockchain network
     * @return Gas price data
     */
    private GasPriceData getGasPriceData(Chain chain) {
        // Try to get from database first (real-time data)
        Optional<GasPrice> dbPrice = gasPriceRepository.findTopByChainOrderByTimestampDesc(chain);

        if (dbPrice.isPresent()) {
            GasPrice gp = dbPrice.get();
            return new GasPriceData(gp.getGasPriceGwei(), gp.getEthPriceUsd());
        }

        // Fall back to configuration
        try {
            BlockchainConfig.ChainConfig config = blockchainConfig.getChainConfig(chain);
            return new GasPriceData(config.getGasPriceGwei(), config.getEthPriceUsd());
        } catch (Exception e) {
            log.warn("No gas price data for {}, using defaults", chain);
            // Ultimate fallback
            return new GasPriceData(new BigDecimal("0.1"), new BigDecimal("3000"));
        }
    }

    /**
     * Compare gas costs across all chains.
     * Helps users understand the cost differences.
     *
     * @return Comparison data for all chains
     */
    public ChainGasComparison compareAllChains() {
        BigDecimal arbitrumCost = calculateTotalGasCost(Chain.ARBITRUM);
        BigDecimal ethereumCost = calculateTotalGasCost(Chain.ETHEREUM);
        BigDecimal optimismCost = calculateTotalGasCost(Chain.OPTIMISM);

        return new ChainGasComparison(
                arbitrumCost,
                ethereumCost,
                optimismCost,
                ethereumCost.divide(arbitrumCost, 0, RoundingMode.HALF_UP).intValue()
        );
    }

    /**
     * Record for gas price data.
     */
    private record GasPriceData(BigDecimal gasPriceGwei, BigDecimal ethPriceUsd) {}

    /**
     * Detailed breakdown of gas costs.
     */
    public record GasCostBreakdown(
            BigDecimal approvalCost,
            BigDecimal depositCost,
            BigDecimal withdrawalCost,
            BigDecimal totalCost,
            BigDecimal gasPriceGwei,
            BigDecimal ethPriceUsd,
            Chain chain
    ) {
        /**
         * Get a formatted summary string.
         */
        public String getSummary() {
            return String.format(
                    "%s: $%.4f total (Approve: $%.4f, Deposit: $%.4f, Withdraw: $%.4f) @ %.4f Gwei",
                    chain, totalCost, approvalCost, depositCost, withdrawalCost, gasPriceGwei);
        }
    }

    /**
     * Comparison of gas costs across chains.
     */
    public record ChainGasComparison(
            BigDecimal arbitrumCost,
            BigDecimal ethereumCost,
            BigDecimal optimismCost,
            int ethereumToArbitrumRatio
    ) {
        /**
         * Get recommendation based on portfolio size.
         */
        public String getRecommendation(BigDecimal portfolioSize) {
            if (portfolioSize.compareTo(new BigDecimal("50000")) < 0) {
                return "For portfolio under $50k, Arbitrum is strongly recommended due to lower gas costs";
            } else if (portfolioSize.compareTo(new BigDecimal("500000")) < 0) {
                return "For portfolio $50k-$500k, Arbitrum is still preferred but Ethereum is viable for long holds";
            } else {
                return "For portfolio over $500k, gas costs are negligible - consider liquidity and rates";
            }
        }
    }
}
