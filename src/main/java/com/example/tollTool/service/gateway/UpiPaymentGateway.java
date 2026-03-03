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
 * UPI Payment Gateway implementation for processing UPI payments.
 * Integrates with UPI payment service providers for seamless transactions.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UpiPaymentGateway implements PaymentGateway {

    private final WebClient.Builder webClientBuilder;

    @Value("${app.payment.upi.base-url:https://api.upi-gateway.com}")
    private String upiGatewayBaseUrl;

    @Value("${app.payment.upi.merchant-id:TOLL_MERCHANT_001}")
    private String merchantId;

    @Value("${app.payment.upi.api-key:dummy-api-key}")
    private String apiKey;

    @Value("${app.payment.upi.timeout-seconds:30}")
    private int timeoutSeconds;

    @Value("${app.payment.upi.enabled:true}")
    private boolean enabled;

    private WebClient webClient;

    /**
     * Initialize WebClient for UPI gateway communication
     */
    private WebClient getWebClient() {
        if (webClient == null) {
            webClient = webClientBuilder
                .baseUrl(upiGatewayBaseUrl)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("X-API-Key", apiKey)
                .defaultHeader("X-Merchant-ID", merchantId)
                .build();
        }
        return webClient;
    }

    @Override
    public PaymentMethod getSupportedPaymentMethod() {
        return PaymentMethod.UPI;
    }

    @Override
    public boolean supports(PaymentMethod paymentMethod) {
        return PaymentMethod.UPI.equals(paymentMethod);
    }

    @Override
    public CompletableFuture<PaymentGatewayResponse> processPayment(TollTransaction transaction) {
        log.info("Processing UPI payment for transaction: {}", transaction.getTransactionId());

        if (!enabled) {
            log.warn("UPI gateway is disabled");
            return CompletableFuture.completedFuture(
                PaymentGatewayResponse.failure("UPI gateway is currently disabled", "GATEWAY_DISABLED")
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
                    .uri("/api/v1/payments/upi/initiate")
                    .bodyValue(paymentRequest)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

                return handlePaymentResponse(response, transaction);

            } catch (WebClientResponseException e) {
                log.error("UPI payment failed for transaction {}: HTTP {}, Body: {}", 
                    transaction.getTransactionId(), e.getStatusCode(), e.getResponseBodyAsString());
                return PaymentGatewayResponse.failure(
                    "UPI payment failed: " + e.getMessage(), 
                    "HTTP_" + e.getStatusCode().value()
                );
            } catch (Exception e) {
                log.error("UPI payment processing error for transaction {}: {}", 
                    transaction.getTransactionId(), e.getMessage(), e);
                return PaymentGatewayResponse.failure(
                    "UPI payment processing error: " + e.getMessage(), 
                    "PROCESSING_ERROR"
                );
            }
        });
    }

    @Override
    public CompletableFuture<PaymentGatewayResponse> processRefund(TollTransaction transaction, 
                                                                  BigDecimal refundAmount, 
                                                                  String reason) {
        log.info("Processing UPI refund for transaction: {}, amount: {}", 
            transaction.getTransactionId(), refundAmount);

        if (!enabled) {
            return CompletableFuture.completedFuture(
                PaymentGatewayResponse.failure("UPI gateway is disabled", "GATEWAY_DISABLED")
            );
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                Map<String, Object> refundRequest = buildRefundRequest(transaction, refundAmount, reason);
                
                Map<String, Object> response = getWebClient()
                    .post()
                    .uri("/api/v1/payments/upi/refund")
                    .bodyValue(refundRequest)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

                return handleRefundResponse(response, transaction);

            } catch (WebClientResponseException e) {
                log.error("UPI refund failed for transaction {}: HTTP {}, Body: {}", 
                    transaction.getTransactionId(), e.getStatusCode(), e.getResponseBodyAsString());
                return PaymentGatewayResponse.failure(
                    "UPI refund failed: " + e.getMessage(), 
                    "HTTP_" + e.getStatusCode().value()
                );
            } catch (Exception e) {
                log.error("UPI refund processing error for transaction {}: {}", 
                    transaction.getTransactionId(), e.getMessage(), e);
                return PaymentGatewayResponse.failure(
                    "UPI refund processing error: " + e.getMessage(), 
                    "PROCESSING_ERROR"
                );
            }
        });
    }

    @Override
    public CompletableFuture<PaymentGatewayResponse> checkPaymentStatus(String gatewayTransactionId) {
        log.info("Checking UPI payment status for gateway transaction: {}", gatewayTransactionId);

        if (!enabled) {
            return CompletableFuture.completedFuture(
                PaymentGatewayResponse.failure("UPI gateway is disabled", "GATEWAY_DISABLED")
            );
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                Map<String, Object> response = getWebClient()
                    .get()
                    .uri("/api/v1/payments/upi/status/{transactionId}", gatewayTransactionId)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

                return handleStatusResponse(response, gatewayTransactionId);

            } catch (WebClientResponseException e) {
                log.error("UPI status check failed for transaction {}: HTTP {}, Body: {}", 
                    gatewayTransactionId, e.getStatusCode(), e.getResponseBodyAsString());
                return PaymentGatewayResponse.failure(
                    "UPI status check failed: " + e.getMessage(), 
                    "HTTP_" + e.getStatusCode().value()
                );
            } catch (Exception e) {
                log.error("UPI status check error for transaction {}: {}", 
                    gatewayTransactionId, e.getMessage(), e);
                return PaymentGatewayResponse.failure(
                    "UPI status check error: " + e.getMessage(), 
                    "PROCESSING_ERROR"
                );
            }
        });
    }

    @Override
    public boolean validatePaymentDetails(TollTransaction transaction) {
        if (transaction == null || transaction.getTotalAmount() == null) {
            log.warn("Invalid transaction or amount for UPI payment");
            return false;
        }

        if (transaction.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            log.warn("Invalid amount for UPI payment: {}", transaction.getTotalAmount());
            return false;
        }

        if (transaction.getTotalAmount().compareTo(BigDecimal.valueOf(100000)) > 0) {
            log.warn("Amount exceeds UPI limit: {}", transaction.getTotalAmount());
            return false;
        }

        if (transaction.getVehicleId() == null || transaction.getVehicleId().trim().isEmpty()) {
            log.warn("Invalid vehicle ID for UPI payment");
            return false;
        }

        return true;
    }

    @Override
    public String getGatewayName() {
        return "UPI Gateway";
    }

    @Override
    public boolean isAvailable() {
        return enabled;
    }

    /**
     * Build payment request for UPI gateway
     */
    private Map<String, Object> buildPaymentRequest(TollTransaction transaction) {
        Map<String, Object> request = new HashMap<>();
        request.put("merchantTransactionId", transaction.getTransactionId().toString());
        request.put("amount", transaction.getTotalAmount().multiply(BigDecimal.valueOf(100)).intValue()); // Convert to paise
        request.put("currency", "INR");
        request.put("description", "Toll payment for vehicle " + transaction.getVehicleId());
        request.put("vehicleId", transaction.getVehicleId());
        request.put("timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        
        // Add callback URLs
        Map<String, String> callbacks = new HashMap<>();
        callbacks.put("success", upiGatewayBaseUrl + "/callback/success");
        callbacks.put("failure", upiGatewayBaseUrl + "/callback/failure");
        request.put("callbacks", callbacks);
        
        return request;
    }

    /**
     * Build refund request for UPI gateway
     */
    private Map<String, Object> buildRefundRequest(TollTransaction transaction, 
                                                  BigDecimal refundAmount, 
                                                  String reason) {
        Map<String, Object> request = new HashMap<>();
        request.put("originalTransactionId", transaction.getGatewayTransactionId());
        request.put("refundTransactionId", "REF_" + UUID.randomUUID().toString());
        request.put("refundAmount", refundAmount.multiply(BigDecimal.valueOf(100)).intValue()); // Convert to paise
        request.put("reason", reason);
        request.put("timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        
        return request;
    }

    /**
     * Handle payment response from UPI gateway
     */
    private PaymentGatewayResponse handlePaymentResponse(Map<String, Object> response, 
                                                        TollTransaction transaction) {
        if (response == null) {
            return PaymentGatewayResponse.failure("Empty response from UPI gateway", "EMPTY_RESPONSE");
        }

        String status = (String) response.get("status");
        String gatewayTransactionId = (String) response.get("gatewayTransactionId");
        String paymentReference = (String) response.get("paymentReference");
        String errorMessage = (String) response.get("errorMessage");
        String errorCode = (String) response.get("errorCode");

        if ("SUCCESS".equals(status) && gatewayTransactionId != null && paymentReference != null) {
            log.info("UPI payment successful for transaction: {}, gateway ID: {}", 
                transaction.getTransactionId(), gatewayTransactionId);
            return PaymentGatewayResponse.success(paymentReference, gatewayTransactionId);
        } else {
            log.warn("UPI payment failed for transaction: {}, status: {}, error: {}", 
                transaction.getTransactionId(), status, errorMessage);
            return PaymentGatewayResponse.failure(
                errorMessage != null ? errorMessage : "UPI payment failed", 
                errorCode
            );
        }
    }

    /**
     * Handle refund response from UPI gateway
     */
    private PaymentGatewayResponse handleRefundResponse(Map<String, Object> response, 
                                                       TollTransaction transaction) {
        if (response == null) {
            return PaymentGatewayResponse.failure("Empty response from UPI gateway", "EMPTY_RESPONSE");
        }

        String status = (String) response.get("status");
        String refundReference = (String) response.get("refundReference");
        String errorMessage = (String) response.get("errorMessage");
        String errorCode = (String) response.get("errorCode");

        if ("SUCCESS".equals(status) && refundReference != null) {
            log.info("UPI refund successful for transaction: {}, refund reference: {}", 
                transaction.getTransactionId(), refundReference);
            return PaymentGatewayResponse.success(refundReference, transaction.getGatewayTransactionId());
        } else {
            log.warn("UPI refund failed for transaction: {}, status: {}, error: {}", 
                transaction.getTransactionId(), status, errorMessage);
            return PaymentGatewayResponse.failure(
                errorMessage != null ? errorMessage : "UPI refund failed", 
                errorCode
            );
        }
    }

    /**
     * Handle status response from UPI gateway
     */
    private PaymentGatewayResponse handleStatusResponse(Map<String, Object> response, 
                                                       String gatewayTransactionId) {
        if (response == null) {
            return PaymentGatewayResponse.failure("Empty response from UPI gateway", "EMPTY_RESPONSE");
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