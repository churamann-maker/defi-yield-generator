package com.portfolio.yieldoptimizer.calculator;

import com.portfolio.yieldoptimizer.config.BlockchainConfig;
import com.portfolio.yieldoptimizer.model.dto.YieldResult;
import com.portfolio.yieldoptimizer.model.entity.GasPrice;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.repository.GasPriceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Unit tests for YieldCalculator.
 *
 * These tests verify the core financial calculations that determine
 * whether a DeFi opportunity is profitable for small portfolios.
 *
 * Key scenarios tested:
 * - Basic yield calculations
 * - Real APY after gas costs
 * - Breakeven day calculations
 * - Edge cases (zero APY, negative yields)
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class YieldCalculatorTest {

    @Mock
    private GasPriceRepository gasPriceRepository;

    @Mock
    private BlockchainConfig blockchainConfig;

    private GasCostCalculator gasCostCalculator;
    private YieldCalculator yieldCalculator;

    @BeforeEach
    void setUp() {
        // Setup mock gas price data for Arbitrum
        GasPrice arbitrumGas = GasPrice.builder()
                .chain(Chain.ARBITRUM)
                .gasPriceGwei(new BigDecimal("0.1"))
                .ethPriceUsd(new BigDecimal("3000"))
                .timestamp(Instant.now())
                .build();

        when(gasPriceRepository.findTopByChainOrderByTimestampDesc(Chain.ARBITRUM))
                .thenReturn(Optional.of(arbitrumGas));

        // Setup mock blockchain config
        BlockchainConfig.ChainConfig arbitrumConfig = new BlockchainConfig.ChainConfig();
        arbitrumConfig.setGasPriceGwei(new BigDecimal("0.1"));
        arbitrumConfig.setEthPriceUsd(new BigDecimal("3000"));

        when(blockchainConfig.getChainConfig(Chain.ARBITRUM)).thenReturn(arbitrumConfig);

        gasCostCalculator = new GasCostCalculator(blockchainConfig, gasPriceRepository);
        yieldCalculator = new YieldCalculator(gasCostCalculator);
    }

    @Nested
    @DisplayName("Expected Yield Calculations")
    class ExpectedYieldTests {

        @Test
        @DisplayName("Should calculate expected yield for $2000 at 5% APY over 30 days")
        void shouldCalculateExpectedYield() {
            // Given
            BigDecimal apy = new BigDecimal("5");
            BigDecimal amount = new BigDecimal("2000");
            int days = 30;

            // When
            BigDecimal expectedYield = yieldCalculator.calculateExpectedYield(apy, amount, days);

            // Then
            // Expected: $2000 × 0.05 × (30/365) = $8.22
            assertEquals(0, expectedYield.compareTo(new BigDecimal("8.2192")), 0.01,
                    "Expected yield should be approximately $8.22");
        }

        @Test
        @DisplayName("Should calculate expected yield for full year")
        void shouldCalculateYearlyYield() {
            // Given
            BigDecimal apy = new BigDecimal("5");
            BigDecimal amount = new BigDecimal("2000");
            int days = 365;

            // When
            BigDecimal expectedYield = yieldCalculator.calculateExpectedYield(apy, amount, days);

            // Then
            // Expected: $2000 × 0.05 = $100
            assertEquals(new BigDecimal("100.0000"), expectedYield,
                    "Yearly yield should be exactly $100");
        }

        @Test
        @DisplayName("Should handle zero APY")
        void shouldHandleZeroApy() {
            // Given
            BigDecimal apy = BigDecimal.ZERO;
            BigDecimal amount = new BigDecimal("2000");
            int days = 30;

            // When
            BigDecimal expectedYield = yieldCalculator.calculateExpectedYield(apy, amount, days);

            // Then
            assertEquals(BigDecimal.ZERO.setScale(4), expectedYield,
                    "Zero APY should yield zero");
        }
    }

    @Nested
    @DisplayName("Real APY Calculations")
    class RealApyTests {

        @Test
        @DisplayName("Should calculate real APY after gas costs")
        void shouldCalculateRealApy() {
            // Given
            BigDecimal nominalApy = new BigDecimal("5");
            BigDecimal amount = new BigDecimal("2000");
            int days = 30;
            BigDecimal gasCost = new BigDecimal("1"); // $1 gas on Arbitrum

            // When
            BigDecimal realApy = yieldCalculator.calculateRealApy(
                    nominalApy, amount, days, gasCost);

            // Then
            // Expected yield: $8.22, minus $1 gas = $7.22
            // Real APY: ($7.22 / $2000) × (365/30) × 100 ≈ 4.39%
            assertTrue(realApy.compareTo(new BigDecimal("4")) > 0,
                    "Real APY should be greater than 4%");
            assertTrue(realApy.compareTo(new BigDecimal("5")) < 0,
                    "Real APY should be less than nominal 5%");
        }

        @Test
        @DisplayName("Should return negative real APY when gas exceeds yield")
        void shouldReturnNegativeApyWhenGasExceedsYield() {
            // Given
            BigDecimal nominalApy = new BigDecimal("5");
            BigDecimal amount = new BigDecimal("2000");
            int days = 30;
            BigDecimal gasCost = new BigDecimal("50"); // $50 gas on Ethereum

            // When
            BigDecimal realApy = yieldCalculator.calculateRealApy(
                    nominalApy, amount, days, gasCost);

            // Then
            // Expected yield: $8.22, minus $50 gas = -$41.78
            assertTrue(realApy.compareTo(BigDecimal.ZERO) < 0,
                    "Real APY should be negative when gas exceeds yield");
        }
    }

    @Nested
    @DisplayName("Breakeven Calculations")
    class BreakevenTests {

        @Test
        @DisplayName("Should calculate breakeven days correctly")
        void shouldCalculateBreakevenDays() {
            // Given
            BigDecimal nominalApy = new BigDecimal("5");
            BigDecimal amount = new BigDecimal("2000");
            BigDecimal gasCost = new BigDecimal("1"); // $1 gas

            // When
            BigDecimal breakevenDays = yieldCalculator.calculateBreakevenDays(
                    nominalApy, amount, gasCost);

            // Then
            // Daily yield: $2000 × 0.05 / 365 = $0.274
            // Breakeven: $1 / $0.274 = 3.65 days
            assertTrue(breakevenDays.compareTo(new BigDecimal("3")) > 0,
                    "Breakeven should be greater than 3 days");
            assertTrue(breakevenDays.compareTo(new BigDecimal("5")) < 0,
                    "Breakeven should be less than 5 days");
        }

        @Test
        @DisplayName("Should calculate long breakeven for Ethereum mainnet gas")
        void shouldCalculateLongBreakevenForHighGas() {
            // Given
            BigDecimal nominalApy = new BigDecimal("5");
            BigDecimal amount = new BigDecimal("2000");
            BigDecimal gasCost = new BigDecimal("50"); // $50 gas on mainnet

            // When
            BigDecimal breakevenDays = yieldCalculator.calculateBreakevenDays(
                    nominalApy, amount, gasCost);

            // Then
            // Breakeven: $50 / $0.274 = 182.5 days
            assertTrue(breakevenDays.compareTo(new BigDecimal("180")) > 0,
                    "Breakeven for high gas should be > 180 days");
        }
    }

    @Nested
    @DisplayName("Complete Calculation Tests")
    class CompleteCalculationTests {

        @Test
        @DisplayName("Should perform complete calculation with all metrics")
        void shouldPerformCompleteCalculation() {
            // Given
            BigDecimal nominalApy = new BigDecimal("5");
            BigDecimal amount = new BigDecimal("2000");
            int days = 30;

            // When
            YieldResult result = yieldCalculator.calculateComplete(
                    nominalApy, amount, days, Chain.ARBITRUM, true);

            // Then
            assertNotNull(result);
            assertNotNull(result.getRealApy());
            assertNotNull(result.getBreakevenDays());
            assertNotNull(result.getTotalGasCostUsd());
            assertNotNull(result.getRecommendation());

            // Verify the calculation is profitable for Arbitrum
            assertTrue(result.getProfitableForTimeHorizon(),
                    "Should be profitable on Arbitrum with low gas");
        }

        @Test
        @DisplayName("Should generate appropriate recommendation for profitable scenario")
        void shouldGenerateRecommendationForProfitable() {
            // Given
            BigDecimal nominalApy = new BigDecimal("5");
            BigDecimal amount = new BigDecimal("2000");
            int days = 30;

            // When
            YieldResult result = yieldCalculator.calculateComplete(
                    nominalApy, amount, days, Chain.ARBITRUM, true);

            // Then
            assertNotNull(result.getRecommendation());
            assertFalse(result.getRecommendation().contains("Warning"),
                    "Should not contain warning for profitable scenario");
        }
    }

    @Nested
    @DisplayName("Minimum Requirements Tests")
    class MinimumRequirementsTests {

        @Test
        @DisplayName("Should calculate minimum APY to break even")
        void shouldCalculateMinimumApy() {
            // Given
            BigDecimal amount = new BigDecimal("2000");
            BigDecimal gasCost = new BigDecimal("10");
            int days = 30;

            // When
            BigDecimal minApy = yieldCalculator.calculateMinimumApyToBreakeven(
                    amount, gasCost, days);

            // Then
            // For $10 gas over 30 days on $2000:
            // minAPY = ($10 / $2000) × (365/30) × 100 = 6.08%
            assertTrue(minApy.compareTo(new BigDecimal("6")) > 0,
                    "Minimum APY should be > 6%");
        }

        @Test
        @DisplayName("Should calculate minimum deposit to break even")
        void shouldCalculateMinimumDeposit() {
            // Given
            BigDecimal apy = new BigDecimal("5");
            BigDecimal gasCost = new BigDecimal("10");
            int days = 30;

            // When
            BigDecimal minDeposit = yieldCalculator.calculateMinimumDeposit(
                    apy, gasCost, days);

            // Then
            // For 5% APY with $10 gas over 30 days:
            // minDeposit = $10 / (0.05 × 30/365) = $2433
            assertTrue(minDeposit.compareTo(new BigDecimal("2000")) > 0,
                    "Minimum deposit should be > $2000");
        }
    }

    @Test
    @DisplayName("Should demonstrate L2 vs mainnet gas difference")
    void shouldDemonstrateL2VsMainnetDifference() {
        // Given: Same yield opportunity on Arbitrum vs hypothetical mainnet scenario
        BigDecimal nominalApy = new BigDecimal("5");
        BigDecimal amount = new BigDecimal("2000");
        int days = 30;

        // Arbitrum: ~$0.14 gas (with mocked data)
        BigDecimal arbitrumGas = gasCostCalculator.calculateTotalGasCost(Chain.ARBITRUM);

        // Calculate real APY for Arbitrum
        BigDecimal arbitrumRealApy = yieldCalculator.calculateRealApy(
                nominalApy, amount, days, arbitrumGas);

        // Simulate mainnet with $50 gas
        BigDecimal mainnetGas = new BigDecimal("50");
        BigDecimal mainnetRealApy = yieldCalculator.calculateRealApy(
                nominalApy, amount, days, mainnetGas);

        // Then
        assertTrue(arbitrumRealApy.compareTo(mainnetRealApy) > 0,
                "Arbitrum real APY should be much higher than mainnet");
        assertTrue(mainnetRealApy.compareTo(BigDecimal.ZERO) < 0,
                "Mainnet should have negative real APY due to high gas");
    }
}
