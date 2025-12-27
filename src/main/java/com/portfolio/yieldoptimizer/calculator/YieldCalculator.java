package com.portfolio.yieldoptimizer.calculator;

import com.portfolio.yieldoptimizer.model.dto.YieldResult;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Calculator for real DeFi yields after gas costs.
 *
 * The Core Problem:
 * =================
 * DeFi protocols advertise APY without considering gas costs.
 * For small portfolios, gas can eat most (or all) of your yield.
 *
 * The Math:
 * =========
 * Expected Yield = Principal × (APY / 100) × (Days / 365)
 * Real Yield = Expected Yield - Gas Costs
 * Real APY = (Real Yield / Principal) × (365 / Days) × 100
 * Breakeven Days = Gas Costs / (Principal × APY / 100 / 365)
 *
 * Example - $2000 at 5% APY, $1 gas (Arbitrum):
 * - Expected Yield (30 days): $2000 × 0.05 × (30/365) = $8.22
 * - Real Yield: $8.22 - $1.00 = $7.22
 * - Real APY: ($7.22 / $2000) × (365/30) × 100 = 4.39%
 * - Breakeven: $1.00 / ($2000 × 0.05 / 365) = 3.65 days
 *
 * Example - $2000 at 5% APY, $50 gas (Ethereum):
 * - Expected Yield (30 days): $8.22
 * - Real Yield: $8.22 - $50 = -$41.78 (LOSS!)
 * - Real APY: -25.37%
 * - Breakeven: 182.5 days (need to hold 6+ months!)
 *
 * Key Insights:
 * =============
 * 1. Gas costs are fixed, yield is proportional to principal
 *    → Larger portfolios are more gas-efficient
 *
 * 2. Gas costs are one-time, yield accumulates over time
 *    → Longer holds are more gas-efficient
 *
 * 3. L2s (Arbitrum, Optimism) have ~100x lower gas than mainnet
 *    → Essential for small portfolios
 *
 * BigDecimal Usage:
 * =================
 * All financial calculations use BigDecimal, never double/float.
 * This prevents floating-point precision errors that can cause:
 * - Incorrect rounding (pennies matter at scale)
 * - Compounding errors over many calculations
 * - Non-deterministic results
 */
@Service
@RequiredArgsConstructor
public class YieldCalculator {

    private static final Logger log = LoggerFactory.getLogger(YieldCalculator.class);

    private final GasCostCalculator gasCostCalculator;

    // Constants
    private static final BigDecimal DAYS_PER_YEAR = new BigDecimal("365");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    // Precision for calculations
    private static final int CALC_SCALE = 10;
    private static final int DISPLAY_SCALE = 4;

    /**
     * Calculate real APY after accounting for gas costs.
     *
     * This is the main calculation method that answers:
     * "What will I actually earn after gas?"
     *
     * @param nominalApy       Advertised APY from protocol (as percentage)
     * @param depositAmount    Amount to deposit in USD
     * @param timeHorizonDays  How long you plan to hold
     * @param gasCostUsd       Total gas cost (round-trip)
     * @return Real APY as percentage
     */
    public BigDecimal calculateRealApy(
            BigDecimal nominalApy,
            BigDecimal depositAmount,
            int timeHorizonDays,
            BigDecimal gasCostUsd) {

        // Calculate expected yield without gas
        BigDecimal expectedYield = calculateExpectedYield(
                nominalApy, depositAmount, timeHorizonDays);

        // Subtract gas costs
        BigDecimal realYield = expectedYield.subtract(gasCostUsd);

        // Convert back to annualized APY
        BigDecimal realApy = annualizeYield(realYield, depositAmount, timeHorizonDays);

        log.debug("Real APY calculation: nominal={}%, amount=${}, days={}, gas=${}, " +
                        "expected=${}, real=${}, realAPY={}%",
                nominalApy, depositAmount, timeHorizonDays, gasCostUsd,
                expectedYield, realYield, realApy);

        return realApy;
    }

    /**
     * Calculate expected yield over a time period (before gas).
     *
     * Formula: Principal × (APY / 100) × (Days / 365)
     *
     * @param nominalApy      APY as percentage (e.g., 5 for 5%)
     * @param depositAmount   Principal amount
     * @param timeHorizonDays Number of days
     * @return Expected yield in USD
     */
    public BigDecimal calculateExpectedYield(
            BigDecimal nominalApy,
            BigDecimal depositAmount,
            int timeHorizonDays) {

        return depositAmount
                .multiply(nominalApy)
                .divide(HUNDRED, CALC_SCALE, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(timeHorizonDays))
                .divide(DAYS_PER_YEAR, CALC_SCALE, RoundingMode.HALF_UP)
                .setScale(DISPLAY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Calculate breakeven days - how long to hold to cover gas costs.
     *
     * Formula: Gas Costs / Daily Yield
     * Where Daily Yield = Principal × (APY / 100) / 365
     *
     * If breakeven > your time horizon, you'll lose money!
     *
     * @param nominalApy    APY as percentage
     * @param depositAmount Principal amount
     * @param gasCostUsd    Total gas cost
     * @return Days needed to break even
     */
    public BigDecimal calculateBreakevenDays(
            BigDecimal nominalApy,
            BigDecimal depositAmount,
            BigDecimal gasCostUsd) {

        // Daily yield = Principal × APY% / 365
        BigDecimal dailyYield = depositAmount
                .multiply(nominalApy)
                .divide(HUNDRED, CALC_SCALE, RoundingMode.HALF_UP)
                .divide(DAYS_PER_YEAR, CALC_SCALE, RoundingMode.HALF_UP);

        // Handle zero/negative yield
        if (dailyYield.compareTo(BigDecimal.ZERO) <= 0) {
            return new BigDecimal("999999"); // Effectively infinite
        }

        // Breakeven = Gas / Daily Yield
        return gasCostUsd
                .divide(dailyYield, CALC_SCALE, RoundingMode.HALF_UP)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Annualize a yield amount to APY percentage.
     *
     * Formula: (Yield / Principal) × (365 / Days) × 100
     *
     * @param yieldAmount    Yield in USD
     * @param principal      Deposit amount
     * @param timeHorizonDays Holding period
     * @return Annualized APY as percentage
     */
    public BigDecimal annualizeYield(
            BigDecimal yieldAmount,
            BigDecimal principal,
            int timeHorizonDays) {

        if (principal.compareTo(BigDecimal.ZERO) <= 0 || timeHorizonDays <= 0) {
            return BigDecimal.ZERO;
        }

        return yieldAmount
                .divide(principal, CALC_SCALE, RoundingMode.HALF_UP)
                .multiply(DAYS_PER_YEAR)
                .divide(BigDecimal.valueOf(timeHorizonDays), CALC_SCALE, RoundingMode.HALF_UP)
                .multiply(HUNDRED)
                .setScale(DISPLAY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Perform a complete yield calculation with all details.
     *
     * This method calculates everything needed to make an informed decision:
     * - Expected yield (before gas)
     * - Real yield (after gas)
     * - Real APY
     * - Breakeven days
     * - Gas cost percentage
     * - Minimum APY/deposit for profitability
     *
     * @param nominalApy       Advertised APY percentage
     * @param depositAmount    Amount to deposit in USD
     * @param timeHorizonDays  Holding period in days
     * @param chain            Blockchain for gas calculation
     * @param includeApproval  Whether to include approval gas cost
     * @return Complete yield calculation result
     */
    public YieldResult calculateComplete(
            BigDecimal nominalApy,
            BigDecimal depositAmount,
            int timeHorizonDays,
            Chain chain,
            boolean includeApproval) {

        // Get gas costs
        GasCostCalculator.GasCostBreakdown gasBreakdown =
                gasCostCalculator.calculateGasCostBreakdown(chain);

        BigDecimal totalGasCost = includeApproval ?
                gasBreakdown.totalCost() :
                gasBreakdown.depositCost().add(gasBreakdown.withdrawalCost());

        // Calculate yields
        BigDecimal expectedYield = calculateExpectedYield(
                nominalApy, depositAmount, timeHorizonDays);

        BigDecimal realYield = expectedYield.subtract(totalGasCost);

        BigDecimal realApy = calculateRealApy(
                nominalApy, depositAmount, timeHorizonDays, totalGasCost);

        BigDecimal breakevenDays = calculateBreakevenDays(
                nominalApy, depositAmount, totalGasCost);

        // Gas cost as percentage of expected yield
        BigDecimal gasCostPercentage = expectedYield.compareTo(BigDecimal.ZERO) > 0 ?
                totalGasCost.divide(expectedYield, CALC_SCALE, RoundingMode.HALF_UP)
                        .multiply(HUNDRED)
                        .setScale(2, RoundingMode.HALF_UP) :
                HUNDRED;

        // Minimum APY to break even for this time horizon
        BigDecimal minApyToBreakeven = calculateMinimumApyToBreakeven(
                depositAmount, totalGasCost, timeHorizonDays);

        // Minimum deposit to break even for this APY
        BigDecimal minDepositToBreakeven = calculateMinimumDeposit(
                nominalApy, totalGasCost, timeHorizonDays);

        // Build result
        YieldResult result = YieldResult.builder()
                .nominalApy(nominalApy)
                .depositAmount(depositAmount)
                .timeHorizonDays(timeHorizonDays)
                .chain(chain.getId())
                .approvalGasCostUsd(gasBreakdown.approvalCost())
                .depositGasCostUsd(gasBreakdown.depositCost())
                .withdrawalGasCostUsd(gasBreakdown.withdrawalCost())
                .totalGasCostUsd(totalGasCost)
                .expectedYieldUsd(expectedYield)
                .realYieldUsd(realYield)
                .realApy(realApy)
                .gasCostPercentage(gasCostPercentage)
                .breakevenDays(breakevenDays)
                .profitableForTimeHorizon(
                        breakevenDays.compareTo(BigDecimal.valueOf(timeHorizonDays)) <= 0)
                .minimumApyToBreakeven(minApyToBreakeven)
                .minimumDepositToBreakeven(minDepositToBreakeven)
                .build();

        // Generate recommendation
        result.generateRecommendation();

        return result;
    }

    /**
     * Calculate minimum APY needed to break even for given parameters.
     *
     * Formula: (Gas / Principal) × (365 / Days) × 100
     *
     * @param depositAmount Principal amount
     * @param gasCostUsd    Gas cost
     * @param timeHorizonDays Holding period
     * @return Minimum APY percentage
     */
    public BigDecimal calculateMinimumApyToBreakeven(
            BigDecimal depositAmount,
            BigDecimal gasCostUsd,
            int timeHorizonDays) {

        if (depositAmount.compareTo(BigDecimal.ZERO) <= 0 || timeHorizonDays <= 0) {
            return BigDecimal.ZERO;
        }

        return gasCostUsd
                .divide(depositAmount, CALC_SCALE, RoundingMode.HALF_UP)
                .multiply(DAYS_PER_YEAR)
                .divide(BigDecimal.valueOf(timeHorizonDays), CALC_SCALE, RoundingMode.HALF_UP)
                .multiply(HUNDRED)
                .setScale(DISPLAY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Calculate minimum deposit needed to break even for given APY.
     *
     * Formula: Gas / (APY% × Days / 365)
     *
     * @param nominalApy    APY percentage
     * @param gasCostUsd    Gas cost
     * @param timeHorizonDays Holding period
     * @return Minimum deposit amount
     */
    public BigDecimal calculateMinimumDeposit(
            BigDecimal nominalApy,
            BigDecimal gasCostUsd,
            int timeHorizonDays) {

        if (nominalApy.compareTo(BigDecimal.ZERO) <= 0 || timeHorizonDays <= 0) {
            return new BigDecimal("999999999"); // Effectively infinite
        }

        BigDecimal yieldRatio = nominalApy
                .divide(HUNDRED, CALC_SCALE, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(timeHorizonDays))
                .divide(DAYS_PER_YEAR, CALC_SCALE, RoundingMode.HALF_UP);

        return gasCostUsd
                .divide(yieldRatio, CALC_SCALE, RoundingMode.HALF_UP)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Calculate the APY difference (nominal - real).
     * Shows the "gas tax" on your returns.
     *
     * @param nominalApy Advertised APY
     * @param realApy    Calculated real APY
     * @return APY difference
     */
    public BigDecimal calculateApyDifference(BigDecimal nominalApy, BigDecimal realApy) {
        return nominalApy.subtract(realApy).setScale(DISPLAY_SCALE, RoundingMode.HALF_UP);
    }
}
