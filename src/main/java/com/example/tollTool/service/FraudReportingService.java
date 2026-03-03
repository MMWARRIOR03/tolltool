package com.example.tollTool.service;

import com.example.tollTool.dto.event.FraudDetectedEvent;
import com.example.tollTool.dto.event.FraudResolvedEvent;
import com.example.tollTool.dto.event.VehicleSuspendedEvent;
import com.example.tollTool.entity.FraudAlert;
import com.example.tollTool.entity.FraudType;
import com.example.tollTool.repository.FraudAlertRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service for fraud reporting and manual review workflows.
 * Handles fraud statistics, manual review cases, and audit trails.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FraudReportingService {

    private final FraudAlertRepository fraudAlertRepository;

    // In-memory storage for demonstration (in production, use database tables)
    private final Map<UUID, ManualReviewCase> manualReviewCases = new HashMap<>();
    private final Map<String, FraudStatistics> fraudStatistics = new HashMap<>();
    private final List<AuditEntry> auditTrail = new ArrayList<>();

    /**
     * Create a manual review case for high-severity fraud
     * @param event the fraud detected event
     */
    @Transactional
    public void createManualReviewCase(FraudDetectedEvent event) {
        log.info("Creating manual review case for fraud alert: alertId={}, vehicleId={}", 
                event.getAlertId(), event.getVehicleId());

        ManualReviewCase reviewCase = ManualReviewCase.builder()
            .caseId(UUID.randomUUID())
            .alertId(event.getAlertId())
            .vehicleId(event.getVehicleId())
            .fraudTypes(event.getFraudTypes())
            .severity(event.getSeverityScore())
            .description(event.getDescription())
            .evidence(event.getEvidence())
            .createdAt(LocalDateTime.now())
            .status(ReviewStatus.PENDING)
            .priority(determinePriority(event.getSeverityScore(), event.getFraudTypes()))
            .assignedTo(null) // Will be assigned by admin
            .build();

        manualReviewCases.put(reviewCase.getCaseId(), reviewCase);

        log.info("Manual review case created: caseId={}, priority={}", 
                reviewCase.getCaseId(), reviewCase.getPriority());

        // Create audit entry
        createAuditEntry("MANUAL_REVIEW_CREATED", event.getVehicleId(), 
                        "Manual review case created for fraud alert", 
                        Map.of("alertId", event.getAlertId(), "caseId", reviewCase.getCaseId()));
    }

    /**
     * Close a manual review case
     * @param alertId the alert ID associated with the case
     */
    @Transactional
    public void closeManualReviewCase(UUID alertId) {
        log.info("Closing manual review case for alert: alertId={}", alertId);

        Optional<ManualReviewCase> caseOpt = manualReviewCases.values().stream()
            .filter(c -> c.getAlertId().equals(alertId))
            .findFirst();

        if (caseOpt.isPresent()) {
            ManualReviewCase reviewCase = caseOpt.get();
            reviewCase.setStatus(ReviewStatus.RESOLVED);
            reviewCase.setResolvedAt(LocalDateTime.now());

            log.info("Manual review case closed: caseId={}", reviewCase.getCaseId());

            // Create audit entry
            createAuditEntry("MANUAL_REVIEW_CLOSED", reviewCase.getVehicleId(), 
                            "Manual review case closed", 
                            Map.of("alertId", alertId, "caseId", reviewCase.getCaseId()));
        } else {
            log.warn("Manual review case not found for alert: alertId={}", alertId);
        }
    }

    /**
     * Update fraud statistics
     * @param event the fraud detected event
     */
    public void updateFraudStatistics(FraudDetectedEvent event) {
        log.debug("Updating fraud statistics for event: alertId={}", event.getAlertId());

        String vehicleId = event.getVehicleId();
        FraudStatistics stats = fraudStatistics.computeIfAbsent(vehicleId, 
            k -> new FraudStatistics(vehicleId));

        stats.incrementTotalIncidents();
        stats.updateLastIncidentTime(event.getDetectedAt());
        stats.updateMaxSeverity(event.getSeverityScore());

        for (FraudType fraudType : event.getFraudTypes()) {
            stats.incrementFraudTypeCount(fraudType);
        }

        log.debug("Fraud statistics updated for vehicle: vehicleId={}, totalIncidents={}", 
                vehicleId, stats.getTotalIncidents());
    }

    /**
     * Update resolution statistics
     * @param event the fraud resolved event
     */
    public void updateResolutionStatistics(FraudResolvedEvent event) {
        log.debug("Updating resolution statistics for event: alertId={}", event.getAlertId());

        String vehicleId = event.getVehicleId();
        FraudStatistics stats = fraudStatistics.get(vehicleId);

        if (stats != null) {
            stats.incrementResolvedIncidents();
            stats.updateLastResolutionTime(event.getResolvedAt());

            log.debug("Resolution statistics updated for vehicle: vehicleId={}, resolvedIncidents={}", 
                    vehicleId, stats.getResolvedIncidents());
        }
    }

    /**
     * Create suspension audit entry
     * @param event the vehicle suspended event
     */
    public void createSuspensionAuditEntry(VehicleSuspendedEvent event) {
        log.info("Creating suspension audit entry for vehicle: vehicleId={}", event.getVehicleId());

        createAuditEntry("VEHICLE_SUSPENDED", event.getVehicleId(), 
                        "Vehicle suspended due to fraud", 
                        Map.of(
                            "alertId", event.getAlertId(),
                            "fraudType", event.getFraudType(),
                            "reason", event.getReason(),
                            "suspendedBy", event.getSuspendedBy(),
                            "duration", event.getSuspensionDurationDays()
                        ));
    }

    /**
     * Get pending manual review cases
     * @param pageable pagination information
     * @return page of pending review cases
     */
    public Page<ManualReviewCase> getPendingReviewCases(Pageable pageable) {
        List<ManualReviewCase> pendingCases = manualReviewCases.values().stream()
            .filter(c -> c.getStatus() == ReviewStatus.PENDING)
            .sorted(Comparator.comparing(ManualReviewCase::getCreatedAt).reversed())
            .collect(Collectors.toList());

        // Simple pagination implementation
        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), pendingCases.size());
        List<ManualReviewCase> pageContent = start < pendingCases.size() ? 
            pendingCases.subList(start, end) : new ArrayList<>();

        return new org.springframework.data.domain.PageImpl<>(
            pageContent, pageable, pendingCases.size());
    }

    /**
     * Get fraud statistics for a vehicle
     * @param vehicleId the vehicle ID
     * @return fraud statistics or null if not found
     */
    public FraudStatistics getFraudStatistics(String vehicleId) {
        return fraudStatistics.get(vehicleId);
    }

    /**
     * Get fraud alerts requiring manual review
     * @param pageable pagination information
     * @return page of fraud alerts
     */
    public Page<FraudAlert> getFraudAlertsForReview(Pageable pageable) {
        // Get high-severity unresolved alerts
        return fraudAlertRepository.findByResolvedFalseAndSeverityGreaterThanEqual(
            8, pageable);
    }

    /**
     * Get fraud statistics summary
     * @return summary of fraud statistics
     */
    public Map<String, Object> getFraudStatisticsSummary() {
        Map<String, Object> summary = new HashMap<>();
        
        long totalVehiclesWithFraud = fraudStatistics.size();
        long totalIncidents = fraudStatistics.values().stream()
            .mapToLong(FraudStatistics::getTotalIncidents)
            .sum();
        long totalResolved = fraudStatistics.values().stream()
            .mapToLong(FraudStatistics::getResolvedIncidents)
            .sum();

        Map<FraudType, Long> fraudTypeBreakdown = new HashMap<>();
        for (FraudStatistics stats : fraudStatistics.values()) {
            for (Map.Entry<FraudType, Integer> entry : stats.getFraudTypeCounts().entrySet()) {
                fraudTypeBreakdown.merge(entry.getKey(), entry.getValue().longValue(), Long::sum);
            }
        }

        summary.put("totalVehiclesWithFraud", totalVehiclesWithFraud);
        summary.put("totalIncidents", totalIncidents);
        summary.put("totalResolved", totalResolved);
        summary.put("resolutionRate", totalIncidents > 0 ? (double) totalResolved / totalIncidents : 0.0);
        summary.put("fraudTypeBreakdown", fraudTypeBreakdown);
        summary.put("pendingReviewCases", manualReviewCases.values().stream()
            .filter(c -> c.getStatus() == ReviewStatus.PENDING)
            .count());

        return summary;
    }

    /**
     * Get audit trail entries
     * @param vehicleId optional vehicle ID filter
     * @param pageable pagination information
     * @return page of audit entries
     */
    public Page<AuditEntry> getAuditTrail(String vehicleId, Pageable pageable) {
        List<AuditEntry> filteredEntries = auditTrail.stream()
            .filter(entry -> vehicleId == null || vehicleId.equals(entry.getVehicleId()))
            .sorted(Comparator.comparing(AuditEntry::getTimestamp).reversed())
            .collect(Collectors.toList());

        // Simple pagination implementation
        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), filteredEntries.size());
        List<AuditEntry> pageContent = start < filteredEntries.size() ? 
            filteredEntries.subList(start, end) : new ArrayList<>();

        return new org.springframework.data.domain.PageImpl<>(
            pageContent, pageable, filteredEntries.size());
    }

    // Private helper methods

    private ReviewPriority determinePriority(int severity, List<FraudType> fraudTypes) {
        if (severity >= 10) {
            return ReviewPriority.CRITICAL;
        } else if (severity >= 8) {
            return ReviewPriority.HIGH;
        } else if (fraudTypes.contains(FraudType.GPS_SPOOFING) || 
                   fraudTypes.contains(FraudType.TELEPORTATION)) {
            return ReviewPriority.HIGH;
        } else {
            return ReviewPriority.MEDIUM;
        }
    }

    private void createAuditEntry(String action, String vehicleId, String description, 
                                Map<String, Object> metadata) {
        AuditEntry entry = AuditEntry.builder()
            .id(UUID.randomUUID())
            .action(action)
            .vehicleId(vehicleId)
            .description(description)
            .timestamp(LocalDateTime.now())
            .performedBy("SYSTEM")
            .metadata(metadata)
            .build();

        auditTrail.add(entry);
        
        // Keep only last 10000 entries to prevent memory issues
        if (auditTrail.size() > 10000) {
            auditTrail.remove(0);
        }

        log.debug("Audit entry created: action={}, vehicleId={}", action, vehicleId);
    }

    // Inner classes for data structures

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class ManualReviewCase {
        private UUID caseId;
        private UUID alertId;
        private String vehicleId;
        private List<FraudType> fraudTypes;
        private Integer severity;
        private String description;
        private String evidence;
        private LocalDateTime createdAt;
        private LocalDateTime resolvedAt;
        private ReviewStatus status;
        private ReviewPriority priority;
        private String assignedTo;
        private String resolutionNotes;
    }

    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class FraudStatistics {
        private String vehicleId;
        private int totalIncidents = 0;
        private int resolvedIncidents = 0;
        private int maxSeverity = 0;
        private LocalDateTime lastIncidentTime;
        private LocalDateTime lastResolutionTime;
        private Map<FraudType, Integer> fraudTypeCounts = new HashMap<>();

        public FraudStatistics(String vehicleId) {
            this.vehicleId = vehicleId;
        }

        public void incrementTotalIncidents() {
            this.totalIncidents++;
        }

        public void incrementResolvedIncidents() {
            this.resolvedIncidents++;
        }

        public void updateLastIncidentTime(LocalDateTime time) {
            this.lastIncidentTime = time;
        }

        public void updateLastResolutionTime(LocalDateTime time) {
            this.lastResolutionTime = time;
        }

        public void updateMaxSeverity(int severity) {
            this.maxSeverity = Math.max(this.maxSeverity, severity);
        }

        public void incrementFraudTypeCount(FraudType fraudType) {
            fraudTypeCounts.merge(fraudType, 1, Integer::sum);
        }
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class AuditEntry {
        private UUID id;
        private String action;
        private String vehicleId;
        private String description;
        private LocalDateTime timestamp;
        private String performedBy;
        private Map<String, Object> metadata;
    }

    public enum ReviewStatus {
        PENDING, IN_PROGRESS, RESOLVED, ESCALATED
    }

    public enum ReviewPriority {
        LOW, MEDIUM, HIGH, CRITICAL
    }
}