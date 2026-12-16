package com.example.tollTool.service;

import com.example.tollTool.controller.PaymentController;
import com.example.tollTool.dto.TollTransactionHistoryRequest;
import com.example.tollTool.dto.TollTransactionHistoryResponse;
import com.example.tollTool.dto.event.PaymentProcessedEvent;
import com.example.tollTool.entity.PaymentMethod;
import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.repository.TollTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Service for handling payment processing with transaction management,
 * validation, and retry mechanisms with exponential backoff.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final TollTransactionRepository tollTransactionRepository;
    private final PaymentValidationService paymentValidationService;
    private final PaymentRetryService paymentRetryService;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${app.toll.max-retry-attempts:3}")
    private int maxRetryAttempts;

    @Value("${app.toll.retry-delay-seconds:30}")
    private int retryDelaySeconds;

    @Value("${app.toll.grace-period-days:7}")
    private int gracePeriodDays;

    @Value("${app.payment.simulation-enabled:false}")
    private boolean simulationEnabled;

    @Value("${app.payment.mock-outcome:SUCCESS}")
    private String mockOutcome = "SUCCESS";

    /**
     * Process payment for a toll transaction by transaction ID
     * @param transactionId the transaction ID to process payment for
     * @return CompletableFuture with payment processing result
     */
    @Transactional
    public CompletableFuture<PaymentResult> processPaymentByTransactionId(UUID transactionId) {
        log.info("Processing payment for transaction ID: {}", transactionId);
        
        try {
            TollTransaction transaction = tollTransactionRepository.findByIdForUpdate(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + transactionId));
            
            return processPayment(transaction);
            
        } catch (Exception e) {
            log.error("Error processing payment for transaction ID {}: {}", transactionId, e.getMessage(), e);
            return CompletableFuture.completedFuture(
                PaymentResult.failure(transactionId, "Error processing payment: " + e.getMessage())
            );
        }
    }

    @Transactional
    public void selectPaymentMethod(UUID transactionId, PaymentMethod paymentMethod) {
        if (paymentMethod == null) throw new IllegalArgumentException("Payment method is required");
        TollTransaction transaction = tollTransactionRepository.findByIdForUpdate(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + transactionId));
        if (transaction.getPaymentStatus() != PaymentStatus.PENDING && transaction.getPaymentStatus() != PaymentStatus.FAILED) {
            throw new IllegalArgumentException("Payment method cannot be changed in the current status");
        }
        if (!paymentValidationService.isPaymentMethodValid(paymentMethod, transaction.getTotalAmount())) {
            throw new IllegalArgumentException("Payment method is not valid for this amount");
        }
        transaction.setPaymentMethod(paymentMethod);
        tollTransactionRepository.save(transaction);
    }

    /**
     * Process payment for a toll transaction
     * @param transaction the toll transaction to process payment for
     * @return CompletableFuture with payment processing result
     */
    @Transactional
    public CompletableFuture<PaymentResult> processPayment(TollTransaction transaction) {
        log.info("Processing payment for transaction: {}", transaction.getTransactionId());

        if (!simulationEnabled) {
            return CompletableFuture.completedFuture(PaymentResult.failure(transaction.getTransactionId(),
                    "Payment processing is unavailable until a real gateway is configured"));
        }
        
        try {
            // Validate payment method and transaction
            PaymentValidationResult validationResult = paymentValidationService.validatePayment(transaction);
            if (!validationResult.isValid()) {
                return CompletableFuture.completedFuture(
                    PaymentResult.failure(transaction.getTransactionId(), validationResult.getErrorMessage())
                );
            }

            // Mark transaction as processing
            transaction.markPaymentProcessing(generateGatewayTransactionId());
            tollTransactionRepository.save(transaction);

            // Process payment asynchronously with retry mechanism
            return processPaymentWithRetry(transaction);

        } catch (Exception e) {
            log.error("Error processing payment for transaction {}: {}", 
                transaction.getTransactionId(), e.getMessage(), e);
            
            transaction.markPaymentFailed("Payment processing error: " + e.getMessage());
            tollTransactionRepository.save(transaction);
            
            return CompletableFuture.completedFuture(
                PaymentResult.failure(transaction.getTransactionId(), e.getMessage())
            );
        }
    }

    /**
     * Process payment with retry mechanism and exponential backoff
     */
    @Retryable(
        value = {PaymentProcessingException.class},
        maxAttempts = 3,
        backoff = @Backoff(delay = 1000, multiplier = 2.0, maxDelay = 30000)
    )
    private CompletableFuture<PaymentResult> processPaymentWithRetry(TollTransaction transaction) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                // Simulate payment gateway processing
                PaymentGatewayResponse response = processWithPaymentGateway(transaction);
                
                if (response.isSuccessful()) {
                    // Mark payment as completed
                    transaction.markPaymentCompleted(
                        response.getPaymentReference(), 
                        response.getGatewayTransactionId()
                    );
                    tollTransactionRepository.save(transaction);
                    
                    // Publish payment processed event
                    publishPaymentProcessedEvent(transaction);
                    
                    log.info("Payment completed successfully for transaction: {}", 
                        transaction.getTransactionId());
                    
                    return PaymentResult.success(
                        transaction.getTransactionId(), 
                        response.getPaymentReference()
                    );
                } else {
                    // Handle payment failure
                    return handlePaymentFailure(transaction, response.getErrorMessage());
                }
                
            } catch (Exception e) {
                log.error("Payment processing failed for transaction {}: {}", 
                    transaction.getTransactionId(), e.getMessage(), e);
                throw new PaymentProcessingException("Payment gateway error", e);
            }
        });
    }

    /**
     * Handle payment failure with retry logic
     */
    private PaymentResult handlePaymentFailure(TollTransaction transaction, String errorMessage) {
        transaction.markPaymentFailed(errorMessage);
        
        if (transaction.canRetry()) {
            log.info("Scheduling retry for transaction: {} (attempt {})", 
                transaction.getTransactionId(), transaction.getRetryCount());
            
            // Schedule retry with exponential backoff
            paymentRetryService.scheduleRetry(transaction);
            
            return PaymentResult.retry(transaction.getTransactionId(), errorMessage);
        } else {
            log.warn("Maximum retry attempts reached for transaction: {}", 
                transaction.getTransactionId());
            
            // Apply grace period for manual resolution
            transaction.addNote("Grace period applied until: " + 
                LocalDateTime.now().plusDays(gracePeriodDays));
            
            tollTransactionRepository.save(transaction);
            
            return PaymentResult.failure(transaction.getTransactionId(), 
                "Payment failed after maximum retry attempts");
        }
    }

    /**
     * Process refund for a completed transaction
     */
    @Transactional
    public CompletableFuture<PaymentResult> processRefund(UUID transactionId, String reason) {
        log.info("Processing refund for transaction: {}", transactionId);

        if (!simulationEnabled) {
            return CompletableFuture.completedFuture(PaymentResult.failure(transactionId,
                    "Refund processing is unavailable until a real gateway is configured"));
        }
        
        return CompletableFuture.supplyAsync(() -> {
            try {
                TollTransaction transaction = tollTransactionRepository.findById(transactionId)
                    .orElseThrow(() -> new IllegalArgumentException("Transaction not found"));
                
                if (!transaction.getPaymentStatus().canRefund()) {
                    return PaymentResult.failure(transactionId, 
                        "Transaction cannot be refunded in current status: " + 
                        transaction.getPaymentStatus());
                }
                
                // Process refund with payment gateway
                PaymentGatewayResponse refundResponse = processRefundWithGateway(transaction, reason);
                
                if (refundResponse.isSuccessful()) {
                    transaction.refundPayment(reason);
                    tollTransactionRepository.save(transaction);
                    
                    log.info("Refund processed successfully for transaction: {}", transactionId);
                    return PaymentResult.success(transactionId, refundResponse.getPaymentReference());
                } else {
                    log.error("Refund failed for transaction {}: {}", 
                        transactionId, refundResponse.getErrorMessage());
                    return PaymentResult.failure(transactionId, refundResponse.getErrorMessage());
                }
                
            } catch (Exception e) {
                log.error("Error processing refund for transaction {}: {}", 
                    transactionId, e.getMessage(), e);
                return PaymentResult.failure(transactionId, e.getMessage());
            }
        });
    }

    /**
     * Cancel a pending payment
     */
    @Transactional
    public PaymentResult cancelPayment(UUID transactionId, String reason) {
        log.info("Cancelling payment for transaction: {}", transactionId);
        
        try {
            TollTransaction transaction = tollTransactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found"));
            
            if (!transaction.getPaymentStatus().isInProgress()) {
                return PaymentResult.failure(transactionId, 
                    "Cannot cancel payment in status: " + transaction.getPaymentStatus());
            }
            
            transaction.cancelPayment(reason);
            tollTransactionRepository.save(transaction);
            
            log.info("Payment cancelled for transaction: {}", transactionId);
            return PaymentResult.success(transactionId, "Payment cancelled");
            
        } catch (Exception e) {
            log.error("Error cancelling payment for transaction {}: {}", 
                transactionId, e.getMessage(), e);
            return PaymentResult.failure(transactionId, e.getMessage());
        }
    }

    /**
     * Get payment status for a transaction
     */
    public PaymentStatus getPaymentStatus(UUID transactionId) {
        return tollTransactionRepository.findById(transactionId)
            .map(TollTransaction::getPaymentStatus)
            .orElseThrow(() -> new IllegalArgumentException("Transaction not found"));
    }

    /**
     * Validate payment method for a transaction
     */
    public boolean validatePaymentMethod(PaymentMethod paymentMethod, BigDecimal amount) {
        return paymentValidationService.isPaymentMethodValid(paymentMethod, amount);
    }

    /**
     * Process payment with appropriate payment gateway (using simulation for testing)
     */
    private PaymentGatewayResponse processWithPaymentGateway(TollTransaction transaction) {
        PaymentMethod method = transaction.getPaymentMethod();
        if (method == null) {
            return PaymentGatewayResponse.failure("Payment method not specified");
        }
        
        log.info("Processing toll payment with simulated gateway for method: {}, amount: {}", 
            method, transaction.getTotalAmount());
        
        // Simulate payment processing (similar to top-up approach)
        boolean paymentSuccess = simulatePaymentGatewayCall(method, transaction.getTotalAmount());
        
        if (paymentSuccess) {
            String paymentReference = generatePaymentReference();
            String gatewayTransactionId = generateGatewayTransactionId();
            
            log.info("Simulated payment successful for transaction: {}, reference: {}", 
                transaction.getTransactionId(), paymentReference);
            
            return PaymentGatewayResponse.success(paymentReference, gatewayTransactionId);
        } else {
            log.warn("Simulated payment failed for transaction: {}", transaction.getTransactionId());
            return PaymentGatewayResponse.failure("Payment gateway declined the transaction");
        }
    }

    /**
     * Process refund with appropriate payment gateway
     */
    private PaymentGatewayResponse processRefundWithGateway(TollTransaction transaction, String reason) {
        PaymentMethod method = transaction.getPaymentMethod();
        if (method == null) {
            return PaymentGatewayResponse.failure("Payment method not specified");
        }
        
        return isMockSuccess()
                ? PaymentGatewayResponse.success(generatePaymentReference(), generateGatewayTransactionId())
                : PaymentGatewayResponse.failure("Mock refund declined");
    }

    /**
     * Simulate payment gateway call (placeholder)
     */
    private boolean simulatePaymentGatewayCall(PaymentMethod method, BigDecimal amount) {
        return isMockSuccess();
    }

    private boolean isMockSuccess() { return "SUCCESS".equalsIgnoreCase(mockOutcome); }

    /**
     * Generate payment reference
     */
    private String generatePaymentReference() {
        return "PAY_" + System.currentTimeMillis() + "_" + 
            UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /**
     * Generate gateway transaction ID
     */
    private String generateGatewayTransactionId() {
        return "GTW_" + System.currentTimeMillis() + "_" + 
            UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /**
     * Generate refund reference
     */
    private String generateRefundReference() {
        return "REF_" + System.currentTimeMillis() + "_" + 
            UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /**
     * Get payment history based on request criteria
     */
    @Transactional(readOnly = true)
    public TollTransactionHistoryResponse getPaymentHistory(TollTransactionHistoryRequest request) {
        log.info("Getting payment history for request: {}", request);
        
        try {
            // Build query criteria
            Pageable pageable = buildPageable(request);
            
            // Get transactions from repository
            Page<TollTransaction> transactionPage = tollTransactionRepository.findAll((root, query, cb) -> {
                var filters = new ArrayList<jakarta.persistence.criteria.Predicate>();
                if (request.getVehicleId() != null) filters.add(cb.equal(root.get("vehicleId"), request.getVehicleId()));
                if (request.getTollZoneId() != null) filters.add(cb.equal(root.get("tollZoneId"), request.getTollZoneId()));
                if (request.getPaymentStatuses() != null && !request.getPaymentStatuses().isEmpty())
                    filters.add(root.get("paymentStatus").in(request.getPaymentStatuses()));
                if (request.getStartDate() != null) filters.add(cb.greaterThanOrEqualTo(root.get("transactionTime"), request.getStartDate()));
                if (request.getEndDate() != null) filters.add(cb.lessThanOrEqualTo(root.get("transactionTime"), request.getEndDate()));
                if (!request.isIncludeDisputed()) filters.add(cb.isFalse(root.get("isDisputed")));
                if (!request.isIncludeHighFraudRisk()) filters.add(cb.or(cb.isNull(root.get("fraudScore")),
                        cb.lessThan(root.get("fraudScore"), new BigDecimal("0.8"))));
                return cb.and(filters.toArray(jakarta.persistence.criteria.Predicate[]::new));
            }, pageable);
            
            // Convert to response DTOs
            List<TollTransactionHistoryResponse.TollTransactionSummary> summaries = 
                transactionPage.getContent().stream()
                    .map(this::convertToTransactionSummary)
                    .toList();
            
            // Calculate summary statistics
            BigDecimal totalAmount = summaries.stream()
                .map(TollTransactionHistoryResponse.TollTransactionSummary::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            
            BigDecimal totalDistance = summaries.stream()
                .map(TollTransactionHistoryResponse.TollTransactionSummary::getDistanceKm)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            
            long completedTransactions = summaries.stream()
                .mapToLong(s -> s.getPaymentStatus().isSuccessful() ? 1 : 0)
                .sum();
            
            long pendingTransactions = summaries.stream()
                .mapToLong(s -> s.getPaymentStatus().isInProgress() ? 1 : 0)
                .sum();
            
            long failedTransactions = summaries.stream()
                .mapToLong(s -> s.getPaymentStatus().isFailed() ? 1 : 0)
                .sum();
            
            return TollTransactionHistoryResponse.builder()
                .transactions(summaries)
                .page(transactionPage.getNumber())
                .size(transactionPage.getSize())
                .totalElements(transactionPage.getTotalElements())
                .totalPages(transactionPage.getTotalPages())
                .hasNext(transactionPage.hasNext())
                .hasPrevious(transactionPage.hasPrevious())
                .totalAmount(totalAmount)
                .totalDistance(totalDistance)
                .completedTransactions(completedTransactions)
                .pendingTransactions(pendingTransactions)
                .failedTransactions(failedTransactions)
                .build();
                
        } catch (Exception e) {
            log.error("Error getting payment history: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to retrieve payment history", e);
        }
    }

    /**
     * Get detailed payment transaction information
     */
    public PaymentController.PaymentTransactionDetails getPaymentTransactionDetails(UUID transactionId) {
        log.info("Getting payment transaction details for: {}", transactionId);
        
        TollTransaction transaction = tollTransactionRepository.findById(transactionId)
            .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + transactionId));
        
        // Get payment attempts (simulated for now)
        List<PaymentController.PaymentAttempt> attempts = buildPaymentAttempts(transaction);
        
        return PaymentController.PaymentTransactionDetails.builder()
            .transactionId(transaction.getTransactionId())
            .vehicleId(transaction.getVehicleId())
            .tollZoneName(transaction.getTollZone() != null ? transaction.getTollZone().getZoneName() : "Unknown")
            .totalAmount(transaction.getTotalAmount())
            .distanceKm(transaction.getDistanceKm())
            .paymentStatus(transaction.getPaymentStatus())
            .paymentMethod(transaction.getPaymentMethod())
            .transactionTime(transaction.getTransactionTime())
            .paymentProcessedAt(transaction.getPaymentProcessedAt())
            .paymentReference(transaction.getPaymentReference())
            .gatewayTransactionId(transaction.getGatewayTransactionId())
            .fraudScore(transaction.getFraudScore())
            .isDisputed(transaction.getIsDisputed())
            .notes(transaction.getNotes())
            .paymentAttempts(attempts)
            .build();
    }

    /**
     * Build pageable object from request
     */
    private Pageable buildPageable(TollTransactionHistoryRequest request) {
        Sort.Direction direction = "ASC".equalsIgnoreCase(request.getSortDirection()) 
            ? Sort.Direction.ASC : Sort.Direction.DESC;
        
        Sort sort = Sort.by(direction, request.getSortBy());
        
        return PageRequest.of(request.getPage(), request.getSize(), sort);
    }

    /**
     * Convert TollTransaction to TollTransactionSummary
     */
    private TollTransactionHistoryResponse.TollTransactionSummary convertToTransactionSummary(TollTransaction transaction) {
        return TollTransactionHistoryResponse.TollTransactionSummary.builder()
            .transactionId(transaction.getTransactionId())
            .vehicleId(transaction.getVehicleId())
            .tollZoneId(transaction.getTollZone() != null ? transaction.getTollZone().getZoneId() : null)
            .tollZoneName(transaction.getTollZone() != null ? transaction.getTollZone().getZoneName() : "Unknown")
            .totalAmount(transaction.getTotalAmount())
            .distanceKm(transaction.getDistanceKm())
            .paymentStatus(transaction.getPaymentStatus())
            .transactionTime(transaction.getTransactionTime())
            .paymentProcessedAt(transaction.getPaymentProcessedAt())
            .fraudScore(transaction.getFraudScore())
            .isDisputed(transaction.getIsDisputed())
            .paymentReference(transaction.getPaymentReference())
            .notes(transaction.getNotes())
            .build();
    }

    /**
     * Build payment attempts list (simulated for now)
     */
    private List<PaymentController.PaymentAttempt> buildPaymentAttempts(TollTransaction transaction) {
        List<PaymentController.PaymentAttempt> attempts = new ArrayList<>();
        
        // Add initial attempt
        attempts.add(PaymentController.PaymentAttempt.builder()
            .attemptTime(transaction.getTransactionTime())
            .status(transaction.getPaymentStatus())
            .errorMessage(transaction.getPaymentStatus().isFailed() ? "Payment failed" : null)
            .gatewayResponse(transaction.getGatewayTransactionId())
            .build());
        
        // Add retry attempts if any (based on retry count)
        if (transaction.getRetryCount() > 0) {
            for (int i = 1; i <= transaction.getRetryCount(); i++) {
                attempts.add(PaymentController.PaymentAttempt.builder()
                    .attemptTime(transaction.getTransactionTime().plusMinutes(i * 5))
                    .status(i == transaction.getRetryCount() ? transaction.getPaymentStatus() : PaymentStatus.FAILED)
                    .errorMessage(i == transaction.getRetryCount() && transaction.getPaymentStatus().isSuccessful() 
                        ? null : "Retry attempt " + i + " failed")
                    .gatewayResponse("RETRY_" + i + "_" + transaction.getGatewayTransactionId())
                    .build());
            }
        }
        
        return attempts;
    }

    /**
     * Process top-up payment for user account balance
     */
    @Transactional
    public PaymentResult processTopUpPayment(com.example.tollTool.entity.User user, 
                                           com.example.tollTool.dto.AccountBalanceTopUpRequest request, 
                                           UUID transactionUuid, String transactionId) {
        log.info("Processing top-up payment for user: {}, amount: {}, transactionId: {}", user.getUserId(), request.getAmount(), transactionId);

        if (!simulationEnabled) {
            return PaymentResult.failure(transactionUuid,
                    "Top-up processing is unavailable until a real gateway is configured", false);
        }
        
        try {
            // Validate payment method specific fields
            if (!request.isValidForPaymentMethod()) {
                return PaymentResult.failure(transactionUuid, 
                    "Invalid payment details for selected payment method", false);
            }
            
            // Validate amount
            if (request.getAmount().compareTo(BigDecimal.valueOf(10.0)) < 0) {
                return PaymentResult.failure(transactionUuid, 
                    "Minimum top-up amount is ₹10", false);
            }
            
            if (request.getAmount().compareTo(BigDecimal.valueOf(50000.0)) > 0) {
                return PaymentResult.failure(transactionUuid, 
                    "Maximum top-up amount is ₹50,000", false);
            }
            
            // Create a mock transaction for gateway processing
            String gatewayTransactionId = generateGatewayTransactionId();
            String paymentReference = generatePaymentReference();
            
            // Simulate payment processing (in real implementation, this would call the actual gateway)
            boolean paymentSuccess = simulateTopUpPaymentGatewayCall(request.getPaymentMethod(), request.getAmount());
            
            if (paymentSuccess) {
                log.info("Top-up payment successful for user: {}, transaction: {}", user.getUserId(), transactionId);
                return PaymentResult.success(transactionUuid, paymentReference, gatewayTransactionId);
            } else {
                log.warn("Top-up payment failed for user: {}, transaction: {}", user.getUserId(), transactionId);
                return PaymentResult.failure(transactionUuid, 
                    "Payment gateway declined the transaction", true);
            }
            
        } catch (Exception e) {
            log.error("Error processing top-up payment for user {}: {}", user.getUserId(), e.getMessage(), e);
            return PaymentResult.failure(transactionUuid, 
                "Payment processing error: " + e.getMessage(), true);
        }
    }

    /**
     * Simulate top-up payment gateway call
     */
    private boolean simulateTopUpPaymentGatewayCall(PaymentMethod method, BigDecimal amount) {
        return isMockSuccess();
    }

    /**
     * Publish payment processed event
     */
    private void publishPaymentProcessedEvent(TollTransaction transaction) {
        PaymentProcessedEvent event = PaymentProcessedEvent.builder()
            .eventId(UUID.randomUUID().toString())
            .vehicleId(transaction.getVehicleId())
            .timestamp(LocalDateTime.now())
            .transactionId(transaction.getTransactionId().toString())
            .amount(transaction.getTotalAmount())
            .paymentStatus(transaction.getPaymentStatus().name())
            .build();
        
        eventPublisher.publishEvent(event);
        log.debug("Published payment processed event for transaction: {}", 
            transaction.getTransactionId());
    }
}
