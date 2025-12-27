package com.portfolio.yieldoptimizer.exception;

/**
 * Exception thrown when data collection from a protocol fails.
 *
 * Possible causes:
 * - The Graph API is down or rate limited
 * - Subgraph is out of sync
 * - Network connectivity issues
 * - Invalid response format
 */
public class DataCollectionException extends RuntimeException {

    private final String collectorId;
    private final String protocolName;

    public DataCollectionException(String collectorId, String message) {
        super(message);
        this.collectorId = collectorId;
        this.protocolName = null;
    }

    public DataCollectionException(String collectorId, String protocolName, String message) {
        super(message);
        this.collectorId = collectorId;
        this.protocolName = protocolName;
    }

    public DataCollectionException(String collectorId, String message, Throwable cause) {
        super(message, cause);
        this.collectorId = collectorId;
        this.protocolName = null;
    }

    public String getCollectorId() {
        return collectorId;
    }

    public String getProtocolName() {
        return protocolName;
    }
}
