package com.portfolio.yieldoptimizer.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Global exception handler for the REST API.
 *
 * Provides consistent error response format across all endpoints:
 * {
 *   "error": "Error type",
 *   "message": "Detailed message",
 *   "timestamp": "2024-01-15T12:00:00Z",
 *   "details": { ... } // Optional additional info
 * }
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Handle data collection failures.
     * Returns 503 Service Unavailable to indicate temporary issue.
     */
    @ExceptionHandler(DataCollectionException.class)
    public ResponseEntity<Map<String, Object>> handleDataCollectionException(
            DataCollectionException ex) {

        log.error("Data collection failed: collector={}, message={}",
                ex.getCollectorId(), ex.getMessage());

        Map<String, Object> response = buildErrorResponse(
                "Data Collection Error",
                ex.getMessage()
        );
        response.put("collectorId", ex.getCollectorId());

        if (ex.getProtocolName() != null) {
            response.put("protocol", ex.getProtocolName());
        }

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(response);
    }

    /**
     * Handle calculation errors.
     * Returns 400 Bad Request if input is invalid, 500 otherwise.
     */
    @ExceptionHandler(CalculationException.class)
    public ResponseEntity<Map<String, Object>> handleCalculationException(
            CalculationException ex) {

        log.error("Calculation failed: type={}, message={}",
                ex.getCalculationType(), ex.getMessage());

        Map<String, Object> response = buildErrorResponse(
                "Calculation Error",
                ex.getMessage()
        );

        if (ex.getCalculationType() != null) {
            response.put("calculationType", ex.getCalculationType());
        }

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * Handle validation errors from @Valid annotations.
     * Returns 400 with details of which fields failed validation.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationException(
            MethodArgumentNotValidException ex) {

        Map<String, String> fieldErrors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        error -> error.getDefaultMessage() != null ?
                                error.getDefaultMessage() : "Invalid value",
                        (existing, replacement) -> existing
                ));

        log.warn("Validation failed: {}", fieldErrors);

        Map<String, Object> response = buildErrorResponse(
                "Validation Error",
                "Invalid request parameters"
        );
        response.put("fieldErrors", fieldErrors);

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * Handle WebClient errors (from The Graph API, etc.).
     */
    @ExceptionHandler(WebClientResponseException.class)
    public ResponseEntity<Map<String, Object>> handleWebClientException(
            WebClientResponseException ex) {

        log.error("External API error: status={}, message={}",
                ex.getStatusCode(), ex.getMessage());

        Map<String, Object> response = buildErrorResponse(
                "External API Error",
                "Failed to fetch data from external service"
        );
        response.put("statusCode", ex.getStatusCode().value());

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(response);
    }

    /**
     * Handle illegal argument exceptions.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgumentException(
            IllegalArgumentException ex) {

        log.warn("Invalid argument: {}", ex.getMessage());

        Map<String, Object> response = buildErrorResponse(
                "Invalid Argument",
                ex.getMessage()
        );

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * Handle all other exceptions.
     * Returns 500 Internal Server Error.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGenericException(Exception ex) {
        log.error("Unexpected error: {}", ex.getMessage(), ex);

        Map<String, Object> response = buildErrorResponse(
                "Internal Server Error",
                "An unexpected error occurred. Please try again later."
        );

        // Don't expose internal error details in production
        // But log them for debugging
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }

    /**
     * Build consistent error response structure.
     */
    private Map<String, Object> buildErrorResponse(String error, String message) {
        Map<String, Object> response = new HashMap<>();
        response.put("error", error);
        response.put("message", message);
        response.put("timestamp", Instant.now().toString());
        return response;
    }
}
