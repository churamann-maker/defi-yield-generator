package com.portfolio.yieldoptimizer.exception;

/**
 * Exception thrown when yield or gas calculations fail.
 *
 * Possible causes:
 * - Invalid input parameters (negative values, etc.)
 * - Division by zero
 * - Overflow in calculations
 * - Missing required data (gas prices, etc.)
 */
public class CalculationException extends RuntimeException {

    private final String calculationType;

    public CalculationException(String message) {
        super(message);
        this.calculationType = null;
    }

    public CalculationException(String calculationType, String message) {
        super(message);
        this.calculationType = calculationType;
    }

    public CalculationException(String message, Throwable cause) {
        super(message, cause);
        this.calculationType = null;
    }

    public String getCalculationType() {
        return calculationType;
    }
}
