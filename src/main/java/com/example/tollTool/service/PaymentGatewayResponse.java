package com.example.tollTool.service;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response from payment gateway operations.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentGatewayResponse {
    
    private boolean successful;
    private String paymentReference;
    private String gatewayTransactionId;
    private String errorMessage;
    private String errorCode;
    
    /**
     * Create a successful gateway response
     * @param paymentReference the payment reference
     * @param gatewayTransactionId the gateway transaction ID
     * @return successful response
     */
    public static PaymentGatewayResponse success(String paymentReference, String gatewayTransactionId) {
        return new PaymentGatewayResponse(true, paymentReference, gatewayTransactionId, null, null);
    }
    
    /**
     * Create a failed gateway response
     * @param errorMessage the error message
     * @return failed response
     */
    public static PaymentGatewayResponse failure(String errorMessage) {
        return new PaymentGatewayResponse(false, null, null, errorMessage, null);
    }
    
    /**
     * Create a failed gateway response with error code
     * @param errorMessage the error message
     * @param errorCode the error code
     * @return failed response
     */
    public static PaymentGatewayResponse failure(String errorMessage, String errorCode) {
        return new PaymentGatewayResponse(false, null, null, errorMessage, errorCode);
    }
    
    /**
     * Check if response is successful
     * @return true if successful
     */
    public boolean isSuccessful() {
        return successful;
    }
    
    /**
     * Check if response is failed
     * @return true if failed
     */
    public boolean isFailed() {
        return !successful;
    }
}