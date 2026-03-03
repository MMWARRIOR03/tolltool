package com.example.tollTool.service;

import com.example.tollTool.dto.event.TripCompletedEvent;
import com.example.tollTool.dto.event.LowBalanceEvent;
import com.example.tollTool.dto.event.PaymentProcessedEvent;
import com.example.tollTool.entity.User;
import com.example.tollTool.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Event handler for mobile notification events.
 * Processes trip completion, low balance, and payment events to send mobile notifications.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MobileNotificationEventHandler {

    private final NotificationService notificationService;
    private final UserRepository userRepository;

    /**
     * Handle trip completion events and send mobile notifications
     */
    @RabbitListener(queues = "trip.completed.queue")
    public void handleTripCompleted(TripCompletedEvent event) {
        log.info("Processing trip completion event: vehicleId={}, transactionId={}, amount={}", 
                event.getVehicleId(), event.getTransactionId(), event.getTollAmount());

        try {
            // Find user by userId from the event
            Optional<User> userOpt = userRepository.findById(event.getUserId());
            if (userOpt.isEmpty()) {
                log.warn("User not found for trip completion notification: userId={}", event.getUserId());
                return;
            }

            User user = userOpt.get();
            
            // Send trip completion notification
            notificationService.sendTripCompletionNotification(
                user,
                event.getVehicleId(),
                event.getTollAmount(),
                event.getDistanceKm(),
                event.getTollZoneName()
            );

            log.info("Trip completion notification sent successfully: userId={}, transactionId={}", 
                    event.getUserId(), event.getTransactionId());

        } catch (Exception e) {
            log.error("Failed to process trip completion event: transactionId={}", 
                    event.getTransactionId(), e);
        }
    }

    /**
     * Handle low balance events and send alert notifications
     */
    @RabbitListener(queues = "balance.low.queue")
    public void handleLowBalance(LowBalanceEvent event) {
        log.info("Processing low balance event: userId={}, balance={}, threshold={}", 
                event.getUserId(), event.getCurrentBalance(), event.getThreshold());

        try {
            // Find user by userId from the event
            Optional<User> userOpt = userRepository.findById(event.getUserId());
            if (userOpt.isEmpty()) {
                log.warn("User not found for low balance notification: userId={}", event.getUserId());
                return;
            }

            User user = userOpt.get();
            
            // Send low balance notification
            notificationService.sendLowBalanceNotification(user);

            log.info("Low balance notification sent successfully: userId={}", event.getUserId());

        } catch (Exception e) {
            log.error("Failed to process low balance event: userId={}", event.getUserId(), e);
        }
    }

    /**
     * Handle payment processed events for payment failure notifications
     */
    @RabbitListener(queues = "payment.processed.queue")
    public void handlePaymentProcessed(PaymentProcessedEvent event) {
        log.info("Processing payment processed event: vehicleId={}, transactionId={}, status={}", 
                event.getVehicleId(), event.getTransactionId(), event.getPaymentStatus());

        try {
            // Parse transaction ID as UUID, handle invalid format gracefully
            java.util.UUID transactionUUID;
            try {
                transactionUUID = java.util.UUID.fromString(event.getTransactionId());
            } catch (IllegalArgumentException e) {
                // If transaction ID is not a valid UUID, generate a random one for notification purposes
                log.warn("Invalid UUID format for transaction ID: {}, generating random UUID", event.getTransactionId());
                transactionUUID = java.util.UUID.randomUUID();
            }

            // Handle payment failure notifications
            if ("FAILED".equalsIgnoreCase(event.getPaymentStatus())) {
                notificationService.sendPaymentFailureNotification(
                    event.getVehicleId(),
                    transactionUUID,
                    event.getAmount(),
                    "Payment processing failed"
                );
                
                log.info("Payment failure notification sent: transactionId={}", event.getTransactionId());
            }
            // Handle payment success notifications
            else if ("SUCCESS".equalsIgnoreCase(event.getPaymentStatus()) || 
                     "COMPLETED".equalsIgnoreCase(event.getPaymentStatus())) {
                notificationService.sendPaymentSuccessNotification(
                    event.getVehicleId(),
                    transactionUUID,
                    event.getAmount()
                );
                
                log.info("Payment success notification sent: transactionId={}", event.getTransactionId());
            }

        } catch (Exception e) {
            log.error("Failed to process payment processed event: transactionId={}", 
                    event.getTransactionId(), e);
        }
    }
}