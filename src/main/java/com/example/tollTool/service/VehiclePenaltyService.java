package com.example.tollTool.service;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.GeofenceViolationRepository;
import com.example.tollTool.repository.VehicleBlacklistRepository;
import com.example.tollTool.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Service for managing vehicle penalties and blacklisting.
 * Handles penalty application, blacklist management, and violation tracking.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VehiclePenaltyService {

    private final GeofenceViolationRepository violationRepository;
    private final VehicleBlacklistRepository blacklistRepository;
    private final VehicleRepository vehicleRepository;

    @Value("${toll.penalty.restricted-area:500.00}")
    private BigDecimal restrictedAreaPenalty;

    @Value("${toll.penalty.off-road:200.00}")
    private BigDecimal offRoadPenalty;

    @Value("${toll.penalty.invalid-coordinates:150.00}")
    private BigDecimal invalidCoordinatesPenalty;

    @Value("${toll.penalty.teleportation:1000.00}")
    private BigDecimal teleportationPenalty;

    @Value("${toll.penalty.gps-manipulation:2000.00}")
    private BigDecimal gpsManipulationPenalty;

    @Value("${toll.blacklist.violation-threshold:5}")
    private int violationThresholdForBlacklist;

    @Value("${toll.blacklist.days-lookback:30}")
    private int daysLookbackForViolations;

    /**
     * Record a geofence violation
     */
    @Transactional
    public GeofenceViolation recordViolation(String vehicleId, GeofenceViolationType violationType, 
                                           BigDecimal latitude, BigDecimal longitude, 
                                           String description, String restrictedAreaName) {
        log.info("Recording geofence violation: vehicleId={}, type={}", vehicleId, violationType);

        GeofenceViolation violation = GeofenceViolation.builder()
                .vehicleId(vehicleId)
                .violationType(violationType)
                .latitude(latitude)
                .longitude(longitude)
                .description(description)
                .restrictedAreaName(restrictedAreaName)
                .detectedAt(LocalDateTime.now())
                .status(ViolationStatus.PENDING)
                .build();

        // Apply penalty based on violation type
        BigDecimal penaltyAmount = calculatePenalty(violationType);
        if (penaltyAmount.compareTo(BigDecimal.ZERO) > 0) {
            violation.applyPenalty(penaltyAmount);
        }

        violation = violationRepository.save(violation);

        // Check if vehicle should be blacklisted
        checkAndApplyBlacklist(vehicleId);

        return violation;
    }

    /**
     * Calculate penalty amount based on violation type
     */
    public BigDecimal calculatePenalty(GeofenceViolationType violationType) {
        return switch (violationType) {
            case RESTRICTED_AREA_ENTRY -> restrictedAreaPenalty;
            case OFF_ROAD_COORDINATES -> offRoadPenalty;
            case INVALID_COORDINATES, SUSPICIOUS_PRECISION -> invalidCoordinatesPenalty;
            case TELEPORTATION_DETECTED -> teleportationPenalty;
            case GPS_MANIPULATION, COORDINATE_DUPLICATION -> gpsManipulationPenalty;
            case UNAUTHORIZED_ZONE_ACCESS -> restrictedAreaPenalty.multiply(BigDecimal.valueOf(0.5));
            default -> BigDecimal.ZERO;
        };
    }

    /**
     * Check if vehicle should be blacklisted based on violation history
     */
    @Transactional
    public void checkAndApplyBlacklist(String vehicleId) {
        // Check if already blacklisted
        if (isVehicleBlacklisted(vehicleId)) {
            return;
        }

        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(daysLookbackForViolations);
        List<GeofenceViolation> recentViolations = violationRepository
                .findRecentViolationsByVehicle(vehicleId, cutoffDate);

        if (recentViolations.size() >= violationThresholdForBlacklist) {
            log.warn("Vehicle {} has {} violations in last {} days, applying blacklist", 
                    vehicleId, recentViolations.size(), daysLookbackForViolations);

            blacklistVehicle(vehicleId, BlacklistReason.REPEATED_VIOLATIONS, 
                    String.format("Automatic blacklist due to %d violations in %d days", 
                            recentViolations.size(), daysLookbackForViolations),
                    "SYSTEM");
        }
    }

    /**
     * Blacklist a vehicle
     */
    @Transactional
    public VehicleBlacklist blacklistVehicle(String vehicleId, BlacklistReason reason, 
                                           String description, String blacklistedBy) {
        return blacklistVehicle(vehicleId, reason, description, blacklistedBy, null, false);
    }

    /**
     * Blacklist a vehicle with expiry date
     */
    @Transactional
    public VehicleBlacklist blacklistVehicle(String vehicleId, BlacklistReason reason, 
                                           String description, String blacklistedBy, 
                                           LocalDateTime expiresAt, boolean isPermanent) {
        log.info("Blacklisting vehicle: vehicleId={}, reason={}, permanent={}", 
                vehicleId, reason, isPermanent);

        // Check if already blacklisted
        Optional<VehicleBlacklist> existingBlacklist = blacklistRepository
                .findActiveBlacklistByVehicleId(vehicleId);
        
        if (existingBlacklist.isPresent()) {
            log.warn("Vehicle {} is already blacklisted", vehicleId);
            return existingBlacklist.get();
        }

        VehicleBlacklist blacklist = VehicleBlacklist.builder()
                .vehicleId(vehicleId)
                .blacklistReason(reason)
                .description(description)
                .blacklistedBy(blacklistedBy)
                .blacklistedAt(LocalDateTime.now())
                .expiresAt(expiresAt)
                .isPermanent(isPermanent)
                .isActive(true)
                .build();

        blacklist = blacklistRepository.save(blacklist);

        // Update vehicle status
        vehicleRepository.findById(vehicleId).ifPresent(vehicle -> {
            vehicle.blacklist();
            vehicleRepository.save(vehicle);
        });

        return blacklist;
    }

    /**
     * Remove vehicle from blacklist
     */
    @Transactional
    public void removeFromBlacklist(String vehicleId, String removedBy, String reason) {
        log.info("Removing vehicle from blacklist: vehicleId={}, removedBy={}", vehicleId, removedBy);

        Optional<VehicleBlacklist> blacklist = blacklistRepository
                .findActiveBlacklistByVehicleId(vehicleId);

        if (blacklist.isPresent()) {
            VehicleBlacklist entry = blacklist.get();
            entry.removeFromBlacklist(removedBy, reason);
            blacklistRepository.save(entry);

            // Update vehicle status
            vehicleRepository.findById(vehicleId).ifPresent(vehicle -> {
                vehicle.activate();
                vehicleRepository.save(vehicle);
            });
        }
    }

    /**
     * Check if vehicle is currently blacklisted
     */
    public boolean isVehicleBlacklisted(String vehicleId) {
        return blacklistRepository.isVehicleBlacklisted(vehicleId);
    }

    /**
     * Get active blacklist entry for vehicle
     */
    public Optional<VehicleBlacklist> getActiveBlacklist(String vehicleId) {
        return blacklistRepository.findActiveBlacklistByVehicleId(vehicleId);
    }

    /**
     * Resolve a violation
     */
    @Transactional
    public void resolveViolation(String violationId, String resolvedBy, String notes) {
        violationRepository.findById(violationId).ifPresent(violation -> {
            violation.resolve(resolvedBy, notes);
            violationRepository.save(violation);
        });
    }

    /**
     * Dismiss a violation as false positive
     */
    @Transactional
    public void dismissViolation(String violationId, String resolvedBy, String notes) {
        violationRepository.findById(violationId).ifPresent(violation -> {
            violation.dismiss(resolvedBy, notes);
            violationRepository.save(violation);
        });
    }

    /**
     * Get violation history for a vehicle
     */
    public List<GeofenceViolation> getViolationHistory(String vehicleId) {
        return violationRepository.findByVehicleIdOrderByDetectedAtDesc(vehicleId);
    }

    /**
     * Get recent violations for a vehicle
     */
    public List<GeofenceViolation> getRecentViolations(String vehicleId, int days) {
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(days);
        return violationRepository.findRecentViolationsByVehicle(vehicleId, cutoffDate);
    }

    /**
     * Get all unresolved violations
     */
    public List<GeofenceViolation> getUnresolvedViolations() {
        return violationRepository.findUnresolvedViolations();
    }

    /**
     * Get high-frequency violators
     */
    public List<String> getHighFrequencyViolators(int days, int threshold) {
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(days);
        return violationRepository.findHighFrequencyViolators(cutoffDate, threshold);
    }

    /**
     * Process expired blacklists
     */
    @Transactional
    public void processExpiredBlacklists() {
        List<VehicleBlacklist> expiredBlacklists = blacklistRepository.findExpiredActiveBlacklists();
        
        for (VehicleBlacklist blacklist : expiredBlacklists) {
            log.info("Processing expired blacklist for vehicle: {}", blacklist.getVehicleId());
            blacklist.removeFromBlacklist("SYSTEM", "Automatic removal - blacklist period expired");
            blacklistRepository.save(blacklist);

            // Reactivate vehicle
            vehicleRepository.findById(blacklist.getVehicleId()).ifPresent(vehicle -> {
                vehicle.activate();
                vehicleRepository.save(vehicle);
            });
        }
    }

    /**
     * Get blacklist statistics
     */
    public List<Object[]> getBlacklistStatistics() {
        return blacklistRepository.getActiveBlacklistCountByReason();
    }

    /**
     * Get violation statistics
     */
    public List<Object[]> getViolationStatistics() {
        return violationRepository.getViolationCountByType();
    }
}