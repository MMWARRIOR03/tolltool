package com.example.tollTool.service;

import com.example.tollTool.config.SecurityLoggingProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Enhanced security logging service that provides detailed debug logging,
 * configurable logging levels, and request correlation IDs for tracking
 * authentication flows.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SecurityLoggingService {

    private final SecurityLoggingProperties loggingProperties;
    private final ObjectMapper objectMapper;
    
    // In-memory storage for log analysis
    private final Map<String, List<SecurityLogEntry>> logEntries = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> logCounters = new ConcurrentHashMap<>();
    private final DateTimeFormatter timestampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    /**
     * Sets up request correlation context with unique request ID and user information.
     * 
     * @param request HTTP request
     * @param userId User ID (optional)
     * @param userType User type (optional)
     * @return Generated request ID
     */
    public String setupRequestContext(HttpServletRequest request, String userId, String userType) {
        String requestId = generateRequestId();
        
        // Set up MDC context for request tracking
        MDC.put("requestId", requestId);
        MDC.put("requestUri", request.getRequestURI());
        MDC.put("requestMethod", request.getMethod());
        
        if (userId != null) {
            MDC.put("userId", maskSensitiveData(userId));
        }
        
        if (userType != null) {
            MDC.put("userType", userType);
        }
        
        if (loggingProperties.isLogIpAddresses()) {
            String sourceIp = extractSourceIp(request);
            MDC.put("sourceIp", sourceIp);
        }
        
        if (loggingProperties.isLogUserAgents()) {
            String userAgent = request.getHeader("User-Agent");
            if (userAgent != null) {
                MDC.put("userAgent", maskSensitiveData(userAgent));
            }
        }
        
        // Log request start if debug enabled
        if (loggingProperties.isDebugEnabled()) {
            logDebug("Request started", Map.of(
                "requestId", requestId,
                "method", request.getMethod(),
                "uri", request.getRequestURI(),
                "queryString", request.getQueryString() != null ? request.getQueryString() : "",
                "contentType", request.getContentType() != null ? request.getContentType() : ""
            ));
        }
        
        return requestId;
    }

    /**
     * Logs authentication attempt with detailed information.
     * 
     * @param userId User ID
     * @param userType User type
     * @param success Whether authentication was successful
     * @param failureReason Reason for failure (if applicable)
     * @param additionalContext Additional context information
     */
    public void logAuthenticationAttempt(String userId, String userType, boolean success, 
                                       String failureReason, Map<String, Object> additionalContext) {
        if (!loggingProperties.isAuthenticationLoggingEnabled()) {
            return;
        }

        String logLevel = loggingProperties.getAuthenticationLogLevel();
        String eventType = success ? "AUTH_SUCCESS" : "AUTH_FAILURE";
        
        Map<String, Object> logData = new HashMap<>();
        logData.put("eventType", eventType);
        logData.put("userId", maskSensitiveData(userId));
        logData.put("userType", userType);
        logData.put("success", success);
        logData.put("timestamp", LocalDateTime.now().format(timestampFormatter));
        
        if (!success && failureReason != null) {
            logData.put("failureReason", failureReason);
        }
        
        if (additionalContext != null) {
            logData.putAll(additionalContext);
        }
        
        // Add performance timing if enabled
        if (loggingProperties.isPerformanceLoggingEnabled()) {
            logData.put("processingTime", System.currentTimeMillis());
        }
        
        String message = success ? 
            String.format("Authentication successful: user=%s, type=%s", maskSensitiveData(userId), userType) :
            String.format("Authentication failed: user=%s, type=%s, reason=%s", maskSensitiveData(userId), userType, failureReason);
        
        logAtLevel(logLevel, message, logData);
        
        // Store for analysis if enabled
        if (loggingProperties.isEventAggregationEnabled()) {
            storeLogEntry(eventType, logData);
        }
        
        // Update counters
        updateLogCounters(eventType);
    }

    /**
     * Logs authorization failure with detailed information.
     * 
     * @param userId User ID
     * @param endpoint Endpoint being accessed
     * @param method HTTP method
     * @param requiredRole Required role
     * @param userRoles User's current roles
     * @param additionalContext Additional context information
     */
    public void logAuthorizationFailure(String userId, String endpoint, String method, 
                                      String requiredRole, List<String> userRoles, 
                                      Map<String, Object> additionalContext) {
        if (!loggingProperties.isAuthorizationLoggingEnabled()) {
            return;
        }

        String logLevel = loggingProperties.getAuthorizationLogLevel();
        String eventType = "AUTHORIZATION_FAILURE";
        
        // Set up MDC context for authorization logging
        MDC.put("endpoint", endpoint);
        MDC.put("method", method);
        MDC.put("requiredRole", requiredRole);
        MDC.put("userRoles", userRoles != null ? String.join(",", userRoles) : "");
        
        Map<String, Object> logData = new HashMap<>();
        logData.put("eventType", eventType);
        logData.put("userId", maskSensitiveData(userId));
        logData.put("endpoint", endpoint);
        logData.put("method", method);
        logData.put("requiredRole", requiredRole);
        logData.put("userRoles", userRoles);
        logData.put("timestamp", LocalDateTime.now().format(timestampFormatter));
        
        if (additionalContext != null) {
            logData.putAll(additionalContext);
        }
        
        String message = String.format("Authorization failed: user=%s, endpoint=%s %s, required=%s, userRoles=%s", 
                maskSensitiveData(userId), method, endpoint, requiredRole, userRoles);
        
        logAtLevel(logLevel, message, logData);
        
        // Store for analysis
        if (loggingProperties.isEventAggregationEnabled()) {
            storeLogEntry(eventType, logData);
        }
        
        // Update counters
        updateLogCounters(eventType);
        
        // Check for suspicious activity
        checkSuspiciousActivity(userId, eventType);
    }

    /**
     * Logs JWT token validation events.
     * 
     * @param tokenId Token ID (masked)
     * @param validationResult Validation result
     * @param processingTimeMs Processing time in milliseconds
     * @param additionalContext Additional context information
     */
    public void logJwtValidation(String tokenId, ValidationResult validationResult, 
                               long processingTimeMs, Map<String, Object> additionalContext) {
        if (!loggingProperties.isJwtLoggingEnabled()) {
            return;
        }

        String logLevel = loggingProperties.getJwtLogLevel();
        String eventType = validationResult.isValid() ? "JWT_VALIDATION_SUCCESS" : "JWT_VALIDATION_FAILURE";
        
        Map<String, Object> logData = new HashMap<>();
        logData.put("eventType", eventType);
        logData.put("tokenId", maskSensitiveData(tokenId));
        logData.put("valid", validationResult.isValid());
        logData.put("processingTimeMs", processingTimeMs);
        logData.put("timestamp", LocalDateTime.now().format(timestampFormatter));
        
        if (!validationResult.isValid()) {
            logData.put("errorCode", validationResult.getErrorCode());
            logData.put("errorMessage", validationResult.getErrorMessage());
        }
        
        if (validationResult.getDebugInfo() != null && loggingProperties.isDetailedErrorLogging()) {
            logData.put("debugInfo", validationResult.getDebugInfo());
        }
        
        if (additionalContext != null) {
            logData.putAll(additionalContext);
        }
        
        String message = validationResult.isValid() ? 
            String.format("JWT validation successful: tokenId=%s, processingTime=%dms", maskSensitiveData(tokenId), processingTimeMs) :
            String.format("JWT validation failed: tokenId=%s, error=%s, processingTime=%dms", 
                    maskSensitiveData(tokenId), validationResult.getErrorCode(), processingTimeMs);
        
        logAtLevel(logLevel, message, logData);
        
        // Store for analysis
        if (loggingProperties.isEventAggregationEnabled()) {
            storeLogEntry(eventType, logData);
        }
        
        // Update counters
        updateLogCounters(eventType);
    }

    /**
     * Logs security events with configurable detail level.
     * 
     * @param eventType Type of security event
     * @param message Event message
     * @param additionalData Additional data to log
     */
    public void logSecurityEvent(String eventType, String message, Map<String, Object> additionalData) {
        String logLevel = loggingProperties.getAuditLogLevel();
        
        Map<String, Object> logData = new HashMap<>();
        logData.put("eventType", eventType);
        logData.put("timestamp", LocalDateTime.now().format(timestampFormatter));
        
        if (additionalData != null) {
            logData.putAll(additionalData);
        }
        
        logAtLevel(logLevel, message, logData);
        
        // Store for analysis
        if (loggingProperties.isEventAggregationEnabled()) {
            storeLogEntry(eventType, logData);
        }
        
        // Update counters
        updateLogCounters(eventType);
    }

    /**
     * Logs debug information with detailed context.
     * 
     * @param message Debug message
     * @param context Context information
     */
    public void logDebug(String message, Map<String, Object> context) {
        if (!loggingProperties.isDebugEnabled()) {
            return;
        }
        
        try {
            if (loggingProperties.isStructuredLoggingEnabled()) {
                String jsonContext = objectMapper.writeValueAsString(context);
                log.debug("{} - Context: {}", message, jsonContext);
            } else {
                log.debug("{} - Context: {}", message, context);
            }
        } catch (JsonProcessingException e) {
            log.debug("{} - Context: {} (JSON serialization failed)", message, context);
        }
    }

    /**
     * Logs performance metrics for security operations.
     * 
     * @param operation Operation name
     * @param durationMs Duration in milliseconds
     * @param additionalMetrics Additional metrics
     */
    public void logPerformanceMetrics(String operation, long durationMs, Map<String, Object> additionalMetrics) {
        if (!loggingProperties.isPerformanceLoggingEnabled()) {
            return;
        }
        
        Map<String, Object> metrics = new HashMap<>();
        metrics.put("operation", operation);
        metrics.put("durationMs", durationMs);
        metrics.put("timestamp", LocalDateTime.now().format(timestampFormatter));
        
        if (additionalMetrics != null) {
            metrics.putAll(additionalMetrics);
        }
        
        log.info("Performance: {} completed in {}ms - {}", operation, durationMs, metrics);
        
        // Store for analysis
        if (loggingProperties.isEventAggregationEnabled()) {
            storeLogEntry("PERFORMANCE_METRIC", metrics);
        }
    }

    /**
     * Gets security log statistics for monitoring.
     * 
     * @return Map of log statistics
     */
    public Map<String, Long> getLogStatistics() {
        Map<String, Long> stats = new HashMap<>();
        
        logCounters.forEach((eventType, counter) -> {
            stats.put(eventType, counter.get());
        });
        
        return stats;
    }

    /**
     * Gets recent log entries for analysis.
     * 
     * @param eventType Event type to filter by (optional)
     * @param limit Maximum number of entries to return
     * @return List of recent log entries
     */
    public List<SecurityLogEntry> getRecentLogEntries(String eventType, int limit) {
        if (eventType != null) {
            List<SecurityLogEntry> entries = logEntries.get(eventType);
            if (entries != null) {
                return entries.stream()
                        .sorted((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()))
                        .limit(limit)
                        .toList();
            }
            return Collections.emptyList();
        } else {
            return logEntries.values().stream()
                    .flatMap(List::stream)
                    .sorted((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()))
                    .limit(limit)
                    .toList();
        }
    }

    /**
     * Clears request context from MDC.
     */
    public void clearRequestContext() {
        MDC.clear();
    }

    /**
     * Generates a unique request ID for correlation.
     * 
     * @return Unique request ID
     */
    private String generateRequestId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /**
     * Extracts source IP address from request.
     * 
     * @param request HTTP request
     * @return Source IP address
     */
    private String extractSourceIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        
        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty()) {
            return xRealIp;
        }
        
        return request.getRemoteAddr();
    }

    /**
     * Masks sensitive data in logs if enabled.
     * 
     * @param data Data to mask
     * @return Masked data
     */
    private String maskSensitiveData(String data) {
        if (!loggingProperties.isMaskSensitiveData() || data == null || data.length() <= 4) {
            return data;
        }
        
        return data.substring(0, 2) + "***" + data.substring(data.length() - 2);
    }

    /**
     * Logs at the specified level.
     * 
     * @param level Log level
     * @param message Message to log
     * @param data Additional data
     */
    private void logAtLevel(String level, String message, Map<String, Object> data) {
        // Apply sampling if enabled
        if (loggingProperties.isLogSamplingEnabled() && 
            Math.random() > loggingProperties.getLogSamplingRate()) {
            return;
        }
        
        try {
            String contextInfo = loggingProperties.isStructuredLoggingEnabled() ? 
                objectMapper.writeValueAsString(data) : data.toString();
            
            switch (level.toUpperCase()) {
                case "DEBUG" -> log.debug("{} - {}", message, contextInfo);
                case "INFO" -> log.info("{} - {}", message, contextInfo);
                case "WARN" -> log.warn("{} - {}", message, contextInfo);
                case "ERROR" -> log.error("{} - {}", message, contextInfo);
                default -> log.info("{} - {}", message, contextInfo);
            }
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize log data: {} - {}", message, data);
        }
    }

    /**
     * Stores log entry for analysis.
     * 
     * @param eventType Event type
     * @param logData Log data
     */
    private void storeLogEntry(String eventType, Map<String, Object> logData) {
        SecurityLogEntry entry = new SecurityLogEntry(eventType, logData, LocalDateTime.now());
        
        logEntries.computeIfAbsent(eventType, k -> new ArrayList<>()).add(entry);
        
        // Limit memory usage
        List<SecurityLogEntry> entries = logEntries.get(eventType);
        if (entries.size() > loggingProperties.getMaxLogEntriesInMemory()) {
            entries.remove(0); // Remove oldest entry
        }
    }

    /**
     * Updates log counters for monitoring.
     * 
     * @param eventType Event type
     */
    private void updateLogCounters(String eventType) {
        logCounters.computeIfAbsent(eventType, k -> new AtomicLong(0)).incrementAndGet();
    }

    /**
     * Checks for suspicious activity patterns.
     * 
     * @param userId User ID
     * @param eventType Event type
     */
    private void checkSuspiciousActivity(String userId, String eventType) {
        if (!loggingProperties.isEventAggregationEnabled()) {
            return;
        }
        
        // Count recent events for this user
        LocalDateTime windowStart = LocalDateTime.now().minusMinutes(loggingProperties.getSuspiciousActivityWindowMinutes());
        
        List<SecurityLogEntry> userEvents = logEntries.values().stream()
                .flatMap(List::stream)
                .filter(entry -> {
                    Object entryUserId = entry.getData().get("userId");
                    return entryUserId != null && entryUserId.equals(maskSensitiveData(userId)) &&
                           entry.getTimestamp().isAfter(windowStart);
                })
                .toList();
        
        if (userEvents.size() >= loggingProperties.getSuspiciousActivityThreshold()) {
            logSecurityEvent("SUSPICIOUS_ACTIVITY_DETECTED", 
                String.format("User %s has %d security events in the last %d minutes", 
                    maskSensitiveData(userId), userEvents.size(), loggingProperties.getSuspiciousActivityWindowMinutes()),
                Map.of("userId", maskSensitiveData(userId), "eventCount", userEvents.size(), "eventType", eventType));
        }
    }

    /**
     * Security log entry for analysis.
     */
    public static class SecurityLogEntry {
        private final String eventType;
        private final Map<String, Object> data;
        private final LocalDateTime timestamp;

        public SecurityLogEntry(String eventType, Map<String, Object> data, LocalDateTime timestamp) {
            this.eventType = eventType;
            this.data = new HashMap<>(data);
            this.timestamp = timestamp;
        }

        public String getEventType() { return eventType; }
        public Map<String, Object> getData() { return data; }
        public LocalDateTime getTimestamp() { return timestamp; }
    }
}