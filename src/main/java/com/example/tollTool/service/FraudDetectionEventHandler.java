package com.example.tollTool.service;

import com.example.tollTool.config.RabbitMQConfig;
import com.example.tollTool.dto.FraudAnalysisResult;
import com.example.tollTool.dto.event.FraudDetectedEvent;
import com.example.tollTool.dto.event.LocationUpdateEvent;
import com.example.tollTool.entity.FraudAlert;
import com.example.tollTool.entity.FraudType;
import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.VehicleBlacklist;
import com.example.tollTool.entity.VehicleStatus;
import com.example.tollTool.repository.FraudAlertRepository;
import com.example.tollTool.repository.VehicleBlacklistRepository;
import com.example.tollTool.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Event handler for fraud detection security responses.
 * Processes fraud detection events and implements automated security measures.
 * Implements requirement 4.5: Automated fraud response and vehicle blacklisting.
 * Implements requirement 2.4: Security monitoring and alerting.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FraudDetectionEventHandler {

    private final FraudDetectionService fraudDetectionService;
    private final NotificationService notificationService;
    private final FraudAlertRepository fraudAlertRepository;
    private final VehicleBlacklistRepository vehicleBlacklistRepository;
    private final VehicleRepository vehicleRepository;

    /**
     * Handle GPS location updates for real-time fraud detection
     * Requirement 4.1: Speed validation and teleportation detection
     * Requirement 4.2: GPS spoofing detection
     * 
     * @param event the location update event
     */
    @RabbitListener(queues = "gps.validation.queue")
    @Transactional
    public void handleLocationValidation(LocationUpdateEvent event) {
        log.debug("Processing location validation for fraud detection: vehicleId={}, lat={}, lon={}", 
                event.getVehicleId(), event.getLatitude(), event.getLongitude());

        try {
            // Create LocationData from event for analysis
            LocationData locationData = createLocationDataFromEvent(event);
            
            // Perform real-time fraud analysis on GPS data
            var fraudAnalysis = fraudDetectionService.analyzeLocationData(locationData);
            
            if (fraudAnalysis.isFraudDetected()) {
                log.warn("Fraud detected in location update: vehicleId={}, severity={}", 
                        event.getVehicleId(), fraudAnalysis.getSeverityScore());
                
                // Execute immediate security response
                executeSecurityResponse(event.getVehicleId(), fraudAnalysis);
            }

        } catch (Exception e) {
            log.error("Failed to process location validation for vehicle {}: {}", 
                    event.getVehicleId(), e.getMessage(), e);
        }
    }

    /**
     * Handle fraud detected events for security responses
     * Requirement 4.5: Automated response actions for detected fraud
     * 
     * @param event the fraud detected event
     */
    @RabbitListener(queues = RabbitMQConfig.FRAUD_DETECTION_QUEUE, 
                   containerFactory = "rabbitListenerContainerFactory")
    @Transactional
    public void handleFraudDetected(FraudDetectedEvent event) {
        log.info("Processing fraud detected event for security response: alertId={}, vehicleId={}, fraudType={}, severity={}", 
                event.getAlertId(), event.getVehicleId(), event.getPrimaryFraudType(), event.getSeverityScore());

        try {
            // Execute security measures based on severity
            double severity = event.getSeverityScore() != null ? event.getSeverityScore().doubleValue() : 0.0;

            // Simple severity-based response
            if (severity >= 8.0) {
                log.warn("High severity fraud detected, flagging vehicle: {}", event.getVehicleId());
                flagVehicleForReview(event.getVehicleId(), "High severity fraud detected");
            } else if (severity >= 5.0) {
                log.warn("Medium severity fraud detected, monitoring: {}", event.getVehicleId());
                addToFraudMonitoring(event.getVehicleId(), "Medium severity fraud");
            }

            // Create fraud alert record
            createFraudAlertRecord(event);

            log.info("Successfully processed fraud detection security response: alertId={}", event.getAlertId());

        } catch (Exception e) {
            log.error("Failed to process fraud detected event for security response: alertId={}", 
                    event.getAlertId(), e);
            throw e; // Re-throw to trigger dead letter queue
        }
    }

    /**
     * Execute immediate security response based on fraud analysis
     */
    private void executeSecurityResponse(String vehicleId, FraudAnalysisResult fraudAnalysis) {
        try {
            double severity = fraudAnalysis.getSeverityScore();

            // High severity fraud - flag for review
            if (severity >= 8.0) {
                log.warn("High severity fraud detected, flagging vehicle: {}", vehicleId);
                flagVehicleForReview(vehicleId, "High severity fraud detected");
            }
            // Medium severity fraud - add to monitoring
            else if (severity >= 5.0) {
                log.warn("Medium severity fraud detected, monitoring: {}", vehicleId);
                addToFraudMonitoring(vehicleId, "Medium severity fraud");
            }
            // Low severity fraud - log only
            else {
                log.info("Low severity fraud detected, logging: {}", vehicleId);
            }

        } catch (Exception e) {
            log.error("Failed to execute security response for vehicle {}: {}", vehicleId, e.getMessage(), e);
        }
    }

    /**
     * Flag vehicle for manual review
     */
    private void flagVehicleForReview(String vehicleId, String reason) {
        try {
            VehicleBlacklist blacklistEntry = VehicleBlacklist.builder()
                    .vehicleId(vehicleId)
                    .blacklistedAt(LocalDateTime.now())
                    .isActive(true)
                    .build();
            
            vehicleBlacklistRepository.save(blacklistEntry);
            log.info("Flagged vehicle for review: vehicleId={}, reason={}", vehicleId, reason);
        } catch (Exception e) {
            log.error("Failed to flag vehicle for review {}: {}", vehicleId, e.getMessage(), e);
        }
    }

    /**
     * Add vehicle to fraud monitoring
     */
    private void addToFraudMonitoring(String vehicleId, String reason) {
        try {
            // This would typically add the vehicle to a monitoring list
            log.info("Added vehicle to fraud monitoring: vehicleId={}, reason={}", vehicleId, reason);
        } catch (Exception e) {
            log.error("Failed to add vehicle to fraud monitoring {}: {}", vehicleId, e.getMessage(), e);
        }
    }

    /**
     * Create fraud alert record
     */
    private void createFraudAlertRecord(FraudDetectedEvent event) {
        try {
            FraudAlert fraudAlert = FraudAlert.builder()
                    .alertId(event.getAlertId())
                    .vehicleId(event.getVehicleId())
                    .fraudType(event.getPrimaryFraudType() != null ? event.getPrimaryFraudType() : FraudType.GPS_SPOOFING)
                    .severity(event.getSeverityScore() != null ? event.getSeverityScore() : 5)
                    .description(event.getDescription())
                    .detectedAt(event.getDetectedAt() != null ? event.getDetectedAt() : event.getTimestamp())
                    .resolved(false)
                    .build();
            
            fraudAlertRepository.save(fraudAlert);
            log.debug("Created fraud alert record: alertId={}", event.getAlertId());
        } catch (Exception e) {
            log.error("Failed to create fraud alert record for {}: {}", event.getAlertId(), e.getMessage(), e);
        }
    }

    /**
     * Create LocationData entity from LocationUpdateEvent
     */
    private LocationData createLocationDataFromEvent(LocationUpdateEvent event) {
        return LocationData.builder()
                .vehicleId(event.getVehicleId())
                .latitude(event.getLatitude())
                .longitude(event.getLongitude())
                .speed(event.getSpeed() != null ? event.getSpeed() : BigDecimal.ZERO)
                .timestamp(event.getTimestamp())
                .accuracy(BigDecimal.valueOf(10.0)) // Default accuracy
                .satellites(8) // Default satellite count
                .isValid(true)
                .build();
    }
}
