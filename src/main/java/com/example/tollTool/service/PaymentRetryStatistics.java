package com.example.tollTool.service;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Statistics for payment retry operations.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentRetryStatistics {
    
    private long pendingRetries;
    private long maxRetriesReached;
    private long totalFailedTransactions;
    private int maxRetryAttempts;
    private int baseRetryDelaySeconds;
    private double retryMultiplier;
    private int maxRetryDelaySeconds;
    
    /**
     * Calculate retry success rate
     * @return success rate as percentage
     */
    public double getRetrySuccessRate() {
        if (totalFailedTransactions == 0) {
            return 100.0;
        }
        
        long successfulRetries = totalFailedTransactions - maxRetriesReached;
        return (double) successfulRetries / totalFailedTransactions * 100.0;
    }
    
    /**
     * Check if retry queue is healthy
     * @return true if retry queue is not overloaded
     */
    public boolean isRetryQueueHealthy() {
        return pendingRetries < 1000; // Threshold for healthy queue
    }
    
    /**
     * Get formatted statistics summary
     * @return formatted string with key statistics
     */
    public String getSummary() {
        return String.format(
            "Retry Statistics: %d pending, %d max retries reached, %.1f%% success rate",
            pendingRetries, maxRetriesReached, getRetrySuccessRate()
        );
    }
}