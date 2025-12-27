package com.portfolio.yieldoptimizer.config;

import com.portfolio.yieldoptimizer.model.entity.GasPrice;
import com.portfolio.yieldoptimizer.model.entity.Protocol;
import com.portfolio.yieldoptimizer.model.entity.YieldSnapshot;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.model.enums.ProtocolType;
import com.portfolio.yieldoptimizer.repository.GasPriceRepository;
import com.portfolio.yieldoptimizer.repository.ProtocolRepository;
import com.portfolio.yieldoptimizer.repository.YieldSnapshotRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Initializes sample data for development and testing.
 *
 * This class:
 * 1. Creates protocol entries for Aave on Arbitrum
 * 2. Adds sample yield snapshots
 * 3. Sets up initial gas price data
 *
 * Only runs in development profile to avoid polluting production data.
 * For production, data comes from the scheduled collectors.
 */
@Configuration
@RequiredArgsConstructor
public class DataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    /**
     * Initialize sample data on application startup.
     *
     * Creates:
     * - Aave V3 protocol on Arbitrum
     * - Sample yield snapshots for USDC, DAI, USDT
     * - Initial gas price entries
     */
    @Bean
    @Profile("!production")
    public CommandLineRunner initializeData(
            ProtocolRepository protocolRepository,
            YieldSnapshotRepository snapshotRepository,
            GasPriceRepository gasPriceRepository,
            BlockchainConfig blockchainConfig) {

        return args -> {
            log.info("Initializing sample data for development...");

            // Create Aave V3 protocol
            Protocol aave = protocolRepository.findByNameAndChain("Aave V3", Chain.ARBITRUM)
                    .orElseGet(() -> {
                        Protocol protocol = Protocol.builder()
                                .name("Aave V3")
                                .chain(Chain.ARBITRUM)
                                .type(ProtocolType.LENDING)
                                .contractAddress("0xa97684ead0e402dC232d5A977953DF7ECBaB3CDb")
                                .website("https://app.aave.com")
                                .totalTvlUsd(500_000_000.0)
                                .active(true)
                                .build();
                        return protocolRepository.save(protocol);
                    });

            log.info("Created/found protocol: {} on {}", aave.getName(), aave.getChain());

            // Create sample yield snapshots if none exist
            if (snapshotRepository.countByProtocol(aave) == 0) {
                log.info("Creating sample yield snapshots...");

                // USDC snapshot
                snapshotRepository.save(YieldSnapshot.builder()
                        .protocol(aave)
                        .token("USDC")
                        .tokenAddress("0xaf88d065e77c8cC2239327C5EDb3A432268e5831")
                        .apy(new BigDecimal("4.52"))
                        .borrowApy(new BigDecimal("6.78"))
                        .utilizationRate(new BigDecimal("72.5"))
                        .liquidity(new BigDecimal("45000000"))
                        .tvl(new BigDecimal("163000000"))
                        .timestamp(Instant.now())
                        .source("sample-data")
                        .build());

                // DAI snapshot
                snapshotRepository.save(YieldSnapshot.builder()
                        .protocol(aave)
                        .token("DAI")
                        .tokenAddress("0xDA10009cBd5D07dd0CeCc66161FC93D7c9000da1")
                        .apy(new BigDecimal("4.21"))
                        .borrowApy(new BigDecimal("5.89"))
                        .utilizationRate(new BigDecimal("68.3"))
                        .liquidity(new BigDecimal("12000000"))
                        .tvl(new BigDecimal("37000000"))
                        .timestamp(Instant.now())
                        .source("sample-data")
                        .build());

                // USDT snapshot
                snapshotRepository.save(YieldSnapshot.builder()
                        .protocol(aave)
                        .token("USDT")
                        .tokenAddress("0xFd086bC7CD5C481DCC9C85ebE478A1C0b69FCbb9")
                        .apy(new BigDecimal("3.98"))
                        .borrowApy(new BigDecimal("5.45"))
                        .utilizationRate(new BigDecimal("65.1"))
                        .liquidity(new BigDecimal("28000000"))
                        .tvl(new BigDecimal("80000000"))
                        .timestamp(Instant.now())
                        .source("sample-data")
                        .build());

                log.info("Created sample yield snapshots for USDC, DAI, USDT");
            }

            // Create initial gas prices
            if (!gasPriceRepository.hasRecentData(
                    Chain.ARBITRUM, Instant.now().minusSeconds(3600))) {

                log.info("Creating initial gas price entries...");

                // Arbitrum gas price
                gasPriceRepository.save(GasPrice.builder()
                        .chain(Chain.ARBITRUM)
                        .gasPriceGwei(new BigDecimal("0.1"))
                        .ethPriceUsd(new BigDecimal("3000"))
                        .timestamp(Instant.now())
                        .source("config-default")
                        .build());

                // Ethereum gas price
                gasPriceRepository.save(GasPrice.builder()
                        .chain(Chain.ETHEREUM)
                        .gasPriceGwei(new BigDecimal("30"))
                        .ethPriceUsd(new BigDecimal("3000"))
                        .timestamp(Instant.now())
                        .source("config-default")
                        .build());

                // Optimism gas price
                gasPriceRepository.save(GasPrice.builder()
                        .chain(Chain.OPTIMISM)
                        .gasPriceGwei(new BigDecimal("0.001"))
                        .ethPriceUsd(new BigDecimal("3000"))
                        .timestamp(Instant.now())
                        .source("config-default")
                        .build());

                log.info("Created initial gas price entries");
            }

            // Log summary
            log.info("Data initialization complete!");
            log.info("  Protocols: {}", protocolRepository.count());
            log.info("  Snapshots: {}", snapshotRepository.count());
            log.info("  Gas prices: {}", gasPriceRepository.count());
        };
    }
}
