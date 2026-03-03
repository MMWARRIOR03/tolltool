package com.example.tollTool.controller;

import com.example.tollTool.service.MetricsService;
import com.example.tollTool.service.PerformanceMonitoringService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.search.Search;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Controller for exposing metrics and performance monitoring endpoints
 */
@RestController
@RequestMapping("/api/metrics")
@RequiredArgsConstructor
@Slf4j
public class MetricsController {

    private final MetricsService metricsService;
    private final PerformanceMonitoringService performanceMonitoringService;
    private final MeterRegistry meterRegistry;

    /**
     * Get system performance summary
     */
    @GetMapping("/performance/summary")
    @PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
    public ResponseEntity<PerformanceMonitoringService.SystemPerformanceSummary> getPerformanceSummary() {
        log.debug("Fetching system performance summary");
        
        PerformanceMonitoringService.SystemPerformanceSummary summary = 
                performanceMonitoringService.getPerformanceSummary();
        
        return ResponseEntity.ok(summary);
    }

    /**
     * Get toll processing metrics
     */
    @GetMapping("/toll-processing")
    @PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
    public ResponseEntity<Map<String, Object>> getTollProcessingMetrics() {
        log.debug("Fetching toll processing metrics");
        
        Map<String, Object> metrics = new HashMap<>();
        
        // Get toll transaction metrics
        Search.in(meterRegistry)
                .name("toll.transactions.total")
                .meters()
                .forEach(meter -> {
                    String key = "toll_transactions_" + meter.getId().getTags().toString().replaceAll("[^a-zA-Z0-9_]", "_");
                    metrics.put(key, meter.measure().iterator().next().getValue());
                });
        
        // Get toll processing duration metrics
        Search.in(meterRegistry)
                .name("toll.processing.duration")
                .meters()
                .forEach(meter -> {
                    String key = "toll_processing_duration_" + meter.getId().getTags().toString().replaceAll("[^a-zA-Z0-9_]", "_");
                    metrics.put(key, meter.measure().iterator().next().getValue());
                });
        
        // Get toll amount distribution
        Search.in(meterRegistry)
                .name("toll.amount.distribution")
                .meters()
                .forEach(meter -> {
                    String key = "toll_amount_distribution_" + meter.getId().getTags().toString().replaceAll("[^a-zA-Z0-9_]", "_");
                    metrics.put(key, meter.measure().iterator().next().getValue());
                });
        
        return ResponseEntity.ok(metrics);
    }

    /**
     * Get GPS processing metrics
     */
    @GetMapping("/gps-processing")
    @PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
    public ResponseEntity<Map<String, Object>> getGpsProcessingMetrics() {
        log.debug("Fetching GPS processing metrics");
        
        Map<String, Object> metrics = new HashMap<>();
        
        // Get GPS data points metrics
        Search.in(meterRegistry)
                .name("gps.datapoints.total")
                .meters()
                .forEach(meter -> {
                    String key = "gps_datapoints_" + meter.getId().getTags().toString().replaceAll("[^a-zA-Z0-9_]", "_");
                    metrics.put(key, meter.measure().iterator().next().getValue());
                });
        
        // Get GPS accuracy metrics
        Search.in(meterRegistry)
                .name("gps.accuracy.current")
                .meters()
                .forEach(meter -> {
                    String key = "gps_accuracy_current";
                    metrics.put(key, meter.measure().iterator().next().getValue());
                });
        
        // Get GPS processing duration
        Search.in(meterRegistry)
                .name("gps.processing.duration")
                .meters()
                .forEach(meter -> {
                    String key = "gps_processing_duration_" + meter.getId().getTags().toString().replaceAll("[^a-zA-Z0-9_]", "_");
                    metrics.put(key, meter.measure().iterator().next().getValue());
                });
        
        // Get GPS validation errors
        Search.in(meterRegistry)
                .name("gps.validation.errors")
                .meters()
                .forEach(meter -> {
                    String key = "gps_validation_errors_" + meter.getId().getTags().toString().replaceAll("[^a-zA-Z0-9_]", "_");
                    metrics.put(key, meter.measure().iterator().next().getValue());
                });
        
        return ResponseEntity.ok(metrics);
    }

    /**
     * Get fraud detection metrics
     */
    @GetMapping("/fraud-detection")
    @PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
    public ResponseEntity<Map<String, Object>> getFraudDetectionMetrics() {
        log.debug("Fetching fraud detection metrics");
        
        Map<String, Object> metrics = new HashMap<>();
        
        // Get fraud detection metrics
        Search.in(meterRegistry)
                .name("fraud.detected.total")
                .meters()
                .forEach(meter -> {
                    String key = "fraud_detected_" + meter.getId().getTags().toString().replaceAll("[^a-zA-Z0-9_]", "_");
                    metrics.put(key, meter.measure().iterator().next().getValue());
                });
        
        // Get fraud detection accuracy
        Search.in(meterRegistry)
                .name("fraud.detection.accuracy")
                .meters()
                .forEach(meter -> {
                    String key = "fraud_detection_accuracy";
                    metrics.put(key, meter.measure().iterator().next().getValue());
                });
        
        // Get fraud detection duration
        Search.in(meterRegistry)
                .name("fraud.detection.duration")
                .meters()
                .forEach(meter -> {
                    String key = "fraud_detection_duration_" + meter.getId().getTags().toString().replaceAll("[^a-zA-Z0-9_]", "_");
                    metrics.put(key, meter.measure().iterator().next().getValue());
                });
        
        return ResponseEntity.ok(metrics);
    }

    /**
     * Get system health metrics
     */
    @GetMapping("/system-health")
    @PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
    public ResponseEntity<Map<String, Object>> getSystemHealthMetrics() {
        log.debug("Fetching system health metrics");
        
        Map<String, Object> metrics = new HashMap<>();
        
        // Get system health score
        Search.in(meterRegistry)
                .name("system.health.score")
                .meters()
                .forEach(meter -> {
                    metrics.put("system_health_score", meter.measure().iterator().next().getValue());
                });
        
        // Get active vehicles count
        Search.in(meterRegistry)
                .name("system.vehicles.active")
                .meters()
                .forEach(meter -> {
                    metrics.put("active_vehicles_count", meter.measure().iterator().next().getValue());
                });
        
        // Get payment failure metrics
        Search.in(meterRegistry)
                .name("payment.failures.total")
                .meters()
                .forEach(meter -> {
                    String key = "payment_failures_" + meter.getId().getTags().toString().replaceAll("[^a-zA-Z0-9_]", "_");
                    metrics.put(key, meter.measure().iterator().next().getValue());
                });
        
        return ResponseEntity.ok(metrics);
    }

    /**
     * Get all available metrics names
     */
    @GetMapping("/available")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<String>> getAvailableMetrics() {
        log.debug("Fetching available metrics names");
        
        List<String> metricNames = meterRegistry.getMeters().stream()
                .map(meter -> meter.getId().getName())
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(metricNames);
    }

    /**
     * Get specific metric by name
     */
    @GetMapping("/metric/{metricName}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
    public ResponseEntity<Map<String, Object>> getMetricByName(@PathVariable String metricName) {
        log.debug("Fetching metric: {}", metricName);
        
        Map<String, Object> result = new HashMap<>();
        
        Search.in(meterRegistry)
                .name(metricName)
                .meters()
                .forEach(meter -> {
                    Map<String, Object> meterData = new HashMap<>();
                    meterData.put("name", meter.getId().getName());
                    meterData.put("type", meter.getId().getType().name());
                    meterData.put("tags", meter.getId().getTags());
                    meterData.put("measurements", meter.measure());
                    
                    String key = meter.getId().getName() + "_" + meter.getId().getTags().toString().hashCode();
                    result.put(key, meterData);
                });
        
        if (result.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        
        return ResponseEntity.ok(result);
    }

    /**
     * Get dashboard data for performance monitoring
     */
    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
    public ResponseEntity<Map<String, Object>> getDashboardData() {
        log.debug("Fetching dashboard data");
        
        Map<String, Object> dashboard = new HashMap<>();
        
        // System overview
        PerformanceMonitoringService.SystemPerformanceSummary summary = 
                performanceMonitoringService.getPerformanceSummary();
        dashboard.put("system_summary", summary);
        
        // Key performance indicators
        Map<String, Double> kpis = new HashMap<>();
        
        // Get system health score
        Search.in(meterRegistry).name("system.health.score").meters()
                .forEach(meter -> kpis.put("health_score", meter.measure().iterator().next().getValue()));
        
        // Get active vehicles
        Search.in(meterRegistry).name("system.vehicles.active").meters()
                .forEach(meter -> kpis.put("active_vehicles", meter.measure().iterator().next().getValue()));
        
        // Get GPS accuracy
        Search.in(meterRegistry).name("gps.accuracy.current").meters()
                .forEach(meter -> kpis.put("gps_accuracy", meter.measure().iterator().next().getValue()));
        
        // Get fraud detection accuracy
        Search.in(meterRegistry).name("fraud.detection.accuracy").meters()
                .forEach(meter -> kpis.put("fraud_accuracy", meter.measure().iterator().next().getValue()));
        
        dashboard.put("kpis", kpis);
        
        // Recent alerts (this would typically come from an alerting service)
        List<Map<String, Object>> alerts = new ArrayList<>();
        
        // Check for system health issues
        Double healthScore = kpis.get("health_score");
        if (healthScore != null && healthScore < 80) {
            Map<String, Object> alert = new HashMap<>();
            alert.put("type", "SYSTEM_HEALTH");
            alert.put("severity", healthScore < 50 ? "CRITICAL" : "WARNING");
            alert.put("message", "System health score is " + healthScore + "%");
            alert.put("timestamp", System.currentTimeMillis());
            alerts.add(alert);
        }
        
        // Check for GPS accuracy issues
        Double gpsAccuracy = kpis.get("gps_accuracy");
        if (gpsAccuracy != null && gpsAccuracy > 20) {
            Map<String, Object> alert = new HashMap<>();
            alert.put("type", "GPS_ACCURACY");
            alert.put("severity", "WARNING");
            alert.put("message", "GPS accuracy is " + gpsAccuracy + " meters");
            alert.put("timestamp", System.currentTimeMillis());
            alerts.add(alert);
        }
        
        dashboard.put("alerts", alerts);
        
        return ResponseEntity.ok(dashboard);
    }

    /**
     * Reset specific metrics (for testing purposes)
     */
    @PostMapping("/reset/{metricName}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> resetMetric(@PathVariable String metricName) {
        log.info("Resetting metric: {}", metricName);
        
        try {
            // Note: Micrometer doesn't support resetting metrics directly
            // This would typically require restarting the application or 
            // implementing custom metric storage
            
            return ResponseEntity.ok("Metric reset request received for: " + metricName);
        } catch (Exception e) {
            log.error("Error resetting metric: {}", metricName, e);
            return ResponseEntity.internalServerError()
                    .body("Error resetting metric: " + e.getMessage());
        }
    }
}