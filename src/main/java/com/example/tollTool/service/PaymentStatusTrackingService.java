package com.example.tollTool.service;

import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.repository.TollTransactionRepository;
import com.example.tollTool.service.gateway.PaymentGateway;
import com.example.tollTool.service.gateway.PaymentGatewayFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Service for tracking payment status and updating transaction records.
 * Handles periodic status checks and notifications for payment updates.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentStatusTrackingService {

    private final TollTransactionRepository tollTransactionRepository;
    private final PaymentGatewayFactory paymentGatewayFactory;
    private final NotificationService notificationService;

    /**
     * Track payment status for a specific transaction
     * @param transactionId the transaction ID to track
     * @return CompletableFuture with updated payment status
     */
    @Async
    public CompletableFuture<PaymentStatus> trackPaymentStatus(UUID transactionId) {
        log.info("Tracking payment status for transaction: {}", transactionId);

        return CompletableFuture.supplyAsync(() -> {
            try {
                Optional<TollTransaction> transactionOpt = tollTransactionRepository.findById(transactionId);
                if (transactionOpt.isEmpty()) {
                    log.warn("Transaction not found: {}", transactionId);
                    return PaymentStatus.FAILED;
                }

                TollTransaction transaction = transactionOpt.get();
                
                // Skip tracking if payment is already in final state
                if (isPaymentInFinalState(transaction.getPaymentStatus())) {
                    log.debug("Payment already in final state for transaction: {}", transactionId);
                    return transaction.getPaymentStatus();
                }

                return checkAndUpdatePaymentStatus(transaction);

            } catch (Exception e) {
                log.error("Error tracking payment status for transaction {}: {}", 
                    transactionId, e.getMessage(), e);
                return PaymentStatus.FAILED;
            }
        });
    }

    /**
     * Periodic task to check status of pending payments
     */
    @Scheduled(fixedDelay = 300000) // Run every 5 minutes
    @Transactional
    public void checkPendingPayments() {
        log.debug("Checking status of pending payments");

        try {
            List<TollTransaction> pendingTransactions = tollTransactionRepository
                .findByPaymentStatusInAndUpdatedAtBefore(
                    List.of(PaymentStatus.PENDING, PaymentStatus.PROCESSING),
                    LocalDateTime.now().minusMinutes(5)
                );

            log.info("Found {} pending transactions to check", pendingTransactions.size());

            for (TollTransaction transaction : pendingTransactions) {
                try {
                    checkAndUpdatePaymentStatus(transaction);
                } catch (Exception e) {
                    log.error("Error checking payment status for transaction {}: {}", 
                        transaction.getTransactionId(), e.getMessage(), e);
                }
            }

        } catch (Exception e) {
            log.error("Error in periodic payment status check: {}", e.getMessage(), e);
        }
    }

    /**
     * Check for expired payment requests
     */
    @Scheduled(fixedDelay = 600000) // Run every 10 minutes
    @Transactional
    public void checkExpiredPayments() {
        log.debug("Checking for expired payments");

        try {
            LocalDateTime expiryTime = LocalDateTime.now().minusHours(24); // 24 hour expiry
            
            List<TollTransaction> expiredTransactions = tollTransactionRepository
                .findByPaymentStatusInAndCreatedAtBefore(
                    List.of(PaymentStatus.PENDING, PaymentStatus.PROCESSING),
                    expiryTime
                );

            log.info("Found {} expired transactions", expiredTransactions.size());

            for (TollTransaction transaction : expiredTransactions) {
                try {
                    expirePayment(transaction);
                } catch (Exception e) {
                    log.error("Error expiring payment for transaction {}: {}", 
                        transaction.getTransactionId(), e.getMessage(), e);
                }
            }

        } catch (Exception e) {
            log.error("Error in expired payment check: {}", e.getMessage(), e);
        }
    }

    /**
     * Get payment status summary for monitoring
     * @return payment status summary
     */
    public PaymentStatusSummary getPaymentStatusSummary() {
        try {
            LocalDateTime last24Hours = LocalDateTime.now().minusHours(24);
            
            long totalTransactions = tollTransactionRepository.countByCreatedAtAfter(last24Hours);
            long completedPayments = tollTransactionRepository.countByPaymentStatusAndCreatedAtAfter(
                PaymentStatus.COMPLETED, last24Hours);
            long failedPayments = tollTransactionRepository.countByPaymentStatusAndCreatedAtAfter(
                PaymentStatus.FAILED, last24Hours);
            long pendingPayments = tollTransactionRepository.countByPaymentStatusInAndCreatedAtAfter(
                List.of(PaymentStatus.PENDING, PaymentStatus.PROCESSING), last24Hours);

            double successRate = totalTransactions > 0 ? 
                (double) completedPayments / totalTransactions * 100 : 0.0;

            return new PaymentStatusSummary(
                totalTransactions,
                completedPayments,
                failedPayments,
                pendingPayments,
                successRate
            );

        } catch (Exception e) {
            log.error("Error getting payment status summary: {}", e.getMessage(), e);
            return new PaymentStatusSummary(0, 0, 0, 0, 0.0);
        }
    }

    /**
     * Check and update payment status for a transaction
     */
    private PaymentStatus checkAndUpdatePaymentStatus(TollTransaction transaction) {
        if (transaction.getGatewayTransactionId() == null) {
            log.warn("No gateway transaction ID for transaction: {}", transaction.getTransactionId());
            return transaction.getPaymentStatus();
        }

        Optional<PaymentGateway> gatewayOpt = paymentGatewayFactory.getGateway(transaction.getPaymentMethod());
        if (gatewayOpt.isEmpty()) {
            log.warn("No gateway available for payment method: {}", transaction.getPaymentMethod());
            return transaction.getPaymentStatus();
        }

        PaymentGateway gateway = gatewayOpt.get();
        
        try {
            PaymentGatewayResponse response = gateway.checkPaymentStatus(
                transaction.getGatewayTransactionId()).get();

            PaymentStatus oldStatus = transaction.getPaymentStatus();
            PaymentStatus newStatus = mapGatewayResponseToStatus(response);

            if (oldStatus != newStatus) {
                updateTransactionStatus(transaction, newStatus, response);
                notifyStatusChange(transaction, oldStatus, newStatus);
            }

            return newStatus;

        } catch (Exception e) {
            log.error("Error checking payment status with gateway for transaction {}: {}", 
                transaction.getTransactionId(), e.getMessage(), e);
            return transaction.getPaymentStatus();
        }
    }

    /**
     * Update transaction status based on gateway response
     */
    private void updateTransactionStatus(TollTransaction transaction, 
                                       PaymentStatus newStatus, 
                                       PaymentGatewayResponse response) {
        PaymentStatus oldStatus = transaction.getPaymentStatus();
        
        switch (newStatus) {
            case COMPLETED -> {
                transaction.markPaymentCompleted(
                    response.getPaymentReference(), 
                    response.getGatewayTransactionId()
                );
            }
            case FAILED -> {
                transaction.markPaymentFailed(
                    response.getErrorMessage() != null ? response.getErrorMessage() : "Payment failed"
                );
            }
            case CANCELLED -> {
                transaction.cancelPayment("Payment cancelled by gateway");
            }
            case EXPIRED -> {
                transaction.markPaymentExpired();
            }
        }

        tollTransactionRepository.save(transaction);
        
        log.info("Updated payment status for transaction {} from {} to {}", 
            transaction.getTransactionId(), oldStatus, newStatus);
    }

    /**
     * Expire a payment transaction
     */
    private void expirePayment(TollTransaction transaction) {
        transaction.markPaymentExpired();
        tollTransactionRepository.save(transaction);
        
        log.info("Expired payment for transaction: {}", transaction.getTransactionId());
        
        // Send expiry notification
        notificationService.sendPaymentExpiryNotification(
            transaction.getVehicleId(),
            transaction.getTransactionId(),
            transaction.getTotalAmount()
        );
    }

    /**
     * Send notification for payment status change
     */
    private void notifyStatusChange(TollTransaction transaction, 
                                  PaymentStatus oldStatus, 
                                  PaymentStatus newStatus) {
        try {
            switch (newStatus) {
                case COMPLETED -> notificationService.sendPaymentSuccessNotification(
                    transaction.getVehicleId(),
                    transaction.getTransactionId(),
                    transaction.getTotalAmount()
                );
                case FAILED -> notificationService.sendPaymentFailureNotification(
                    transaction.getVehicleId(),
                    transaction.getTransactionId(),
                    transaction.getTotalAmount(),
                    "Payment processing failed"
                );
                case CANCELLED -> notificationService.sendPaymentCancellationNotification(
                    transaction.getVehicleId(),
                    transaction.getTransactionId(),
                    transaction.getTotalAmount()
                );
            }
        } catch (Exception e) {
            log.error("Error sending payment status notification for transaction {}: {}", 
                transaction.getTransactionId(), e.getMessage(), e);
        }
    }

    /**
     * Map gateway response to payment status
     */
    private PaymentStatus mapGatewayResponseToStatus(PaymentGatewayResponse response) {
        if (response.isSuccessful()) {
            return PaymentStatus.COMPLETED;
        } else {
            String errorCode = response.getErrorCode();
            if ("PAYMENT_PENDING".equals(errorCode) || "PENDING_3DS".equals(errorCode)) {
                return PaymentStatus.PROCESSING;
            } else if ("PAYMENT_CANCELLED".equals(errorCode)) {
                return PaymentStatus.CANCELLED;
            } else if ("PAYMENT_EXPIRED".equals(errorCode)) {
                return PaymentStatus.EXPIRED;
            } else {
                return PaymentStatus.FAILED;
            }
        }
    }

    /**
     * Check if payment is in final state (no further updates needed)
     */
    private boolean isPaymentInFinalState(PaymentStatus status) {
        return status == PaymentStatus.COMPLETED || 
               status == PaymentStatus.FAILED || 
               status == PaymentStatus.CANCELLED || 
               status == PaymentStatus.EXPIRED ||
               status == PaymentStatus.REFUNDED;
    }

    /**
     * Payment status summary for monitoring
     */
    public record PaymentStatusSummary(
        long totalTransactions,
        long completedPayments,
        long failedPayments,
        long pendingPayments,
        double successRate
    ) {}
}