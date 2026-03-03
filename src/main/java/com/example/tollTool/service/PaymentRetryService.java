package com.example.tollTool.service;

import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.repository.TollTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Service for handling payment retry mechanisms with exponential backoff.
 * Manages failed payment retries and scheduling.
 */
@Service
@Slf4j
public class PaymentRetryService {

    private final TollTransactionRepository tollTransactionRepository;
    private final PaymentService paymentService;
    
    public PaymentRetryService(TollTransactionRepository tollTransactionRepository,
                              @Lazy PaymentService paymentService) {
        this.tollTransactionRepository = tollTransactionRepository;
        this.paymentService = paymentService;
    }

    @Value("${app.toll.max-retry-attempts:3}")
    private int maxRetryAttempts;

    @Value("${app.toll.retry-delay-seconds:30}")
    private int baseRetryDelaySeconds;

    @Value("${app.toll.retry-multiplier:2.0}")
    private double retryMultiplier;

    @Value("${app.toll.max-retry-delay-seconds:1800}")
    private int maxRetryDelaySeconds;

    /**
     * Schedule a retry for a failed payment transaction
     * @param transaction the transaction to retry
     */
    @Async
    public void scheduleRetry(TollTransaction transaction) {
        if (!transaction.canRetry()) {
            log.warn("Transaction {} cannot be retried (retry count: {})", 
                transaction.getTransactionId(), transaction.getRetryCount());
            return;
        }

        int retryCount = transaction.getRetryCount();
        long delaySeconds = calculateRetryDelay(retryCount);
        
        log.info("Scheduling retry for transaction {} in {} seconds (attempt {})", 
            transaction.getTransactionId(), delaySeconds, retryCount + 1);

        // Schedule the retry asynchronously
        CompletableFuture.delayedExecutor(delaySeconds, TimeUnit.SECONDS)
            .execute(() -> executeRetry(transaction.getTransactionId()));
    }

    /**
     * Execute retry for a specific transaction
     * @param transactionId the transaction ID to retry
     */
    @Async
    @Transactional
    public void executeRetry(java.util.UUID transactionId) {
        try {
            TollTransaction transaction = tollTransactionRepository.findById(transactionId)
                .orElse(null);
            
            if (transaction == null) {
                log.warn("Transaction {} not found for retry", transactionId);
                return;
            }

            if (!transaction.canRetry()) {
                log.warn("Transaction {} can no longer be retried", transactionId);
                return;
            }

            log.info("Executing retry for transaction {} (attempt {})", 
                transactionId, transaction.getRetryCount() + 1);

            // Reset payment status to pending for retry
            transaction.setPaymentStatus(com.example.tollTool.entity.PaymentStatus.PENDING);
            transaction.setFailureReason(null);
            tollTransactionRepository.save(transaction);

            // Process payment again
            paymentService.processPayment(transaction)
                .thenAccept(result -> {
                    if (result.isSuccess()) {
                        log.info("Retry successful for transaction {}", transactionId);
                    } else {
                        log.warn("Retry failed for transaction {}: {}", 
                            transactionId, result.getErrorMessage());
                    }
                })
                .exceptionally(throwable -> {
                    log.error("Error during retry for transaction {}: {}", 
                        transactionId, throwable.getMessage(), throwable);
                    return null;
                });

        } catch (Exception e) {
            log.error("Error executing retry for transaction {}: {}", 
                transactionId, e.getMessage(), e);
        }
    }

    /**
     * Calculate retry delay using exponential backoff
     * @param retryCount the current retry count
     * @return delay in seconds
     */
    private long calculateRetryDelay(int retryCount) {
        // Exponential backoff: baseDelay * (multiplier ^ retryCount)
        double delay = baseRetryDelaySeconds * Math.pow(retryMultiplier, retryCount);
        
        // Add jitter to prevent thundering herd (±25% randomization)
        double jitter = 0.25 * delay * (Math.random() * 2 - 1);
        delay += jitter;
        
        // Cap at maximum delay
        return Math.min((long) delay, maxRetryDelaySeconds);
    }

    /**
     * Scheduled task to process pending retries
     * Runs every 5 minutes to check for transactions that need retry
     */
    @Scheduled(fixedRate = 300000) // 5 minutes
    @Transactional
    public void processScheduledRetries() {
        log.debug("Processing scheduled payment retries");
        
        try {
            // Find failed transactions that can be retried
            List<TollTransaction> failedTransactions = tollTransactionRepository
                .findByPaymentStatusAndRetryCountLessThan(
                    com.example.tollTool.entity.PaymentStatus.FAILED, 
                    maxRetryAttempts
                );

            if (failedTransactions.isEmpty()) {
                log.debug("No transactions found for retry");
                return;
            }

            log.info("Found {} transactions for potential retry", failedTransactions.size());

            for (TollTransaction transaction : failedTransactions) {
                // Check if enough time has passed since last failure
                if (shouldRetryTransaction(transaction)) {
                    scheduleRetry(transaction);
                }
            }

        } catch (Exception e) {
            log.error("Error processing scheduled retries: {}", e.getMessage(), e);
        }
    }

    /**
     * Check if a transaction should be retried based on timing
     * @param transaction the transaction to check
     * @return true if should retry
     */
    private boolean shouldRetryTransaction(TollTransaction transaction) {
        if (transaction.getUpdatedAt() == null) {
            return true; // No previous attempt recorded
        }

        long timeSinceLastAttempt = java.time.Duration.between(
            transaction.getUpdatedAt(), 
            LocalDateTime.now()
        ).getSeconds();

        long requiredDelay = calculateRetryDelay(transaction.getRetryCount());
        
        return timeSinceLastAttempt >= requiredDelay;
    }

    /**
     * Get retry statistics for monitoring
     * @return retry statistics
     */
    public PaymentRetryStatistics getRetryStatistics() {
        try {
            long pendingRetries = tollTransactionRepository
                .countByPaymentStatusAndRetryCountLessThan(
                    com.example.tollTool.entity.PaymentStatus.FAILED, 
                    maxRetryAttempts
                );

            long maxRetriesReached = tollTransactionRepository
                .countByPaymentStatusAndRetryCountGreaterThanEqual(
                    com.example.tollTool.entity.PaymentStatus.FAILED, 
                    maxRetryAttempts
                );

            long totalFailed = tollTransactionRepository
                .countByPaymentStatus(com.example.tollTool.entity.PaymentStatus.FAILED);

            return PaymentRetryStatistics.builder()
                .pendingRetries(pendingRetries)
                .maxRetriesReached(maxRetriesReached)
                .totalFailedTransactions(totalFailed)
                .maxRetryAttempts(maxRetryAttempts)
                .baseRetryDelaySeconds(baseRetryDelaySeconds)
                .retryMultiplier(retryMultiplier)
                .maxRetryDelaySeconds(maxRetryDelaySeconds)
                .build();

        } catch (Exception e) {
            log.error("Error getting retry statistics: {}", e.getMessage(), e);
            return PaymentRetryStatistics.builder().build();
        }
    }

    /**
     * Force retry for a specific transaction (admin function)
     * @param transactionId the transaction ID to force retry
     * @return true if retry was scheduled
     */
    @Transactional
    public boolean forceRetry(java.util.UUID transactionId) {
        try {
            TollTransaction transaction = tollTransactionRepository.findById(transactionId)
                .orElse(null);
            
            if (transaction == null) {
                log.warn("Transaction {} not found for force retry", transactionId);
                return false;
            }

            if (transaction.isPaymentSuccessful()) {
                log.warn("Cannot retry successful transaction {}", transactionId);
                return false;
            }

            // Reset retry count to allow force retry
            if (transaction.getRetryCount() >= maxRetryAttempts) {
                transaction.setRetryCount(maxRetryAttempts - 1);
                tollTransactionRepository.save(transaction);
            }

            scheduleRetry(transaction);
            log.info("Force retry scheduled for transaction {}", transactionId);
            return true;

        } catch (Exception e) {
            log.error("Error forcing retry for transaction {}: {}", 
                transactionId, e.getMessage(), e);
            return false;
        }
    }

    /**
     * Cancel all pending retries for a transaction
     * @param transactionId the transaction ID
     * @return true if cancelled
     */
    @Transactional
    public boolean cancelRetries(java.util.UUID transactionId) {
        try {
            TollTransaction transaction = tollTransactionRepository.findById(transactionId)
                .orElse(null);
            
            if (transaction == null) {
                return false;
            }

            // Set retry count to maximum to prevent further retries
            transaction.setRetryCount(maxRetryAttempts);
            transaction.addNote("Retries cancelled by admin");
            tollTransactionRepository.save(transaction);

            log.info("Retries cancelled for transaction {}", transactionId);
            return true;

        } catch (Exception e) {
            log.error("Error cancelling retries for transaction {}: {}", 
                transactionId, e.getMessage(), e);
            return false;
        }
    }
}