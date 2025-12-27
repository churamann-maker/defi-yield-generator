package com.portfolio.yieldoptimizer.model.dto;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Request DTO for calculating real yield on a specific opportunity.
 *
 * This allows users to input specific APY and parameters to see
 * exactly what their returns would be after gas costs.
 *
 * Use this to:
 * - Compare opportunities from different sources
 * - Plan investments with specific parameters
 * - Understand the impact of different time horizons
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CalculationRequest {

    /**
     * The nominal APY to calculate with.
     * This is the advertised/protocol-stated APY.
     *
     * Typical ranges:
     * - Stablecoins: 2-10% APY
     * - ETH/BTC: 1-5% APY (supply), 3-10% APY (LP)
     * - Altcoins: 5-50%+ APY (often unsustainable)
     */
    @NotNull(message = "Nominal APY is required")
    @DecimalMin(value = "0.01", message = "APY must be at least 0.01%")
    @DecimalMax(value = "1000.0", message = "APY cannot exceed 1000%")
    private BigDecimal nominalApy;

    /**
     * Amount to deposit in USD.
     */
    @NotNull(message = "Deposit amount is required")
    @DecimalMin(value = "10.00", message = "Minimum deposit is $10")
    @DecimalMax(value = "10000000.00", message = "Maximum deposit is $10,000,000")
    private BigDecimal depositAmount;

    /**
     * Investment time horizon in days.
     */
    @NotNull(message = "Time horizon is required")
    @Min(value = 1, message = "Minimum time horizon is 1 day")
    @Max(value = 3650, message = "Maximum time horizon is 10 years")
    private Integer timeHorizonDays;

    /**
     * Chain to calculate gas costs for.
     * Different chains have vastly different gas costs:
     * - ethereum: $20-100+ round trip
     * - arbitrum: $0.50-2 round trip
     * - optimism: $0.20-1 round trip
     * - polygon: $0.01-0.10 round trip
     */
    @NotBlank(message = "Chain is required")
    @Builder.Default
    private String chain = "arbitrum";

    /**
     * Optional: Override the default gas price (in Gwei).
     * If not provided, uses the latest recorded gas price.
     */
    @DecimalMin(value = "0.001", message = "Gas price must be positive")
    private BigDecimal gasPriceGweiOverride;

    /**
     * Optional: Override the default ETH price (in USD).
     * If not provided, uses the latest recorded ETH price.
     */
    @DecimalMin(value = "1.0", message = "ETH price must be positive")
    private BigDecimal ethPriceUsdOverride;

    /**
     * Whether this is a first-time deposit (requires approval tx).
     * Subsequent deposits to same pool skip approval.
     * Default: true (assume first time for conservative estimate)
     */
    @Builder.Default
    private Boolean includeApprovalCost = true;
}
