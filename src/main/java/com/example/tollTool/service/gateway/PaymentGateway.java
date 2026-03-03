package com.example.tollTool.service.gateway;

import com.example.tollTool.entity.PaymentMethod;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.service.PaymentGatewayResponse;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;

/**
 * Base interface for payment gateway integrations.
 * Defines common operations for processing payments through external gateways.
 */
public interface PaymentGateway {

    /**
     * Get the payment method supported by this gateway
     * @return the supported payment method
     */
    PaymentMethod getSupportedPaymentMethod();

    /**
     * Check if the gateway supports the given payment method
     * @param paymentMethod the payment method to check
     * @return true if supported
     */
    boolean supports(PaymentMethod paymentMethod);

    /**
     * Process a payment transaction
     * @param transaction the toll transaction to process
     * @return CompletableFuture with payment gateway response
     */
    CompletableFuture<PaymentGatewayResponse> processPayment(TollTransaction transaction);

    /**
     * Process a refund for a completed transaction
     * @param transaction the original transaction
     * @param refundAmount the amount to refund
     * @param reason the reason for refund
     * @return CompletableFuture with refund response
     */
    CompletableFuture<PaymentGatewayResponse> processRefund(TollTransaction transaction, 
                                                           BigDecimal refundAmount, 
                                                           String reason);

    /**
     * Check the status of a payment transaction
     * @param gatewayTransactionId the gateway transaction ID
     * @return CompletableFuture with payment status response
     */
    CompletableFuture<PaymentGatewayResponse> checkPaymentStatus(String gatewayTransactionId);

    /**
     * Validate payment details before processing
     * @param transaction the transaction to validate
     * @return true if payment details are valid
     */
    boolean validatePaymentDetails(TollTransaction transaction);

    /**
     * Get the gateway name for logging and identification
     * @return the gateway name
     */
    String getGatewayName();

    /**
     * Check if the gateway is currently available
     * @return true if gateway is available
     */
    boolean isAvailable();
}