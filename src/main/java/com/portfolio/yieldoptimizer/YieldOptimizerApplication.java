package com.portfolio.yieldoptimizer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * DeFi Yield Optimizer Application
 *
 * A Spring Boot application that helps optimize DeFi yield farming for small portfolios
 * by calculating real APY after accounting for gas costs. This is crucial for understanding
 * which DeFi opportunities actually make economic sense for small capital amounts.
 *
 * Key Features:
 * - Fetches yield data from DeFi protocols (starting with Aave on Arbitrum)
 * - Calculates real APY after gas costs
 * - Provides REST API for accessing yield data and optimization suggestions
 * - Scheduled data collection for historical tracking
 *
 * Why Gas Costs Matter:
 * For a $2000 portfolio on Ethereum mainnet:
 * - Round-trip gas (approve + deposit + withdraw): ~$30-50
 * - At 5% APY, you'd need to hold for 100+ days just to break even on gas!
 *
 * On Arbitrum (L2):
 * - Round-trip gas: ~$0.50-1.00
 * - Break-even time at 5% APY: ~4-7 days
 *
 * This is why we focus on Arbitrum for small portfolios.
 */
@SpringBootApplication
@EnableScheduling
public class YieldOptimizerApplication {

    public static void main(String[] args) {
        SpringApplication.run(YieldOptimizerApplication.class, args);
    }
}
