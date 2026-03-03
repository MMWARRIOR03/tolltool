package com.example.tollTool.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration properties for security health checks.
 * Allows customization of health check thresholds and behavior.
 */
@Data
@Component
@ConfigurationProperties(prefix = "toll.security.health")
public class SecurityHealthProperties {

    /**
     * Maximum acceptable time for JWT validation in milliseconds
     */
    private long jwtValidationTimeoutMs = 1000;

    /**
     * Maximum acceptable time for authentication response in milliseconds
     */
    private long authResponseTimeoutMs = 5000;

    /**
     * Maximum acceptable failure rate (0.0 to 1.0)
     */
    private double maxFailureRate = 0.20;

    /**
     * Minimum number of operations required for meaningful assessment
     */
    private int minOperationsForAssessment = 10;

    /**
     * Threshold in minutes for considering metrics stale
     */
    private int metricsStalenessThresholdMinutes = 60;

    /**
     * Interval in minutes between health checks
     */
    private int checkIntervalMinutes = 5;

    /**
     * Enable detailed health checks (may impact performance)
     */
    private boolean enableDetailedChecks = true;

    /**
     * Enable performance-based health checks
     */
    private boolean enablePerformanceChecks = true;

    /**
     * Maximum acceptable suspicious activity count
     */
    private long maxSuspiciousActivityCount = 10;

    /**
     * Maximum acceptable brute force attempts
     */
    private long maxBruteForceAttempts = 5;

    /**
     * Maximum acceptable rate limit violations
     */
    private long maxRateLimitViolations = 25;

    /**
     * Enable automatic health check alerts
     */
    private boolean enableHealthAlerts = true;

    /**
     * Health check alert cooldown period in minutes
     */
    private int healthAlertCooldownMinutes = 15;

    /**
     * Enable health check metrics collection
     */
    private boolean enableHealthMetrics = true;

    /**
     * Health check timeout in milliseconds
     */
    private long healthCheckTimeoutMs = 10000;

    /**
     * Enable circuit breaker for health checks
     */
    private boolean enableCircuitBreaker = false;

    /**
     * Circuit breaker failure threshold
     */
    private int circuitBreakerFailureThreshold = 5;

    /**
     * Circuit breaker recovery timeout in milliseconds
     */
    private long circuitBreakerRecoveryTimeoutMs = 60000;
}