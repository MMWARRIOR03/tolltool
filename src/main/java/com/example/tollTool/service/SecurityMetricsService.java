package com.example.tollTool.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.DoubleAdder;

/**
 * Service for collecting and exposing security metrics for monitoring and alerting.
 * Tracks authentication success/failure rates, authorization denials, and security events.
 */
@Service
@Slf4j
public class SecurityMetricsService {

    private final MeterRegistry meterRegistry;
    
    // Counters for authentication events
    private final Counter authSuccessCounter;
    private final Counter authFailureCounter;
    private final Counter authTimeoutCounter;
    
    // Counters for authorization events
    private final Counter authzSuccessCounter;
    private final Counter authzFailureCounter;
    
    // Counters for JWT events
    private final Counter jwtValidationSuccessCounter;
    private final Counter jwtValidationFailureCounter;
    private final Counter jwtExpirationCounter;
    
    // Counters for security events
    private final Counter securityEventCounter;
    private final Counter suspiciousActivityCounter;
    private final Counter bruteForceAttemptCounter;
    private final Counter rateLimitViolationCounter;
    
    // Timers for performance metrics
    private final Timer authenticationTimer;
    private final Timer authorizationTimer;
    private final Timer jwtValidationTimer;
    
    // In-memory storage for detailed metrics
    private final Map<String, AtomicLong> endpointDenialCounts = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> ipAddressEventCounts = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> userEventCounts = new ConcurrentHashMap<>();
    private final Map<String, LocalDateTime> lastEventTimes = new ConcurrentHashMap<>();
    
    // Rate calculation storage
    private final Map<String, List<LocalDateTime>> eventTimestamps = new ConcurrentHashMap<>();
    private final DoubleAdder authSuccessRate = new DoubleAdder();
    private final DoubleAdder authFailureRate = new DoubleAdder();
    
    // Alert thresholds
    private static final double HIGH_FAILURE_RATE_THRESHOLD = 0.1; // 10%
    private static final int SUSPICIOUS_ACTIVITY_THRESHOLD = 10;
    private static final int BRUTE_FORCE_THRESHOLD = 5;
    private static final long RATE_CALCULATION_WINDOW_MINUTES = 60;

    public SecurityMetricsService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        
        // Initialize counters
        this.authSuccessCounter = Counter.builder("security.authentication.success")
                .description("Number of successful authentication attempts")
                .register(meterRegistry);
                
        this.authFailureCounter = Counter.builder("security.authentication.failure")
                .description("Number of failed authentication attempts")
                .register(meterRegistry);
                
        this.authTimeoutCounter = Counter.builder("security.authentication.timeout")
                .description("Number of authentication timeouts")
                .register(meterRegistry);
                
        this.authzSuccessCounter = Counter.builder("security.authorization.success")
                .description("Number of successful authorization checks")
                .register(meterRegistry);
                
        this.authzFailureCounter = Counter.builder("security.authorization.failure")
                .description("Number of failed authorization checks")
                .register(meterRegistry);
                
        this.jwtValidationSuccessCounter = Counter.builder("security.jwt.validation.success")
                .description("Number of successful JWT validations")
                .register(meterRegistry);
                
        this.jwtValidationFailureCounter = Counter.builder("security.jwt.validation.failure")
                .description("Number of failed JWT validations")
                .register(meterRegistry);
                
        this.jwtExpirationCounter = Counter.builder("security.jwt.expiration")
                .description("Number of expired JWT tokens")
                .register(meterRegistry);
                
        this.securityEventCounter = Counter.builder("security.events.total")
                .description("Total number of security events")
                .register(meterRegistry);
                
        this.suspiciousActivityCounter = Counter.builder("security.suspicious.activity")
                .description("Number of suspicious activity detections")
                .register(meterRegistry);
                
        this.bruteForceAttemptCounter = Counter.builder("security.brute.force.attempts")
                .description("Number of brute force attack attempts")
                .register(meterRegistry);
                
        this.rateLimitViolationCounter = Counter.builder("security.rate.limit.violations")
                .description("Number of rate limit violations")
                .register(meterRegistry);
        
        // Initialize timers
        this.authenticationTimer = Timer.builder("security.authentication.duration")
                .description("Time taken for authentication operations")
                .register(meterRegistry);
                
        this.authorizationTimer = Timer.builder("security.authorization.duration")
                .description("Time taken for authorization operations")
                .register(meterRegistry);
                
        this.jwtValidationTimer = Timer.builder("security.jwt.validation.duration")
                .description("Time taken for JWT validation operations")
                .register(meterRegistry);
        
        // Initialize gauges
        Gauge.builder("security.authentication.success.rate", this, SecurityMetricsService::getAuthenticationSuccessRate)
                .description("Authentication success rate (0.0 to 1.0)")
                .register(meterRegistry);
                
        Gauge.builder("security.authentication.failure.rate", this, SecurityMetricsService::getAuthenticationFailureRate)
                .description("Authentication failure rate (0.0 to 1.0)")
                .register(meterRegistry);
                
        Gauge.builder("security.active.sessions", this, SecurityMetricsService::getActiveSessionCount)
                .description("Number of active user sessions")
                .register(meterRegistry);
                
        Gauge.builder("security.suspicious.ips", this, SecurityMetricsService::getSuspiciousIpCount)
                .description("Number of IP addresses with suspicious activity")
                .register(meterRegistry);
    }

    /**
     * Records a successful authentication event.
     * 
     * @param userId User ID
     * @param userType User type
     * @param sourceIp Source IP address
     * @param durationMs Authentication duration in milliseconds
     */
    public void recordAuthenticationSuccess(String userId, String userType, String sourceIp, long durationMs) {
        authSuccessCounter.increment();
        authenticationTimer.record(durationMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        
        recordEventTimestamp("auth_success");
        updateUserEventCount(userId, "auth_success");
        updateIpEventCount(sourceIp, "auth_success");
        
        log.debug("Recorded authentication success: user={}, type={}, ip={}, duration={}ms", 
                userId, userType, sourceIp, durationMs);
    }

    /**
     * Records a failed authentication event.
     * 
     * @param userId User ID (may be null for invalid users)
     * @param userType User type
     * @param sourceIp Source IP address
     * @param failureReason Reason for failure
     * @param durationMs Authentication duration in milliseconds
     */
    public void recordAuthenticationFailure(String userId, String userType, String sourceIp, 
                                          String failureReason, long durationMs) {
        authFailureCounter.increment();
        authenticationTimer.record(durationMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        
        recordEventTimestamp("auth_failure");
        if (userId != null) {
            updateUserEventCount(userId, "auth_failure");
        }
        updateIpEventCount(sourceIp, "auth_failure");
        
        // Check for brute force attempts
        checkBruteForceAttempt(sourceIp);
        
        log.debug("Recorded authentication failure: user={}, type={}, ip={}, reason={}, duration={}ms", 
                userId, userType, sourceIp, failureReason, durationMs);
    }

    /**
     * Records an authentication timeout event.
     * 
     * @param userId User ID
     * @param sourceIp Source IP address
     * @param timeoutMs Timeout duration in milliseconds
     */
    public void recordAuthenticationTimeout(String userId, String sourceIp, long timeoutMs) {
        authTimeoutCounter.increment();
        
        recordEventTimestamp("auth_timeout");
        updateUserEventCount(userId, "auth_timeout");
        updateIpEventCount(sourceIp, "auth_timeout");
        
        log.debug("Recorded authentication timeout: user={}, ip={}, timeout={}ms", 
                userId, sourceIp, timeoutMs);
    }

    /**
     * Records a successful authorization event.
     * 
     * @param userId User ID
     * @param endpoint Endpoint accessed
     * @param method HTTP method
     * @param role Required role
     * @param durationMs Authorization duration in milliseconds
     */
    public void recordAuthorizationSuccess(String userId, String endpoint, String method, 
                                         String role, long durationMs) {
        authzSuccessCounter.increment();
        authorizationTimer.record(durationMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        
        recordEventTimestamp("authz_success");
        updateUserEventCount(userId, "authz_success");
        
        log.debug("Recorded authorization success: user={}, endpoint={} {}, role={}, duration={}ms", 
                userId, method, endpoint, role, durationMs);
    }

    /**
     * Records a failed authorization event.
     * 
     * @param userId User ID
     * @param endpoint Endpoint accessed
     * @param method HTTP method
     * @param requiredRole Required role
     * @param userRoles User's roles
     * @param sourceIp Source IP address
     * @param durationMs Authorization duration in milliseconds
     */
    public void recordAuthorizationFailure(String userId, String endpoint, String method, 
                                         String requiredRole, List<String> userRoles, 
                                         String sourceIp, long durationMs) {
        authzFailureCounter.increment();
        authorizationTimer.record(durationMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        
        recordEventTimestamp("authz_failure");
        updateUserEventCount(userId, "authz_failure");
        updateIpEventCount(sourceIp, "authz_failure");
        updateEndpointDenialCount(endpoint, method);
        
        log.debug("Recorded authorization failure: user={}, endpoint={} {}, required={}, userRoles={}, duration={}ms", 
                userId, method, endpoint, requiredRole, userRoles, durationMs);
    }

    /**
     * Records a JWT validation success event.
     * 
     * @param tokenId Token ID (masked)
     * @param userId User ID
     * @param durationMs Validation duration in milliseconds
     */
    public void recordJwtValidationSuccess(String tokenId, String userId, long durationMs) {
        jwtValidationSuccessCounter.increment();
        jwtValidationTimer.record(durationMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        
        recordEventTimestamp("jwt_success");
        updateUserEventCount(userId, "jwt_success");
        
        log.debug("Recorded JWT validation success: tokenId={}, user={}, duration={}ms", 
                tokenId, userId, durationMs);
    }

    /**
     * Records a JWT validation failure event.
     * 
     * @param tokenId Token ID (masked)
     * @param errorCode Error code
     * @param sourceIp Source IP address
     * @param durationMs Validation duration in milliseconds
     */
    public void recordJwtValidationFailure(String tokenId, String errorCode, String sourceIp, long durationMs) {
        jwtValidationFailureCounter.increment();
        jwtValidationTimer.record(durationMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        
        if ("EXPIRED".equals(errorCode)) {
            jwtExpirationCounter.increment();
        }
        
        recordEventTimestamp("jwt_failure");
        updateIpEventCount(sourceIp, "jwt_failure");
        
        log.debug("Recorded JWT validation failure: tokenId={}, error={}, ip={}, duration={}ms", 
                tokenId, errorCode, sourceIp, durationMs);
    }

    /**
     * Records a security event.
     * 
     * @param eventType Event type
     * @param userId User ID (optional)
     * @param sourceIp Source IP address (optional)
     * @param severity Severity level
     */
    public void recordSecurityEvent(String eventType, String userId, String sourceIp, String severity) {
        securityEventCounter.increment();
        
        recordEventTimestamp("security_event");
        if (userId != null) {
            updateUserEventCount(userId, "security_event");
        }
        if (sourceIp != null) {
            updateIpEventCount(sourceIp, "security_event");
        }
        
        // Check for suspicious activity
        if ("HIGH".equals(severity) || "CRITICAL".equals(severity)) {
            checkSuspiciousActivity(sourceIp, userId);
        }
        
        log.debug("Recorded security event: type={}, user={}, ip={}, severity={}", 
                eventType, userId, sourceIp, severity);
    }

    /**
     * Records a rate limit violation.
     * 
     * @param sourceIp Source IP address
     * @param endpoint Endpoint accessed
     * @param limit Rate limit that was exceeded
     */
    public void recordRateLimitViolation(String sourceIp, String endpoint, int limit) {
        rateLimitViolationCounter.increment();
        
        recordEventTimestamp("rate_limit_violation");
        updateIpEventCount(sourceIp, "rate_limit_violation");
        
        log.debug("Recorded rate limit violation: ip={}, endpoint={}, limit={}", 
                sourceIp, endpoint, limit);
    }

    /**
     * Gets authentication success rate (0.0 to 1.0).
     * 
     * @return Authentication success rate
     */
    public double getAuthenticationSuccessRate() {
        double successCount = authSuccessCounter.count();
        double failureCount = authFailureCounter.count();
        double totalCount = successCount + failureCount;
        
        return totalCount > 0 ? successCount / totalCount : 0.0;
    }

    /**
     * Gets authentication failure rate (0.0 to 1.0).
     * 
     * @return Authentication failure rate
     */
    public double getAuthenticationFailureRate() {
        double successCount = authSuccessCounter.count();
        double failureCount = authFailureCounter.count();
        double totalCount = successCount + failureCount;
        
        return totalCount > 0 ? failureCount / totalCount : 0.0;
    }

    /**
     * Gets the number of active sessions (estimated).
     * 
     * @return Number of active sessions
     */
    public double getActiveSessionCount() {
        // Estimate based on recent successful authentications
        LocalDateTime cutoff = LocalDateTime.now().minus(30, ChronoUnit.MINUTES);
        
        return userEventCounts.entrySet().stream()
                .filter(entry -> {
                    String key = entry.getKey();
                    return key.endsWith("_auth_success") && 
                           lastEventTimes.getOrDefault(key, LocalDateTime.MIN).isAfter(cutoff);
                })
                .count();
    }

    /**
     * Gets the number of IP addresses with suspicious activity.
     * 
     * @return Number of suspicious IP addresses
     */
    public double getSuspiciousIpCount() {
        LocalDateTime cutoff = LocalDateTime.now().minus(60, ChronoUnit.MINUTES);
        
        return ipAddressEventCounts.entrySet().stream()
                .filter(entry -> {
                    String key = entry.getKey();
                    return (key.contains("_auth_failure") || key.contains("_security_event")) &&
                           entry.getValue().get() >= SUSPICIOUS_ACTIVITY_THRESHOLD &&
                           lastEventTimes.getOrDefault(key, LocalDateTime.MIN).isAfter(cutoff);
                })
                .map(entry -> entry.getKey().split("_")[0]) // Extract IP address
                .distinct()
                .count();
    }

    /**
     * Gets endpoint denial statistics.
     * 
     * @return Map of endpoint to denial count
     */
    public Map<String, Long> getEndpointDenialStatistics() {
        Map<String, Long> stats = new HashMap<>();
        endpointDenialCounts.forEach((endpoint, count) -> {
            stats.put(endpoint, count.get());
        });
        return stats;
    }

    /**
     * Gets IP address event statistics.
     * 
     * @return Map of IP address to event count
     */
    public Map<String, Long> getIpAddressStatistics() {
        Map<String, Long> stats = new HashMap<>();
        ipAddressEventCounts.forEach((key, count) -> {
            stats.put(key, count.get());
        });
        return stats;
    }

    /**
     * Gets user event statistics.
     * 
     * @return Map of user to event count
     */
    public Map<String, Long> getUserEventStatistics() {
        Map<String, Long> stats = new HashMap<>();
        userEventCounts.forEach((key, count) -> {
            stats.put(key, count.get());
        });
        return stats;
    }

    /**
     * Gets comprehensive security metrics summary.
     * 
     * @return Security metrics summary
     */
    public SecurityMetricsSummary getSecurityMetricsSummary() {
        return SecurityMetricsSummary.builder()
                .authenticationSuccessCount((long) authSuccessCounter.count())
                .authenticationFailureCount((long) authFailureCounter.count())
                .authenticationSuccessRate(getAuthenticationSuccessRate())
                .authenticationFailureRate(getAuthenticationFailureRate())
                .authorizationSuccessCount((long) authzSuccessCounter.count())
                .authorizationFailureCount((long) authzFailureCounter.count())
                .jwtValidationSuccessCount((long) jwtValidationSuccessCounter.count())
                .jwtValidationFailureCount((long) jwtValidationFailureCounter.count())
                .securityEventCount((long) securityEventCounter.count())
                .suspiciousActivityCount((long) suspiciousActivityCounter.count())
                .bruteForceAttemptCount((long) bruteForceAttemptCounter.count())
                .rateLimitViolationCount((long) rateLimitViolationCounter.count())
                .activeSessionCount((long) getActiveSessionCount())
                .suspiciousIpCount((long) getSuspiciousIpCount())
                .lastUpdated(LocalDateTime.now())
                .build();
    }

    /**
     * Resets all metrics (for testing purposes).
     */
    public void resetMetrics() {
        endpointDenialCounts.clear();
        ipAddressEventCounts.clear();
        userEventCounts.clear();
        lastEventTimes.clear();
        eventTimestamps.clear();
        
        log.info("Security metrics have been reset");
    }

    /**
     * Records event timestamp for rate calculations.
     * 
     * @param eventType Event type
     */
    private void recordEventTimestamp(String eventType) {
        LocalDateTime now = LocalDateTime.now();
        eventTimestamps.computeIfAbsent(eventType, k -> new ArrayList<>()).add(now);
        
        // Clean up old timestamps
        LocalDateTime cutoff = now.minus(RATE_CALCULATION_WINDOW_MINUTES, ChronoUnit.MINUTES);
        eventTimestamps.get(eventType).removeIf(timestamp -> timestamp.isBefore(cutoff));
    }

    /**
     * Updates user event count.
     * 
     * @param userId User ID
     * @param eventType Event type
     */
    private void updateUserEventCount(String userId, String eventType) {
        String key = userId + "_" + eventType;
        userEventCounts.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
        lastEventTimes.put(key, LocalDateTime.now());
    }

    /**
     * Updates IP address event count.
     * 
     * @param sourceIp Source IP address
     * @param eventType Event type
     */
    private void updateIpEventCount(String sourceIp, String eventType) {
        String key = sourceIp + "_" + eventType;
        ipAddressEventCounts.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
        lastEventTimes.put(key, LocalDateTime.now());
    }

    /**
     * Updates endpoint denial count.
     * 
     * @param endpoint Endpoint
     * @param method HTTP method
     */
    private void updateEndpointDenialCount(String endpoint, String method) {
        String key = method + " " + endpoint;
        endpointDenialCounts.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
    }

    /**
     * Checks for brute force attempts.
     * 
     * @param sourceIp Source IP address
     */
    private void checkBruteForceAttempt(String sourceIp) {
        String key = sourceIp + "_auth_failure";
        AtomicLong failureCount = ipAddressEventCounts.get(key);
        
        if (failureCount != null && failureCount.get() >= BRUTE_FORCE_THRESHOLD) {
            bruteForceAttemptCounter.increment();
            
            log.warn("Brute force attempt detected from IP: {} with {} failures", 
                    sourceIp, failureCount.get());
        }
    }

    /**
     * Checks for suspicious activity.
     * 
     * @param sourceIp Source IP address
     * @param userId User ID
     */
    private void checkSuspiciousActivity(String sourceIp, String userId) {
        boolean suspicious = false;
        
        // Check IP-based suspicious activity
        if (sourceIp != null) {
            long ipEventCount = ipAddressEventCounts.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith(sourceIp + "_"))
                    .mapToLong(entry -> entry.getValue().get())
                    .sum();
            
            if (ipEventCount >= SUSPICIOUS_ACTIVITY_THRESHOLD) {
                suspicious = true;
            }
        }
        
        // Check user-based suspicious activity
        if (userId != null) {
            long userEventCount = userEventCounts.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith(userId + "_"))
                    .mapToLong(entry -> entry.getValue().get())
                    .sum();
            
            if (userEventCount >= SUSPICIOUS_ACTIVITY_THRESHOLD) {
                suspicious = true;
            }
        }
        
        if (suspicious) {
            suspiciousActivityCounter.increment();
            
            log.warn("Suspicious activity detected: ip={}, user={}", sourceIp, userId);
        }
    }

    /**
     * Scheduled task to calculate and update rates.
     */
    @Scheduled(fixedRate = 60000) // Every minute
    public void updateRates() {
        try {
            // Calculate authentication rates
            List<LocalDateTime> authSuccessEvents = eventTimestamps.get("auth_success");
            List<LocalDateTime> authFailureEvents = eventTimestamps.get("auth_failure");
            
            if (authSuccessEvents != null && authFailureEvents != null) {
                double successRate = authSuccessEvents.size() / (double) RATE_CALCULATION_WINDOW_MINUTES;
                double failureRate = authFailureEvents.size() / (double) RATE_CALCULATION_WINDOW_MINUTES;
                
                authSuccessRate.reset();
                authSuccessRate.add(successRate);
                
                authFailureRate.reset();
                authFailureRate.add(failureRate);
                
                // Check for high failure rate alert
                if (failureRate > HIGH_FAILURE_RATE_THRESHOLD) {
                    log.warn("High authentication failure rate detected: {} failures per minute", failureRate);
                }
            }
            
            log.debug("Updated security metrics rates");
        } catch (Exception e) {
            log.error("Error updating security metrics rates", e);
        }
    }

    /**
     * Security metrics summary data class.
     */
    public static class SecurityMetricsSummary {
        private final long authenticationSuccessCount;
        private final long authenticationFailureCount;
        private final double authenticationSuccessRate;
        private final double authenticationFailureRate;
        private final long authorizationSuccessCount;
        private final long authorizationFailureCount;
        private final long jwtValidationSuccessCount;
        private final long jwtValidationFailureCount;
        private final long securityEventCount;
        private final long suspiciousActivityCount;
        private final long bruteForceAttemptCount;
        private final long rateLimitViolationCount;
        private final long activeSessionCount;
        private final long suspiciousIpCount;
        private final LocalDateTime lastUpdated;

        private SecurityMetricsSummary(Builder builder) {
            this.authenticationSuccessCount = builder.authenticationSuccessCount;
            this.authenticationFailureCount = builder.authenticationFailureCount;
            this.authenticationSuccessRate = builder.authenticationSuccessRate;
            this.authenticationFailureRate = builder.authenticationFailureRate;
            this.authorizationSuccessCount = builder.authorizationSuccessCount;
            this.authorizationFailureCount = builder.authorizationFailureCount;
            this.jwtValidationSuccessCount = builder.jwtValidationSuccessCount;
            this.jwtValidationFailureCount = builder.jwtValidationFailureCount;
            this.securityEventCount = builder.securityEventCount;
            this.suspiciousActivityCount = builder.suspiciousActivityCount;
            this.bruteForceAttemptCount = builder.bruteForceAttemptCount;
            this.rateLimitViolationCount = builder.rateLimitViolationCount;
            this.activeSessionCount = builder.activeSessionCount;
            this.suspiciousIpCount = builder.suspiciousIpCount;
            this.lastUpdated = builder.lastUpdated;
        }

        // Getters
        public long getAuthenticationSuccessCount() { return authenticationSuccessCount; }
        public long getAuthenticationFailureCount() { return authenticationFailureCount; }
        public double getAuthenticationSuccessRate() { return authenticationSuccessRate; }
        public double getAuthenticationFailureRate() { return authenticationFailureRate; }
        public long getAuthorizationSuccessCount() { return authorizationSuccessCount; }
        public long getAuthorizationFailureCount() { return authorizationFailureCount; }
        public long getJwtValidationSuccessCount() { return jwtValidationSuccessCount; }
        public long getJwtValidationFailureCount() { return jwtValidationFailureCount; }
        public long getSecurityEventCount() { return securityEventCount; }
        public long getSuspiciousActivityCount() { return suspiciousActivityCount; }
        public long getBruteForceAttemptCount() { return bruteForceAttemptCount; }
        public long getRateLimitViolationCount() { return rateLimitViolationCount; }
        public long getActiveSessionCount() { return activeSessionCount; }
        public long getSuspiciousIpCount() { return suspiciousIpCount; }
        public LocalDateTime getLastUpdated() { return lastUpdated; }

        public static Builder builder() {
            return new Builder();
        }

        public static class Builder {
            private long authenticationSuccessCount;
            private long authenticationFailureCount;
            private double authenticationSuccessRate;
            private double authenticationFailureRate;
            private long authorizationSuccessCount;
            private long authorizationFailureCount;
            private long jwtValidationSuccessCount;
            private long jwtValidationFailureCount;
            private long securityEventCount;
            private long suspiciousActivityCount;
            private long bruteForceAttemptCount;
            private long rateLimitViolationCount;
            private long activeSessionCount;
            private long suspiciousIpCount;
            private LocalDateTime lastUpdated;

            public Builder authenticationSuccessCount(long authenticationSuccessCount) {
                this.authenticationSuccessCount = authenticationSuccessCount;
                return this;
            }

            public Builder authenticationFailureCount(long authenticationFailureCount) {
                this.authenticationFailureCount = authenticationFailureCount;
                return this;
            }

            public Builder authenticationSuccessRate(double authenticationSuccessRate) {
                this.authenticationSuccessRate = authenticationSuccessRate;
                return this;
            }

            public Builder authenticationFailureRate(double authenticationFailureRate) {
                this.authenticationFailureRate = authenticationFailureRate;
                return this;
            }

            public Builder authorizationSuccessCount(long authorizationSuccessCount) {
                this.authorizationSuccessCount = authorizationSuccessCount;
                return this;
            }

            public Builder authorizationFailureCount(long authorizationFailureCount) {
                this.authorizationFailureCount = authorizationFailureCount;
                return this;
            }

            public Builder jwtValidationSuccessCount(long jwtValidationSuccessCount) {
                this.jwtValidationSuccessCount = jwtValidationSuccessCount;
                return this;
            }

            public Builder jwtValidationFailureCount(long jwtValidationFailureCount) {
                this.jwtValidationFailureCount = jwtValidationFailureCount;
                return this;
            }

            public Builder securityEventCount(long securityEventCount) {
                this.securityEventCount = securityEventCount;
                return this;
            }

            public Builder suspiciousActivityCount(long suspiciousActivityCount) {
                this.suspiciousActivityCount = suspiciousActivityCount;
                return this;
            }

            public Builder bruteForceAttemptCount(long bruteForceAttemptCount) {
                this.bruteForceAttemptCount = bruteForceAttemptCount;
                return this;
            }

            public Builder rateLimitViolationCount(long rateLimitViolationCount) {
                this.rateLimitViolationCount = rateLimitViolationCount;
                return this;
            }

            public Builder activeSessionCount(long activeSessionCount) {
                this.activeSessionCount = activeSessionCount;
                return this;
            }

            public Builder suspiciousIpCount(long suspiciousIpCount) {
                this.suspiciousIpCount = suspiciousIpCount;
                return this;
            }

            public Builder lastUpdated(LocalDateTime lastUpdated) {
                this.lastUpdated = lastUpdated;
                return this;
            }

            public SecurityMetricsSummary build() {
                return new SecurityMetricsSummary(this);
            }
        }
    }
}