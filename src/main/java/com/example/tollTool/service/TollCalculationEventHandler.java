package com.example.tollTool.service;

import com.example.tollTool.config.RabbitMQConfig;
import com.example.tollTool.dto.event.TollCalculatedEvent;
import com.example.tollTool.dto.event.TripCompletedEvent;
import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.entity.User;
import com.example.tollTool.repository.TollTransactionRepository;
import com.example.tollTool.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Event handler for toll calculation events.
 * Processes toll calculations and triggers payment processing.
 * Implements requirement 1.3: Automatic toll calculation and payment processing.
 * Implements requirement 2.4: Transaction logging and monitoring.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TollCalculationEventHandler {

    private final PaymentService paymentService;
    private final NotificationService notificationService;
    private final TollTransactionRepository tollTransactionRepository;
    private final UserRepository userRepository;

    /**
     * Handle toll calculated events to trigger payment processing
     * Requirement 1.3: Process toll calculations and initiate payments
     * Requirement 2.4: Log transactions for monitoring and reporting
     * 
     * @param event the toll calculated event
     */
    @RabbitListener(queues = RabbitMQConfig.TOLL_CALCULATION_QUEUE)
    @Transactional
    public void handleTollCalculated(TollCalculatedEvent event) {
        log.info("Processing toll calculated event: transactionId={}, vehicleId={}, amount={}, routeSegment={}", 
                event.getTransactionId(), event.getVehicleId(), event.getAmount(), event.getRouteSegmentId());

        try {
            UUID transactionId = UUID.fromString(event.getTransactionId());
            
            // Find the toll transaction
            TollTransaction transaction = tollTransactionRepository.findById(transactionId)
                    .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + transactionId));

            // Validate transaction is in correct state for payment processing
            if (transaction.getPaymentStatus() != PaymentStatus.PENDING) {
                log.warn("Transaction {} is not in PENDING status, current status: {}", 
                        transactionId, transaction.getPaymentStatus());
                return;
            }

            // Find user for balance checking and notifications
            Optional<User> userOpt = findUserByVehicleId(event.getVehicleId());
            if (userOpt.isEmpty()) {
                log.error("User not found for vehicle {}, cannot process payment", event.getVehicleId());
                updateTransactionStatus(transaction, PaymentStatus.FAILED, "User not found");
                return;
            }

            User user = userOpt.get();

            // Check user account balance before processing payment
            if (!hasSufficientBalance(user, event.getAmount())) {
                log.warn("Insufficient balance for user {}, amount required: {}, current balance: {}", 
                        user.getUserId(), event.getAmount(), user.getAccountBalance());
                
                handleInsufficientBalance(transaction, user, event.getAmount());
                return;
            }

            // Process payment asynchronously
            processPaymentAsync(transaction, user);

            log.info("Successfully initiated payment processing for transaction: {}", transactionId);

        } catch (Exception e) {
            log.error("Failed to process toll calculated event for transaction {}: {}", 
                    event.getTransactionId(), e.getMessage(), e);
            
            // Update transaction status to failed
            try {
                UUID transactionId = UUID.fromString(event.getTransactionId());
                TollTransaction transaction = tollTransactionRepository.findById(transactionId).orElse(null);
                if (transaction != null) {
                    updateTransactionStatus(transaction, PaymentStatus.FAILED, e.getMessage());
                }
            } catch (Exception updateError) {
                log.error("Failed to update transaction status after error: {}", updateError.getMessage());
            }
            
            throw e; // Re-throw to trigger dead letter queue
        }
    }

    /**
     * Handle trip completed events for user notifications
     * Requirement 2.4: Send trip completion notifications to users
     * 
     * @param event the trip completed event
     */
    @RabbitListener(queues = RabbitMQConfig.TRIP_COMPLETED_QUEUE)
    @Transactional
    public void handleTripCompleted(TripCompletedEvent event) {
        log.info("Processing trip completed event: vehicleId={}, transactionId={}, amount={}, distance={}km", 
                event.getVehicleId(), event.getTransactionId(), event.getTollAmount(), event.getDistanceKm());

        try {
            // Find user for notification
            Optional<User> userOpt = userRepository.findById(event.getUserId());
            if (userOpt.isEmpty()) {
                log.warn("User not found for trip completion notification: userId={}", event.getUserId());
                return;
            }

            User user = userOpt.get();

            // Send basic trip completion notification
            log.info("Trip completed for user {}: amount={}, distance={}km", 
                    user.getUserId(), event.getTollAmount(), event.getDistanceKm());

            log.info("Successfully processed trip completion for user: {}", event.getUserId());

        } catch (Exception e) {
            log.error("Failed to process trip completed event for transaction {}: {}", 
                    event.getTransactionId(), e.getMessage(), e);
        }
    }

    /**
     * Process payment asynchronously
     */
    private void processPaymentAsync(TollTransaction transaction, User user) {
        try {
            // Update transaction status to processing
            updateTransactionStatus(transaction, PaymentStatus.PROCESSING, "Payment initiated");

            // Process payment through payment service
            var paymentFuture = paymentService.processPayment(transaction);

            // Handle payment result asynchronously
            paymentFuture.thenAccept(result -> {
                try {
                    if (result.isSuccess()) {
                        log.info("Payment processed successfully for transaction: {}", transaction.getTransactionId());
                        
                        // Update user balance
                        updateUserBalance(user, transaction.getTotalAmount());
                        
                    } else {
                        log.warn("Payment processing failed for transaction {}: {}", 
                                transaction.getTransactionId(), result.getMessage());
                        
                        // Update transaction status
                        updateTransactionStatus(transaction, PaymentStatus.FAILED, result.getMessage());
                    }
                } catch (Exception e) {
                    log.error("Error in payment result processing for transaction {}: {}", 
                            transaction.getTransactionId(), e.getMessage(), e);
                }
            }).exceptionally(ex -> {
                log.error("Payment processing exception for transaction {}: {}", 
                        transaction.getTransactionId(), ex.getMessage(), ex);
                
                updateTransactionStatus(transaction, PaymentStatus.FAILED, ex.getMessage());
                return null;
            });

        } catch (Exception e) {
            log.error("Failed to initiate payment processing for transaction {}: {}", 
                    transaction.getTransactionId(), e.getMessage(), e);
            updateTransactionStatus(transaction, PaymentStatus.FAILED, e.getMessage());
        }
    }

    /**
     * Handle insufficient balance scenario
     */
    private void handleInsufficientBalance(TollTransaction transaction, User user, BigDecimal requiredAmount) {
        // Update transaction status
        updateTransactionStatus(transaction, PaymentStatus.FAILED, "Insufficient balance");

        log.info("Handled insufficient balance for user {}: required={}, available={}", 
                user.getUserId(), requiredAmount, user.getAccountBalance());
    }

    /**
     * Update transaction status
     */
    private void updateTransactionStatus(TollTransaction transaction, PaymentStatus status, String message) {
        try {
            transaction.setPaymentStatus(status);
            transaction.setPaymentReference(message);
            transaction.setUpdatedAt(LocalDateTime.now());
            tollTransactionRepository.save(transaction);
            
            log.debug("Updated transaction {} status to {}", transaction.getTransactionId(), status);
        } catch (Exception e) {
            log.error("Failed to update transaction status for {}: {}", 
                    transaction.getTransactionId(), e.getMessage(), e);
        }
    }

    /**
     * Update user balance after successful payment
     */
    private void updateUserBalance(User user, BigDecimal amount) {
        try {
            BigDecimal newBalance = user.getAccountBalance().subtract(amount);
            user.setAccountBalance(newBalance);
            user.setUpdatedAt(LocalDateTime.now());
            userRepository.save(user);
            
            log.debug("Updated user {} balance: new balance = {}", user.getUserId(), newBalance);
        } catch (Exception e) {
            log.error("Failed to update user balance for {}: {}", user.getUserId(), e.getMessage(), e);
        }
    }



    /**
     * Find user by vehicle ID
     */
    private Optional<User> findUserByVehicleId(String vehicleId) {
        try {
            return userRepository.findByVehicleId(vehicleId);
        } catch (Exception e) {
            log.error("Failed to find user by vehicle ID {}: {}", vehicleId, e.getMessage(), e);
            return Optional.empty();
        }
    }

    /**
     * Check if user has sufficient balance
     */
    private boolean hasSufficientBalance(User user, BigDecimal requiredAmount) {
        return user.getAccountBalance().compareTo(requiredAmount) >= 0;
    }
}