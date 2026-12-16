package com.example.tollTool.controller;

import com.example.tollTool.dto.TollTransactionHistoryRequest;
import com.example.tollTool.dto.TollTransactionHistoryResponse;
import com.example.tollTool.entity.PaymentMethod;
import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.service.PaymentService;
import com.example.tollTool.service.PaymentStatusTrackingService;
import com.example.tollTool.service.PaymentResult;
import com.example.tollTool.service.gateway.PaymentGatewayFactory;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * REST controller for payment processing and management operations.
 * Handles payment processing, status tracking, refunds, and payment history.
 */
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@Slf4j

public class PaymentController {

    private final PaymentService paymentService;
    private final PaymentStatusTrackingService paymentStatusTrackingService;
    private final PaymentGatewayFactory paymentGatewayFactory;

    @PutMapping("/transaction/{transactionId}/method")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and @paymentAuthorizationService.canAccess(authentication, #transactionId))")
    public ResponseEntity<Void> selectPaymentMethod(@PathVariable UUID transactionId,
                                                     @Valid @RequestBody PaymentMethodRequest request) {
        try {
            paymentService.selectPaymentMethod(transactionId, request.paymentMethod());
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
    }

    public record PaymentMethodRequest(@jakarta.validation.constraints.NotNull PaymentMethod paymentMethod) {}

    /**
     * Process payment for a toll transaction
     */
    @PostMapping("/process/{transactionId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and @paymentAuthorizationService.canAccess(authentication, #transactionId))")
    public CompletableFuture<ResponseEntity<PaymentProcessResponse>> processPayment(
            @PathVariable UUID transactionId) {
        
        log.info("Processing payment for transaction: {}", transactionId);
        
        return paymentService.processPaymentByTransactionId(transactionId)
            .thenApply(result -> {
                PaymentProcessResponse response = PaymentProcessResponse.builder()
                    .transactionId(result.getTransactionId())
                    .success(result.isSuccess())
                    .paymentReference(result.getPaymentReference())
                    .message(result.getMessage())
                    .resultType(result.getResultType().name())
                    .build();
                
                HttpStatus status = result.isSuccess() ? HttpStatus.OK : HttpStatus.BAD_REQUEST;
                return ResponseEntity.status(status).body(response);
            })
            .exceptionally(ex -> {
                log.error("Error processing payment for transaction {}: {}", transactionId, ex.getMessage(), ex);
                PaymentProcessResponse errorResponse = PaymentProcessResponse.builder()
                    .transactionId(transactionId)
                    .success(false)
                    .message("Payment processing failed: " + ex.getMessage())
                    .resultType("ERROR")
                    .build();
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
            });
    }

    /**
     * Get payment status for a transaction
     */
    @GetMapping("/status/{transactionId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and @paymentAuthorizationService.canAccess(authentication, #transactionId))")
    public ResponseEntity<PaymentStatusResponse> getPaymentStatus(
            @PathVariable UUID transactionId) {
        
        log.info("Getting payment status for transaction: {}", transactionId);
        
        try {
            PaymentStatus status = paymentService.getPaymentStatus(transactionId);
            
            PaymentStatusResponse response = PaymentStatusResponse.builder()
                .transactionId(transactionId)
                .paymentStatus(status.name())
                .statusDescription(status.getDescription())
                .isSuccessful(status.isSuccessful())
                .isFailed(status.isFailed())
                .isInProgress(status.isInProgress())
                .canRetry(status.canRetry())
                .canRefund(status.canRefund())
                .build();
            
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("Transaction not found: {}", transactionId);
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            log.error("Error getting payment status for transaction {}: {}", transactionId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Process refund for a completed transaction
     */
    @PostMapping("/refund/{transactionId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('CUSTOMER_SERVICE')")
    public CompletableFuture<ResponseEntity<PaymentProcessResponse>> processRefund(
            @PathVariable UUID transactionId,
            @Valid @RequestBody RefundRequest refundRequest) {
        
        log.info("Processing refund for transaction: {}, reason: {}", transactionId, refundRequest.getReason());
        
        return paymentService.processRefund(transactionId, refundRequest.getReason())
            .thenApply(result -> {
                PaymentProcessResponse response = PaymentProcessResponse.builder()
                    .transactionId(result.getTransactionId())
                    .success(result.isSuccess())
                    .paymentReference(result.getPaymentReference())
                    .message(result.getMessage())
                    .resultType(result.getResultType().name())
                    .build();
                
                HttpStatus status = result.isSuccess() ? HttpStatus.OK : HttpStatus.BAD_REQUEST;
                return ResponseEntity.status(status).body(response);
            })
            .exceptionally(ex -> {
                log.error("Error processing refund for transaction {}: {}", transactionId, ex.getMessage(), ex);
                PaymentProcessResponse errorResponse = PaymentProcessResponse.builder()
                    .transactionId(transactionId)
                    .success(false)
                    .message("Refund processing failed: " + ex.getMessage())
                    .resultType("ERROR")
                    .build();
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
            });
    }

    /**
     * Cancel a pending payment
     */
    @PostMapping("/cancel/{transactionId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('CUSTOMER_SERVICE')")
    public ResponseEntity<PaymentProcessResponse> cancelPayment(
            @PathVariable UUID transactionId,
            @Valid @RequestBody CancellationRequest cancellationRequest) {
        
        log.info("Cancelling payment for transaction: {}, reason: {}", transactionId, cancellationRequest.getReason());
        
        try {
            PaymentResult result = paymentService.cancelPayment(transactionId, cancellationRequest.getReason());
            
            PaymentProcessResponse response = PaymentProcessResponse.builder()
                .transactionId(result.getTransactionId())
                .success(result.isSuccess())
                .message(result.getMessage())
                .resultType(result.getResultType().name())
                .build();
            
            HttpStatus status = result.isSuccess() ? HttpStatus.OK : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status).body(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("Transaction not found: {}", transactionId);
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            log.error("Error cancelling payment for transaction {}: {}", transactionId, e.getMessage(), e);
            PaymentProcessResponse errorResponse = PaymentProcessResponse.builder()
                .transactionId(transactionId)
                .success(false)
                .message("Payment cancellation failed: " + e.getMessage())
                .resultType("ERROR")
                .build();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
        }
    }

    /**
     * Track payment status for a transaction
     */
    @PostMapping("/track/{transactionId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and @paymentAuthorizationService.canAccess(authentication, #transactionId))")
    public CompletableFuture<ResponseEntity<PaymentStatusResponse>> trackPaymentStatus(
            @PathVariable UUID transactionId) {
        
        log.info("Tracking payment status for transaction: {}", transactionId);
        
        return paymentStatusTrackingService.trackPaymentStatus(transactionId)
            .thenApply(status -> {
                PaymentStatusResponse response = PaymentStatusResponse.builder()
                    .transactionId(transactionId)
                    .paymentStatus(status.name())
                    .statusDescription(status.getDescription())
                    .isSuccessful(status.isSuccessful())
                    .isFailed(status.isFailed())
                    .isInProgress(status.isInProgress())
                    .canRetry(status.canRetry())
                    .canRefund(status.canRefund())
                    .build();
                
                return ResponseEntity.ok(response);
            })
            .exceptionally(ex -> {
                log.error("Error tracking payment status for transaction {}: {}", transactionId, ex.getMessage(), ex);
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
            });
    }

    /**
     * Get supported payment methods
     */
    @GetMapping("/methods")
    public ResponseEntity<List<PaymentMethodInfo>> getSupportedPaymentMethods() {
        log.info("Getting supported payment methods");
        
        try {
            List<PaymentMethod> supportedMethods = paymentGatewayFactory.getSupportedPaymentMethods();
            
            List<PaymentMethodInfo> methodInfos = supportedMethods.stream()
                .map(method -> PaymentMethodInfo.builder()
                    .method(method.name())
                    .displayName(method.getDisplayName())
                    .description(method.getDescription())
                    .isElectronic(method.isElectronic())
                    .supportsInstantProcessing(method.supportsInstantProcessing())
                    .isMobileFriendly(method.isMobileFriendly())
                    .build())
                .toList();
            
            return ResponseEntity.ok(methodInfos);
            
        } catch (Exception e) {
            log.error("Error getting supported payment methods: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get payment gateway status
     */
    @GetMapping("/gateways/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<PaymentGatewayFactory.GatewayStatus>> getGatewayStatus() {
        log.info("Getting payment gateway status");
        
        try {
            List<PaymentGatewayFactory.GatewayStatus> gatewayStatuses = paymentGatewayFactory.getGatewayStatuses();
            return ResponseEntity.ok(gatewayStatuses);
            
        } catch (Exception e) {
            log.error("Error getting gateway status: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get payment status summary for monitoring
     */
    @GetMapping("/summary")
    @PreAuthorize("hasRole('ADMIN') or hasRole('MONITOR')")
    public ResponseEntity<PaymentStatusTrackingService.PaymentStatusSummary> getPaymentSummary() {
        log.info("Getting payment status summary");
        
        try {
            PaymentStatusTrackingService.PaymentStatusSummary summary = paymentStatusTrackingService.getPaymentStatusSummary();
            return ResponseEntity.ok(summary);
            
        } catch (Exception e) {
            log.error("Error getting payment summary: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get payment history for a vehicle
     */
    @GetMapping("/history/{vehicleId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and @vehicleRepository.existsByVehicleIdAndOwnerId(#vehicleId, principal.userId))")
    public ResponseEntity<TollTransactionHistoryResponse> getPaymentHistory(
            @PathVariable String vehicleId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam(required = false) List<PaymentStatus> statuses,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "transactionTime") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDirection) {
        
        log.info("Getting payment history for vehicle: {}", vehicleId);
        
        try {
            TollTransactionHistoryRequest request = TollTransactionHistoryRequest.builder()
                .vehicleId(vehicleId)
                .startDate(startDate)
                .endDate(endDate)
                .paymentStatuses(statuses)
                .page(page)
                .size(size)
                .sortBy(sortBy)
                .sortDirection(sortDirection)
                .build();
            
            TollTransactionHistoryResponse response = paymentService.getPaymentHistory(request);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Error getting payment history for vehicle {}: {}", vehicleId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get payment history for all transactions (admin only)
     */
    @GetMapping("/history")
    @PreAuthorize("hasRole('ADMIN') or hasRole('MONITOR')")
    public ResponseEntity<TollTransactionHistoryResponse> getAllPaymentHistory(
            @RequestParam(required = false) String vehicleId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam(required = false) List<PaymentStatus> statuses,
            @RequestParam(required = false) UUID tollZoneId,
            @RequestParam(defaultValue = "false") boolean includeDisputed,
            @RequestParam(defaultValue = "false") boolean includeHighFraudRisk,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "transactionTime") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDirection) {
        
        log.info("Getting all payment history with filters");
        
        try {
            TollTransactionHistoryRequest request = TollTransactionHistoryRequest.builder()
                .vehicleId(vehicleId)
                .tollZoneId(tollZoneId)
                .startDate(startDate)
                .endDate(endDate)
                .paymentStatuses(statuses)
                .includeDisputed(includeDisputed)
                .includeHighFraudRisk(includeHighFraudRisk)
                .page(page)
                .size(size)
                .sortBy(sortBy)
                .sortDirection(sortDirection)
                .build();
            
            TollTransactionHistoryResponse response = paymentService.getPaymentHistory(request);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Error getting all payment history: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get payment transaction details
     */
    @GetMapping("/transaction/{transactionId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and @paymentAuthorizationService.canAccess(authentication, #transactionId))")
    public ResponseEntity<PaymentTransactionDetails> getPaymentTransactionDetails(
            @PathVariable UUID transactionId) {
        
        log.info("Getting payment transaction details for: {}", transactionId);
        
        try {
            PaymentTransactionDetails details = paymentService.getPaymentTransactionDetails(transactionId);
            return ResponseEntity.ok(details);
            
        } catch (IllegalArgumentException e) {
            log.warn("Transaction not found: {}", transactionId);
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            log.error("Error getting transaction details for {}: {}", transactionId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    // DTOs for request/response

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class PaymentProcessResponse {
        private UUID transactionId;
        private boolean success;
        private String paymentReference;
        private String message;
        private String resultType;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class PaymentStatusResponse {
        private UUID transactionId;
        private String paymentStatus;
        private String statusDescription;
        private boolean isSuccessful;
        private boolean isFailed;
        private boolean isInProgress;
        private boolean canRetry;
        private boolean canRefund;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class PaymentMethodInfo {
        private String method;
        private String displayName;
        private String description;
        private boolean isElectronic;
        private boolean supportsInstantProcessing;
        private boolean isMobileFriendly;
    }

    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class RefundRequest {
        @jakarta.validation.constraints.NotBlank(message = "Refund reason is required")
        @jakarta.validation.constraints.Size(max = 500, message = "Refund reason cannot exceed 500 characters")
        private String reason;
    }

    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class CancellationRequest {
        @jakarta.validation.constraints.NotBlank(message = "Cancellation reason is required")
        @jakarta.validation.constraints.Size(max = 500, message = "Cancellation reason cannot exceed 500 characters")
        private String reason;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class PaymentTransactionDetails {
        private UUID transactionId;
        private String vehicleId;
        private String tollZoneName;
        private java.math.BigDecimal totalAmount;
        private java.math.BigDecimal distanceKm;
        private PaymentStatus paymentStatus;
        private PaymentMethod paymentMethod;
        private java.time.LocalDateTime transactionTime;
        private java.time.LocalDateTime paymentProcessedAt;
        private String paymentReference;
        private String gatewayTransactionId;
        private java.math.BigDecimal fraudScore;
        private boolean isDisputed;
        private String notes;
        private List<PaymentAttempt> paymentAttempts;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class PaymentAttempt {
        private java.time.LocalDateTime attemptTime;
        private PaymentStatus status;
        private String errorMessage;
        private String gatewayResponse;
    }
}
