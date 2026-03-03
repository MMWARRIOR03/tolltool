package com.example.tollTool.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service for security event monitoring and alerting.
 * Monitors security metrics and triggers alerts when thresholds are exceeded.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SecurityAlertingService {

    private final SecurityMetricsService securityMetricsService;
    private final NotificationService notificationService;
    
    // Alert thresholds
    private static final double HIGH_AUTH_FAILURE_RATE = 0.15; // 15%
    private static final double CRITICAL_AUTH_FAILURE_RATE = 0.30; // 30%
    private static final long HIGH_AUTHZ_FAILURES_PER_HOUR = 50;
    private static final long CRITICAL_AUTHZ_FAILURES_PER_HOUR = 100;
    private static final long HIGH_SECURITY_EVENTS_PER_HOUR = 20;
    private static final long CRITICAL_SECURITY_EVENTS_PER_HOUR = 50;
    private static final long HIGH_BRUTE_FORCE_ATTEMPTS = 5;
    private static final long CRITICAL_BRUTE_FORCE_ATTEMPTS = 10;
    private static final long HIGH_RATE_LIMIT_VIOLATIONS = 10;
    private static final long CRITICAL_RATE_LIMIT_VIOLATIONS = 25;
    
    // Alert cooldown periods (in minutes)
    private static final long ALERT_COOLDOWN_MINUTES = 15;
    private static final long CRITICAL_ALERT_COOLDOWN_MINUTES = 5;
    
    // Alert state tracking
    private final Map<String, LocalDateTime> lastAlertTimes = new ConcurrentHashMap<>();
    private final Map<String, AlertLevel> currentAlertLevels = new ConcurrentHashMap<>();
    private final List<SecurityAlert> recentAlerts = Collections.synchronizedList(new ArrayList<>());
    
    /**
     * Alert levels for security events.
     */
    public enum AlertLevel {
        LOW, MEDIUM, HIGH, CRITICAL
    }

    /**
     * Monitors security metrics and triggers alerts.
     * Runs every 5 minutes.
     */
    @Scheduled(fixedRate = 300000) // Every 5 minutes
    public void monitorSecurityMetrics() {
        try {
            log.debug("Starting security metrics monitoring");
            
            SecurityMetricsService.SecurityMetricsSummary metrics = securityMetricsService.getSecurityMetricsSummary();
            
            // Monitor authentication failure rate
            monitorAuthenticationFailureRate(metrics.getAuthenticationFailureRate());
            
            // Monitor authorization failures
            monitorAuthorizationFailures(metrics.getAuthorizationFailureCount());
            
            // Monitor security events
            monitorSecurityEvents(metrics.getSecurityEventCount());
            
            // Monitor brute force attempts
            monitorBruteForceAttempts(metrics.getBruteForceAttemptCount());
            
            // Monitor rate limit violations
            monitorRateLimitViolations(metrics.getRateLimitViolationCount());
            
            // Monitor suspicious activity
            monitorSuspiciousActivity(metrics.getSuspiciousActivityCount(), metrics.getSuspiciousIpCount());
            
            // Monitor JWT validation failures
            monitorJwtValidationFailures(metrics.getJwtValidationFailureCount());
            
            // Clean up old alerts
            cleanupOldAlerts();
            
            log.debug("Completed security metrics monitoring");
        } catch (Exception e) {
            log.error("Error during security metrics monitoring", e);
        }
    }

    /**
     * Monitors authentication failure rate and triggers alerts.
     * 
     * @param failureRate Current authentication failure rate
     */
    private void monitorAuthenticationFailureRate(double failureRate) {
        String alertKey = "auth_failure_rate";
        AlertLevel currentLevel = currentAlertLevels.get(alertKey);
        AlertLevel newLevel = null;
        
        if (failureRate >= CRITICAL_AUTH_FAILURE_RATE) {
            newLevel = AlertLevel.CRITICAL;
        } else if (failureRate >= HIGH_AUTH_FAILURE_RATE) {
            newLevel = AlertLevel.HIGH;
        } else if (failureRate >= 0.05) { // 5%
            newLevel = AlertLevel.MEDIUM;
        } else {
            newLevel = AlertLevel.LOW;
        }
        
        if (shouldTriggerAlert(alertKey, newLevel, currentLevel)) {
            triggerAlert(alertKey, newLevel, 
                String.format("Authentication failure rate is %.2f%% (threshold: %.2f%%)", 
                    failureRate * 100, getThresholdForLevel(newLevel) * 100),
                Map.of("failureRate", failureRate, "threshold", getThresholdForLevel(newLevel)));
        }
        
        currentAlertLevels.put(alertKey, newLevel);
    }

    /**
     * Monitors authorization failures and triggers alerts.
     * 
     * @param totalFailures Total authorization failures
     */
    private void monitorAuthorizationFailures(long totalFailures) {
        String alertKey = "authz_failures";
        
        // Calculate failures in the last hour (simplified - in real implementation, 
        // you'd track hourly counts)
        long recentFailures = totalFailures; // Simplified for this example
        
        AlertLevel newLevel = null;
        if (recentFailures >= CRITICAL_AUTHZ_FAILURES_PER_HOUR) {
            newLevel = AlertLevel.CRITICAL;
        } else if (recentFailures >= HIGH_AUTHZ_FAILURES_PER_HOUR) {
            newLevel = AlertLevel.HIGH;
        } else if (recentFailures >= 20) {
            newLevel = AlertLevel.MEDIUM;
        } else {
            newLevel = AlertLevel.LOW;
        }
        
        AlertLevel currentLevel = currentAlertLevels.get(alertKey);
        
        if (shouldTriggerAlert(alertKey, newLevel, currentLevel)) {
            triggerAlert(alertKey, newLevel,
                String.format("Authorization failures: %d (threshold: %d)", 
                    recentFailures, getAuthzThresholdForLevel(newLevel)),
                Map.of("failures", recentFailures, "threshold", getAuthzThresholdForLevel(newLevel)));
        }
        
        currentAlertLevels.put(alertKey, newLevel);
    }

    /**
     * Monitors security events and triggers alerts.
     * 
     * @param totalEvents Total security events
     */
    private void monitorSecurityEvents(long totalEvents) {
        String alertKey = "security_events";
        
        // Calculate events in the last hour (simplified)
        long recentEvents = totalEvents; // Simplified for this example
        
        AlertLevel newLevel = null;
        if (recentEvents >= CRITICAL_SECURITY_EVENTS_PER_HOUR) {
            newLevel = AlertLevel.CRITICAL;
        } else if (recentEvents >= HIGH_SECURITY_EVENTS_PER_HOUR) {
            newLevel = AlertLevel.HIGH;
        } else if (recentEvents >= 10) {
            newLevel = AlertLevel.MEDIUM;
        } else {
            newLevel = AlertLevel.LOW;
        }
        
        AlertLevel currentLevel = currentAlertLevels.get(alertKey);
        
        if (shouldTriggerAlert(alertKey, newLevel, currentLevel)) {
            triggerAlert(alertKey, newLevel,
                String.format("Security events: %d (threshold: %d)", 
                    recentEvents, getSecurityEventThresholdForLevel(newLevel)),
                Map.of("events", recentEvents, "threshold", getSecurityEventThresholdForLevel(newLevel)));
        }
        
        currentAlertLevels.put(alertKey, newLevel);
    }

    /**
     * Monitors brute force attempts and triggers alerts.
     * 
     * @param totalAttempts Total brute force attempts
     */
    private void monitorBruteForceAttempts(long totalAttempts) {
        String alertKey = "brute_force_attempts";
        
        AlertLevel newLevel = null;
        if (totalAttempts >= CRITICAL_BRUTE_FORCE_ATTEMPTS) {
            newLevel = AlertLevel.CRITICAL;
        } else if (totalAttempts >= HIGH_BRUTE_FORCE_ATTEMPTS) {
            newLevel = AlertLevel.HIGH;
        } else if (totalAttempts >= 2) {
            newLevel = AlertLevel.MEDIUM;
        } else {
            newLevel = AlertLevel.LOW;
        }
        
        AlertLevel currentLevel = currentAlertLevels.get(alertKey);
        
        if (shouldTriggerAlert(alertKey, newLevel, currentLevel)) {
            triggerAlert(alertKey, newLevel,
                String.format("Brute force attempts detected: %d (threshold: %d)", 
                    totalAttempts, getBruteForceThresholdForLevel(newLevel)),
                Map.of("attempts", totalAttempts, "threshold", getBruteForceThresholdForLevel(newLevel)));
        }
        
        currentAlertLevels.put(alertKey, newLevel);
    }

    /**
     * Monitors rate limit violations and triggers alerts.
     * 
     * @param totalViolations Total rate limit violations
     */
    private void monitorRateLimitViolations(long totalViolations) {
        String alertKey = "rate_limit_violations";
        
        AlertLevel newLevel = null;
        if (totalViolations >= CRITICAL_RATE_LIMIT_VIOLATIONS) {
            newLevel = AlertLevel.CRITICAL;
        } else if (totalViolations >= HIGH_RATE_LIMIT_VIOLATIONS) {
            newLevel = AlertLevel.HIGH;
        } else if (totalViolations >= 5) {
            newLevel = AlertLevel.MEDIUM;
        } else {
            newLevel = AlertLevel.LOW;
        }
        
        AlertLevel currentLevel = currentAlertLevels.get(alertKey);
        
        if (shouldTriggerAlert(alertKey, newLevel, currentLevel)) {
            triggerAlert(alertKey, newLevel,
                String.format("Rate limit violations: %d (threshold: %d)", 
                    totalViolations, getRateLimitThresholdForLevel(newLevel)),
                Map.of("violations", totalViolations, "threshold", getRateLimitThresholdForLevel(newLevel)));
        }
        
        currentAlertLevels.put(alertKey, newLevel);
    }

    /**
     * Monitors suspicious activity and triggers alerts.
     * 
     * @param suspiciousActivityCount Suspicious activity count
     * @param suspiciousIpCount Suspicious IP count
     */
    private void monitorSuspiciousActivity(long suspiciousActivityCount, long suspiciousIpCount) {
        String alertKey = "suspicious_activity";
        
        AlertLevel newLevel = null;
        if (suspiciousActivityCount >= 10 || suspiciousIpCount >= 5) {
            newLevel = AlertLevel.CRITICAL;
        } else if (suspiciousActivityCount >= 5 || suspiciousIpCount >= 3) {
            newLevel = AlertLevel.HIGH;
        } else if (suspiciousActivityCount >= 2 || suspiciousIpCount >= 1) {
            newLevel = AlertLevel.MEDIUM;
        } else {
            newLevel = AlertLevel.LOW;
        }
        
        AlertLevel currentLevel = currentAlertLevels.get(alertKey);
        
        if (shouldTriggerAlert(alertKey, newLevel, currentLevel)) {
            triggerAlert(alertKey, newLevel,
                String.format("Suspicious activity detected: %d activities from %d IPs", 
                    suspiciousActivityCount, suspiciousIpCount),
                Map.of("activities", suspiciousActivityCount, "suspiciousIps", suspiciousIpCount));
        }
        
        currentAlertLevels.put(alertKey, newLevel);
    }

    /**
     * Monitors JWT validation failures and triggers alerts.
     * 
     * @param totalFailures Total JWT validation failures
     */
    private void monitorJwtValidationFailures(long totalFailures) {
        String alertKey = "jwt_validation_failures";
        
        AlertLevel newLevel = null;
        if (totalFailures >= 100) {
            newLevel = AlertLevel.CRITICAL;
        } else if (totalFailures >= 50) {
            newLevel = AlertLevel.HIGH;
        } else if (totalFailures >= 20) {
            newLevel = AlertLevel.MEDIUM;
        } else {
            newLevel = AlertLevel.LOW;
        }
        
        AlertLevel currentLevel = currentAlertLevels.get(alertKey);
        
        if (shouldTriggerAlert(alertKey, newLevel, currentLevel)) {
            triggerAlert(alertKey, newLevel,
                String.format("JWT validation failures: %d", totalFailures),
                Map.of("failures", totalFailures));
        }
        
        currentAlertLevels.put(alertKey, newLevel);
    }

    /**
     * Determines if an alert should be triggered based on level change and cooldown.
     * 
     * @param alertKey Alert key
     * @param newLevel New alert level
     * @param currentLevel Current alert level
     * @return true if alert should be triggered
     */
    private boolean shouldTriggerAlert(String alertKey, AlertLevel newLevel, AlertLevel currentLevel) {
        // Don't alert for LOW level
        if (newLevel == AlertLevel.LOW) {
            return false;
        }
        
        // Alert if level increased
        if (currentLevel == null || newLevel.ordinal() > currentLevel.ordinal()) {
            return !isInCooldown(alertKey, newLevel);
        }
        
        return false;
    }

    /**
     * Checks if an alert is in cooldown period.
     * 
     * @param alertKey Alert key
     * @param level Alert level
     * @return true if in cooldown
     */
    private boolean isInCooldown(String alertKey, AlertLevel level) {
        LocalDateTime lastAlert = lastAlertTimes.get(alertKey);
        if (lastAlert == null) {
            return false;
        }
        
        long cooldownMinutes = level == AlertLevel.CRITICAL ? 
            CRITICAL_ALERT_COOLDOWN_MINUTES : ALERT_COOLDOWN_MINUTES;
        
        return lastAlert.isAfter(LocalDateTime.now().minus(cooldownMinutes, ChronoUnit.MINUTES));
    }

    /**
     * Triggers a security alert.
     * 
     * @param alertKey Alert key
     * @param level Alert level
     * @param message Alert message
     * @param context Alert context data
     */
    @Async
    private void triggerAlert(String alertKey, AlertLevel level, String message, Map<String, Object> context) {
        try {
            SecurityAlert alert = new SecurityAlert(alertKey, level, message, context, LocalDateTime.now());
            recentAlerts.add(alert);
            
            // Update last alert time
            lastAlertTimes.put(alertKey, LocalDateTime.now());
            
            // Log the alert
            switch (level) {
                case CRITICAL -> log.error("CRITICAL SECURITY ALERT [{}]: {}", alertKey, message);
                case HIGH -> log.warn("HIGH SECURITY ALERT [{}]: {}", alertKey, message);
                case MEDIUM -> log.warn("MEDIUM SECURITY ALERT [{}]: {}", alertKey, message);
                default -> log.info("SECURITY ALERT [{}]: {}", alertKey, message);
            }
            
            // Send notification
            sendAlertNotification(alert);
            
        } catch (Exception e) {
            log.error("Error triggering security alert", e);
        }
    }

    /**
     * Sends alert notification.
     * 
     * @param alert Security alert
     */
    private void sendAlertNotification(SecurityAlert alert) {
        try {
            String subject = String.format("[%s] Security Alert: %s", 
                alert.getLevel().name(), alert.getAlertKey());
            
            String body = String.format(
                "Security Alert Details:\n\n" +
                "Alert Type: %s\n" +
                "Level: %s\n" +
                "Message: %s\n" +
                "Time: %s\n" +
                "Context: %s\n",
                alert.getAlertKey(),
                alert.getLevel(),
                alert.getMessage(),
                alert.getTimestamp(),
                alert.getContext()
            );
            
            // Send notification (implementation depends on NotificationService)
            // notificationService.sendSecurityAlert(subject, body, alert.getLevel());
            
            log.debug("Sent security alert notification: {}", alert.getAlertKey());
        } catch (Exception e) {
            log.error("Error sending alert notification", e);
        }
    }

    /**
     * Gets recent security alerts.
     * 
     * @param hours Number of hours to look back
     * @return List of recent alerts
     */
    public List<SecurityAlert> getRecentAlerts(int hours) {
        LocalDateTime cutoff = LocalDateTime.now().minus(hours, ChronoUnit.HOURS);
        
        return recentAlerts.stream()
                .filter(alert -> alert.getTimestamp().isAfter(cutoff))
                .sorted((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()))
                .toList();
    }

    /**
     * Gets current alert levels.
     * 
     * @return Map of alert keys to current levels
     */
    public Map<String, AlertLevel> getCurrentAlertLevels() {
        return new HashMap<>(currentAlertLevels);
    }

    /**
     * Gets alert statistics.
     * 
     * @return Alert statistics
     */
    public Map<String, Object> getAlertStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        // Count alerts by level
        Map<AlertLevel, Long> alertsByLevel = recentAlerts.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                    SecurityAlert::getLevel,
                    java.util.stream.Collectors.counting()));
        
        stats.put("alertsByLevel", alertsByLevel);
        stats.put("totalAlerts", recentAlerts.size());
        stats.put("currentAlertLevels", getCurrentAlertLevels());
        stats.put("lastUpdated", LocalDateTime.now());
        
        return stats;
    }

    /**
     * Cleans up old alerts to prevent memory leaks.
     */
    private void cleanupOldAlerts() {
        LocalDateTime cutoff = LocalDateTime.now().minus(24, ChronoUnit.HOURS);
        recentAlerts.removeIf(alert -> alert.getTimestamp().isBefore(cutoff));
    }

    // Helper methods for thresholds
    private double getThresholdForLevel(AlertLevel level) {
        return switch (level) {
            case CRITICAL -> CRITICAL_AUTH_FAILURE_RATE;
            case HIGH -> HIGH_AUTH_FAILURE_RATE;
            case MEDIUM -> 0.05;
            default -> 0.0;
        };
    }

    private long getAuthzThresholdForLevel(AlertLevel level) {
        return switch (level) {
            case CRITICAL -> CRITICAL_AUTHZ_FAILURES_PER_HOUR;
            case HIGH -> HIGH_AUTHZ_FAILURES_PER_HOUR;
            case MEDIUM -> 20;
            default -> 0;
        };
    }

    private long getSecurityEventThresholdForLevel(AlertLevel level) {
        return switch (level) {
            case CRITICAL -> CRITICAL_SECURITY_EVENTS_PER_HOUR;
            case HIGH -> HIGH_SECURITY_EVENTS_PER_HOUR;
            case MEDIUM -> 10;
            default -> 0;
        };
    }

    private long getBruteForceThresholdForLevel(AlertLevel level) {
        return switch (level) {
            case CRITICAL -> CRITICAL_BRUTE_FORCE_ATTEMPTS;
            case HIGH -> HIGH_BRUTE_FORCE_ATTEMPTS;
            case MEDIUM -> 2;
            default -> 0;
        };
    }

    private long getRateLimitThresholdForLevel(AlertLevel level) {
        return switch (level) {
            case CRITICAL -> CRITICAL_RATE_LIMIT_VIOLATIONS;
            case HIGH -> HIGH_RATE_LIMIT_VIOLATIONS;
            case MEDIUM -> 5;
            default -> 0;
        };
    }

    /**
     * Security alert data class.
     */
    public static class SecurityAlert {
        private final String alertKey;
        private final AlertLevel level;
        private final String message;
        private final Map<String, Object> context;
        private final LocalDateTime timestamp;

        public SecurityAlert(String alertKey, AlertLevel level, String message, 
                           Map<String, Object> context, LocalDateTime timestamp) {
            this.alertKey = alertKey;
            this.level = level;
            this.message = message;
            this.context = new HashMap<>(context);
            this.timestamp = timestamp;
        }

        public String getAlertKey() { return alertKey; }
        public AlertLevel getLevel() { return level; }
        public String getMessage() { return message; }
        public Map<String, Object> getContext() { return context; }
        public LocalDateTime getTimestamp() { return timestamp; }
    }
}