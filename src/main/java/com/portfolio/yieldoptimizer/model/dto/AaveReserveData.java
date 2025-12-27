package com.portfolio.yieldoptimizer.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;

/**
 * DTO for parsing Aave V3 subgraph reserve data.
 *
 * Understanding Aave's Lending Pool:
 * ==================================
 * Aave is a decentralized lending protocol where:
 * - Suppliers deposit assets and earn interest
 * - Borrowers take loans against collateral and pay interest
 * - Interest rates are algorithmically determined by utilization
 *
 * Key Metrics:
 * - liquidityRate: APY for suppliers (in Ray units)
 * - variableBorrowRate: APY borrowers pay (in Ray units)
 * - utilizationRate: % of deposits currently borrowed
 *
 * Ray Units:
 * Aave stores rates in "Ray" format with 27 decimals for precision.
 * Example: 5% APY = 0.05 = 50000000000000000000000000 (5 × 10^25)
 *
 * To convert: rate / 10^27 = decimal APY
 * To get percentage: (rate / 10^27) × 100 = APY%
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AaveReserveData {

    /**
     * Token symbol (e.g., "USDC", "DAI").
     */
    private String symbol;

    /**
     * Full token name (e.g., "USD Coin").
     */
    private String name;

    /**
     * Underlying token contract address.
     */
    @JsonProperty("underlyingAsset")
    private String underlyingAsset;

    /**
     * Current supply APY in Ray units (27 decimals).
     * This is the interest rate paid to depositors.
     *
     * The rate is already in APY form (includes compounding).
     * Aave compounds per second, so APY ≈ e^APR - 1
     */
    @JsonProperty("liquidityRate")
    private String liquidityRate;

    /**
     * Current variable borrow rate in Ray units.
     * This is what borrowers pay.
     * Always higher than liquidityRate due to reserve factor.
     */
    @JsonProperty("variableBorrowRate")
    private String variableBorrowRate;

    /**
     * Total aToken supply (represents total deposits).
     * In the token's native decimals (6 for USDC, 18 for DAI).
     */
    @JsonProperty("totalATokenSupply")
    private String totalATokenSupply;

    /**
     * Available liquidity for borrowing.
     * Low liquidity = high utilization = higher rates but withdrawal risk.
     */
    @JsonProperty("availableLiquidity")
    private String availableLiquidity;

    /**
     * Total stable debt (fixed-rate borrows).
     */
    @JsonProperty("totalCurrentVariableDebt")
    private String totalCurrentVariableDebt;

    /**
     * Price of the underlying asset in ETH.
     */
    @JsonProperty("priceInEth")
    private String priceInEth;

    /**
     * Number of decimals for this token.
     */
    private Integer decimals;

    /**
     * Whether this reserve is active (can be used).
     */
    @JsonProperty("isActive")
    private Boolean isActive;

    /**
     * Whether this reserve is frozen (no new deposits).
     */
    @JsonProperty("isFrozen")
    private Boolean isFrozen;

    // ===== Conversion Methods =====

    /**
     * Ray precision: 10^27.
     * Aave uses this for precise rate calculations.
     */
    private static final BigDecimal RAY = new BigDecimal("1000000000000000000000000000");

    /**
     * Converts the Ray-formatted liquidity rate to APY percentage.
     *
     * @return APY as a percentage (e.g., 5.25 for 5.25%)
     */
    public BigDecimal getSupplyApyPercent() {
        if (liquidityRate == null || liquidityRate.isEmpty()) {
            return BigDecimal.ZERO;
        }
        try {
            BigDecimal rate = new BigDecimal(liquidityRate);
            // Convert from Ray to decimal, then to percentage
            return rate.divide(RAY, 10, RoundingMode.HALF_UP)
                    .multiply(new BigDecimal("100"))
                    .setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    /**
     * Converts the Ray-formatted borrow rate to APY percentage.
     *
     * @return Borrow APY as a percentage
     */
    public BigDecimal getBorrowApyPercent() {
        if (variableBorrowRate == null || variableBorrowRate.isEmpty()) {
            return BigDecimal.ZERO;
        }
        try {
            BigDecimal rate = new BigDecimal(variableBorrowRate);
            return rate.divide(RAY, 10, RoundingMode.HALF_UP)
                    .multiply(new BigDecimal("100"))
                    .setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    /**
     * Calculates the utilization rate (borrowed / total supplied).
     *
     * High utilization (>80%) means:
     * - Higher yields (supply/demand)
     * - But withdrawal might be delayed
     *
     * @return Utilization rate as percentage (0-100)
     */
    public BigDecimal getUtilizationRatePercent() {
        try {
            BigDecimal available = new BigDecimal(
                    availableLiquidity != null ? availableLiquidity : "0");
            BigDecimal totalSupply = new BigDecimal(
                    totalATokenSupply != null ? totalATokenSupply : "0");

            if (totalSupply.compareTo(BigDecimal.ZERO) == 0) {
                return BigDecimal.ZERO;
            }

            BigDecimal borrowed = totalSupply.subtract(available);
            return borrowed.divide(totalSupply, 4, RoundingMode.HALF_UP)
                    .multiply(new BigDecimal("100"))
                    .setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    /**
     * Gets available liquidity adjusted for token decimals.
     *
     * @return Available liquidity in token units
     */
    public BigDecimal getAvailableLiquidityDecimal() {
        if (availableLiquidity == null) {
            return BigDecimal.ZERO;
        }
        try {
            BigDecimal raw = new BigDecimal(availableLiquidity);
            int tokenDecimals = decimals != null ? decimals : 18;
            BigDecimal divisor = BigDecimal.TEN.pow(tokenDecimals);
            return raw.divide(divisor, tokenDecimals, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    /**
     * Wrapper for GraphQL response containing reserve data.
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Response {
        private Data data;

        @lombok.Data
        @NoArgsConstructor
        @AllArgsConstructor
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class Data {
            private List<AaveReserveData> reserves;
        }
    }
}
