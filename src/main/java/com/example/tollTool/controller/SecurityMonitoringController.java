package com.example.tollTool.controller;

import com.example.tollTool.service.SecurityAlertingService;
import com.example.tollTool.service.SecurityLoggingService;
import com.example.tollTool.service.SecurityMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map;

/**
 * Controller for security monitoring and metrics endpoints.
 * Provides access to security metrics, alerts, and monitoring data.
 */
@RestController
@RequestMapping("/api/security/monitoring")
@RequiredArgsConstructor
@Slf4j
public class SecurityMonitoringController {

    private final SecurityMetricsService securityMetricsService;
    private final SecurityAlertingService securityAlertingService;
    private final SecurityLoggingService securityLoggingService;

    /**
     * Gets comprehensive security metrics summary.
     * 
     * @return Security metrics summary
     */
    @GetMapping("/metrics")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SecurityMetricsService.SecurityMetricsSummary> getSecurityMetrics() {
        try {
            SecurityMetricsService.SecurityMetricsSummary metrics = securityMetricsService.getSecurityMetricsSummary();
            return ResponseEntity.ok(metrics);
        } catch (Exception e) {
            log.error("Error retrieving security metrics", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Gets authentication metrics.
     * 
     * @return Authentication metrics
     */
    @GetMapping("/metrics/authentication")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getAuthenticationMetrics() {
        try {
            SecurityMetricsService.SecurityMetricsSummary metrics = securityMetricsService.getSecurityMetricsSummary();
            
            Map<String, Object> authMetrics = new HashMap<>();
            authMetrics.put("successCount", metrics.getAuthenticationSuccessCount());
            authMetrics.put("failureCount", metrics.getAuthenticationFailureCount());
            authMetrics.put("successRate", metrics.getAuthenticationSuccessRate());
            authMetrics.put("failureRate", metrics.getAuthenticationFailureRate());
            authMetrics.put("activeSessionCount", metrics.getActiveSessionCount());
            authMetrics.put("lastUpdated", metrics.getLastUpdated());
            
            return ResponseEntity.ok(authMetrics);
        } catch (Exception e) {
            log.error("Error retrieving authentication metrics", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Gets authorization metrics.
     * 
     * @return Authorization metrics
     */
    @GetMapping("/metrics/authorization")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getAuthorizationMetrics() {
        try {
            SecurityMetricsService.SecurityMetricsSummary metrics = securityMetricsService.getSecurityMetricsSummary();
            
            Map<String, Object> authzMetrics = new HashMap<>();
            authzMetrics.put("successCount", metrics.getAuthorizationSuccessCount());
            authzMetrics.put("failureCount", metrics.getAuthorizationFailureCount());
            authzMetrics.put("endpointDenials", securityMetricsService.getEndpointDenialStatistics());
            authzMetrics.put("lastUpdated", metrics.getLastUpdated());
            
            return ResponseEntity.ok(authzMetrics);
        } catch (Exception e) {
            log.error("Error retrieving authorization metrics", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Gets JWT validation metrics.
     * 
     * @return JWT validation metrics
     */
    @GetMapping("/metrics/jwt")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getJwtMetrics() {
        try {
            SecurityMetricsService.SecurityMetricsSummary metrics = securityMetricsService.getSecurityMetricsSummary();
            
            Map<String, Object> jwtMetrics = new HashMap<>();
            jwtMetrics.put("validationSuccessCount", metrics.getJwtValidationSuccessCount());
            jwtMetrics.put("validationFailureCount", metrics.getJwtValidationFailureCount());
            jwtMetrics.put("lastUpdated", metrics.getLastUpdated());
            
            return ResponseEntity.ok(jwtMetrics);
        } catch (Exception e) {
            log.error("Error retrieving JWT metrics", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Gets security event metrics.
     * 
     * @return Security event metrics
     */
    @GetMapping("/metrics/events")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getSecurityEventMetrics() {
        try {
            SecurityMetricsService.SecurityMetricsSummary metrics = securityMetricsService.getSecurityMetricsSummary();
            
            Map<String, Object> eventMetrics = new HashMap<>();
            eventMetrics.put("totalEvents", metrics.getSecurityEventCount());
            eventMetrics.put("suspiciousActivityCount", metrics.getSuspiciousActivityCount());
            eventMetrics.put("bruteForceAttempts", metrics.getBruteForceAttemptCount());
            eventMetrics.put("rateLimitViolations", metrics.getRateLimitViolationCount());
            eventMetrics.put("suspiciousIpCount", metrics.getSuspiciousIpCount());
            eventMetrics.put("ipStatistics", securityMetricsService.getIpAddressStatistics());
            eventMetrics.put("lastUpdated", metrics.getLastUpdated());
            
            return ResponseEntity.ok(eventMetrics);
        } catch (Exception e) {
            log.error("Error retrieving security event metrics", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Gets recent security alerts.
     * 
     * @param hours Number of hours to look back (default: 24)
     * @return List of recent security alerts
     */
    @GetMapping("/alerts")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<SecurityAlertingService.SecurityAlert>> getRecentAlerts(
            @RequestParam(defaultValue = "24") int hours) {
        try {
            List<SecurityAlertingService.SecurityAlert> alerts = securityAlertingService.getRecentAlerts(hours);
            return ResponseEntity.ok(alerts);
        } catch (Exception e) {
            log.error("Error retrieving security alerts", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Gets current alert levels.
     * 
     * @return Map of alert keys to current levels
     */
    @GetMapping("/alerts/levels")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, SecurityAlertingService.AlertLevel>> getCurrentAlertLevels() {
        try {
            Map<String, SecurityAlertingService.AlertLevel> levels = securityAlertingService.getCurrentAlertLevels();
            return ResponseEntity.ok(levels);
        } catch (Exception e) {
            log.error("Error retrieving current alert levels", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Gets alert statistics.
     * 
     * @return Alert statistics
     */
    @GetMapping("/alerts/statistics")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getAlertStatistics() {
        try {
            Map<String, Object> stats = securityAlertingService.getAlertStatistics();
            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            log.error("Error retrieving alert statistics", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Gets security log statistics.
     * 
     * @return Security log statistics
     */
    @GetMapping("/logs/statistics")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Long>> getLogStatistics() {
        try {
            Map<String, Long> stats = securityLoggingService.getLogStatistics();
            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            log.error("Error retrieving log statistics", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Gets recent security log entries.
     * 
     * @param eventType Event type to filter by (optional)
     * @param limit Maximum number of entries to return (default: 100)
     * @return List of recent log entries
     */
    @GetMapping("/logs/recent")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<SecurityLoggingService.SecurityLogEntry>> getRecentLogEntries(
            @RequestParam(required = false) String eventType,
            @RequestParam(defaultValue = "100") int limit) {
        try {
            List<SecurityLoggingService.SecurityLogEntry> entries = 
                securityLoggingService.getRecentLogEntries(eventType, limit);
            return ResponseEntity.ok(entries);
        } catch (Exception e) {
            log.error("Error retrieving recent log entries", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Gets security dashboard data.
     * 
     * @return Comprehensive security dashboard data
     */
    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getSecurityDashboard() {
        try {
            Map<String, Object> dashboard = new HashMap<>();
            
            // Get metrics summary
            SecurityMetricsService.SecurityMetricsSummary metrics = securityMetricsService.getSecurityMetricsSummary();
            dashboard.put("metrics", metrics);
            
            // Get recent alerts
            List<SecurityAlertingService.SecurityAlert> recentAlerts = securityAlertingService.getRecentAlerts(24);
            dashboard.put("recentAlerts", recentAlerts);
            
            // Get current alert levels
            Map<String, SecurityAlertingService.AlertLevel> alertLevels = securityAlertingService.getCurrentAlertLevels();
            dashboard.put("currentAlertLevels", alertLevels);
            
            // Get endpoint denial statistics
            Map<String, Long> endpointDenials = securityMetricsService.getEndpointDenialStatistics();
            dashboard.put("endpointDenials", endpointDenials);
            
            // Get IP address statistics
            Map<String, Long> ipStatistics = securityMetricsService.getIpAddressStatistics();
            dashboard.put("ipStatistics", ipStatistics);
            
            // Get log statistics
            Map<String, Long> logStats = securityLoggingService.getLogStatistics();
            dashboard.put("logStatistics", logStats);
            
            return ResponseEntity.ok(dashboard);
        } catch (Exception e) {
            log.error("Error retrieving security dashboard data", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Resets security metrics (for testing purposes).
     * 
     * @return Success message
     */
    @PostMapping("/metrics/reset")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> resetMetrics() {
        try {
            securityMetricsService.resetMetrics();
            
            Map<String, String> response = new HashMap<>();
            response.put("message", "Security metrics have been reset");
            response.put("status", "success");
            
            log.info("Security metrics reset by admin user");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error resetting security metrics", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Gets security monitoring health status.
     * 
     * @return Health status
     */
    @GetMapping("/health")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getMonitoringHealth() {
        try {
            Map<String, Object> health = new HashMap<>();
            
            // Check if metrics are being collected
            SecurityMetricsService.SecurityMetricsSummary metrics = securityMetricsService.getSecurityMetricsSummary();
            boolean metricsHealthy = metrics.getLastUpdated() != null;
            
            // Check if alerts are working
            Map<String, SecurityAlertingService.AlertLevel> alertLevels = securityAlertingService.getCurrentAlertLevels();
            boolean alertsHealthy = alertLevels != null;
            
            // Check if logging is working
            Map<String, Long> logStats = securityLoggingService.getLogStatistics();
            boolean loggingHealthy = logStats != null;
            
            health.put("metricsHealthy", metricsHealthy);
            health.put("alertsHealthy", alertsHealthy);
            health.put("loggingHealthy", loggingHealthy);
            health.put("overallHealthy", metricsHealthy && alertsHealthy && loggingHealthy);
            health.put("lastChecked", java.time.LocalDateTime.now());
            
            return ResponseEntity.ok(health);
        } catch (Exception e) {
            log.error("Error checking monitoring health", e);
            return ResponseEntity.internalServerError().build();
        }
    }
}