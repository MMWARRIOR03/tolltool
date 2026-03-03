package com.example.tollTool.service;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.search.Search;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service for monitoring metrics and generating alerts based on thresholds
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AlertingService {

    private final MeterRegistry meterRegistry;
    private final NotificationService notificationService;
    
    @Value("${app.monitoring.performance.alert-thresholds.system-health:80}")
    private double systemHealthThreshold;
    
    @Value("${app.monitoring.performance.alert-thresholds.gps-accuracy:20}")
    private double gpsAccuracyThreshold;
    
    @Value("${app.monitoring.performance.alert-thresholds.memory-usage:85}")
    private double memoryUsageThreshold;
    
    @Value("${app.monitoring.performance.alert-thresholds.response-time:5000}")
    private double responseTimeThreshold;
    
    // Track alert states to prevent spam
    private final Map<String, LocalDateTime> lastAlertTimes = new ConcurrentHashMap<>();
    private final Map<String, AlertSeverity> currentAlertStates = new ConcurrentHashMap<>();
    
    // Alert cooldown period (5 minutes)
    private static final long ALERT_COOLDOWN_MINUTES = 5;

    /**
     * Scheduled task to check metrics and generate alerts
     */
    @Scheduled(fixedRate = 30000) // Every 30 seconds
    public void checkMetricsAndGenerateAlerts() {
        log.debug("Checking metrics for alert conditions");
        
        try {
            checkSystemHealthAlerts();
            checkGpsAccuracyAlerts();
            checkMemoryUsageAlerts();
            checkResponseTimeAlerts();
            checkFraudDetectionAlerts();
            checkPaymentFailureAlerts();
            checkDatabasePerformanceAlerts();
        } catch (Exception e) {
            log.error("Error checking metrics for alerts", e);
        }
    }

    private void checkSystemHealthAlerts() {
        Search.in(meterRegistry)
                .name("system.health.score")
                .meters()
                .forEach(meter -> {
                    double healthScore = meter.measure().iterator().next().getValue();
                    
                    if (healthScore < 50) {
                        generateAlert("SYSTEM_HEALTH_CRITICAL", 
                                AlertSeverity.CRITICAL,
                                "System health score is critically low: " + healthScore + "%");
                    } else if (healthScore < systemHealthThreshold) {
                        generateAlert("SYSTEM_HEALTH_WARNING", 
                                AlertSeverity.WARNING,
                                "System health score is below threshold: " + healthScore + "%");
                    } else {
                        clearAlert("SYSTEM_HEALTH_CRITICAL");
                        clearAlert("SYSTEM_HEALTH_WARNING");
                    }
                });
    }

    private void checkGpsAccuracyAlerts() {
        Search.in(meterRegistry)
                .name("gps.accuracy.current")
                .meters()
                .forEach(meter -> {
                    double accuracy = meter.measure().iterator().next().getValue();
                    
                    if (accuracy > 50) {
                        generateAlert("GPS_ACCURACY_CRITICAL", 
                                AlertSeverity.CRITICAL,
                                "GPS accuracy is critically poor: " + accuracy + " meters");
                    } else if (accuracy > gpsAccuracyThreshold) {
                        generateAlert("GPS_ACCURACY_WARNING", 
                                AlertSeverity.WARNING,
                                "GPS accuracy is below threshold: " + accuracy + " meters");
                    } else {
                        clearAlert("GPS_ACCURACY_CRITICAL");
                        clearAlert("GPS_ACCURACY_WARNING");
                    }
                });
    }

    private void checkMemoryUsageAlerts() {
        Runtime runtime = Runtime.getRuntime();
        double memoryUsage = (double) (runtime.totalMemory() - runtime.freeMemory()) / runtime.totalMemory() * 100;
        
        if (memoryUsage > 95) {
            generateAlert("MEMORY_USAGE_CRITICAL", 
                    AlertSeverity.CRITICAL,
                    "Memory usage is critically high: " + String.format("%.1f", memoryUsage) + "%");
        } else if (memoryUsage > memoryUsageThreshold) {
            generateAlert("MEMORY_USAGE_WARNING", 
                    AlertSeverity.WARNING,
                    "Memory usage is above threshold: " + String.format("%.1f", memoryUsage) + "%");
        } else {
            clearAlert("MEMORY_USAGE_CRITICAL");
            clearAlert("MEMORY_USAGE_WARNING");
        }
    }

    private void checkResponseTimeAlerts() {
        // Check toll processing response times
        Search.in(meterRegistry)
                .name("toll.processing.duration")
                .meters()
                .forEach(meter -> {
                    meter.measure().forEach(measurement -> {
                        if (measurement.getStatistic().name().equals("MEAN")) {
                            double meanTime = measurement.getValue() * 1000; // Convert to milliseconds
                            
                            if (meanTime > responseTimeThreshold * 2) {
                                generateAlert("TOLL_PROCESSING_SLOW_CRITICAL", 
                                        AlertSeverity.CRITICAL,
                                        "Toll processing response time is critically slow: " + 
                                        String.format("%.0f", meanTime) + "ms");
                            } else if (meanTime > responseTimeThreshold) {
                                generateAlert("TOLL_PROCESSING_SLOW_WARNING", 
                                        AlertSeverity.WARNING,
                                        "Toll processing response time is slow: " + 
                                        String.format("%.0f", meanTime) + "ms");
                            } else {
                                clearAlert("TOLL_PROCESSING_SLOW_CRITICAL");
                                clearAlert("TOLL_PROCESSING_SLOW_WARNING");
                            }
                        }
                    });
                });
    }

    private void checkFraudDetectionAlerts() {
        // Check fraud detection accuracy
        Search.in(meterRegistry)
                .name("fraud.detection.accuracy")
                .meters()
                .forEach(meter -> {
                    double accuracy = meter.measure().iterator().next().getValue();
                    
                    if (accuracy < 70) {
                        generateAlert("FRAUD_DETECTION_ACCURACY_LOW", 
                                AlertSeverity.WARNING,
                                "Fraud detection accuracy is low: " + String.format("%.1f", accuracy) + "%");
                    } else {
                        clearAlert("FRAUD_DETECTION_ACCURACY_LOW");
                    }
                });
        
        // Check for high fraud detection rate
        Search.in(meterRegistry)
                .name("fraud.detected.total")
                .meters()
                .forEach(meter -> {
                    double fraudCount = meter.measure().iterator().next().getValue();
                    
                    // This is a simplified check - in reality, you'd compare against historical averages
                    if (fraudCount > 100) { // Threshold for demonstration
                        generateAlert("HIGH_FRAUD_ACTIVITY", 
                                AlertSeverity.WARNING,
                                "High fraud activity detected: " + fraudCount + " cases");
                    }
                });
    }

    private void checkPaymentFailureAlerts() {
        Search.in(meterRegistry)
                .name("payment.failures.total")
                .meters()
                .forEach(meter -> {
                    double failureCount = meter.measure().iterator().next().getValue();
                    
                    // This is a simplified check - in reality, you'd compare against success rate
                    if (failureCount > 50) { // Threshold for demonstration
                        generateAlert("HIGH_PAYMENT_FAILURES", 
                                AlertSeverity.WARNING,
                                "High payment failure rate detected: " + failureCount + " failures");
                    }
                });
    }

    private void checkDatabasePerformanceAlerts() {
        Search.in(meterRegistry)
                .name("database.query.duration")
                .meters()
                .forEach(meter -> {
                    meter.measure().forEach(measurement -> {
                        if (measurement.getStatistic().name().equals("MEAN")) {
                            double meanTime = measurement.getValue() * 1000; // Convert to milliseconds
                            
                            if (meanTime > 1000) { // 1 second threshold
                                generateAlert("DATABASE_SLOW_QUERIES", 
                                        AlertSeverity.WARNING,
                                        "Database queries are slow: " + 
                                        String.format("%.0f", meanTime) + "ms average");
                            } else {
                                clearAlert("DATABASE_SLOW_QUERIES");
                            }
                        }
                    });
                });
    }

    private void generateAlert(String alertType, AlertSeverity severity, String message) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime lastAlertTime = lastAlertTimes.get(alertType);
        AlertSeverity currentSeverity = currentAlertStates.get(alertType);
        
        // Check if we should send this alert (cooldown period or severity change)
        boolean shouldSendAlert = lastAlertTime == null || 
                                 lastAlertTime.plusMinutes(ALERT_COOLDOWN_MINUTES).isBefore(now) ||
                                 (currentSeverity != null && currentSeverity != severity);
        
        if (shouldSendAlert) {
            log.warn("ALERT [{}] {}: {}", severity, alertType, message);
            
            // Send notification
            try {
                sendAlertNotification(alertType, severity, message);
            } catch (Exception e) {
                log.error("Failed to send alert notification", e);
            }
            
            lastAlertTimes.put(alertType, now);
            currentAlertStates.put(alertType, severity);
        }
    }

    private void clearAlert(String alertType) {
        if (currentAlertStates.containsKey(alertType)) {
            log.info("ALERT CLEARED: {}", alertType);
            currentAlertStates.remove(alertType);
            
            // Optionally send a "resolved" notification
            try {
                sendAlertResolvedNotification(alertType);
            } catch (Exception e) {
                log.error("Failed to send alert resolved notification", e);
            }
        }
    }

    private void sendAlertNotification(String alertType, AlertSeverity severity, String message) {
        // Create alert notification
        Map<String, Object> alertData = new HashMap<>();
        alertData.put("type", alertType);
        alertData.put("severity", severity.name());
        alertData.put("message", message);
        alertData.put("timestamp", LocalDateTime.now());
        alertData.put("system", "GPS Toll Collection System");
        
        // Send to notification service (this would typically send emails, SMS, etc.)
        log.info("Sending alert notification: {}", alertData);
        
        // In a real implementation, you would:
        // - Send email to administrators
        // - Send SMS for critical alerts
        // - Post to Slack/Teams channels
        // - Create tickets in monitoring systems
        // - Send push notifications to mobile apps
    }

    private void sendAlertResolvedNotification(String alertType) {
        Map<String, Object> resolvedData = new HashMap<>();
        resolvedData.put("type", alertType);
        resolvedData.put("status", "RESOLVED");
        resolvedData.put("timestamp", LocalDateTime.now());
        resolvedData.put("system", "GPS Toll Collection System");
        
        log.info("Sending alert resolved notification: {}", resolvedData);
    }

    /**
     * Get current active alerts
     */
    public List<ActiveAlert> getActiveAlerts() {
        List<ActiveAlert> activeAlerts = new ArrayList<>();
        
        currentAlertStates.forEach((alertType, severity) -> {
            LocalDateTime alertTime = lastAlertTimes.get(alertType);
            activeAlerts.add(new ActiveAlert(alertType, severity, alertTime));
        });
        
        return activeAlerts;
    }

    /**
     * Manually trigger an alert check (for testing)
     */
    public void triggerAlertCheck() {
        log.info("Manually triggering alert check");
        checkMetricsAndGenerateAlerts();
    }

    /**
     * Alert severity levels
     */
    public enum AlertSeverity {
        INFO, WARNING, CRITICAL
    }

    /**
     * Active alert data class
     */
    public static class ActiveAlert {
        private final String type;
        private final AlertSeverity severity;
        private final LocalDateTime timestamp;

        public ActiveAlert(String type, AlertSeverity severity, LocalDateTime timestamp) {
            this.type = type;
            this.severity = severity;
            this.timestamp = timestamp;
        }

        public String getType() { return type; }
        public AlertSeverity getSeverity() { return severity; }
        public LocalDateTime getTimestamp() { return timestamp; }
    }
}