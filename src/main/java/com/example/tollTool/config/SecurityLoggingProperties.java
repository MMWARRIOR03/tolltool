package com.example.tollTool.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration properties for security logging.
 * Allows runtime configuration of logging levels and behavior.
 */
@Data
@Component
@ConfigurationProperties(prefix = "toll.security.logging")
public class SecurityLoggingProperties {

    /**
     * Enable or disable security debug logging
     */
    private boolean debugEnabled = false;

    /**
     * Enable or disable authentication flow logging
     */
    private boolean authenticationLoggingEnabled = true;

    /**
     * Enable or disable authorization failure logging
     */
    private boolean authorizationLoggingEnabled = true;

    /**
     * Enable or disable JWT token validation logging
     */
    private boolean jwtLoggingEnabled = true;

    /**
     * Enable or disable request correlation ID generation
     */
    private boolean correlationIdEnabled = true;

    /**
     * Enable or disable detailed error logging
     */
    private boolean detailedErrorLogging = true;

    /**
     * Enable or disable performance logging
     */
    private boolean performanceLoggingEnabled = false;

    /**
     * Enable or disable security event aggregation
     */
    private boolean eventAggregationEnabled = true;

    /**
     * Log level for authentication events (DEBUG, INFO, WARN, ERROR)
     */
    private String authenticationLogLevel = "INFO";

    /**
     * Log level for authorization events (DEBUG, INFO, WARN, ERROR)
     */
    private String authorizationLogLevel = "WARN";

    /**
     * Log level for JWT validation events (DEBUG, INFO, WARN, ERROR)
     */
    private String jwtLogLevel = "DEBUG";

    /**
     * Log level for security audit events (DEBUG, INFO, WARN, ERROR)
     */
    private String auditLogLevel = "INFO";

    /**
     * Maximum number of log entries to keep in memory for analysis
     */
    private int maxLogEntriesInMemory = 1000;

    /**
     * Interval in minutes for log analysis and aggregation
     */
    private int logAnalysisIntervalMinutes = 60;

    /**
     * Enable or disable sensitive data masking in logs
     */
    private boolean maskSensitiveData = true;

    /**
     * Enable or disable IP address logging
     */
    private boolean logIpAddresses = true;

    /**
     * Enable or disable user agent logging
     */
    private boolean logUserAgents = true;

    /**
     * Enable or disable request headers logging
     */
    private boolean logRequestHeaders = false;

    /**
     * Enable or disable response headers logging
     */
    private boolean logResponseHeaders = false;

    /**
     * Threshold for suspicious activity detection (number of events)
     */
    private int suspiciousActivityThreshold = 10;

    /**
     * Time window in minutes for suspicious activity detection
     */
    private int suspiciousActivityWindowMinutes = 60;

    /**
     * Enable or disable automatic log cleanup
     */
    private boolean autoLogCleanupEnabled = true;

    /**
     * Number of days to retain security logs
     */
    private int logRetentionDays = 90;

    /**
     * Enable or disable log compression
     */
    private boolean logCompressionEnabled = true;

    /**
     * Enable or disable structured JSON logging
     */
    private boolean structuredLoggingEnabled = false;

    /**
     * Custom log format pattern
     */
    private String customLogPattern = "%d{yyyy-MM-dd HH:mm:ss.SSS} [%X{requestId:-}] [%X{userId:-}] %-5level %logger{36} - %msg%n";

    /**
     * Enable or disable log sampling for high-volume events
     */
    private boolean logSamplingEnabled = false;

    /**
     * Sampling rate (0.0 to 1.0) for high-volume events
     */
    private double logSamplingRate = 0.1;

    /**
     * Enable or disable async logging
     */
    private boolean asyncLoggingEnabled = true;

    /**
     * Async logging queue size
     */
    private int asyncLoggingQueueSize = 1000;

    /**
     * Enable or disable log forwarding to external systems
     */
    private boolean logForwardingEnabled = false;

    /**
     * External log forwarding endpoint
     */
    private String logForwardingEndpoint;

    /**
     * Log forwarding batch size
     */
    private int logForwardingBatchSize = 100;

    /**
     * Log forwarding interval in seconds
     */
    private int logForwardingIntervalSeconds = 60;
}