package com.example.tollTool.service.gateway;

import com.example.tollTool.entity.PaymentMethod;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.service.PaymentGatewayResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Credit Card Payment Gateway implementation for processing credit card payments.
 * Integrates with major credit card processors for secure transactions.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CreditCardPaymentGateway implements PaymentGateway {

    private final WebClient.Builder webClientBuilder;

    @Value("${app.payment.creditcard.base-url:https://api.creditcard-gateway.com}")
    private String creditCardGatewayBaseUrl;

    @Value("${app.payment.creditcard.merchant-id:TOLL_CC_MERCHANT_001}")
    private String merchantId;

    @Value("${app.payment.creditcard.api-key:dummy-cc-api-key}")
    private String apiKey;

    @Value("${app.payment.creditcard.secret-key:dummy-cc-secret}")
    private String secretKey;

    @Value("${app.payment.creditcard.timeout-seconds:45}")
    private int timeoutSeconds;

    @Value("${app.payment.creditcard.enabled:true}")
    private boolean enabled;

    private WebClient webClient;

    /**
     * Initialize WebClient for Credit Card gateway communication
     */
    private WebClient getWebClient() {
        if (webClient == null) {
            webClient = webClientBuilder
                .baseUrl(creditCardGatewayBaseUrl)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("X-API-Key", apiKey)
                .defaultHeader("X-Merchant-ID", merchantId)
                .defaultHeader("Authorization", "Bearer " + secretKey)
                .build();
        }
        return webClient;
    }

    @Override
    public PaymentMethod getSupportedPaymentMethod() {
        return PaymentMethod.CREDIT_CARD;
    }

    @Override
    public boolean supports(PaymentMethod paymentMethod) {
        return PaymentMethod.CREDIT_CARD.equals(paymentMethod) || 
               PaymentMethod.DEBIT_CARD.equals(paymentMethod);
    }

    @Override
    public CompletableFuture<PaymentGatewayResponse> processPayment(TollTransaction transaction) {
        log.info("Processing credit card payment for transaction: {}", transaction.getTransactionId());

        if (!enabled) {
            log.warn("Credit card gateway is disabled");
            return CompletableFuture.completedFuture(
                PaymentGatewayResponse.failure("Credit card gateway is currently disabled", "GATEWAY_DISABLED")
            );
        }

        if (!validatePaymentDetails(transaction)) {
            return CompletableFuture.completedFuture(
                PaymentGatewayResponse.failure("Invalid payment details", "INVALID_DETAILS")
            );
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                Map<String, Object> paymentRequest = buildPaymentRequest(transaction);
                
                Map<String, Object> response = getWebClient()
                    .post()
                    .uri("/api/v1/payments/card/charge")
                    .bodyValue(paymentRequest)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

                return handlePaymentResponse(response, transaction);

            } catch (WebClientResponseException e) {
                log.error("Credit card payment failed for transaction {}: HTTP {}, Body: {}", 
                    transaction.getTransactionId(), e.getStatusCode(), e.getResponseBodyAsString());
                return PaymentGatewayResponse.failure(
                    "Credit card payment failed: " + e.getMessage(), 
                    "HTTP_" + e.getStatusCode().value()
                );
            } catch (Exception e) {
                log.error("Credit card payment processing error for transaction {}: {}", 
                    transaction.getTransactionId(), e.getMessage(), e);
                return PaymentGatewayResponse.failure(
                    "Credit card payment processing error: " + e.getMessage(), 
                    "PROCESSING_ERROR"
                );
            }
        });
    }

    @Override
    public CompletableFuture<PaymentGatewayResponse> processRefund(TollTransaction transaction, 
                                                                  BigDecimal refundAmount, 
                                                                  String reason) {
        log.info("Processing credit card refund for transaction: {}, amount: {}", 
            transaction.getTransactionId(), refundAmount);

        if (!enabled) {
            return CompletableFuture.completedFuture(
                PaymentGatewayResponse.failure("Credit card gateway is disabled", "GATEWAY_DISABLED")
            );
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                Map<String, Object> refundRequest = buildRefundRequest(transaction, refundAmount, reason);
                
                Map<String, Object> response = getWebClient()
                    .post()
                    .uri("/api/v1/payments/card/refund")
                    .bodyValue(refundRequest)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

                return handleRefundResponse(response, transaction);

            } catch (WebClientResponseException e) {
                log.error("Credit card refund failed for transaction {}: HTTP {}, Body: {}", 
                    transaction.getTransactionId(), e.getStatusCode(), e.getResponseBodyAsString());
                return PaymentGatewayResponse.failure(
                    "Credit card refund failed: " + e.getMessage(), 
                    "HTTP_" + e.getStatusCode().value()
                );
            } catch (Exception e) {
                log.error("Credit card refund processing error for transaction {}: {}", 
                    transaction.getTransactionId(), e.getMessage(), e);
                return PaymentGatewayResponse.failure(
                    "Credit card refund processing error: " + e.getMessage(), 
                    "PROCESSING_ERROR"
                );
            }
        });
    }

    @Override
    public CompletableFuture<PaymentGatewayResponse> checkPaymentStatus(String gatewayTransactionId) {
        log.info("Checking credit card payment status for gateway transaction: {}", gatewayTransactionId);

        if (!enabled) {
            return CompletableFuture.completedFuture(
                PaymentGatewayResponse.failure("Credit card gateway is disabled", "GATEWAY_DISABLED")
            );
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                Map<String, Object> response = getWebClient()
                    .get()
                    .uri("/api/v1/payments/card/status/{transactionId}", gatewayTransactionId)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

                return handleStatusResponse(response, gatewayTransactionId);

            } catch (WebClientResponseException e) {
                log.error("Credit card status check failed for transaction {}: HTTP {}, Body: {}", 
                    gatewayTransactionId, e.getStatusCode(), e.getResponseBodyAsString());
                return PaymentGatewayResponse.failure(
                    "Credit card status check failed: " + e.getMessage(), 
                    "HTTP_" + e.getStatusCode().value()
                );
            } catch (Exception e) {
                log.error("Credit card status check error for transaction {}: {}", 
                    gatewayTransactionId, e.getMessage(), e);
                return PaymentGatewayResponse.failure(
                    "Credit card status check error: " + e.getMessage(), 
                    "PROCESSING_ERROR"
                );
            }
        });
    }

    @Override
    public boolean validatePaymentDetails(TollTransaction transaction) {
        if (transaction == null || transaction.getTotalAmount() == null) {
            log.warn("Invalid transaction or amount for credit card payment");
            return false;
        }

        if (transaction.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            log.warn("Invalid amount for credit card payment: {}", transaction.getTotalAmount());
            return false;
        }

        if (transaction.getTotalAmount().compareTo(BigDecimal.valueOf(500000)) > 0) {
            log.warn("Amount exceeds credit card limit: {}", transaction.getTotalAmount());
            return false;
        }

        if (transaction.getVehicleId() == null || transaction.getVehicleId().trim().isEmpty()) {
            log.warn("Invalid vehicle ID for credit card payment");
            return false;
        }

        return true;
    }

    @Override
    public String getGatewayName() {
        return "Credit Card Gateway";
    }

    @Override
    public boolean isAvailable() {
        return enabled;
    }

    /**
     * Build payment request for credit card gateway
     */
    private Map<String, Object> buildPaymentRequest(TollTransaction transaction) {
        Map<String, Object> request = new HashMap<>();
        request.put("merchantTransactionId", transaction.getTransactionId().toString());
        request.put("amount", transaction.getTotalAmount().multiply(BigDecimal.valueOf(100)).intValue()); // Convert to paise
        request.put("currency", "INR");
        request.put("description", "Toll payment for vehicle " + transaction.getVehicleId());
        request.put("vehicleId", transaction.getVehicleId());
        request.put("timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        
        // Add payment method specific details
        Map<String, Object> cardDetails = new HashMap<>();
        cardDetails.put("paymentMethod", transaction.getPaymentMethod().name());
        cardDetails.put("autoCapture", true);
        cardDetails.put("threeDSecure", true);
        request.put("cardDetails", cardDetails);
        
        // Add callback URLs
        Map<String, String> callbacks = new HashMap<>();
        callbacks.put("success", creditCardGatewayBaseUrl + "/callback/success");
        callbacks.put("failure", creditCardGatewayBaseUrl + "/callback/failure");
        callbacks.put("threeds", creditCardGatewayBaseUrl + "/callback/3ds");
        request.put("callbacks", callbacks);
        
        return request;
    }

    /**
     * Build refund request for credit card gateway
     */
    private Map<String, Object> buildRefundRequest(TollTransaction transaction, 
                                                  BigDecimal refundAmount, 
                                                  String reason) {
        Map<String, Object> request = new HashMap<>();
        request.put("originalTransactionId", transaction.getGatewayTransactionId());
        request.put("refundTransactionId", "REF_CC_" + UUID.randomUUID().toString());
        request.put("refundAmount", refundAmount.multiply(BigDecimal.valueOf(100)).intValue()); // Convert to paise
        request.put("reason", reason);
        request.put("timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        request.put("refundType", "FULL".equals(reason) ? "FULL" : "PARTIAL");
        
        return request;
    }

    /**
     * Handle payment response from credit card gateway
     */
    private PaymentGatewayResponse handlePaymentResponse(Map<String, Object> response, 
                                                        TollTransaction transaction) {
        if (response == null) {
            return PaymentGatewayResponse.failure("Empty response from credit card gateway", "EMPTY_RESPONSE");
        }

        String status = (String) response.get("status");
        String gatewayTransactionId = (String) response.get("gatewayTransactionId");
        String paymentReference = (String) response.get("paymentReference");
        String errorMessage = (String) response.get("errorMessage");
        String errorCode = (String) response.get("errorCode");
        String authCode = (String) response.get("authorizationCode");

        if ("SUCCESS".equals(status) && gatewayTransactionId != null && paymentReference != null) {
            log.info("Credit card payment successful for transaction: {}, gateway ID: {}, auth code: {}", 
                transaction.getTransactionId(), gatewayTransactionId, authCode);
            return PaymentGatewayResponse.success(paymentReference, gatewayTransactionId);
        } else if ("PENDING".equals(status)) {
            log.info("Credit card payment pending for transaction: {}, gateway ID: {}", 
                transaction.getTransactionId(), gatewayTransactionId);
            return PaymentGatewayResponse.failure("Payment is pending 3D Secure authentication", "PENDING_3DS");
        } else {
            log.warn("Credit card payment failed for transaction: {}, status: {}, error: {}", 
                transaction.getTransactionId(), status, errorMessage);
            return PaymentGatewayResponse.failure(
                errorMessage != null ? errorMessage : "Credit card payment failed", 
                errorCode
            );
        }
    }

    /**
     * Handle refund response from credit card gateway
     */
    private PaymentGatewayResponse handleRefundResponse(Map<String, Object> response, 
                                                       TollTransaction transaction) {
        if (response == null) {
            return PaymentGatewayResponse.failure("Empty response from credit card gateway", "EMPTY_RESPONSE");
        }

        String status = (String) response.get("status");
        String refundReference = (String) response.get("refundReference");
        String errorMessage = (String) response.get("errorMessage");
        String errorCode = (String) response.get("errorCode");

        if ("SUCCESS".equals(status) && refundReference != null) {
            log.info("Credit card refund successful for transaction: {}, refund reference: {}", 
                transaction.getTransactionId(), refundReference);
            return PaymentGatewayResponse.success(refundReference, transaction.getGatewayTransactionId());
        } else if ("PENDING".equals(status)) {
            log.info("Credit card refund pending for transaction: {}", transaction.getTransactionId());
            return PaymentGatewayResponse.failure("Refund is being processed", "REFUND_PENDING");
        } else {
            log.warn("Credit card refund failed for transaction: {}, status: {}, error: {}", 
                transaction.getTransactionId(), status, errorMessage);
            return PaymentGatewayResponse.failure(
                errorMessage != null ? errorMessage : "Credit card refund failed", 
                errorCode
            );
        }
    }

    /**
     * Handle status response from credit card gateway
     */
    private PaymentGatewayResponse handleStatusResponse(Map<String, Object> response, 
                                                       String gatewayTransactionId) {
        if (response == null) {
            return PaymentGatewayResponse.failure("Empty response from credit card gateway", "EMPTY_RESPONSE");
        }

        String status = (String) response.get("status");
        String paymentReference = (String) response.get("paymentReference");
        String errorMessage = (String) response.get("errorMessage");
        String errorCode = (String) response.get("errorCode");

        if ("SUCCESS".equals(status)) {
            return PaymentGatewayResponse.success(paymentReference, gatewayTransactionId);
        } else if ("PENDING".equals(status)) {
            return PaymentGatewayResponse.failure("Payment is still pending", "PAYMENT_PENDING");
        } else {
            return PaymentGatewayResponse.failure(
                errorMessage != null ? errorMessage : "Payment failed", 
                errorCode
            );
        }
    }
}