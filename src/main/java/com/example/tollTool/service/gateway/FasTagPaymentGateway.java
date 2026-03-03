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
 * FASTag Payment Gateway implementation for processing FASTag payments.
 * Integrates with NHAI FASTag system for electronic toll collection.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FasTagPaymentGateway implements PaymentGateway {

    private final WebClient.Builder webClientBuilder;

    @Value("${app.payment.fastag.base-url:https://api.fastag-gateway.nhai.gov.in}")
    private String fasTagGatewayBaseUrl;

    @Value("${app.payment.fastag.acquirer-id:TOLL_FASTAG_ACQ_001}")
    private String acquirerId;

    @Value("${app.payment.fastag.terminal-id:TOLL_TERM_001}")
    private String terminalId;

    @Value("${app.payment.fastag.api-key:dummy-fastag-api-key}")
    private String apiKey;

    @Value("${app.payment.fastag.certificate-path:}")
    private String certificatePath;

    @Value("${app.payment.fastag.timeout-seconds:20}")
    private int timeoutSeconds;

    @Value("${app.payment.fastag.enabled:true}")
    private boolean enabled;

    private WebClient webClient;

    /**
     * Initialize WebClient for FASTag gateway communication
     */
    private WebClient getWebClient() {
        if (webClient == null) {
            webClient = webClientBuilder
                .baseUrl(fasTagGatewayBaseUrl)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("X-API-Key", apiKey)
                .defaultHeader("X-Acquirer-ID", acquirerId)
                .defaultHeader("X-Terminal-ID", terminalId)
                .build();
        }
        return webClient;
    }

    @Override
    public PaymentMethod getSupportedPaymentMethod() {
        return PaymentMethod.FASTAG;
    }

    @Override
    public boolean supports(PaymentMethod paymentMethod) {
        return PaymentMethod.FASTAG.equals(paymentMethod);
    }

    @Override
    public CompletableFuture<PaymentGatewayResponse> processPayment(TollTransaction transaction) {
        log.info("Processing FASTag payment for transaction: {}", transaction.getTransactionId());

        if (!enabled) {
            log.warn("FASTag gateway is disabled");
            return CompletableFuture.completedFuture(
                PaymentGatewayResponse.failure("FASTag gateway is currently disabled", "GATEWAY_DISABLED")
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
                    .uri("/api/v2/toll/debit")
                    .bodyValue(paymentRequest)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

                return handlePaymentResponse(response, transaction);

            } catch (WebClientResponseException e) {
                log.error("FASTag payment failed for transaction {}: HTTP {}, Body: {}", 
                    transaction.getTransactionId(), e.getStatusCode(), e.getResponseBodyAsString());
                return PaymentGatewayResponse.failure(
                    "FASTag payment failed: " + e.getMessage(), 
                    "HTTP_" + e.getStatusCode().value()
                );
            } catch (Exception e) {
                log.error("FASTag payment processing error for transaction {}: {}", 
                    transaction.getTransactionId(), e.getMessage(), e);
                return PaymentGatewayResponse.failure(
                    "FASTag payment processing error: " + e.getMessage(), 
                    "PROCESSING_ERROR"
                );
            }
        });
    }

    @Override
    public CompletableFuture<PaymentGatewayResponse> processRefund(TollTransaction transaction, 
                                                                  BigDecimal refundAmount, 
                                                                  String reason) {
        log.info("Processing FASTag refund for transaction: {}, amount: {}", 
            transaction.getTransactionId(), refundAmount);

        if (!enabled) {
            return CompletableFuture.completedFuture(
                PaymentGatewayResponse.failure("FASTag gateway is disabled", "GATEWAY_DISABLED")
            );
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                Map<String, Object> refundRequest = buildRefundRequest(transaction, refundAmount, reason);
                
                Map<String, Object> response = getWebClient()
                    .post()
                    .uri("/api/v2/toll/credit")
                    .bodyValue(refundRequest)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

                return handleRefundResponse(response, transaction);

            } catch (WebClientResponseException e) {
                log.error("FASTag refund failed for transaction {}: HTTP {}, Body: {}", 
                    transaction.getTransactionId(), e.getStatusCode(), e.getResponseBodyAsString());
                return PaymentGatewayResponse.failure(
                    "FASTag refund failed: " + e.getMessage(), 
                    "HTTP_" + e.getStatusCode().value()
                );
            } catch (Exception e) {
                log.error("FASTag refund processing error for transaction {}: {}", 
                    transaction.getTransactionId(), e.getMessage(), e);
                return PaymentGatewayResponse.failure(
                    "FASTag refund processing error: " + e.getMessage(), 
                    "PROCESSING_ERROR"
                );
            }
        });
    }

    @Override
    public CompletableFuture<PaymentGatewayResponse> checkPaymentStatus(String gatewayTransactionId) {
        log.info("Checking FASTag payment status for gateway transaction: {}", gatewayTransactionId);

        if (!enabled) {
            return CompletableFuture.completedFuture(
                PaymentGatewayResponse.failure("FASTag gateway is disabled", "GATEWAY_DISABLED")
            );
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                Map<String, Object> response = getWebClient()
                    .get()
                    .uri("/api/v2/toll/status/{transactionId}", gatewayTransactionId)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

                return handleStatusResponse(response, gatewayTransactionId);

            } catch (WebClientResponseException e) {
                log.error("FASTag status check failed for transaction {}: HTTP {}, Body: {}", 
                    gatewayTransactionId, e.getStatusCode(), e.getResponseBodyAsString());
                return PaymentGatewayResponse.failure(
                    "FASTag status check failed: " + e.getMessage(), 
                    "HTTP_" + e.getStatusCode().value()
                );
            } catch (Exception e) {
                log.error("FASTag status check error for transaction {}: {}", 
                    gatewayTransactionId, e.getMessage(), e);
                return PaymentGatewayResponse.failure(
                    "FASTag status check error: " + e.getMessage(), 
                    "PROCESSING_ERROR"
                );
            }
        });
    }

    @Override
    public boolean validatePaymentDetails(TollTransaction transaction) {
        if (transaction == null || transaction.getTotalAmount() == null) {
            log.warn("Invalid transaction or amount for FASTag payment");
            return false;
        }

        if (transaction.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            log.warn("Invalid amount for FASTag payment: {}", transaction.getTotalAmount());
            return false;
        }

        if (transaction.getTotalAmount().compareTo(BigDecimal.valueOf(10000)) > 0) {
            log.warn("Amount exceeds FASTag limit: {}", transaction.getTotalAmount());
            return false;
        }

        if (transaction.getVehicleId() == null || transaction.getVehicleId().trim().isEmpty()) {
            log.warn("Invalid vehicle ID for FASTag payment");
            return false;
        }

        return true;
    }

    @Override
    public String getGatewayName() {
        return "FASTag Gateway";
    }

    @Override
    public boolean isAvailable() {
        return enabled;
    }

    /**
     * Build payment request for FASTag gateway
     */
    private Map<String, Object> buildPaymentRequest(TollTransaction transaction) {
        Map<String, Object> request = new HashMap<>();
        request.put("merchantTransactionId", transaction.getTransactionId().toString());
        request.put("amount", transaction.getTotalAmount().multiply(BigDecimal.valueOf(100)).intValue()); // Convert to paise
        request.put("currency", "INR");
        request.put("vehicleId", transaction.getVehicleId());
        request.put("timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        
        // FASTag specific fields
        Map<String, Object> tollDetails = new HashMap<>();
        tollDetails.put("plazaId", "PLAZA_001"); // This would come from toll zone configuration
        tollDetails.put("laneId", "LANE_001");
        tollDetails.put("vehicleClass", getVehicleClass(transaction.getVehicleId()));
        tollDetails.put("tagId", getFasTagId(transaction.getVehicleId()));
        request.put("tollDetails", tollDetails);
        
        // Transaction metadata
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("routeSegmentId", transaction.getRouteSegmentId());
        metadata.put("entryTime", transaction.getCreatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        metadata.put("exitTime", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        request.put("metadata", metadata);
        
        return request;
    }

    /**
     * Build refund request for FASTag gateway
     */
    private Map<String, Object> buildRefundRequest(TollTransaction transaction, 
                                                  BigDecimal refundAmount, 
                                                  String reason) {
        Map<String, Object> request = new HashMap<>();
        request.put("originalTransactionId", transaction.getGatewayTransactionId());
        request.put("refundTransactionId", "REF_FT_" + UUID.randomUUID().toString());
        request.put("refundAmount", refundAmount.multiply(BigDecimal.valueOf(100)).intValue()); // Convert to paise
        request.put("reason", reason);
        request.put("timestamp", LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        
        // FASTag specific refund details
        Map<String, Object> refundDetails = new HashMap<>();
        refundDetails.put("refundType", "TOLL_REVERSAL");
        refundDetails.put("vehicleId", transaction.getVehicleId());
        refundDetails.put("tagId", getFasTagId(transaction.getVehicleId()));
        request.put("refundDetails", refundDetails);
        
        return request;
    }

    /**
     * Handle payment response from FASTag gateway
     */
    private PaymentGatewayResponse handlePaymentResponse(Map<String, Object> response, 
                                                        TollTransaction transaction) {
        if (response == null) {
            return PaymentGatewayResponse.failure("Empty response from FASTag gateway", "EMPTY_RESPONSE");
        }

        String status = (String) response.get("status");
        String gatewayTransactionId = (String) response.get("gatewayTransactionId");
        String paymentReference = (String) response.get("paymentReference");
        String errorMessage = (String) response.get("errorMessage");
        String errorCode = (String) response.get("errorCode");
        String tagBalance = (String) response.get("remainingBalance");

        if ("SUCCESS".equals(status) && gatewayTransactionId != null && paymentReference != null) {
            log.info("FASTag payment successful for transaction: {}, gateway ID: {}, remaining balance: {}", 
                transaction.getTransactionId(), gatewayTransactionId, tagBalance);
            return PaymentGatewayResponse.success(paymentReference, gatewayTransactionId);
        } else if ("INSUFFICIENT_BALANCE".equals(status)) {
            log.warn("FASTag payment failed due to insufficient balance for transaction: {}", 
                transaction.getTransactionId());
            return PaymentGatewayResponse.failure("Insufficient FASTag balance", "INSUFFICIENT_BALANCE");
        } else if ("TAG_NOT_FOUND".equals(status)) {
            log.warn("FASTag not found for transaction: {}", transaction.getTransactionId());
            return PaymentGatewayResponse.failure("FASTag not found or inactive", "TAG_NOT_FOUND");
        } else {
            log.warn("FASTag payment failed for transaction: {}, status: {}, error: {}", 
                transaction.getTransactionId(), status, errorMessage);
            return PaymentGatewayResponse.failure(
                errorMessage != null ? errorMessage : "FASTag payment failed", 
                errorCode
            );
        }
    }

    /**
     * Handle refund response from FASTag gateway
     */
    private PaymentGatewayResponse handleRefundResponse(Map<String, Object> response, 
                                                       TollTransaction transaction) {
        if (response == null) {
            return PaymentGatewayResponse.failure("Empty response from FASTag gateway", "EMPTY_RESPONSE");
        }

        String status = (String) response.get("status");
        String refundReference = (String) response.get("refundReference");
        String errorMessage = (String) response.get("errorMessage");
        String errorCode = (String) response.get("errorCode");

        if ("SUCCESS".equals(status) && refundReference != null) {
            log.info("FASTag refund successful for transaction: {}, refund reference: {}", 
                transaction.getTransactionId(), refundReference);
            return PaymentGatewayResponse.success(refundReference, transaction.getGatewayTransactionId());
        } else {
            log.warn("FASTag refund failed for transaction: {}, status: {}, error: {}", 
                transaction.getTransactionId(), status, errorMessage);
            return PaymentGatewayResponse.failure(
                errorMessage != null ? errorMessage : "FASTag refund failed", 
                errorCode
            );
        }
    }

    /**
     * Handle status response from FASTag gateway
     */
    private PaymentGatewayResponse handleStatusResponse(Map<String, Object> response, 
                                                       String gatewayTransactionId) {
        if (response == null) {
            return PaymentGatewayResponse.failure("Empty response from FASTag gateway", "EMPTY_RESPONSE");
        }

        String status = (String) response.get("status");
        String paymentReference = (String) response.get("paymentReference");
        String errorMessage = (String) response.get("errorMessage");
        String errorCode = (String) response.get("errorCode");

        if ("SUCCESS".equals(status)) {
            return PaymentGatewayResponse.success(paymentReference, gatewayTransactionId);
        } else {
            return PaymentGatewayResponse.failure(
                errorMessage != null ? errorMessage : "Payment failed", 
                errorCode
            );
        }
    }

    /**
     * Get vehicle class for FASTag processing (placeholder implementation)
     */
    private String getVehicleClass(String vehicleId) {
        // This would typically lookup vehicle details from database
        // For now, return default class
        return "CAR"; // Could be CAR, LCV, TRUCK, BUS, etc.
    }

    /**
     * Get FASTag ID for vehicle (placeholder implementation)
     */
    private String getFasTagId(String vehicleId) {
        // This would typically lookup FASTag ID from vehicle registration
        // For now, generate a mock FASTag ID
        return "FT_" + vehicleId.hashCode();
    }
}