package com.example.tollTool.entity;

/**
 * Enumeration representing the status of toll payment transactions.
 * Used to track the lifecycle of payment processing.
 */
public enum PaymentStatus {
    PENDING("Pending", "Payment is being processed"),
    PROCESSING("Processing", "Payment is currently being processed by gateway"),
    COMPLETED("Completed", "Payment has been successfully processed"),
    FAILED("Failed", "Payment processing failed"),
    CANCELLED("Cancelled", "Payment was cancelled by user or system"),
    REFUNDED("Refunded", "Payment has been refunded"),
    DISPUTED("Disputed", "Payment is under dispute"),
    EXPIRED("Expired", "Payment request has expired");

    private final String displayName;
    private final String description;

    PaymentStatus(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    /**
     * Check if the payment status indicates a successful payment
     * @return true if payment is completed
     */
    public boolean isSuccessful() {
        return this == COMPLETED;
    }

    /**
     * Check if the payment status indicates a failed payment
     * @return true if payment failed, was cancelled, or expired
     */
    public boolean isFailed() {
        return this == FAILED || this == CANCELLED || this == EXPIRED;
    }

    /**
     * Check if the payment is still in progress
     * @return true if payment is pending or processing
     */
    public boolean isInProgress() {
        return this == PENDING || this == PROCESSING;
    }

    /**
     * Check if the payment can be retried
     * @return true if payment failed or expired and can be retried
     */
    public boolean canRetry() {
        return this == FAILED || this == EXPIRED;
    }

    /**
     * Check if the payment can be refunded
     * @return true if payment is completed and can be refunded
     */
    public boolean canRefund() {
        return this == COMPLETED;
    }
}