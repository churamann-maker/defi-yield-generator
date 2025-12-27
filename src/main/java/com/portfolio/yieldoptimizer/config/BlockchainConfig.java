package com.portfolio.yieldoptimizer.config;

import com.portfolio.yieldoptimizer.model.enums.Chain;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;

import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

/**
 * Configuration for blockchain connections and gas parameters.
 *
 * This configuration class:
 * 1. Loads chain-specific settings from application.yml
 * 2. Creates Web3j instances for blockchain RPC calls
 * 3. Provides gas cost constants for different operations
 *
 * Why we need this:
 * - Each chain has different gas prices and costs
 * - RPC endpoints vary by chain
 * - Gas units for operations can differ slightly
 *
 * Gas Units by Operation:
 * =======================
 * These are approximate gas units for common DeFi operations.
 * Actual costs vary by contract complexity and state changes.
 *
 * - ERC20 Approve: ~50,000 gas
 *   First-time permission for protocol to spend your tokens
 *
 * - Aave Deposit: ~150,000-300,000 gas
 *   Deposits token and mints aToken
 *
 * - Aave Withdraw: ~150,000-300,000 gas
 *   Burns aToken and returns underlying
 *
 * - Uniswap V3 LP: ~300,000-500,000 gas
 *   More complex due to concentrated liquidity
 */
@Configuration
@ConfigurationProperties(prefix = "blockchain")
@Getter
@Setter
public class BlockchainConfig {

    /**
     * Chain-specific configurations loaded from application.yml.
     */
    private ChainConfig arbitrum = new ChainConfig();
    private ChainConfig ethereum = new ChainConfig();
    private ChainConfig optimism = new ChainConfig();

    /**
     * Gas units for standard operations.
     * These are conservative estimates.
     */
    public static final long APPROVE_GAS_UNITS = 50_000L;
    public static final long DEPOSIT_GAS_UNITS = 200_000L;  // Aave deposit
    public static final long WITHDRAW_GAS_UNITS = 200_000L; // Aave withdraw

    /**
     * Map of Web3j instances per chain.
     * Lazily initialized on first access.
     */
    private final Map<Chain, Web3j> web3jInstances = new EnumMap<>(Chain.class);

    /**
     * Configuration for a single blockchain.
     */
    @Data
    public static class ChainConfig {
        private String rpcUrl;
        private int chainId;
        private BigDecimal gasPriceGwei = BigDecimal.ZERO;
        private BigDecimal ethPriceUsd = new BigDecimal("3000");
        private GasUnits gasUnits = new GasUnits();
    }

    /**
     * Gas unit configuration for operations.
     */
    @Data
    public static class GasUnits {
        private long approve = APPROVE_GAS_UNITS;
        private long deposit = DEPOSIT_GAS_UNITS;
        private long withdraw = WITHDRAW_GAS_UNITS;
    }

    /**
     * Get configuration for a specific chain.
     *
     * @param chain The blockchain network
     * @return Chain configuration
     */
    public ChainConfig getChainConfig(Chain chain) {
        return switch (chain) {
            case ARBITRUM -> arbitrum;
            case ETHEREUM -> ethereum;
            case OPTIMISM -> optimism;
            case POLYGON -> throw new UnsupportedOperationException("Polygon not configured yet");
        };
    }

    /**
     * Get or create a Web3j instance for a chain.
     *
     * Web3j is used for:
     * - Reading blockchain state (balances, contract data)
     * - Getting current gas prices
     * - Sending transactions (if needed)
     *
     * @param chain The blockchain network
     * @return Web3j instance for the chain
     */
    public Web3j getWeb3j(Chain chain) {
        return web3jInstances.computeIfAbsent(chain, c -> {
            ChainConfig config = getChainConfig(c);
            return Web3j.build(new HttpService(config.getRpcUrl()));
        });
    }

    /**
     * Calculate total gas units for a complete DeFi operation.
     * Includes: approve + deposit + withdraw (round trip)
     *
     * @param chain The blockchain network
     * @return Total gas units
     */
    public long getRoundTripGasUnits(Chain chain) {
        ChainConfig config = getChainConfig(chain);
        GasUnits units = config.getGasUnits();
        return units.getApprove() + units.getDeposit() + units.getWithdraw();
    }

    /**
     * Calculate gas cost in USD for a given number of gas units.
     *
     * Formula: gasUnits × gasPriceGwei × 10^-9 × ethPriceUSD
     *
     * @param chain    The blockchain network
     * @param gasUnits Number of gas units
     * @return Cost in USD
     */
    public BigDecimal calculateGasCostUsd(Chain chain, long gasUnits) {
        ChainConfig config = getChainConfig(chain);
        BigDecimal gweiToEth = new BigDecimal("0.000000001"); // 10^-9

        return BigDecimal.valueOf(gasUnits)
                .multiply(config.getGasPriceGwei())
                .multiply(gweiToEth)
                .multiply(config.getEthPriceUsd());
    }

    /**
     * Calculate round-trip gas cost for a chain.
     * This is the total cost to deposit and later withdraw.
     *
     * @param chain The blockchain network
     * @return Round-trip cost in USD
     */
    public BigDecimal calculateRoundTripGasCostUsd(Chain chain) {
        return calculateGasCostUsd(chain, getRoundTripGasUnits(chain));
    }

    /**
     * Get comparison of gas costs across chains.
     * Useful for showing users why L2s are better for small amounts.
     *
     * @return Map of chain to round-trip gas cost
     */
    public Map<Chain, BigDecimal> compareGasCosts() {
        Map<Chain, BigDecimal> comparison = new EnumMap<>(Chain.class);

        for (Chain chain : Chain.values()) {
            try {
                comparison.put(chain, calculateRoundTripGasCostUsd(chain));
            } catch (UnsupportedOperationException e) {
                // Skip chains that aren't configured
            }
        }

        return comparison;
    }

    /**
     * Log the configured gas costs on startup.
     */
    @PostConstruct
    public void logConfiguration() {
        org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(BlockchainConfig.class);

        log.info("Blockchain configuration loaded:");
        log.info("  Arbitrum - RPC: {}, Gas: {} Gwei, ETH: ${}",
                arbitrum.getRpcUrl(),
                arbitrum.getGasPriceGwei(),
                arbitrum.getEthPriceUsd());
        log.info("  Estimated round-trip gas cost on Arbitrum: ${}",
                calculateRoundTripGasCostUsd(Chain.ARBITRUM).setScale(4, java.math.RoundingMode.HALF_UP));
    }
}
