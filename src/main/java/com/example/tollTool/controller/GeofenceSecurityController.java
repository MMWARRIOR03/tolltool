package com.example.tollTool.controller;

import com.example.tollTool.entity.GeofenceViolation;
import com.example.tollTool.entity.VehicleBlacklist;
import com.example.tollTool.service.VehiclePenaltyService;
import com.example.tollTool.service.GeofenceValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * REST controller for managing geofence security, violations, and vehicle blacklisting.
 * Provides endpoints for administrators to monitor and manage security violations.
 */
@RestController
@RequestMapping("/api/geofence-security")
@RequiredArgsConstructor
@Slf4j
public class GeofenceSecurityController {

    private final VehiclePenaltyService penaltyService;
    private final GeofenceValidator geofenceValidator;

    /**
     * Get violation history for a specific vehicle
     */
    @GetMapping("/violations/vehicle/{vehicleId}")
    public ResponseEntity<List<GeofenceViolation>> getViolationHistory(@PathVariable String vehicleId) {
        log.info("Getting violation history for vehicle: {}", vehicleId);
        List<GeofenceViolation> violations = penaltyService.getViolationHistory(vehicleId);
        return ResponseEntity.ok(violations);
    }

    /**
     * Get recent violations for a vehicle
     */
    @GetMapping("/violations/vehicle/{vehicleId}/recent")
    public ResponseEntity<List<GeofenceViolation>> getRecentViolations(
            @PathVariable String vehicleId,
            @RequestParam(defaultValue = "30") int days) {
        log.info("Getting recent violations for vehicle: {} (last {} days)", vehicleId, days);
        List<GeofenceViolation> violations = penaltyService.getRecentViolations(vehicleId, days);
        return ResponseEntity.ok(violations);
    }

    /**
     * Get all unresolved violations
     */
    @GetMapping("/violations/unresolved")
    public ResponseEntity<List<GeofenceViolation>> getUnresolvedViolations() {
        log.info("Getting all unresolved violations");
        List<GeofenceViolation> violations = penaltyService.getUnresolvedViolations();
        return ResponseEntity.ok(violations);
    }

    /**
     * Resolve a violation
     */
    @PutMapping("/violations/{violationId}/resolve")
    public ResponseEntity<Void> resolveViolation(
            @PathVariable String violationId,
            @RequestParam String resolvedBy,
            @RequestParam(required = false) String notes) {
        log.info("Resolving violation: {} by {}", violationId, resolvedBy);
        penaltyService.resolveViolation(violationId, resolvedBy, notes);
        return ResponseEntity.ok().build();
    }

    /**
     * Dismiss a violation as false positive
     */
    @PutMapping("/violations/{violationId}/dismiss")
    public ResponseEntity<Void> dismissViolation(
            @PathVariable String violationId,
            @RequestParam String resolvedBy,
            @RequestParam(required = false) String notes) {
        log.info("Dismissing violation: {} by {}", violationId, resolvedBy);
        penaltyService.dismissViolation(violationId, resolvedBy, notes);
        return ResponseEntity.ok().build();
    }

    /**
     * Get high-frequency violators
     */
    @GetMapping("/violations/high-frequency")
    public ResponseEntity<List<String>> getHighFrequencyViolators(
            @RequestParam(defaultValue = "30") int days,
            @RequestParam(defaultValue = "5") int threshold) {
        log.info("Getting high-frequency violators (last {} days, threshold: {})", days, threshold);
        List<String> violators = penaltyService.getHighFrequencyViolators(days, threshold);
        return ResponseEntity.ok(violators);
    }

    /**
     * Check if vehicle is blacklisted
     */
    @GetMapping("/blacklist/check/{vehicleId}")
    public ResponseEntity<Map<String, Object>> checkBlacklistStatus(@PathVariable String vehicleId) {
        log.info("Checking blacklist status for vehicle: {}", vehicleId);
        boolean isBlacklisted = penaltyService.isVehicleBlacklisted(vehicleId);
        Optional<VehicleBlacklist> blacklist = penaltyService.getActiveBlacklist(vehicleId);
        
        Map<String, Object> response = Map.of(
            "vehicleId", vehicleId,
            "isBlacklisted", isBlacklisted,
            "blacklistEntry", blacklist.orElse(null)
        );
        
        return ResponseEntity.ok(response);
    }

    /**
     * Blacklist a vehicle
     */
    @PostMapping("/blacklist/{vehicleId}")
    public ResponseEntity<VehicleBlacklist> blacklistVehicle(
            @PathVariable String vehicleId,
            @RequestBody BlacklistRequest request) {
        log.info("Blacklisting vehicle: {} for reason: {}", vehicleId, request.getReason());
        
        VehicleBlacklist blacklist = penaltyService.blacklistVehicle(
            vehicleId, 
            request.getReason(), 
            request.getDescription(), 
            request.getBlacklistedBy(),
            request.getExpiresAt(),
            request.isPermanent()
        );
        
        return ResponseEntity.ok(blacklist);
    }

    /**
     * Remove vehicle from blacklist
     */
    @DeleteMapping("/blacklist/{vehicleId}")
    public ResponseEntity<Void> removeFromBlacklist(
            @PathVariable String vehicleId,
            @RequestParam String removedBy,
            @RequestParam(required = false) String reason) {
        log.info("Removing vehicle from blacklist: {} by {}", vehicleId, removedBy);
        penaltyService.removeFromBlacklist(vehicleId, removedBy, reason);
        return ResponseEntity.ok().build();
    }

    /**
     * Get violation statistics
     */
    @GetMapping("/statistics/violations")
    public ResponseEntity<List<Object[]>> getViolationStatistics() {
        log.info("Getting violation statistics");
        List<Object[]> statistics = penaltyService.getViolationStatistics();
        return ResponseEntity.ok(statistics);
    }

    /**
     * Get blacklist statistics
     */
    @GetMapping("/statistics/blacklist")
    public ResponseEntity<List<Object[]>> getBlacklistStatistics() {
        log.info("Getting blacklist statistics");
        List<Object[]> statistics = penaltyService.getBlacklistStatistics();
        return ResponseEntity.ok(statistics);
    }

    /**
     * Process expired blacklists
     */
    @PostMapping("/blacklist/process-expired")
    public ResponseEntity<Void> processExpiredBlacklists() {
        log.info("Processing expired blacklists");
        penaltyService.processExpiredBlacklists();
        return ResponseEntity.ok().build();
    }

    /**
     * Clear geofence validation cache
     */
    @PostMapping("/cache/clear")
    public ResponseEntity<Void> clearValidationCache() {
        log.info("Clearing geofence validation cache");
        geofenceValidator.clearValidationCache();
        return ResponseEntity.ok().build();
    }

    /**
     * Get cache statistics
     */
    @GetMapping("/cache/statistics")
    public ResponseEntity<Map<String, Object>> getCacheStatistics() {
        log.info("Getting cache statistics");
        Map<String, Object> statistics = geofenceValidator.getCacheStatistics();
        return ResponseEntity.ok(statistics);
    }

    /**
     * Request DTO for blacklisting vehicles
     */
    public static class BlacklistRequest {
        private com.example.tollTool.entity.BlacklistReason reason;
        private String description;
        private String blacklistedBy;
        private LocalDateTime expiresAt;
        private boolean permanent;

        // Getters and setters
        public com.example.tollTool.entity.BlacklistReason getReason() { return reason; }
        public void setReason(com.example.tollTool.entity.BlacklistReason reason) { this.reason = reason; }
        
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        
        public String getBlacklistedBy() { return blacklistedBy; }
        public void setBlacklistedBy(String blacklistedBy) { this.blacklistedBy = blacklistedBy; }
        
        public LocalDateTime getExpiresAt() { return expiresAt; }
        public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
        
        public boolean isPermanent() { return permanent; }
        public void setPermanent(boolean permanent) { this.permanent = permanent; }
    }
}