package com.example.tollTool.service;

import com.example.tollTool.dto.event.FraudDetectedEvent;
import com.example.tollTool.dto.event.FraudResolvedEvent;
import com.example.tollTool.dto.event.VehicleSuspendedEvent;
import com.example.tollTool.entity.FraudAlert;
import com.example.tollTool.entity.FraudType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Service for publishing fraud-related events to RabbitMQ.
 * Handles event creation and message routing for fraud detection system.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FraudEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    /**
     * Publish a fraud detected event
     * @param fraudAlert the fraud alert that was created
     * @param fraudTypes list of detected fraud types
     * @param confidence confidence level of the detection
     * @param recommendedAction recommended action to take
     * @param metadata additional metadata about the fraud detection
     */
    public void publishFraudDetectedEvent(FraudAlert fraudAlert, List<FraudType> fraudTypes, 
                                        String recommendedAction, Map<String, Object> metadata) {
        try {
            FraudDetectedEvent event = FraudDetectedEvent.builder()
                .eventType("FRAUD_DETECTED")
                .vehicleId(fraudAlert.getVehicleId())
                .source("FraudDetectionService")
                .alertId(fraudAlert.getAlertId())
                .fraudTypes(fraudTypes)
                .severityScore(fraudAlert.getSeverity())
                .confidence(fraudAlert.getLatitude()) // Using latitude as placeholder for confidence
                .description(fraudAlert.getDescription())
                .evidence(fraudAlert.getEvidence())
                .recommendedAction(recommendedAction)
                .latitude(fraudAlert.getLatitude())
                .longitude(fraudAlert.getLongitude())
                .detectedAt(fraudAlert.getDetectedAt())
                .metadata(metadata != null ? metadata : new HashMap<>())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            log.info("Published fraud detected event: alertId={}, vehicleId={}, fraudTypes={}", 
                    fraudAlert.getAlertId(), fraudAlert.getVehicleId(), fraudTypes);

        } catch (Exception e) {
            log.error("Failed to publish fraud detected event for alert: {}", fraudAlert.getAlertId(), e);
        }
    }

    /**
     * Publish a fraud resolved event
     * @param alertId the ID of the resolved fraud alert
     * @param vehicleId the vehicle ID
     * @param resolvedBy who resolved the alert
     * @param resolutionNotes notes about the resolution
     * @param resolutionAction action taken to resolve
     */
    public void publishFraudResolvedEvent(UUID alertId, String vehicleId, String resolvedBy, 
                                        String resolutionNotes, String resolutionAction) {
        try {
            FraudResolvedEvent event = FraudResolvedEvent.builder()
                .eventType("FRAUD_RESOLVED")
                .vehicleId(vehicleId)
                .source("FraudManagementService")
                .alertId(alertId)
                .resolvedBy(resolvedBy)
                .resolutionNotes(resolutionNotes)
                .resolvedAt(LocalDateTime.now())
                .resolutionAction(resolutionAction)
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            log.info("Published fraud resolved event: alertId={}, vehicleId={}, resolvedBy={}", 
                    alertId, vehicleId, resolvedBy);

        } catch (Exception e) {
            log.error("Failed to publish fraud resolved event for alert: {}", alertId, e);
        }
    }

    /**
     * Publish a vehicle suspended event
     * @param vehicleId the suspended vehicle ID
     * @param alertId the fraud alert that caused the suspension
     * @param fraudType the type of fraud that caused suspension
     * @param reason reason for suspension
     * @param suspendedBy who suspended the vehicle
     * @param suspensionDurationDays duration of suspension in days
     */
    public void publishVehicleSuspendedEvent(String vehicleId, UUID alertId, FraudType fraudType, 
                                           String reason, String suspendedBy, Integer suspensionDurationDays) {
        try {
            VehicleSuspendedEvent event = VehicleSuspendedEvent.builder()
                .eventType("VEHICLE_SUSPENDED")
                .vehicleId(vehicleId)
                .source("FraudDetectionService")
                .alertId(alertId)
                .fraudType(fraudType)
                .reason(reason)
                .suspendedAt(LocalDateTime.now())
                .suspendedBy(suspendedBy)
                .suspensionDurationDays(suspensionDurationDays)
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            log.info("Published vehicle suspended event: vehicleId={}, alertId={}, fraudType={}", 
                    vehicleId, alertId, fraudType);

        } catch (Exception e) {
            log.error("Failed to publish vehicle suspended event for vehicle: {}", vehicleId, e);
        }
    }
}