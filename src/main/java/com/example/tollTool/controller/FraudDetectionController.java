package com.example.tollTool.controller;

import com.example.tollTool.dto.FraudAnalysisResult;
import com.example.tollTool.entity.FraudAlert;
import com.example.tollTool.entity.FraudType;
import com.example.tollTool.repository.FraudAlertRepository;
import com.example.tollTool.service.FraudDetectionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST controller for fraud detection and management operations.
 * Provides endpoints for viewing fraud alerts and managing suspicious vehicles.
 */
@RestController
@RequestMapping("/api/fraud")
@RequiredArgsConstructor
@Slf4j
public class FraudDetectionController {

    private final FraudDetectionService fraudDetectionService;
    private final FraudAlertRepository fraudAlertRepository;

    /**
     * Get fraud alerts for a specific vehicle
     */
    @GetMapping("/alerts/vehicle/{vehicleId}")
    public ResponseEntity<Page<FraudAlert>> getFraudAlertsByVehicle(
            @PathVariable String vehicleId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        
        log.info("Retrieving fraud alerts for vehicle: {}", vehicleId);
        
        Pageable pageable = PageRequest.of(page, size);
        Page<FraudAlert> alerts = fraudAlertRepository.findByVehicleIdOrderByDetectedAtDesc(vehicleId, pageable);
        
        return ResponseEntity.ok(alerts);
    }

    /**
     * Get all unresolved fraud alerts
     */
    @GetMapping("/alerts/unresolved")
    public ResponseEntity<Page<FraudAlert>> getUnresolvedFraudAlerts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        
        log.info("Retrieving unresolved fraud alerts");
        
        Pageable pageable = PageRequest.of(page, size);
        Page<FraudAlert> alerts = fraudAlertRepository.findByResolvedFalseOrderByDetectedAtDesc(pageable);
        
        return ResponseEntity.ok(alerts);
    }

    /**
     * Get high severity fraud alerts
     */
    @GetMapping("/alerts/high-severity")
    public ResponseEntity<Page<FraudAlert>> getHighSeverityFraudAlerts(
            @RequestParam(defaultValue = "8") int minSeverity,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        
        log.info("Retrieving high severity fraud alerts (severity >= {})", minSeverity);
        
        Pageable pageable = PageRequest.of(page, size);
        Page<FraudAlert> alerts = fraudAlertRepository.findBySeverityGreaterThanEqualOrderByDetectedAtDesc(minSeverity, pageable);
        
        return ResponseEntity.ok(alerts);
    }

    /**
     * Get fraud alerts by type within a time range
     */
    @GetMapping("/alerts/by-type")
    public ResponseEntity<List<FraudAlert>> getFraudAlertsByType(
            @RequestParam FraudType fraudType,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        log.info("Retrieving fraud alerts by type: {} between {} and {}", fraudType, startTime, endTime);
        
        List<FraudAlert> alerts = fraudAlertRepository.findByFraudTypeAndDetectedAtBetweenOrderByDetectedAtDesc(
                fraudType, startTime, endTime);
        
        return ResponseEntity.ok(alerts);
    }

    /**
     * Get fraud statistics by type for a time period
     */
    @GetMapping("/statistics")
    public ResponseEntity<Map<String, Object>> getFraudStatistics(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        log.info("Retrieving fraud statistics between {} and {}", startTime, endTime);
        
        List<Object[]> stats = fraudAlertRepository.getFraudStatisticsByType(startTime, endTime);
        
        Map<String, Object> result = Map.of(
            "period", Map.of("start", startTime, "end", endTime),
            "fraudTypeStats", stats.stream()
                .map(row -> Map.of("fraudType", row[0], "count", row[1]))
                .toList(),
            "totalAlerts", stats.stream().mapToLong(row -> (Long) row[1]).sum()
        );
        
        return ResponseEntity.ok(result);
    }

    /**
     * Flag a vehicle as suspicious
     */
    @PostMapping("/flag-vehicle")
    public ResponseEntity<String> flagSuspiciousVehicle(
            @RequestParam String vehicleId,
            @RequestParam FraudType fraudType,
            @RequestParam(required = false) String reason) {
        
        log.info("Flagging vehicle as suspicious: vehicleId={}, fraudType={}, reason={}", 
                vehicleId, fraudType, reason);
        
        try {
            fraudDetectionService.flagSuspiciousVehicle(vehicleId, fraudType);
            return ResponseEntity.ok("Vehicle flagged successfully");
        } catch (Exception e) {
            log.error("Error flagging vehicle: {}", vehicleId, e);
            return ResponseEntity.internalServerError().body("Error flagging vehicle: " + e.getMessage());
        }
    }

    /**
     * Resolve a fraud alert
     */
    @PutMapping("/alerts/{alertId}/resolve")
    public ResponseEntity<String> resolveFraudAlert(
            @PathVariable UUID alertId,
            @RequestParam String resolvedBy,
            @RequestParam(required = false) String resolutionNotes) {
        
        log.info("Resolving fraud alert: alertId={}, resolvedBy={}", alertId, resolvedBy);
        
        return fraudAlertRepository.findById(alertId)
            .map(alert -> {
                alert.resolve(resolvedBy, resolutionNotes);
                fraudAlertRepository.save(alert);
                return ResponseEntity.ok("Fraud alert resolved successfully");
            })
            .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Get critical unresolved fraud alerts
     */
    @GetMapping("/alerts/critical")
    public ResponseEntity<List<FraudAlert>> getCriticalUnresolvedAlerts() {
        log.info("Retrieving critical unresolved fraud alerts");
        
        List<FraudAlert> criticalAlerts = fraudAlertRepository.findCriticalUnresolvedAlerts();
        return ResponseEntity.ok(criticalAlerts);
    }

    /**
     * Check if a vehicle has recent fraud alerts
     */
    @GetMapping("/vehicle/{vehicleId}/recent-alerts")
    public ResponseEntity<Map<String, Object>> checkRecentFraudAlerts(
            @PathVariable String vehicleId,
            @RequestParam(defaultValue = "24") int hours) {
        
        log.info("Checking recent fraud alerts for vehicle: {} (last {} hours)", vehicleId, hours);
        
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        boolean hasRecentAlerts = fraudAlertRepository.hasRecentFraudAlerts(vehicleId, since);
        
        List<FraudAlert> recentAlerts = fraudAlertRepository.findRecentAlertsByVehicleId(vehicleId, since);
        
        Map<String, Object> result = Map.of(
            "vehicleId", vehicleId,
            "hasRecentAlerts", hasRecentAlerts,
            "alertCount", recentAlerts.size(),
            "recentAlerts", recentAlerts,
            "checkPeriodHours", hours
        );
        
        return ResponseEntity.ok(result);
    }

    /**
     * Get fraud alert count for a vehicle within a time range
     */
    @GetMapping("/vehicle/{vehicleId}/alert-count")
    public ResponseEntity<Map<String, Object>> getFraudAlertCount(
            @PathVariable String vehicleId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        log.info("Getting fraud alert count for vehicle: {} between {} and {}", vehicleId, startTime, endTime);
        
        Long alertCount = fraudAlertRepository.countByVehicleIdAndTimeRange(vehicleId, startTime, endTime);
        
        Map<String, Object> result = Map.of(
            "vehicleId", vehicleId,
            "alertCount", alertCount,
            "period", Map.of("start", startTime, "end", endTime)
        );
        
        return ResponseEntity.ok(result);
    }
}