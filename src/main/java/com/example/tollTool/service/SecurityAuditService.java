package com.example.tollTool.service;

import com.example.tollTool.entity.SecurityAuditLog;
import com.example.tollTool.repository.SecurityAuditLogRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Service for security audit logging and monitoring.
 * Tracks security events, suspicious activities, and system access.
 * Enhanced with SecurityLoggingService integration for detailed logging.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SecurityAuditService {

    private final SecurityAuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;
    private final SecurityLoggingService securityLoggingService;
    
    // In-memory counters for real-time monitoring
    private final Map<String, AtomicLong> securityEventCounters = new ConcurrentHashMap<>();
    private final Map<String, LocalDateTime> lastEventTimes = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> authenticationMetrics = new ConcurrentHashMap<>();

    /**
     * Logs a security event asynchronously.
     * 
     * @param eventType Type of security event
     * @param sourceIp Source IP address
     * @param resource Resource being accessed
     * @param description Event description
     * @param userAgent User agent string
     */
    @Async("securityAuditExecutor")
    public void logSecurityEvent(String eventType, String sourceIp, String resource, 
                                String description, String userAgent) {
        try {
            SecurityAuditLog auditLog = SecurityAuditLog.builder()
                    .eventType(eventType)
                    .sourceIp(sourceIp)
                    .resource(resource)
                    .description(description)
                    .userAgent(userAgent)
                    .timestamp(LocalDateTime.now())
                    .build();

            auditLogRepository.save(auditLog);

            // Update in-memory counters
            updateEventCounters(eventType, sourceIp);

            // Log to application logs for immediate visibility
            log.warn("Security Event: {} from {} accessing {} - {}", 
                    eventType, sourceIp, resource, description);

            // Check for suspicious patterns
            checkSuspiciousActivity(eventType, sourceIp);

        } catch (Exception e) {
            log.error("Failed to log security event", e);
        }
    }

    /**
     * Logs a security event with additional context data.
     * 
     * @param eventType Type of security event
     * @param contextData Additional context data as key-value pairs
     */
    @Async("securityAuditExecutor")
    public void logSecurityEvent(String eventType, Map<String, String> contextData) {
        try {
            String description = contextData.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .reduce((a, b) -> a + ", " + b)
                .orElse("");
            
            String sourceIp = contextData.getOrDefault("sourceIp", "unknown");
            String resource = contextData.getOrDefault("resource", "unknown");
            String userAgent = contextData.getOrDefault("userAgent", "unknown");

            SecurityAuditLog auditLog = SecurityAuditLog.builder()
                    .eventType(eventType)
                    .sourceIp(sourceIp)
                    .resource(resource)
                    .description(description)
                    .userAgent(userAgent)
                    .timestamp(LocalDateTime.now())
                    .build();

            auditLogRepository.save(auditLog);

            // Update in-memory counters
            updateEventCounters(eventType, sourceIp);

            // Log to application logs for immediate visibility
            log.warn("Security Event: {} - {}", eventType, description);

            // Check for suspicious patterns
            checkSuspiciousActivity(eventType, sourceIp);

        } catch (Exception e) {
            log.error("Failed to log security event with context data", e);
        }
    }

    /**
     * Logs authentication events with enhanced logging.
     * 
     * @param username Username attempting authentication
     * @param sourceIp Source IP address
     * @param success Whether authentication was successful
     * @param reason Reason for failure (if applicable)
     */
    @Async("securityAuditExecutor")
    public void logAuthenticationEvent(String username, String sourceIp, boolean success, String reason) {
        String eventType = success ? "AUTH_SUCCESS" : "AUTH_FAILURE";
        String description = success ? 
                "Successful authentication for user: " + username :
                "Failed authentication for user: " + username + " - " + reason;

        // Use enhanced logging service
        securityLoggingService.logSecurityEvent(eventType, description, Map.of(
            "username", username,
            "sourceIp", sourceIp,
            "success", success,
            "reason", reason != null ? reason : ""
        ));

        logSecurityEvent(eventType, sourceIp, "/api/auth/login", description, null);
        
        // Update authentication metrics
        updateAuthenticationMetrics(success);
    }

    /**
     * Logs detailed authentication attempts with additional context and enhanced logging.
     * 
     * @param userId User ID attempting authentication
     * @param userType Type of user (USER, ADMIN, DEVICE)
     * @param sourceIp Source IP address
     * @param userAgent User agent string
     * @param success Whether authentication was successful
     * @param failureReason Detailed reason for failure
     * @param sessionId Session ID if available
     */
    @Async("securityAuditExecutor")
    public void logAuthenticationAttempt(String userId, String userType, String sourceIp, 
                                       String userAgent, boolean success, String failureReason, 
                                       String sessionId) {
        try {
            // Use enhanced logging service for detailed authentication logging
            securityLoggingService.logAuthenticationAttempt(
                userId, userType, success, failureReason,
                Map.of(
                    "sourceIp", sourceIp != null ? sourceIp : "",
                    "userAgent", userAgent != null ? userAgent : "",
                    "sessionId", sessionId != null ? sessionId : ""
                )
            );

            String eventType = success ? "AUTH_SUCCESS" : "AUTH_FAILURE";
            
            Map<String, Object> additionalData = new HashMap<>();
            additionalData.put("userType", userType);
            additionalData.put("sessionId", sessionId);
            additionalData.put("timestamp", LocalDateTime.now().toString());
            if (!success && failureReason != null) {
                additionalData.put("failureReason", failureReason);
            }

            SecurityAuditLog auditLog = SecurityAuditLog.builder()
                    .eventType(eventType)
                    .sourceIp(sourceIp)
                    .resource("/api/auth/login")
                    .description(success ? 
                        String.format("Successful %s authentication for user: %s", userType, userId) :
                        String.format("Failed %s authentication for user: %s - %s", userType, userId, failureReason))
                    .userAgent(userAgent)
                    .userId(userId)
                    .sessionId(sessionId)
                    .timestamp(LocalDateTime.now())
                    .additionalData(objectMapper.writeValueAsString(additionalData))
                    .build();

            auditLogRepository.save(auditLog);

            // Update counters and metrics
            updateEventCounters(eventType, sourceIp);
            updateAuthenticationMetrics(success);

            // Check for suspicious patterns
            checkSuspiciousActivity(eventType, sourceIp);

        } catch (JsonProcessingException e) {
            log.error("Failed to serialize additional data for authentication event", e);
            // Fall back to simple logging
            logAuthenticationEvent(userId, sourceIp, success, failureReason);
        } catch (Exception e) {
            log.error("Failed to log authentication attempt", e);
        }
    }

    /**
     * Logs authorization failures with detailed information and enhanced logging.
     * 
     * @param userId User ID attempting access
     * @param endpoint Endpoint being accessed
     * @param method HTTP method
     * @param requiredRole Required role for access
     * @param userRoles User's current roles
     * @param sourceIp Source IP address
     */
    @Async("securityAuditExecutor")
    public void logAuthorizationFailure(String userId, String endpoint, String method, 
                                      String requiredRole, List<String> userRoles, String sourceIp) {
        try {
            // Use enhanced logging service for authorization failures
            securityLoggingService.logAuthorizationFailure(
                userId, endpoint, method, requiredRole, userRoles,
                Map.of("sourceIp", sourceIp != null ? sourceIp : "")
            );

            Map<String, Object> additionalData = new HashMap<>();
            additionalData.put("method", method);
            additionalData.put("requiredRole", requiredRole);
            additionalData.put("userRoles", userRoles);
            additionalData.put("timestamp", LocalDateTime.now().toString());

            SecurityAuditLog auditLog = SecurityAuditLog.builder()
                    .eventType("AUTHORIZATION_FAILURE")
                    .sourceIp(sourceIp)
                    .resource(endpoint)
                    .description(String.format("Access denied for user %s to %s %s - required role: %s, user roles: %s", 
                            userId, method, endpoint, requiredRole, userRoles))
                    .userId(userId)
                    .timestamp(LocalDateTime.now())
                    .additionalData(objectMapper.writeValueAsString(additionalData))
                    .build();

            auditLogRepository.save(auditLog);

            // Update counters
            updateEventCounters("AUTHORIZATION_FAILURE", sourceIp);

        } catch (Exception e) {
            log.error("Failed to log authorization failure", e);
        }
    }

    /**
     * Logs security events with authentication context.
     * 
     * @param eventType Type of security event
     * @param auth Authentication object
     * @param endpoint Endpoint being accessed
     * @param description Event description
     * @param sourceIp Source IP address
     * @param userAgent User agent string
     */
    @Async("securityAuditExecutor")
    public void logSecurityEventWithAuth(String eventType, Authentication auth, String endpoint, 
                                       String description, String sourceIp, String userAgent) {
        try {
            String userId = null;
            String sessionId = null;
            
            if (auth != null && auth.getPrincipal() instanceof TollUserPrincipal principal) {
                userId = principal.getUserId();
                // Extract session ID if available from authentication details
                if (auth.getDetails() instanceof Map<?, ?> details) {
                    sessionId = (String) details.get("sessionId");
                }
            }

            SecurityAuditLog auditLog = SecurityAuditLog.builder()
                    .eventType(eventType)
                    .sourceIp(sourceIp)
                    .resource(endpoint)
                    .description(description)
                    .userAgent(userAgent)
                    .userId(userId)
                    .sessionId(sessionId)
                    .timestamp(LocalDateTime.now())
                    .build();

            auditLogRepository.save(auditLog);

            // Update counters
            updateEventCounters(eventType, sourceIp);

            log.info("Security event: {} - user={}, endpoint={}, description={}", 
                    eventType, userId, endpoint, description);

            // Check for suspicious patterns
            checkSuspiciousActivity(eventType, sourceIp);

        } catch (Exception e) {
            log.error("Failed to log security event with authentication", e);
        }
    }

    /**
     * Logs GPS data access events.
     * 
     * @param vehicleId Vehicle ID
     * @param sourceIp Source IP address
     * @param action Action performed (READ, WRITE, UPDATE)
     * @param encrypted Whether data was encrypted
     */
    @Async("securityAuditExecutor")
    public void logGpsDataAccess(String vehicleId, String sourceIp, String action, boolean encrypted) {
        String eventType = "GPS_DATA_ACCESS";
        String description = String.format("GPS data %s for vehicle %s (encrypted: %s)", 
                action, vehicleId, encrypted);

        logSecurityEvent(eventType, sourceIp, "/api/gps/*", description, null);
    }

    /**
     * Logs payment processing events.
     * 
     * @param userId User ID
     * @param transactionId Transaction ID
     * @param amount Transaction amount
     * @param sourceIp Source IP address
     * @param success Whether payment was successful
     */
    @Async("securityAuditExecutor")
    public void logPaymentEvent(String userId, String transactionId, String amount, 
                               String sourceIp, boolean success) {
        String eventType = success ? "PAYMENT_SUCCESS" : "PAYMENT_FAILURE";
        String description = String.format("Payment %s for user %s, transaction %s, amount %s", 
                success ? "processed" : "failed", userId, transactionId, amount);

        logSecurityEvent(eventType, sourceIp, "/api/payment/*", description, null);
    }

    /**
     * Logs fraud detection events.
     * 
     * @param vehicleId Vehicle ID
     * @param fraudType Type of fraud detected
     * @param confidence Confidence level (0.0 to 1.0)
     * @param details Additional details
     */
    @Async("securityAuditExecutor")
    public void logFraudDetection(String vehicleId, String fraudType, double confidence, String details) {
        String eventType = "FRAUD_DETECTED";
        String description = String.format("Fraud detected for vehicle %s: %s (confidence: %.2f) - %s", 
                vehicleId, fraudType, confidence, details);

        logSecurityEvent(eventType, "SYSTEM", "/api/fraud/*", description, null);
    }

    /**
     * Logs admin actions for audit trail.
     * 
     * @param adminUserId Admin user ID
     * @param action Action performed
     * @param targetResource Target resource
     * @param sourceIp Source IP address
     */
    @Async("securityAuditExecutor")
    public void logAdminAction(String adminUserId, String action, String targetResource, String sourceIp) {
        String eventType = "ADMIN_ACTION";
        String description = String.format("Admin %s performed %s on %s", 
                adminUserId, action, targetResource);

        logSecurityEvent(eventType, sourceIp, targetResource, description, null);
    }

    /**
     * Updates authentication metrics for monitoring.
     */
    private void updateAuthenticationMetrics(boolean success) {
        String metricKey = success ? "auth_success_count" : "auth_failure_count";
        authenticationMetrics.computeIfAbsent(metricKey, k -> new AtomicLong(0)).incrementAndGet();
        
        // Update hourly metrics
        String hourlyKey = metricKey + "_" + LocalDateTime.now().getHour();
        authenticationMetrics.computeIfAbsent(hourlyKey, k -> new AtomicLong(0)).incrementAndGet();
    }

    /**
     * Updates event counters for monitoring.
     */
    private void updateEventCounters(String eventType, String sourceIp) {
        // Update global event counter
        securityEventCounters.computeIfAbsent(eventType, k -> new AtomicLong(0)).incrementAndGet();
        
        // Update IP-specific counter
        String ipKey = eventType + ":" + sourceIp;
        securityEventCounters.computeIfAbsent(ipKey, k -> new AtomicLong(0)).incrementAndGet();
        
        // Update last event time
        lastEventTimes.put(ipKey, LocalDateTime.now());
    }

    /**
     * Gets comprehensive security metrics for monitoring dashboard.
     * 
     * @return SecurityMetrics object with all metrics
     */
    public SecurityMetrics getSecurityMetrics() {
        Map<String, Long> eventStats = new HashMap<>();
        Map<String, Long> authStats = new HashMap<>();
        
        // Collect event statistics
        securityEventCounters.forEach((key, counter) -> {
            if (!key.contains(":")) { // Only global counters, not IP-specific
                eventStats.put(key, counter.get());
            }
        });
        
        // Collect authentication statistics
        authenticationMetrics.forEach((key, counter) -> {
            if (!key.contains("_")) { // Only main counters, not hourly
                authStats.put(key, counter.get());
            }
        });
        
        // Calculate authentication success rate
        long successCount = authStats.getOrDefault("auth_success_count", 0L);
        long failureCount = authStats.getOrDefault("auth_failure_count", 0L);
        long totalAttempts = successCount + failureCount;
        double successRate = totalAttempts > 0 ? (double) successCount / totalAttempts * 100 : 0.0;
        
        return SecurityMetrics.builder()
                .eventStatistics(eventStats)
                .authenticationStatistics(authStats)
                .authenticationSuccessRate(successRate)
                .totalAuthenticationAttempts(totalAttempts)
                .lastUpdated(LocalDateTime.now())
                .build();
    }

    /**
     * Gets authentication metrics for the last N hours.
     * 
     * @param hours Number of hours to look back
     * @return Map of hourly authentication metrics
     */
    public Map<String, Long> getAuthenticationMetricsForHours(int hours) {
        Map<String, Long> hourlyMetrics = new HashMap<>();
        LocalDateTime now = LocalDateTime.now();
        
        for (int i = 0; i < hours; i++) {
            int hour = now.minusHours(i).getHour();
            String successKey = "auth_success_count_" + hour;
            String failureKey = "auth_failure_count_" + hour;
            
            long successCount = authenticationMetrics.getOrDefault(successKey, new AtomicLong(0)).get();
            long failureCount = authenticationMetrics.getOrDefault(failureKey, new AtomicLong(0)).get();
            
            hourlyMetrics.put("hour_" + hour + "_success", successCount);
            hourlyMetrics.put("hour_" + hour + "_failure", failureCount);
        }
        
        return hourlyMetrics;
    }

    /**
     * Gets security events by severity level.
     * 
     * @param severity Severity level (LOW, MEDIUM, HIGH, CRITICAL)
     * @param hours Number of hours to look back
     * @return List of security events
     */
    public List<SecurityAuditLog> getEventsBySeverity(String severity, int hours) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        return auditLogRepository.findBySeverityAndTimestampAfterOrderByTimestampDesc(severity, since);
    }

    /**
     * Gets top IP addresses by event count.
     * 
     * @param eventType Event type to filter by (optional)
     * @param hours Number of hours to look back
     * @param limit Maximum number of results
     * @return Map of IP addresses to event counts
     */
    public Map<String, Long> getTopIpsByEventCount(String eventType, int hours, int limit) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        
        List<SecurityAuditLog> events;
        if (eventType != null) {
            events = auditLogRepository.findByEventTypeAndTimestampAfterOrderByTimestampDesc(eventType, since);
        } else {
            events = auditLogRepository.findByTimestampAfterOrderByTimestampDesc(since);
        }
        
        return events.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                    SecurityAuditLog::getSourceIp,
                    java.util.stream.Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(limit)
                .collect(java.util.stream.Collectors.toMap(
                    Map.Entry::getKey,
                    Map.Entry::getValue,
                    (e1, e2) -> e1,
                    java.util.LinkedHashMap::new));
    }

    /**
     * Checks if an IP address is showing suspicious behavior.
     * 
     * @param sourceIp IP address to check
     * @param hours Number of hours to look back
     * @return true if suspicious behavior detected
     */
    public boolean isSuspiciousIp(String sourceIp, int hours) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        List<SecurityAuditLog> events = auditLogRepository.findBySourceIpAndTimestampAfterOrderByTimestampDesc(sourceIp, since);
        
        long failureCount = events.stream()
                .filter(event -> "AUTH_FAILURE".equals(event.getEventType()))
                .count();
        
        long rateLimitCount = events.stream()
                .filter(event -> "RATE_LIMIT_EXCEEDED".equals(event.getEventType()))
                .count();
        
        // Consider suspicious if more than 10 auth failures or 5 rate limit violations
        return failureCount > 10 || rateLimitCount > 5;
    }

    /**
     * Checks for suspicious activity patterns.
     */
    private void checkSuspiciousActivity(String eventType, String sourceIp) {
        String ipKey = eventType + ":" + sourceIp;
        AtomicLong counter = securityEventCounters.get(ipKey);
        
        if (counter != null) {
            long count = counter.get();
            
            // Check for brute force attacks
            if ("AUTH_FAILURE".equals(eventType) && count >= 5) {
                logSecurityEvent("SUSPICIOUS_ACTIVITY", sourceIp, "/api/auth/*", 
                        "Possible brute force attack detected - " + count + " failed attempts", null);
            }
            
            // Check for rate limit violations
            if ("RATE_LIMIT_EXCEEDED".equals(eventType) && count >= 10) {
                logSecurityEvent("SUSPICIOUS_ACTIVITY", sourceIp, "/*", 
                        "Persistent rate limit violations - " + count + " attempts", null);
            }
        }
    }

    /**
     * Gets security event statistics for monitoring dashboard.
     * 
     * @return Map of event types and their counts
     */
    public Map<String, Long> getSecurityEventStatistics() {
        Map<String, Long> stats = new ConcurrentHashMap<>();
        
        securityEventCounters.forEach((key, counter) -> {
            if (!key.contains(":")) { // Only global counters, not IP-specific
                stats.put(key, counter.get());
            }
        });
        
        return stats;
    }

    /**
     * Gets recent security events for a specific IP.
     * 
     * @param sourceIp Source IP address
     * @param hours Number of hours to look back
     * @return List of recent security events
     */
    public List<SecurityAuditLog> getRecentEventsForIp(String sourceIp, int hours) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        return auditLogRepository.findBySourceIpAndTimestampAfterOrderByTimestampDesc(sourceIp, since);
    }

    /**
     * Gets recent security events by type.
     * 
     * @param eventType Event type
     * @param hours Number of hours to look back
     * @return List of recent security events
     */
    public List<SecurityAuditLog> getRecentEventsByType(String eventType, int hours) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        return auditLogRepository.findByEventTypeAndTimestampAfterOrderByTimestampDesc(eventType, since);
    }

    /**
     * Clears old audit logs (for maintenance).
     * 
     * @param daysToKeep Number of days to keep logs
     * @return Number of deleted records
     */
    public long cleanupOldLogs(int daysToKeep) {
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(daysToKeep);
        long deletedCount = auditLogRepository.deleteByTimestampBefore(cutoffDate);
        
        log.info("Cleaned up {} old security audit logs older than {} days", deletedCount, daysToKeep);
        return deletedCount;
    }

    /**
     * Security metrics data class for monitoring dashboard.
     */
    public static class SecurityMetrics {
        private final Map<String, Long> eventStatistics;
        private final Map<String, Long> authenticationStatistics;
        private final double authenticationSuccessRate;
        private final long totalAuthenticationAttempts;
        private final LocalDateTime lastUpdated;

        private SecurityMetrics(Builder builder) {
            this.eventStatistics = builder.eventStatistics;
            this.authenticationStatistics = builder.authenticationStatistics;
            this.authenticationSuccessRate = builder.authenticationSuccessRate;
            this.totalAuthenticationAttempts = builder.totalAuthenticationAttempts;
            this.lastUpdated = builder.lastUpdated;
        }

        public Map<String, Long> getEventStatistics() { return eventStatistics; }
        public Map<String, Long> getAuthenticationStatistics() { return authenticationStatistics; }
        public double getAuthenticationSuccessRate() { return authenticationSuccessRate; }
        public long getTotalAuthenticationAttempts() { return totalAuthenticationAttempts; }
        public LocalDateTime getLastUpdated() { return lastUpdated; }

        public static Builder builder() {
            return new Builder();
        }

        public static class Builder {
            private Map<String, Long> eventStatistics = new HashMap<>();
            private Map<String, Long> authenticationStatistics = new HashMap<>();
            private double authenticationSuccessRate;
            private long totalAuthenticationAttempts;
            private LocalDateTime lastUpdated;

            public Builder eventStatistics(Map<String, Long> eventStatistics) {
                this.eventStatistics = eventStatistics;
                return this;
            }

            public Builder authenticationStatistics(Map<String, Long> authenticationStatistics) {
                this.authenticationStatistics = authenticationStatistics;
                return this;
            }

            public Builder authenticationSuccessRate(double authenticationSuccessRate) {
                this.authenticationSuccessRate = authenticationSuccessRate;
                return this;
            }

            public Builder totalAuthenticationAttempts(long totalAuthenticationAttempts) {
                this.totalAuthenticationAttempts = totalAuthenticationAttempts;
                return this;
            }

            public Builder lastUpdated(LocalDateTime lastUpdated) {
                this.lastUpdated = lastUpdated;
                return this;
            }

            public SecurityMetrics build() {
                return new SecurityMetrics(this);
            }
        }
    }
}