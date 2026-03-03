package com.example.tollTool.service;

import com.example.tollTool.config.RabbitMQConfig;
import com.example.tollTool.dto.event.PaymentProcessedEvent;
import com.example.tollTool.dto.event.TollCalculatedEvent;
import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.repository.TollTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Service for handling payment-related RabbitMQ events.
 * Processes payment events, triggers payment processing, and handles payment notifications.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentEventHandler {

    private final PaymentService paymentService;
    private final NotificationService notificationService;
    private final TollTransactionRepository tollTransactionRepository;
    private final RabbitTemplate rabbitTemplate;

    /**
     * Handle toll calculated events to trigger payment processing
     * @param event the toll calculated event
     */
    @RabbitListener(queues = RabbitMQConfig.TOLL_CALCULATION_QUEUE)
    @Transactional
    public void handleTollCalculatedEvent(TollCalculatedEvent event) {
        log.info("Processing toll calculated event: transactionId={}, vehicleId={}, amount={}", 
            event.getTransactionId(), event.getVehicleId(), event.getAmount());
        
        try {
            UUID transactionId = UUID.fromString(event.getTransactionId());
            
            // Find the transaction
            TollTransaction transaction = tollTransactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + transactionId));
            
            // Only process payment if transaction is in PENDING status
            if (transaction.getPaymentStatus() == PaymentStatus.PENDING) {
                log.info("Initiating payment processing for transaction: {}", transactionId);
                
                // Process payment asynchronously
                CompletableFuture<PaymentResult> paymentFuture = paymentService.processPayment(transaction);
                
                // Handle payment result
                paymentFuture.thenAccept(result -> {
                    if (result.isSuccess()) {
                        log.info("Payment processed successfully for transaction: {}", transactionId);
                        // Send success notification
                        sendPaymentNotification(transaction, "Payment processed successfully");
                    } else {
                        log.warn("Payment processing failed for transaction {}: {}", 
                            transactionId, result.getMessage());
                        // Send failure notification
                        sendPaymentNotification(transaction, "Payment processing failed: " + result.getMessage());
                    }
                }).exceptionally(ex -> {
                    log.error("Error in payment processing callback for transaction {}: {}", 
                        transactionId, ex.getMessage(), ex);
                    sendPaymentNotification(transaction, "Payment processing error: " + ex.getMessage());
                    return null;
                });
                
            } else {
                log.info("Transaction {} is not in PENDING status, current status: {}", 
                    transactionId, transaction.getPaymentStatus());
            }
            
        } catch (Exception e) {
            log.error("Error processing toll calculated event for transaction {}: {}", 
                event.getTransactionId(), e.getMessage(), e);
            
            // Send error notification if possible
            try {
                UUID transactionId = UUID.fromString(event.getTransactionId());
                TollTransaction transaction = tollTransactionRepository.findById(transactionId).orElse(null);
                if (transaction != null) {
                    sendPaymentNotification(transaction, "Error processing toll calculation: " + e.getMessage());
                }
            } catch (Exception notificationError) {
                log.error("Failed to send error notification: {}", notificationError.getMessage());
            }
        }
    }

    /**
     * Handle payment processed events for notifications and downstream processing
     * @param event the payment processed event
     */
    @RabbitListener(queues = RabbitMQConfig.PAYMENT_PROCESSING_QUEUE)
    @Transactional
    public void handlePaymentProcessedEvent(PaymentProcessedEvent event) {
        log.info("Processing payment processed event: transactionId={}, vehicleId={}, status={}", 
            event.getTransactionId(), event.getVehicleId(), event.getPaymentStatus());
        
        try {
            UUID transactionId = UUID.fromString(event.getTransactionId());
            
            // Find the transaction
            TollTransaction transaction = tollTransactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + transactionId));
            
            // Send appropriate notification based on payment status
            PaymentStatus status = PaymentStatus.valueOf(event.getPaymentStatus());
            
            switch (status) {
                case COMPLETED -> {
                    log.info("Payment completed for transaction: {}", transactionId);
                    sendPaymentSuccessNotification(transaction);
                    
                    // Publish to notification exchange for mobile app
                    publishNotificationEvent(transaction, "Payment Successful", 
                        String.format("Your toll payment of ₹%.2f has been processed successfully.", 
                            event.getAmount()));
                }
                case FAILED -> {
                    log.warn("Payment failed for transaction: {}", transactionId);
                    sendPaymentFailureNotification(transaction);
                    
                    // Publish to notification exchange for mobile app
                    publishNotificationEvent(transaction, "Payment Failed", 
                        "Your toll payment could not be processed. Please check your payment method.");
                }
                case PROCESSING -> {
                    log.info("Payment is being processed for transaction: {}", transactionId);
                    sendPaymentProcessingNotification(transaction);
                }
                case REFUNDED -> {
                    log.info("Payment refunded for transaction: {}", transactionId);
                    sendPaymentRefundNotification(transaction);
                    
                    // Publish to notification exchange for mobile app
                    publishNotificationEvent(transaction, "Payment Refunded", 
                        String.format("Your toll payment of ₹%.2f has been refunded.", 
                            event.getAmount()));
                }
                default -> {
                    log.info("Payment status updated for transaction {}: {}", transactionId, status);
                    sendPaymentStatusUpdateNotification(transaction, status);
                }
            }
            
        } catch (Exception e) {
            log.error("Error processing payment processed event for transaction {}: {}", 
                event.getTransactionId(), e.getMessage(), e);
        }
    }

    /**
     * Send payment notification
     */
    private void sendPaymentNotification(TollTransaction transaction, String message) {
        try {
            notificationService.sendPaymentNotification(
                transaction.getVehicleId(), 
                transaction.getTransactionId().toString(), 
                message
            );
        } catch (Exception e) {
            log.error("Failed to send payment notification for transaction {}: {}", 
                transaction.getTransactionId(), e.getMessage());
        }
    }

    /**
     * Send payment success notification
     */
    private void sendPaymentSuccessNotification(TollTransaction transaction) {
        String message = String.format(
            "Payment successful! Amount: ₹%.2f, Reference: %s", 
            transaction.getTotalAmount(), 
            transaction.getPaymentReference()
        );
        sendPaymentNotification(transaction, message);
    }

    /**
     * Send payment failure notification
     */
    private void sendPaymentFailureNotification(TollTransaction transaction) {
        String message = String.format(
            "Payment failed for amount ₹%.2f. Please check your payment method or try again.", 
            transaction.getTotalAmount()
        );
        sendPaymentNotification(transaction, message);
    }

    /**
     * Send payment processing notification
     */
    private void sendPaymentProcessingNotification(TollTransaction transaction) {
        String message = String.format(
            "Your payment of ₹%.2f is being processed. You will be notified once completed.", 
            transaction.getTotalAmount()
        );
        sendPaymentNotification(transaction, message);
    }

    /**
     * Send payment refund notification
     */
    private void sendPaymentRefundNotification(TollTransaction transaction) {
        String message = String.format(
            "Refund processed for ₹%.2f. Amount will be credited to your account within 3-5 business days.", 
            transaction.getTotalAmount()
        );
        sendPaymentNotification(transaction, message);
    }

    /**
     * Send payment status update notification
     */
    private void sendPaymentStatusUpdateNotification(TollTransaction transaction, PaymentStatus status) {
        String message = String.format(
            "Payment status updated to %s for transaction amount ₹%.2f", 
            status.getDescription(), 
            transaction.getTotalAmount()
        );
        sendPaymentNotification(transaction, message);
    }

    /**
     * Publish notification event to notification exchange
     */
    private void publishNotificationEvent(TollTransaction transaction, String title, String message) {
        try {
            NotificationEvent notificationEvent = NotificationEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .vehicleId(transaction.getVehicleId())
                .timestamp(java.time.LocalDateTime.now())
                .title(title)
                .message(message)
                .type("PAYMENT")
                .transactionId(transaction.getTransactionId().toString())
                .build();
            
            rabbitTemplate.convertAndSend(
                RabbitMQConfig.NOTIFICATION_EXCHANGE,
                RabbitMQConfig.NOTIFICATION_ROUTING_KEY,
                notificationEvent
            );
            
            log.debug("Published notification event for transaction: {}", transaction.getTransactionId());
            
        } catch (Exception e) {
            log.error("Failed to publish notification event for transaction {}: {}", 
                transaction.getTransactionId(), e.getMessage());
        }
    }

    /**
     * Notification event DTO for mobile app notifications
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class NotificationEvent {
        private String eventId;
        private String vehicleId;
        private java.time.LocalDateTime timestamp;
        private String title;
        private String message;
        private String type;
        private String transactionId;
    }
}