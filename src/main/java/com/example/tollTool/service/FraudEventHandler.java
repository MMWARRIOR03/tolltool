package com.example.tollTool.service;

import com.example.tollTool.config.RabbitMQConfig;
import com.example.tollTool.dto.event.FraudDetectedEvent;
import com.example.tollTool.dto.event.FraudResolvedEvent;
import com.example.tollTool.dto.event.VehicleSuspendedEvent;
import com.example.tollTool.entity.FraudType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

/**
 * Service for handling fraud-related events from RabbitMQ.
 * Processes fraud detection events and triggers automated responses.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FraudEventHandler {

    private final FraudResponseService fraudResponseService;
    private final NotificationService notificationService;
    private final FraudReportingService fraudReportingService;

    /**
     * Handle fraud detected events
     * @param event the fraud detected event
     */
    @RabbitListener(queues = RabbitMQConfig.FRAUD_DETECTION_QUEUE)
    public void handleFraudDetectedEvent(FraudDetectedEvent event) {
        log.info("Processing fraud detected event: alertId={}, vehicleId={}, severity={}", 
                event.getAlertId(), event.getVehicleId(), event.getSeverityScore());

        try {
            // Execute automated response based on severity and fraud type
            fraudResponseService.executeAutomatedResponse(event);

            // Send notifications to relevant parties
            notificationService.sendFraudAlert(event);

            // Create fraud report entry for manual review if needed
            if (event.requiresImmediateAction()) {
                fraudReportingService.createManualReviewCase(event);
            }

            // Log fraud statistics for monitoring
            fraudReportingService.updateFraudStatistics(event);

            log.info("Successfully processed fraud detected event: alertId={}", event.getAlertId());

        } catch (Exception e) {
            log.error("Failed to process fraud detected event: alertId={}", event.getAlertId(), e);
            throw e; // Re-throw to trigger dead letter queue
        }
    }

    /**
     * Handle fraud resolved events
     * @param event the fraud resolved event
     */
    @RabbitListener(queues = RabbitMQConfig.FRAUD_DETECTION_QUEUE, 
                   containerFactory = "rabbitListenerContainerFactory")
    public void handleFraudResolvedEvent(FraudResolvedEvent event) {
        log.info("Processing fraud resolved event: alertId={}, vehicleId={}, resolvedBy={}", 
                event.getAlertId(), event.getVehicleId(), event.getResolvedBy());

        try {
            // Update fraud statistics
            fraudReportingService.updateResolutionStatistics(event);

            // Send resolution notifications
            notificationService.sendFraudResolutionNotification(event);

            // Close manual review case if exists
            fraudReportingService.closeManualReviewCase(event.getAlertId());

            log.info("Successfully processed fraud resolved event: alertId={}", event.getAlertId());

        } catch (Exception e) {
            log.error("Failed to process fraud resolved event: alertId={}", event.getAlertId(), e);
            throw e;
        }
    }

    /**
     * Handle vehicle suspended events
     * @param event the vehicle suspended event
     */
    @RabbitListener(queues = RabbitMQConfig.FRAUD_DETECTION_QUEUE,
                   containerFactory = "rabbitListenerContainerFactory")
    public void handleVehicleSuspendedEvent(VehicleSuspendedEvent event) {
        log.info("Processing vehicle suspended event: vehicleId={}, fraudType={}, suspendedBy={}", 
                event.getVehicleId(), event.getFraudType(), event.getSuspendedBy());

        try {
            // Execute suspension-related actions
            fraudResponseService.processSuspension(event);

            // Send suspension notifications
            notificationService.sendVehicleSuspensionNotification(event);

            // Create audit trail entry
            fraudReportingService.createSuspensionAuditEntry(event);

            // Schedule suspension review if applicable
            if (event.getSuspensionDurationDays() != null && event.getSuspensionDurationDays() > 0) {
                fraudResponseService.scheduleSuspensionReview(event);
            }

            log.info("Successfully processed vehicle suspended event: vehicleId={}", event.getVehicleId());

        } catch (Exception e) {
            log.error("Failed to process vehicle suspended event: vehicleId={}", event.getVehicleId(), e);
            throw e;
        }
    }
}