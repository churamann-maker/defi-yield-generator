package com.portfolio.yieldoptimizer.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Result of yield calculations showing detailed breakdown.
 *
 * This DTO helps users understand the math behind real yield calculations.
 * It's particularly useful for the /calculate endpoint where users can
 * experiment with different scenarios.
 *
 * The Core Formula:
 * =================
 * Expected Yield = Principal × (APY / 100) × (Days / 365)
 * Real Yield = Expected Yield - Gas Costs
 * Real APY = (Real Yield / Principal) × (365 / Days) × 100
 * Breakeven Days = Gas Costs / (Principal × APY / 100 / 365)
 *
 * Example Calculations:
 * ====================
 * Inputs:
 * - Principal: $2,000
 * - Nominal APY: 5%
 * - Time Horizon: 30 days
 * - Gas Cost: $1.00
 *
 * Calculations:
 * - Daily Yield Rate: 5% / 365 = 0.0137% per day
 * - Expected Yield: $2,000 × 0.05 × (30/365) = $8.22
 * - Real Yield: $8.22 - $1.00 = $7.22
 * - Real APY: ($7.22 / $2,000) × (365/30) × 100 = 4.39%
 * - Breakeven: $1.00 / ($2,000 × 0.05 / 365) = 3.65 days
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class YieldResult {

    // ===== Input Parameters =====

    /**
     * The nominal APY as advertised by the protocol.
     */
    private BigDecimal nominalApy;

    /**
     * The deposit amount in USD.
     */
    private BigDecimal depositAmount;

    /**
     * Time horizon for the investment in days.
     */
    private Integer timeHorizonDays;

    /**
     * Chain where the yield is earned.
     */
    private String chain;

    // ===== Gas Cost Breakdown =====

    /**
     * Gas cost for token approval transaction.
     * First-time users need to approve the protocol to spend their tokens.
     * Subsequent deposits to the same pool skip this step.
     */
    private BigDecimal approvalGasCostUsd;

    /**
     * Gas cost for deposit transaction.
     */
    private BigDecimal depositGasCostUsd;

    /**
     * Gas cost for withdrawal transaction.
     */
    private BigDecimal withdrawalGasCostUsd;

    /**
     * Total round-trip gas cost (approve + deposit + withdraw).
     */
    private BigDecimal totalGasCostUsd;

    // ===== Yield Calculations =====

    /**
     * Expected yield in USD before gas costs.
     * Formula: depositAmount × (nominalApy / 100) × (timeHorizonDays / 365)
     */
    private BigDecimal expectedYieldUsd;

    /**
     * Actual yield after subtracting gas costs.
     * Formula: expectedYieldUsd - totalGasCostUsd
     *
     * Can be negative if gas costs exceed expected yield!
     */
    private BigDecimal realYieldUsd;

    /**
     * Real APY after accounting for gas costs.
     * Formula: (realYieldUsd / depositAmount) × (365 / timeHorizonDays) × 100
     *
     * This is the true annualized return you'd earn.
     */
    private BigDecimal realApy;

    /**
     * The percentage of expected yield lost to gas.
     * Formula: (totalGasCostUsd / expectedYieldUsd) × 100
     *
     * For small portfolios or short time horizons, this can exceed 100%!
     */
    private BigDecimal gasCostPercentage;

    // ===== Breakeven Analysis =====

    /**
     * Days needed to break even on gas costs.
     * Formula: totalGasCostUsd / (depositAmount × nominalApy / 100 / 365)
     *
     * If you withdraw before this, you lose money.
     */
    private BigDecimal breakevenDays;

    /**
     * Whether the investment breaks even within the time horizon.
     */
    private Boolean profitableForTimeHorizon;

    // ===== Sensitivity Analysis =====

    /**
     * Minimum APY needed to break even for this time horizon.
     * Formula: (totalGasCostUsd / depositAmount) × (365 / timeHorizonDays) × 100
     */
    private BigDecimal minimumApyToBreakeven;

    /**
     * Minimum deposit amount needed for this APY to break even.
     * Formula: totalGasCostUsd / (nominalApy / 100 × timeHorizonDays / 365)
     */
    private BigDecimal minimumDepositToBreakeven;

    // ===== Additional Info =====

    /**
     * Helpful note or recommendation based on the calculation.
     */
    private String recommendation;

    /**
     * Generates a recommendation based on the calculation results.
     */
    public void generateRecommendation() {
        if (realYieldUsd.compareTo(BigDecimal.ZERO) < 0) {
            this.recommendation = String.format(
                    "Warning: You would LOSE $%.2f over %d days. Gas costs exceed expected yield. " +
                            "Consider: (1) Larger deposit amount, (2) Longer time horizon, or (3) Lower gas chain.",
                    realYieldUsd.negate().doubleValue(), timeHorizonDays);
        } else if (breakevenDays.compareTo(BigDecimal.valueOf(timeHorizonDays)) > 0) {
            this.recommendation = String.format(
                    "Caution: Breakeven is %.1f days, but your time horizon is %d days. " +
                            "Extend holding period to at least %.0f days to profit.",
                    breakevenDays.doubleValue(), timeHorizonDays, breakevenDays.doubleValue() + 1);
        } else if (gasCostPercentage.compareTo(BigDecimal.valueOf(10)) > 0) {
            this.recommendation = String.format(
                    "Note: Gas costs eat %.1f%% of your expected yield. " +
                            "Consider increasing deposit amount or time horizon to improve efficiency.",
                    gasCostPercentage.doubleValue());
        } else {
            this.recommendation = String.format(
                    "Good opportunity! You'd earn $%.2f (%.2f%% real APY) over %d days. " +
                            "Gas costs are only %.1f%% of expected yield.",
                    realYieldUsd.doubleValue(), realApy.doubleValue(), timeHorizonDays,
                    gasCostPercentage.doubleValue());
        }
    }
}
