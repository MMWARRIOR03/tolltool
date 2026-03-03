package com.example.tollTool.service;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Result of payment processing operations.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentResult {
    
    private boolean success;
    private UUID transactionId;
    private String paymentReference;
    private String gatewayTransactionId;
    private String errorMessage;
    private String failureReason;
    private PaymentResultType resultType;
    private boolean canRetry;
    
    /**
     * Create a successful payment result
     * @param transactionId the transaction ID
     * @param paymentReference the payment reference
     * @return successful payment result
     */
    public static PaymentResult success(UUID transactionId, String paymentReference) {
        return success(transactionId, paymentReference, null);
    }

    /**
     * Create a successful payment result with gateway transaction ID
     * @param transactionId the transaction ID
     * @param paymentReference the payment reference
     * @param gatewayTransactionId the gateway transaction ID
     * @return successful payment result
     */
    public static PaymentResult success(UUID transactionId, String paymentReference, String gatewayTransactionId) {
        PaymentResult result = new PaymentResult();
        result.success = true;
        result.transactionId = transactionId;
        result.paymentReference = paymentReference;
        result.gatewayTransactionId = gatewayTransactionId;
        result.resultType = PaymentResultType.SUCCESS;
        result.canRetry = false;
        return result;
    }
    
    /**
     * Create a failed payment result
     * @param transactionId the transaction ID
     * @param errorMessage the error message
     * @return failed payment result
     */
    public static PaymentResult failure(UUID transactionId, String errorMessage) {
        return failure(transactionId, errorMessage, false);
    }

    /**
     * Create a failed payment result with retry option
     * @param transactionId the transaction ID
     * @param errorMessage the error message
     * @param canRetry whether the payment can be retried
     * @return failed payment result
     */
    public static PaymentResult failure(UUID transactionId, String errorMessage, boolean canRetry) {
        PaymentResult result = new PaymentResult();
        result.success = false;
        result.transactionId = transactionId;
        result.errorMessage = errorMessage;
        result.failureReason = errorMessage;
        result.resultType = PaymentResultType.FAILURE;
        result.canRetry = canRetry;
        return result;
    }
    
    /**
     * Create a retry payment result
     * @param transactionId the transaction ID
     * @param errorMessage the error message
     * @return retry payment result
     */
    public static PaymentResult retry(UUID transactionId, String errorMessage) {
        PaymentResult result = new PaymentResult();
        result.success = false;
        result.transactionId = transactionId;
        result.errorMessage = errorMessage;
        result.failureReason = errorMessage;
        result.resultType = PaymentResultType.RETRY;
        result.canRetry = true;
        return result;
    }
    
    /**
     * Check if payment was successful
     * @return true if successful
     */
    public boolean isSuccess() {
        return success;
    }

    /**
     * Check if payment was successful (alias)
     * @return true if successful
     */
    public boolean isSuccessful() {
        return success;
    }

    /**
     * Get failure reason
     * @return failure reason
     */
    public String getFailureReason() {
        return failureReason != null ? failureReason : errorMessage;
    }

    /**
     * Get gateway transaction ID
     * @return gateway transaction ID
     */
    public String getGatewayTransactionId() {
        return gatewayTransactionId;
    }

    /**
     * Check if payment can be retried
     * @return true if can be retried
     */
    public boolean canRetry() {
        return canRetry;
    }
    
    /**
     * Check if payment failed
     * @return true if failed
     */
    public boolean isFailure() {
        return !success && resultType == PaymentResultType.FAILURE;
    }
    
    /**
     * Check if payment will be retried
     * @return true if will be retried
     */
    public boolean isRetry() {
        return !success && resultType == PaymentResultType.RETRY;
    }
    
    /**
     * Get formatted result message
     * @return formatted message
     */
    public String getMessage() {
        if (success) {
            return String.format("Payment successful for transaction %s (Reference: %s)", 
                transactionId, paymentReference);
        } else {
            String action = isRetry() ? "will be retried" : "failed";
            return String.format("Payment %s for transaction %s: %s", 
                action, transactionId, errorMessage);
        }
    }
    
    /**
     * Payment result types
     */
    public enum PaymentResultType {
        SUCCESS,
        FAILURE,
        RETRY
    }
}