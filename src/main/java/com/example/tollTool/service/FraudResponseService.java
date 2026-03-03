package com.example.tollTool.service;

import com.example.tollTool.dto.event.FraudDetectedEvent;
import com.example.tollTool.dto.event.VehicleSuspendedEvent;
import com.example.tollTool.entity.FraudType;
import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.VehicleBlacklist;
import com.example.tollTool.entity.BlacklistReason;
import com.example.tollTool.repository.VehicleRepository;
import com.example.tollTool.repository.VehicleBlacklistRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Service for executing automated responses to fraud detection events.
 * Handles vehicle suspensions, blacklisting, and other automated actions.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FraudResponseService {

    private final VehicleRepository vehicleRepository;
    private final VehicleBlacklistRepository vehicleBlacklistRepository;
    private final VehiclePenaltyService vehiclePenaltyService;
    private final FraudEventPublisher fraudEventPublisher;

    @Value("${toll.fraud.auto-suspend-threshold:8}")
    private int autoSuspendThreshold;

    @Value("${toll.fraud.auto-blacklist-threshold:10}")
    private int autoBlacklistThreshold;

    @Value("${toll.fraud.default-suspension-days:7}")
    private int defaultSuspensionDays;

    @Value("${toll.fraud.max-suspension-days:30}")
    private int maxSuspensionDays;

    /**
     * Execute automated response based on fraud detection event
     * @param event the fraud detected event
     */
    @Transactional
    public void executeAutomatedResponse(FraudDetectedEvent event) {
        log.info("Executing automated response for fraud event: alertId={}, severity={}", 
                event.getAlertId(), event.getSeverityScore());

        String vehicleId = event.getVehicleId();
        int severity = event.getSeverityScore();
        FraudType primaryFraudType = event.getPrimaryFraudType();

        // Execute response based on severity and fraud type
        if (severity >= autoBlacklistThreshold) {
            executeBlacklistAction(vehicleId, event.getAlertId(), primaryFraudType, 
                                 "Critical fraud detected - automatic blacklisting");
        } else if (severity >= autoSuspendThreshold) {
            executeSuspensionAction(vehicleId, event.getAlertId(), primaryFraudType, 
                                  calculateSuspensionDuration(severity, primaryFraudType));
        } else if (severity >= 5) {
            executeMonitoringAction(vehicleId, event.getAlertId(), primaryFraudType);
        }

        // Apply penalty charges for certain fraud types
        if (shouldApplyPenalty(primaryFraudType)) {
            applyFraudPenalty(vehicleId, event.getAlertId(), primaryFraudType, severity);
        }
    }

    /**
     * Process vehicle suspension event
     * @param event the vehicle suspended event
     */
    @Transactional
    public void processSuspension(VehicleSuspendedEvent event) {
        log.info("Processing suspension for vehicle: {}", event.getVehicleId());

        Optional<Vehicle> vehicleOpt = vehicleRepository.findById(event.getVehicleId());
        if (vehicleOpt.isPresent()) {
            Vehicle vehicle = vehicleOpt.get();
            vehicle.suspend();
            vehicleRepository.save(vehicle);
            
            log.info("Vehicle suspended successfully: vehicleId={}", event.getVehicleId());
        } else {
            log.warn("Vehicle not found for suspension: vehicleId={}", event.getVehicleId());
        }
    }

    /**
     * Schedule suspension review for temporary suspensions
     * @param event the vehicle suspended event
     */
    @Async
    public CompletableFuture<Void> scheduleSuspensionReview(VehicleSuspendedEvent event) {
        log.info("Scheduling suspension review for vehicle: {} in {} days", 
                event.getVehicleId(), event.getSuspensionDurationDays());

        // In a real implementation, this would schedule a job using a scheduler like Quartz
        // For now, we'll just log the scheduling
        LocalDateTime reviewDate = LocalDateTime.now().plusDays(event.getSuspensionDurationDays());
        
        log.info("Suspension review scheduled for vehicle: {} on {}", 
                event.getVehicleId(), reviewDate);

        return CompletableFuture.completedFuture(null);
    }

    // Private helper methods

    private void executeBlacklistAction(String vehicleId, java.util.UUID alertId, 
                                      FraudType fraudType, String reason) {
        log.warn("Executing blacklist action for vehicle: {} due to {}", vehicleId, fraudType);

        try {
            // Check if vehicle is already blacklisted
            Optional<VehicleBlacklist> existingBlacklist = 
                vehicleBlacklistRepository.findActiveBlacklistByVehicleId(vehicleId);

            if (existingBlacklist.isEmpty()) {
                VehicleBlacklist blacklist = VehicleBlacklist.builder()
                    .vehicleId(vehicleId)
                    .blacklistReason(mapFraudTypeToBlacklistReason(fraudType))
                    .description(reason)
                    .blacklistedAt(LocalDateTime.now())
                    .blacklistedBy("SYSTEM_AUTO")
                    .isActive(true)
                    .build();

                vehicleBlacklistRepository.save(blacklist);
                log.info("Vehicle blacklisted: vehicleId={}, reason={}", vehicleId, reason);
            } else {
                log.info("Vehicle already blacklisted: vehicleId={}", vehicleId);
            }

            // Suspend the vehicle as well
            executeSuspensionAction(vehicleId, alertId, fraudType, maxSuspensionDays);

        } catch (Exception e) {
            log.error("Failed to blacklist vehicle: vehicleId={}", vehicleId, e);
        }
    }

    private void executeSuspensionAction(String vehicleId, java.util.UUID alertId, 
                                       FraudType fraudType, int suspensionDays) {
        log.warn("Executing suspension action for vehicle: {} for {} days", vehicleId, suspensionDays);

        try {
            Optional<Vehicle> vehicleOpt = vehicleRepository.findById(vehicleId);
            if (vehicleOpt.isPresent()) {
                Vehicle vehicle = vehicleOpt.get();
                vehicle.suspend();
                vehicleRepository.save(vehicle);

                // Publish vehicle suspended event
                fraudEventPublisher.publishVehicleSuspendedEvent(
                    vehicleId, alertId, fraudType, 
                    "Automatic suspension due to fraud detection",
                    "SYSTEM_AUTO", suspensionDays);

                log.info("Vehicle suspended: vehicleId={}, duration={} days", vehicleId, suspensionDays);
            } else {
                log.warn("Vehicle not found for suspension: vehicleId={}", vehicleId);
            }

        } catch (Exception e) {
            log.error("Failed to suspend vehicle: vehicleId={}", vehicleId, e);
        }
    }

    private void executeMonitoringAction(String vehicleId, java.util.UUID alertId, FraudType fraudType) {
        log.info("Executing monitoring action for vehicle: {} due to {}", vehicleId, fraudType);

        // In a real implementation, this would:
        // 1. Add vehicle to enhanced monitoring list
        // 2. Increase GPS reporting frequency
        // 3. Flag for manual review
        // 4. Set up additional validation rules

        log.info("Vehicle added to enhanced monitoring: vehicleId={}", vehicleId);
    }

    private void applyFraudPenalty(String vehicleId, java.util.UUID alertId, 
                                 FraudType fraudType, int severity) {
        log.info("Applying fraud penalty for vehicle: {} due to {}", vehicleId, fraudType);

        try {
            // Apply penalty through blacklisting for fraud cases
            vehiclePenaltyService.blacklistVehicle(vehicleId, 
                mapFraudTypeToBlacklistReason(fraudType),
                "Fraud penalty applied for " + fraudType,
                "SYSTEM_AUTO");
            log.info("Fraud penalty applied: vehicleId={}, fraudType={}", vehicleId, fraudType);

        } catch (Exception e) {
            log.error("Failed to apply fraud penalty: vehicleId={}", vehicleId, e);
        }
    }

    private int calculateSuspensionDuration(int severity, FraudType fraudType) {
        int baseDuration = defaultSuspensionDays;

        // Adjust duration based on fraud type
        switch (fraudType) {
            case GPS_SPOOFING:
            case TELEPORTATION:
                baseDuration = 14; // 2 weeks for serious fraud
                break;
            case SPEED_ANOMALY:
                baseDuration = 7; // 1 week for speed violations
                break;
            case COORDINATE_DUPLICATION:
                baseDuration = 10; // 10 days for coordinate fraud
                break;
            default:
                baseDuration = defaultSuspensionDays;
                break;
        }

        // Adjust based on severity
        if (severity >= 9) {
            baseDuration = Math.min(baseDuration * 2, maxSuspensionDays);
        }

        return baseDuration;
    }

    private boolean shouldApplyPenalty(FraudType fraudType) {
        return fraudType == FraudType.GPS_SPOOFING || 
               fraudType == FraudType.TELEPORTATION ||
               fraudType == FraudType.SPEED_ANOMALY;
    }

    private BlacklistReason mapFraudTypeToBlacklistReason(FraudType fraudType) {
        switch (fraudType) {
            case GPS_SPOOFING:
            case COORDINATE_DUPLICATION:
                return BlacklistReason.DEVICE_TAMPERING;
            case TELEPORTATION:
            case SPEED_ANOMALY:
                return BlacklistReason.FRAUD_DETECTED;
            default:
                return BlacklistReason.FRAUD_DETECTED;
        }
    }
}