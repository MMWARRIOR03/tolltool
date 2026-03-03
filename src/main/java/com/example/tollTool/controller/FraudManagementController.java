package com.example.tollTool.controller;

import com.example.tollTool.entity.FraudAlert;
import com.example.tollTool.service.FraudReportingService;
import com.example.tollTool.service.FraudEventPublisher;
import com.example.tollTool.repository.FraudAlertRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * REST controller for fraud management and manual review workflows.
 * Provides endpoints for administrators to review and resolve fraud alerts.
 */
@RestController
@RequestMapping("/api/fraud-management")
@RequiredArgsConstructor
@Slf4j
public class FraudManagementController {

    private final FraudReportingService fraudReportingService;
    private final FraudEventPublisher fraudEventPublisher;
    private final FraudAlertRepository fraudAlertRepository;

    /**
     * Get pending manual review cases
     * @param page page number (default: 0)
     * @param size page size (default: 20)
     * @param sort sort field (default: createdAt)
     * @param direction sort direction (default: desc)
     * @return page of pending review cases
     */
    @GetMapping("/review-cases")
    public ResponseEntity<Page<FraudReportingService.ManualReviewCase>> getPendingReviewCases(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sort,
            @RequestParam(defaultValue = "desc") String direction) {
        
        log.info("Getting pending review cases: page={}, size={}", page, size);

        Sort.Direction sortDirection = "desc".equalsIgnoreCase(direction) ? 
            Sort.Direction.DESC : Sort.Direction.ASC;
        Pageable pageable = PageRequest.of(page, size, Sort.by(sortDirection, sort));

        Page<FraudReportingService.ManualReviewCase> reviewCases = 
            fraudReportingService.getPendingReviewCases(pageable);

        return ResponseEntity.ok(reviewCases);
    }

    /**
     * Get fraud alerts requiring manual review
     * @param page page number (default: 0)
     * @param size page size (default: 20)
     * @return page of fraud alerts
     */
    @GetMapping("/alerts")
    public ResponseEntity<Page<FraudAlert>> getFraudAlertsForReview(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        
        log.info("Getting fraud alerts for review: page={}, size={}", page, size);

        Pageable pageable = PageRequest.of(page, size, 
            Sort.by(Sort.Direction.DESC, "detectedAt"));

        Page<FraudAlert> alerts = fraudReportingService.getFraudAlertsForReview(pageable);

        return ResponseEntity.ok(alerts);
    }

    /**
     * Resolve a fraud alert
     * @param alertId the alert ID to resolve
     * @param request the resolution request
     * @return success response
     */
    @PostMapping("/alerts/{alertId}/resolve")
    public ResponseEntity<Map<String, String>> resolveFraudAlert(
            @PathVariable UUID alertId,
            @RequestBody ResolveFraudRequest request) {
        
        log.info("Resolving fraud alert: alertId={}, resolvedBy={}", alertId, request.getResolvedBy());

        try {
            Optional<FraudAlert> alertOpt = fraudAlertRepository.findById(alertId);
            if (alertOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }

            FraudAlert alert = alertOpt.get();
            if (alert.getResolved()) {
                return ResponseEntity.badRequest()
                    .body(Map.of("error", "Alert is already resolved"));
            }

            // Resolve the alert
            alert.resolve(request.getResolvedBy(), request.getResolutionNotes());
            fraudAlertRepository.save(alert);

            // Publish fraud resolved event
            fraudEventPublisher.publishFraudResolvedEvent(
                alertId, alert.getVehicleId(), request.getResolvedBy(),
                request.getResolutionNotes(), request.getResolutionAction());

            log.info("Fraud alert resolved successfully: alertId={}", alertId);

            return ResponseEntity.ok(Map.of(
                "message", "Fraud alert resolved successfully",
                "alertId", alertId.toString()
            ));

        } catch (Exception e) {
            log.error("Failed to resolve fraud alert: alertId={}", alertId, e);
            return ResponseEntity.internalServerError()
                .body(Map.of("error", "Failed to resolve fraud alert: " + e.getMessage()));
        }
    }

    /**
     * Get fraud statistics summary
     * @return fraud statistics summary
     */
    @GetMapping("/statistics")
    public ResponseEntity<Map<String, Object>> getFraudStatistics() {
        log.info("Getting fraud statistics summary");

        Map<String, Object> statistics = fraudReportingService.getFraudStatisticsSummary();
        return ResponseEntity.ok(statistics);
    }

    /**
     * Get fraud statistics for a specific vehicle
     * @param vehicleId the vehicle ID
     * @return fraud statistics for the vehicle
     */
    @GetMapping("/statistics/{vehicleId}")
    public ResponseEntity<FraudReportingService.FraudStatistics> getVehicleFraudStatistics(
            @PathVariable String vehicleId) {
        
        log.info("Getting fraud statistics for vehicle: vehicleId={}", vehicleId);

        FraudReportingService.FraudStatistics statistics = 
            fraudReportingService.getFraudStatistics(vehicleId);

        if (statistics == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(statistics);
    }

    /**
     * Get audit trail entries
     * @param vehicleId optional vehicle ID filter
     * @param page page number (default: 0)
     * @param size page size (default: 50)
     * @return page of audit entries
     */
    @GetMapping("/audit-trail")
    public ResponseEntity<Page<FraudReportingService.AuditEntry>> getAuditTrail(
            @RequestParam(required = false) String vehicleId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        
        log.info("Getting audit trail: vehicleId={}, page={}, size={}", vehicleId, page, size);

        Pageable pageable = PageRequest.of(page, size, 
            Sort.by(Sort.Direction.DESC, "timestamp"));

        Page<FraudReportingService.AuditEntry> auditEntries = 
            fraudReportingService.getAuditTrail(vehicleId, pageable);

        return ResponseEntity.ok(auditEntries);
    }

    /**
     * Get unresolved fraud alerts count
     * @return count of unresolved alerts
     */
    @GetMapping("/alerts/count/unresolved")
    public ResponseEntity<Map<String, Long>> getUnresolvedAlertsCount() {
        log.info("Getting unresolved fraud alerts count");

        long count = fraudAlertRepository.countByResolvedFalse();
        return ResponseEntity.ok(Map.of("unresolvedCount", count));
    }

    /**
     * Get high-severity fraud alerts count
     * @return count of high-severity alerts
     */
    @GetMapping("/alerts/count/high-severity")
    public ResponseEntity<Map<String, Long>> getHighSeverityAlertsCount() {
        log.info("Getting high-severity fraud alerts count");

        long count = fraudAlertRepository.countByResolvedFalseAndSeverityGreaterThanEqual(8);
        return ResponseEntity.ok(Map.of("highSeverityCount", count));
    }

    // Request DTOs

    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class ResolveFraudRequest {
        private String resolvedBy;
        private String resolutionNotes;
        private String resolutionAction;
    }
}