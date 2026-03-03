package com.example.tollTool.service;

import com.example.tollTool.dto.event.FraudDetectedEvent;
import com.example.tollTool.dto.event.FraudResolvedEvent;
import com.example.tollTool.dto.event.VehicleSuspendedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Service for sending notifications related to fraud detection and responses.
 * Handles email, SMS, and push notifications for various fraud events.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final PushNotificationService pushNotificationService;

    @Value("${toll.notifications.fraud.enabled:true}")
    private boolean fraudNotificationsEnabled;

    @Value("${toll.notifications.admin.email:admin@tollsystem.com}")
    private String adminEmail;

    @Value("${toll.notifications.critical.threshold:8}")
    private int criticalNotificationThreshold;

    @Value("${toll.notifications.low-balance.threshold:100}")
    private BigDecimal lowBalanceThreshold;

    /**
     * Send fraud alert notification
     * @param event the fraud detected event
     */
    @Async
    public CompletableFuture<Void> sendFraudAlert(FraudDetectedEvent event) {
        if (!fraudNotificationsEnabled) {
            return CompletableFuture.completedFuture(null);
        }

        log.info("Sending fraud alert notification: alertId={}, vehicleId={}, severity={}", 
                event.getAlertId(), event.getVehicleId(), event.getSeverityScore());

        try {
            // Send different types of notifications based on severity
            if (event.isCritical()) {
                sendCriticalFraudAlert(event);
            } else if (event.requiresImmediateAction()) {
                sendHighPriorityFraudAlert(event);
            } else {
                sendStandardFraudAlert(event);
            }

            // Send notification to vehicle owner if not critical
            if (!event.isCritical()) {
                sendVehicleOwnerNotification(event);
            }

            log.info("Fraud alert notifications sent successfully: alertId={}", event.getAlertId());

        } catch (Exception e) {
            log.error("Failed to send fraud alert notifications: alertId={}", event.getAlertId(), e);
        }

        return CompletableFuture.completedFuture(null);
    }

    /**
     * Send fraud resolution notification
     * @param event the fraud resolved event
     */
    @Async
    public CompletableFuture<Void> sendFraudResolutionNotification(FraudResolvedEvent event) {
        if (!fraudNotificationsEnabled) {
            return CompletableFuture.completedFuture(null);
        }

        log.info("Sending fraud resolution notification: alertId={}, vehicleId={}", 
                event.getAlertId(), event.getVehicleId());

        try {
            // Send resolution notification to admin
            sendAdminResolutionNotification(event);

            // Send resolution notification to vehicle owner
            sendVehicleOwnerResolutionNotification(event);

            log.info("Fraud resolution notifications sent successfully: alertId={}", event.getAlertId());

        } catch (Exception e) {
            log.error("Failed to send fraud resolution notifications: alertId={}", event.getAlertId(), e);
        }

        return CompletableFuture.completedFuture(null);
    }

    /**
     * Send vehicle suspension notification
     * @param event the vehicle suspended event
     */
    @Async
    public CompletableFuture<Void> sendVehicleSuspensionNotification(VehicleSuspendedEvent event) {
        if (!fraudNotificationsEnabled) {
            return CompletableFuture.completedFuture(null);
        }

        log.info("Sending vehicle suspension notification: vehicleId={}, fraudType={}", 
                event.getVehicleId(), event.getFraudType());

        try {
            // Send suspension notification to admin
            sendAdminSuspensionNotification(event);

            // Send suspension notification to vehicle owner
            sendVehicleOwnerSuspensionNotification(event);

            log.info("Vehicle suspension notifications sent successfully: vehicleId={}", event.getVehicleId());

        } catch (Exception e) {
            log.error("Failed to send vehicle suspension notifications: vehicleId={}", event.getVehicleId(), e);
        }

        return CompletableFuture.completedFuture(null);
    }

    // Private helper methods for different notification types

    private void sendCriticalFraudAlert(FraudDetectedEvent event) {
        log.warn("CRITICAL FRAUD ALERT: Vehicle {} - {} (Severity: {})", 
                event.getVehicleId(), event.getDescription(), event.getSeverityScore());

        // In a real implementation, this would:
        // 1. Send immediate SMS to admin
        // 2. Send email with high priority
        // 3. Trigger push notifications
        // 4. Create incident ticket
        // 5. Possibly call emergency contacts

        simulateNotificationSending("CRITICAL_EMAIL", adminEmail, 
            "Critical Fraud Alert", formatCriticalAlertMessage(event));
        simulateNotificationSending("CRITICAL_SMS", "+1234567890", 
            "Critical fraud detected", formatCriticalSMSMessage(event));
    }

    private void sendHighPriorityFraudAlert(FraudDetectedEvent event) {
        log.warn("HIGH PRIORITY FRAUD ALERT: Vehicle {} - {} (Severity: {})", 
                event.getVehicleId(), event.getDescription(), event.getSeverityScore());

        simulateNotificationSending("HIGH_PRIORITY_EMAIL", adminEmail, 
            "High Priority Fraud Alert", formatHighPriorityAlertMessage(event));
    }

    private void sendStandardFraudAlert(FraudDetectedEvent event) {
        log.info("STANDARD FRAUD ALERT: Vehicle {} - {} (Severity: {})", 
                event.getVehicleId(), event.getDescription(), event.getSeverityScore());

        simulateNotificationSending("STANDARD_EMAIL", adminEmail, 
            "Fraud Alert", formatStandardAlertMessage(event));
    }

    private void sendVehicleOwnerNotification(FraudDetectedEvent event) {
        log.info("Sending fraud notification to vehicle owner: vehicleId={}", event.getVehicleId());

        // In a real implementation, this would look up the vehicle owner's contact info
        String ownerEmail = "owner@example.com"; // Placeholder
        String ownerPhone = "+1234567890"; // Placeholder

        simulateNotificationSending("OWNER_EMAIL", ownerEmail, 
            "Toll System Alert", formatOwnerAlertMessage(event));
        
        if (event.requiresImmediateAction()) {
            simulateNotificationSending("OWNER_SMS", ownerPhone, 
                "Toll Alert", formatOwnerSMSMessage(event));
        }
    }

    private void sendAdminResolutionNotification(FraudResolvedEvent event) {
        log.info("Sending resolution notification to admin: alertId={}", event.getAlertId());

        simulateNotificationSending("ADMIN_EMAIL", adminEmail, 
            "Fraud Alert Resolved", formatResolutionMessage(event));
    }

    private void sendVehicleOwnerResolutionNotification(FraudResolvedEvent event) {
        log.info("Sending resolution notification to vehicle owner: vehicleId={}", event.getVehicleId());

        String ownerEmail = "owner@example.com"; // Placeholder
        simulateNotificationSending("OWNER_EMAIL", ownerEmail, 
            "Toll System Update", formatOwnerResolutionMessage(event));
    }

    private void sendAdminSuspensionNotification(VehicleSuspendedEvent event) {
        log.info("Sending suspension notification to admin: vehicleId={}", event.getVehicleId());

        simulateNotificationSending("ADMIN_EMAIL", adminEmail, 
            "Vehicle Suspended", formatSuspensionMessage(event));
    }

    private void sendVehicleOwnerSuspensionNotification(VehicleSuspendedEvent event) {
        log.warn("Sending suspension notification to vehicle owner: vehicleId={}", event.getVehicleId());

        String ownerEmail = "owner@example.com"; // Placeholder
        String ownerPhone = "+1234567890"; // Placeholder

        simulateNotificationSending("OWNER_EMAIL", ownerEmail, 
            "Vehicle Suspended", formatOwnerSuspensionMessage(event));
        simulateNotificationSending("OWNER_SMS", ownerPhone, 
            "Vehicle Suspended", formatOwnerSuspensionSMSMessage(event));
    }

    // Message formatting methods

    private String formatCriticalAlertMessage(FraudDetectedEvent event) {
        return String.format(
            "CRITICAL FRAUD DETECTED\n\n" +
            "Alert ID: %s\n" +
            "Vehicle ID: %s\n" +
            "Fraud Types: %s\n" +
            "Severity: %d/10\n" +
            "Location: %s\n" +
            "Time: %s\n" +
            "Description: %s\n" +
            "Recommended Action: %s\n\n" +
            "IMMEDIATE ACTION REQUIRED!",
            event.getAlertId(), event.getVehicleId(), event.getFraudTypes(),
            event.getSeverityScore(), formatCoordinates(event.getLatitude(), event.getLongitude()),
            event.getDetectedAt(), event.getDescription(), event.getRecommendedAction()
        );
    }

    private String formatCriticalSMSMessage(FraudDetectedEvent event) {
        return String.format("CRITICAL: Fraud detected on vehicle %s. Severity %d. Immediate action required.", 
                           event.getVehicleId(), event.getSeverityScore());
    }

    private String formatHighPriorityAlertMessage(FraudDetectedEvent event) {
        return String.format(
            "HIGH PRIORITY FRAUD ALERT\n\n" +
            "Alert ID: %s\n" +
            "Vehicle ID: %s\n" +
            "Fraud Types: %s\n" +
            "Severity: %d/10\n" +
            "Time: %s\n" +
            "Description: %s\n" +
            "Recommended Action: %s",
            event.getAlertId(), event.getVehicleId(), event.getFraudTypes(),
            event.getSeverityScore(), event.getDetectedAt(), 
            event.getDescription(), event.getRecommendedAction()
        );
    }

    private String formatStandardAlertMessage(FraudDetectedEvent event) {
        return String.format(
            "Fraud Alert\n\n" +
            "Alert ID: %s\n" +
            "Vehicle ID: %s\n" +
            "Fraud Type: %s\n" +
            "Severity: %d/10\n" +
            "Time: %s\n" +
            "Description: %s",
            event.getAlertId(), event.getVehicleId(), event.getPrimaryFraudType(),
            event.getSeverityScore(), event.getDetectedAt(), event.getDescription()
        );
    }

    private String formatOwnerAlertMessage(FraudDetectedEvent event) {
        return String.format(
            "Dear Vehicle Owner,\n\n" +
            "We have detected unusual activity on your vehicle (ID: %s) in our toll system.\n\n" +
            "Time: %s\n" +
            "Issue: %s\n\n" +
            "If this activity is legitimate, please contact our support team. " +
            "If you suspect unauthorized use of your vehicle, please report it immediately.\n\n" +
            "Thank you,\nToll System Team",
            event.getVehicleId(), event.getDetectedAt(), event.getDescription()
        );
    }

    private String formatOwnerSMSMessage(FraudDetectedEvent event) {
        return String.format("Toll Alert: Unusual activity detected on vehicle %s. Contact support if needed.", 
                           event.getVehicleId());
    }

    private String formatResolutionMessage(FraudResolvedEvent event) {
        return String.format(
            "Fraud Alert Resolved\n\n" +
            "Alert ID: %s\n" +
            "Vehicle ID: %s\n" +
            "Resolved By: %s\n" +
            "Resolution Time: %s\n" +
            "Resolution Action: %s\n" +
            "Notes: %s",
            event.getAlertId(), event.getVehicleId(), event.getResolvedBy(),
            event.getResolvedAt(), event.getResolutionAction(), event.getResolutionNotes()
        );
    }

    private String formatOwnerResolutionMessage(FraudResolvedEvent event) {
        return String.format(
            "Dear Vehicle Owner,\n\n" +
            "The alert on your vehicle (ID: %s) has been resolved.\n\n" +
            "Resolution Time: %s\n" +
            "Action Taken: %s\n\n" +
            "Thank you for your patience.\n\n" +
            "Best regards,\nToll System Team",
            event.getVehicleId(), event.getResolvedAt(), event.getResolutionAction()
        );
    }

    private String formatSuspensionMessage(VehicleSuspendedEvent event) {
        return String.format(
            "Vehicle Suspended\n\n" +
            "Vehicle ID: %s\n" +
            "Fraud Type: %s\n" +
            "Reason: %s\n" +
            "Suspended By: %s\n" +
            "Suspension Time: %s\n" +
            "Duration: %s days",
            event.getVehicleId(), event.getFraudType(), event.getReason(),
            event.getSuspendedBy(), event.getSuspendedAt(), event.getSuspensionDurationDays()
        );
    }

    private String formatOwnerSuspensionMessage(VehicleSuspendedEvent event) {
        return String.format(
            "Dear Vehicle Owner,\n\n" +
            "Your vehicle (ID: %s) has been suspended from the toll system.\n\n" +
            "Reason: %s\n" +
            "Suspension Date: %s\n" +
            "Duration: %s days\n\n" +
            "To appeal this decision or for more information, please contact our support team.\n\n" +
            "Best regards,\nToll System Team",
            event.getVehicleId(), event.getReason(), event.getSuspendedAt(), 
            event.getSuspensionDurationDays()
        );
    }

    private String formatOwnerSuspensionSMSMessage(VehicleSuspendedEvent event) {
        return String.format("Vehicle %s suspended for %d days. Reason: %s. Contact support for details.", 
                           event.getVehicleId(), event.getSuspensionDurationDays(), event.getReason());
    }

    private String formatCoordinates(java.math.BigDecimal lat, java.math.BigDecimal lon) {
        if (lat == null || lon == null) {
            return "Unknown";
        }
        return String.format("%.6f, %.6f", lat.doubleValue(), lon.doubleValue());
    }

    /**
     * Send payment success notification
     * @param vehicleId the vehicle ID
     * @param transactionId the transaction ID
     * @param amount the payment amount
     */
    @Async
    public CompletableFuture<Void> sendPaymentSuccessNotification(String vehicleId, UUID transactionId, BigDecimal amount) {
        log.info("Sending payment success notification: vehicleId={}, transactionId={}, amount={}", 
                vehicleId, transactionId, amount);

        try {
            String ownerEmail = "owner@example.com"; // Placeholder - would lookup from vehicle registration
            String userId = "user_" + vehicleId; // Placeholder - would lookup actual user ID

            String subject = "Payment Successful - Toll Transaction";
            String message = formatPaymentSuccessMessage(vehicleId, transactionId, amount);

            // Send email notification
            simulateNotificationSending("PAYMENT_SUCCESS_EMAIL", ownerEmail, subject, message);
            
            // Send push notification for payment success
            String pushTitle = "Payment Successful";
            String pushMessage = String.format("Toll payment of ₹%.2f completed successfully", amount.doubleValue());
            String pushData = String.format("{\"type\":\"payment_success\",\"transactionId\":\"%s\",\"amount\":%.2f}", 
                transactionId.toString(), amount.doubleValue());
            
            pushNotificationService.sendPushNotification(userId, pushTitle, pushMessage, pushData);

            log.info("Payment success notifications sent successfully: transactionId={}", transactionId);

        } catch (Exception e) {
            log.error("Failed to send payment success notifications: transactionId={}", transactionId, e);
        }

        return CompletableFuture.completedFuture(null);
    }

    /**
     * Send payment failure notification
     * @param vehicleId the vehicle ID
     * @param transactionId the transaction ID
     * @param amount the payment amount
     * @param reason the failure reason
     */
    @Async
    public CompletableFuture<Void> sendPaymentFailureNotification(String vehicleId, UUID transactionId, 
                                                                 BigDecimal amount, String reason) {
        log.info("Sending payment failure notification: vehicleId={}, transactionId={}, amount={}, reason={}", 
                vehicleId, transactionId, amount, reason);

        try {
            String ownerEmail = "owner@example.com"; // Placeholder - would lookup from vehicle registration
            String ownerPhone = "+1234567890"; // Placeholder
            String userId = "user_" + vehicleId; // Placeholder - would lookup actual user ID

            String subject = "Payment Failed - Toll Transaction";
            String message = formatPaymentFailureMessage(vehicleId, transactionId, amount, reason);

            // Send email notification
            simulateNotificationSending("PAYMENT_FAILURE_EMAIL", ownerEmail, subject, message);
            
            // Send push notification for payment failure
            String pushTitle = "Payment Failed";
            String pushMessage = String.format("Toll payment of ₹%.2f failed. Please check your payment method.", amount.doubleValue());
            String pushData = String.format("{\"type\":\"payment_failure\",\"transactionId\":\"%s\",\"amount\":%.2f,\"reason\":\"%s\",\"priority\":\"high\"}", 
                transactionId.toString(), amount.doubleValue(), reason);
            
            pushNotificationService.sendPushNotification(userId, pushTitle, pushMessage, pushData);

            // Send SMS notification
            simulateNotificationSending("PAYMENT_FAILURE_SMS", ownerPhone, "Payment Failed", 
                String.format("Toll payment of ₹%.2f failed. Please check your payment method.", amount.doubleValue()));

            log.info("Payment failure notifications sent successfully: transactionId={}", transactionId);

        } catch (Exception e) {
            log.error("Failed to send payment failure notifications: transactionId={}", transactionId, e);
        }

        return CompletableFuture.completedFuture(null);
    }

    /**
     * Send payment expiry notification
     * @param vehicleId the vehicle ID
     * @param transactionId the transaction ID
     * @param amount the payment amount
     */
    @Async
    public CompletableFuture<Void> sendPaymentExpiryNotification(String vehicleId, UUID transactionId, BigDecimal amount) {
        log.info("Sending payment expiry notification: vehicleId={}, transactionId={}, amount={}", 
                vehicleId, transactionId, amount);

        try {
            String ownerEmail = "owner@example.com"; // Placeholder
            String ownerPhone = "+1234567890"; // Placeholder

            String subject = "Payment Expired - Toll Transaction";
            String message = formatPaymentExpiryMessage(vehicleId, transactionId, amount);

            simulateNotificationSending("PAYMENT_EXPIRY_EMAIL", ownerEmail, subject, message);
            simulateNotificationSending("PAYMENT_EXPIRY_SMS", ownerPhone, "Payment Expired", 
                String.format("Toll payment of ₹%.2f expired. Please contact support.", amount.doubleValue()));

            log.info("Payment expiry notifications sent successfully: transactionId={}", transactionId);

        } catch (Exception e) {
            log.error("Failed to send payment expiry notifications: transactionId={}", transactionId, e);
        }

        return CompletableFuture.completedFuture(null);
    }

    /**
     * Send payment cancellation notification
     * @param vehicleId the vehicle ID
     * @param transactionId the transaction ID
     * @param amount the payment amount
     */
    @Async
    public CompletableFuture<Void> sendPaymentCancellationNotification(String vehicleId, UUID transactionId, BigDecimal amount) {
        log.info("Sending payment cancellation notification: vehicleId={}, transactionId={}, amount={}", 
                vehicleId, transactionId, amount);

        try {
            String ownerEmail = "owner@example.com"; // Placeholder

            String subject = "Payment Cancelled - Toll Transaction";
            String message = formatPaymentCancellationMessage(vehicleId, transactionId, amount);

            simulateNotificationSending("PAYMENT_CANCELLATION_EMAIL", ownerEmail, subject, message);

            log.info("Payment cancellation notifications sent successfully: transactionId={}", transactionId);

        } catch (Exception e) {
            log.error("Failed to send payment cancellation notifications: transactionId={}", transactionId, e);
        }

        return CompletableFuture.completedFuture(null);
    }

    // Payment notification message formatting methods

    private String formatPaymentSuccessMessage(String vehicleId, UUID transactionId, BigDecimal amount) {
        return String.format(
            "Dear Vehicle Owner,\n\n" +
            "Your toll payment has been processed successfully.\n\n" +
            "Transaction Details:\n" +
            "Vehicle ID: %s\n" +
            "Transaction ID: %s\n" +
            "Amount: ₹%.2f\n" +
            "Status: Completed\n\n" +
            "Thank you for using our toll system.\n\n" +
            "Best regards,\nToll System Team",
            vehicleId, transactionId.toString().substring(0, 8), amount.doubleValue()
        );
    }

    private String formatPaymentFailureMessage(String vehicleId, UUID transactionId, BigDecimal amount, String reason) {
        return String.format(
            "Dear Vehicle Owner,\n\n" +
            "Your toll payment could not be processed.\n\n" +
            "Transaction Details:\n" +
            "Vehicle ID: %s\n" +
            "Transaction ID: %s\n" +
            "Amount: ₹%.2f\n" +
            "Failure Reason: %s\n\n" +
            "Please check your payment method and try again. " +
            "If the issue persists, contact our support team.\n\n" +
            "Best regards,\nToll System Team",
            vehicleId, transactionId.toString().substring(0, 8), amount.doubleValue(), reason
        );
    }

    private String formatPaymentExpiryMessage(String vehicleId, UUID transactionId, BigDecimal amount) {
        return String.format(
            "Dear Vehicle Owner,\n\n" +
            "Your toll payment request has expired.\n\n" +
            "Transaction Details:\n" +
            "Vehicle ID: %s\n" +
            "Transaction ID: %s\n" +
            "Amount: ₹%.2f\n\n" +
            "Please contact our support team if you need assistance with this transaction.\n\n" +
            "Best regards,\nToll System Team",
            vehicleId, transactionId.toString().substring(0, 8), amount.doubleValue()
        );
    }

    private String formatPaymentCancellationMessage(String vehicleId, UUID transactionId, BigDecimal amount) {
        return String.format(
            "Dear Vehicle Owner,\n\n" +
            "Your toll payment has been cancelled.\n\n" +
            "Transaction Details:\n" +
            "Vehicle ID: %s\n" +
            "Transaction ID: %s\n" +
            "Amount: ₹%.2f\n" +
            "Status: Cancelled\n\n" +
            "If you did not request this cancellation, please contact our support team.\n\n" +
            "Best regards,\nToll System Team",
            vehicleId, transactionId.toString().substring(0, 8), amount.doubleValue()
        );
    }

    /**
     * Send generic payment notification
     * @param vehicleId the vehicle ID
     * @param transactionId the transaction ID
     * @param message the notification message
     */
    @Async
    public CompletableFuture<Void> sendPaymentNotification(String vehicleId, String transactionId, String message) {
        log.info("Sending payment notification: vehicleId={}, transactionId={}", vehicleId, transactionId);

        try {
            String ownerEmail = "owner@example.com"; // Placeholder
            String subject = "Toll Payment Update";

            simulateNotificationSending("PAYMENT_NOTIFICATION_EMAIL", ownerEmail, subject, message);
            simulateNotificationSending("PAYMENT_NOTIFICATION_PUSH", vehicleId, "Payment Update", message);

            log.info("Payment notification sent successfully: transactionId={}", transactionId);

        } catch (Exception e) {
            log.error("Failed to send payment notification: transactionId={}", transactionId, e);
        }

        return CompletableFuture.completedFuture(null);
    }

    /**
     * Send welcome notification to new user
     * @param user the new user
     */
    @Async
    public CompletableFuture<Void> sendWelcomeNotification(com.example.tollTool.entity.User user) {
        log.info("Sending welcome notification to user: {}", user.getUserId());

        try {
            String subject = "Welcome to GPS Toll System";
            String message = formatWelcomeMessage(user);

            simulateNotificationSending("WELCOME_EMAIL", user.getEmail(), subject, message);
            
            if (user.getPhoneVerified()) {
                simulateNotificationSending("WELCOME_SMS", user.getPhoneNumber(), 
                    "Welcome to GPS Toll System", "Welcome! Your account is ready to use.");
            }

            log.info("Welcome notification sent successfully to user: {}", user.getUserId());

        } catch (Exception e) {
            log.error("Failed to send welcome notification to user {}: {}", user.getUserId(), e.getMessage(), e);
        }

        return CompletableFuture.completedFuture(null);
    }

    /**
     * Send balance top-up notification
     * @param user the user
     * @param amount the top-up amount
     * @param previousBalance the previous balance
     * @param newBalance the new balance
     */
    @Async
    public CompletableFuture<Void> sendBalanceTopUpNotification(com.example.tollTool.entity.User user, 
                                                               BigDecimal amount, 
                                                               BigDecimal previousBalance, 
                                                               BigDecimal newBalance) {
        log.info("Sending balance top-up notification to user: {}, amount: {}", user.getUserId(), amount);

        try {
            String subject = "Account Balance Top-Up Successful";
            String message = formatBalanceTopUpMessage(user, amount, previousBalance, newBalance);

            simulateNotificationSending("BALANCE_TOPUP_EMAIL", user.getEmail(), subject, message);
            simulateNotificationSending("BALANCE_TOPUP_PUSH", user.getUserId(), "Balance Updated", 
                String.format("₹%.2f added to your account. New balance: ₹%.2f", 
                    amount.doubleValue(), newBalance.doubleValue()));

            log.info("Balance top-up notification sent successfully to user: {}", user.getUserId());

        } catch (Exception e) {
            log.error("Failed to send balance top-up notification to user {}: {}", user.getUserId(), e.getMessage(), e);
        }

        return CompletableFuture.completedFuture(null);
    }

    /**
     * Send low balance notification
     * @param user the user with low balance
     */
    @Async
    public CompletableFuture<Void> sendLowBalanceNotification(com.example.tollTool.entity.User user) {
        log.info("Sending low balance notification to user: {}", user.getUserId());

        try {
            String subject = "Low Account Balance Alert";
            String message = formatLowBalanceMessage(user);

            // Send email notification
            simulateNotificationSending("LOW_BALANCE_EMAIL", user.getEmail(), subject, message);
            
            // Send push notification with high priority for low balance
            String pushTitle = "Low Balance Alert";
            String pushMessage = String.format("Your account balance is ₹%.2f. Please top up to continue using toll services.", 
                user.getAccountBalance().doubleValue());
            String pushData = String.format("{\"type\":\"low_balance\",\"balance\":%.2f,\"threshold\":%.2f,\"priority\":\"high\"}", 
                user.getAccountBalance().doubleValue(), lowBalanceThreshold.doubleValue());
            
            pushNotificationService.sendPushNotification(user.getUserId(), pushTitle, pushMessage, pushData);

            // Send SMS if phone is verified
            if (user.getPhoneVerified()) {
                simulateNotificationSending("LOW_BALANCE_SMS", user.getPhoneNumber(), 
                    "Low Balance Alert", String.format("Account balance: ₹%.2f. Top up now to avoid service interruption.", 
                        user.getAccountBalance().doubleValue()));
            }

            log.info("Low balance notification sent successfully to user: {}", user.getUserId());

        } catch (Exception e) {
            log.error("Failed to send low balance notification to user {}: {}", user.getUserId(), e.getMessage(), e);
        }

        return CompletableFuture.completedFuture(null);
    }

    /**
     * Send trip completion notification
     * @param user the user
     * @param vehicleId the vehicle ID
     * @param tollAmount the toll amount charged
     * @param distance the distance traveled
     * @param tollZoneName the toll zone name
     */
    @Async
    public CompletableFuture<Void> sendTripCompletionNotification(com.example.tollTool.entity.User user,
                                                                 String vehicleId,
                                                                 BigDecimal tollAmount,
                                                                 BigDecimal distance,
                                                                 String tollZoneName) {
        log.info("Sending trip completion notification to user: {}, vehicle: {}", user.getUserId(), vehicleId);

        try {
            String subject = "Trip Completed - Toll Charged";
            String message = formatTripCompletionMessage(user, vehicleId, tollAmount, distance, tollZoneName);

            // Send email notification
            simulateNotificationSending("TRIP_COMPLETION_EMAIL", user.getEmail(), subject, message);
            
            // Send push notification with trip summary
            String pushTitle = "Trip Completed";
            String pushMessage = String.format("Toll: ₹%.2f for %.2f km in %s", 
                tollAmount.doubleValue(), distance.doubleValue(), tollZoneName);
            String pushData = String.format("{\"type\":\"trip_completion\",\"vehicleId\":\"%s\",\"amount\":%.2f,\"distance\":%.2f,\"zone\":\"%s\"}", 
                vehicleId, tollAmount.doubleValue(), distance.doubleValue(), tollZoneName);
            
            pushNotificationService.sendPushNotification(user.getUserId(), pushTitle, pushMessage, pushData);

            log.info("Trip completion notification sent successfully to user: {}", user.getUserId());

        } catch (Exception e) {
            log.error("Failed to send trip completion notification to user {}: {}", user.getUserId(), e.getMessage(), e);
        }

        return CompletableFuture.completedFuture(null);
    }

    // Message formatting methods for user notifications

    private String formatWelcomeMessage(com.example.tollTool.entity.User user) {
        return String.format(
            "Dear %s,\n\n" +
            "Welcome to the GPS-Based Dynamic Toll Collection System!\n\n" +
            "Your account has been successfully created with the following details:\n" +
            "User ID: %s\n" +
            "Email: %s\n" +
            "Phone: %s\n" +
            "Account Balance: %s\n\n" +
            "You can now:\n" +
            "• Register your vehicles for toll collection\n" +
            "• Monitor your trips and toll charges in real-time\n" +
            "• Top up your account balance\n" +
            "• View detailed trip history and reports\n\n" +
            "Download our mobile app to get started and manage your account on the go.\n\n" +
            "If you have any questions, our support team is here to help.\n\n" +
            "Best regards,\nGPS Toll System Team",
            user.getFullName(), user.getUserId(), user.getEmail(), 
            user.getMaskedPhoneNumber(), user.getFormattedBalance()
        );
    }

    private String formatBalanceTopUpMessage(com.example.tollTool.entity.User user, 
                                           BigDecimal amount, 
                                           BigDecimal previousBalance, 
                                           BigDecimal newBalance) {
        return String.format(
            "Dear %s,\n\n" +
            "Your account balance has been successfully updated.\n\n" +
            "Transaction Details:\n" +
            "Amount Added: ₹%.2f\n" +
            "Previous Balance: ₹%.2f\n" +
            "New Balance: ₹%.2f\n" +
            "Transaction Time: %s\n\n" +
            "You can now continue using our toll services without interruption.\n\n" +
            "Thank you for choosing our GPS Toll System.\n\n" +
            "Best regards,\nGPS Toll System Team",
            user.getFullName(), amount.doubleValue(), previousBalance.doubleValue(), 
            newBalance.doubleValue(), java.time.LocalDateTime.now().toString()
        );
    }

    private String formatLowBalanceMessage(com.example.tollTool.entity.User user) {
        return String.format(
            "Dear %s,\n\n" +
            "Your account balance is running low.\n\n" +
            "Current Balance: %s\n" +
            "Low Balance Threshold: ₹%.2f\n\n" +
            "To avoid service interruption, please top up your account balance as soon as possible.\n\n" +
            "You can top up your account through:\n" +
            "• Our mobile app\n" +
            "• Online portal\n" +
            "• Authorized payment centers\n\n" +
            "Supported payment methods: UPI, Credit/Debit Cards, Net Banking, FASTag\n\n" +
            "If you have any questions, please contact our support team.\n\n" +
            "Best regards,\nGPS Toll System Team",
            user.getFullName(), user.getFormattedBalance(), 
            user.getLowBalanceThreshold().doubleValue()
        );
    }

    private String formatTripCompletionMessage(com.example.tollTool.entity.User user,
                                             String vehicleId,
                                             BigDecimal tollAmount,
                                             BigDecimal distance,
                                             String tollZoneName) {
        return String.format(
            "Dear %s,\n\n" +
            "Your trip has been completed and toll charges have been processed.\n\n" +
            "Trip Details:\n" +
            "Vehicle ID: %s\n" +
            "Toll Zone: %s\n" +
            "Distance Traveled: %.2f km\n" +
            "Toll Amount: ₹%.2f\n" +
            "Remaining Balance: %s\n" +
            "Trip Completion Time: %s\n\n" +
            "You can view detailed trip information and route map in your mobile app.\n\n" +
            "Thank you for using our GPS Toll System.\n\n" +
            "Best regards,\nGPS Toll System Team",
            user.getFullName(), vehicleId, tollZoneName, distance.doubleValue(), 
            tollAmount.doubleValue(), user.getFormattedBalance(), 
            java.time.LocalDateTime.now().toString()
        );
    }

    private void simulateNotificationSending(String type, String recipient, String subject, String message) {
        // In a real implementation, this would integrate with:
        // - Email service (SendGrid, AWS SES, etc.)
        // - SMS service (Twilio, AWS SNS, etc.)
        // - Push notification service (Firebase, etc.)
        
        log.info("NOTIFICATION [{}] TO [{}]: {} - {}", type, recipient, subject, 
                message.length() > 100 ? message.substring(0, 100) + "..." : message);
    }

    /**
     * Register FCM token for push notifications
     * @param userId the user ID
     * @param fcmToken the FCM token
     */
    public void registerFCMToken(String userId, String fcmToken) {
        log.info("Registering FCM token for user: {}", userId);
        pushNotificationService.registerFCMToken(userId, fcmToken);
    }

    /**
     * Unregister FCM token
     * @param userId the user ID
     */
    public void unregisterFCMToken(String userId) {
        log.info("Unregistering FCM token for user: {}", userId);
        pushNotificationService.unregisterFCMToken(userId);
    }

    /**
     * Send immediate notification for critical events
     * @param userId the user ID
     * @param title the notification title
     * @param message the notification message
     * @param priority the priority level (high, normal, low)
     */
    @Async
    public CompletableFuture<Void> sendImmediateNotification(String userId, String title, String message, String priority) {
        log.info("Sending immediate notification: userId={}, title={}, priority={}", userId, title, priority);

        try {
            String pushData = String.format("{\"type\":\"immediate\",\"priority\":\"%s\",\"timestamp\":\"%s\"}", 
                priority, java.time.LocalDateTime.now().toString());
            
            pushNotificationService.sendPushNotification(userId, title, message, pushData);

            log.info("Immediate notification sent successfully: userId={}", userId);

        } catch (Exception e) {
            log.error("Failed to send immediate notification to user {}: {}", userId, e.getMessage(), e);
        }

        return CompletableFuture.completedFuture(null);
    }

    /**
     * Send dispute submission notification
     * @param userId the user ID who submitted the dispute
     * @param disputeId the dispute ID
     */
    @Async
    public CompletableFuture<Void> sendDisputeSubmissionNotification(String userId, String disputeId) {
        log.info("Sending dispute submission notification: userId={}, disputeId={}", userId, disputeId);

        try {
            String subject = "Dispute Submitted Successfully";
            String message = formatDisputeSubmissionMessage(disputeId);
            
            // Send email notification
            String userEmail = "user@example.com"; // Placeholder - would lookup from user service
            simulateNotificationSending("DISPUTE_SUBMISSION_EMAIL", userEmail, subject, message);
            
            // Send push notification
            String pushTitle = "Dispute Submitted";
            String pushMessage = "Your dispute has been submitted and will be reviewed within 48 hours.";
            String pushData = String.format("{\"type\":\"dispute_submission\",\"disputeId\":\"%s\"}", disputeId);
            
            pushNotificationService.sendPushNotification(userId, pushTitle, pushMessage, pushData);

            log.info("Dispute submission notification sent successfully: disputeId={}", disputeId);

        } catch (Exception e) {
            log.error("Failed to send dispute submission notification: disputeId={}", disputeId, e);
        }

        return CompletableFuture.completedFuture(null);
    }

    /**
     * Send dispute resolution notification
     * @param userId the user ID
     * @param disputeId the dispute ID
     * @param status the resolution status
     */
    @Async
    public CompletableFuture<Void> sendDisputeResolutionNotification(String userId, String disputeId, 
                                                                    com.example.tollTool.entity.DisputeStatus status) {
        log.info("Sending dispute resolution notification: userId={}, disputeId={}, status={}", userId, disputeId, status);

        try {
            String subject = "Dispute Resolution Update";
            String message = formatDisputeResolutionMessage(disputeId, status);
            
            // Send email notification
            String userEmail = "user@example.com"; // Placeholder - would lookup from user service
            simulateNotificationSending("DISPUTE_RESOLUTION_EMAIL", userEmail, subject, message);
            
            // Send push notification
            String pushTitle = "Dispute Update";
            String pushMessage = String.format("Your dispute has been %s", status.toString().toLowerCase().replace("_", " "));
            String pushData = String.format("{\"type\":\"dispute_resolution\",\"disputeId\":\"%s\",\"status\":\"%s\"}", 
                disputeId, status.toString());
            
            pushNotificationService.sendPushNotification(userId, pushTitle, pushMessage, pushData);

            // Send SMS for important status updates
            if (status == com.example.tollTool.entity.DisputeStatus.RESOLVED || 
                status == com.example.tollTool.entity.DisputeStatus.REJECTED) {
                String userPhone = "+1234567890"; // Placeholder
                simulateNotificationSending("DISPUTE_RESOLUTION_SMS", userPhone, "Dispute Update", 
                    String.format("Your dispute %s has been %s. Check your email for details.", 
                        disputeId.substring(0, 8), status.toString().toLowerCase()));
            }

            log.info("Dispute resolution notification sent successfully: disputeId={}", disputeId);

        } catch (Exception e) {
            log.error("Failed to send dispute resolution notification: disputeId={}", disputeId, e);
        }

        return CompletableFuture.completedFuture(null);
    }

    // Message formatting methods for dispute notifications

    private String formatDisputeSubmissionMessage(String disputeId) {
        return String.format(
            "Dear Customer,\n\n" +
            "Your dispute has been successfully submitted to our system.\n\n" +
            "Dispute Details:\n" +
            "Dispute ID: %s\n" +
            "Submission Time: %s\n" +
            "Status: Under Review\n\n" +
            "Our customer service team will review your dispute within 48 hours. " +
            "You will receive an email notification once the review is complete.\n\n" +
            "You can track the status of your dispute through our mobile app or web portal.\n\n" +
            "If you have any additional information or evidence to support your dispute, " +
            "please reply to this email or contact our support team.\n\n" +
            "Thank you for your patience.\n\n" +
            "Best regards,\nCustomer Service Team\nGPS Toll System",
            disputeId, java.time.LocalDateTime.now().toString()
        );
    }

    private String formatDisputeResolutionMessage(String disputeId, com.example.tollTool.entity.DisputeStatus status) {
        String statusMessage;
        String nextSteps;
        
        switch (status) {
            case RESOLVED:
                statusMessage = "Your dispute has been resolved in your favor.";
                nextSteps = "Any applicable refunds will be processed within 3-5 business days.";
                break;
            case REJECTED:
                statusMessage = "After careful review, your dispute has been rejected.";
                nextSteps = "If you disagree with this decision, you can appeal within 30 days by contacting our support team.";
                break;
            case UNDER_REVIEW:
                statusMessage = "Your dispute is currently under review by our team.";
                nextSteps = "We will provide an update within 48 hours.";
                break;
            default:
                statusMessage = "Your dispute status has been updated.";
                nextSteps = "Please check your account for more details.";
        }
        
        return String.format(
            "Dear Customer,\n\n" +
            "We have an update regarding your dispute.\n\n" +
            "Dispute Details:\n" +
            "Dispute ID: %s\n" +
            "Status: %s\n" +
            "Resolution Time: %s\n\n" +
            "%s\n\n" +
            "Next Steps:\n" +
            "%s\n\n" +
            "You can view the complete dispute details and any resolution notes " +
            "in your account dashboard.\n\n" +
            "If you have any questions about this resolution, please don't hesitate " +
            "to contact our customer service team.\n\n" +
            "Thank you for using our GPS Toll System.\n\n" +
            "Best regards,\nCustomer Service Team\nGPS Toll System",
            disputeId, status.toString().replace("_", " "), 
            java.time.LocalDateTime.now().toString(), statusMessage, nextSteps
        );
    }
}