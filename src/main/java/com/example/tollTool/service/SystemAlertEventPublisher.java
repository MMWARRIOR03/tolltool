package com.example.tollTool.service;

import com.example.tollTool.dto.event.LocationUpdateEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Service for publishing system-wide alert events to RabbitMQ.
 * Handles critical system issues, performance alerts, and infrastructure problems.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SystemAlertEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    /**
     * Publish a database connection failure alert
     * @param databaseName the name of the database
     * @param errorMessage the error message
     * @param connectionAttempts number of connection attempts made
     */
    public void publishDatabaseConnectionFailureAlert(String databaseName, String errorMessage, int connectionAttempts) {
        publishSystemAlert(
            "DATABASE_CONNECTION_FAILURE",
            9, // High severity
            String.format("Database connection failed: %s - %s", databaseName, errorMessage),
            Map.of(
                "databaseName", databaseName,
                "connectionAttempts", connectionAttempts,
                "errorMessage", errorMessage
            )
        );
    }

    /**
     * Publish a message queue connection failure alert
     * @param queueName the name of the queue
     * @param errorMessage the error message
     */
    public void publishMessageQueueFailureAlert(String queueName, String errorMessage) {
        publishSystemAlert(
            "MESSAGE_QUEUE_FAILURE",
            8, // High severity
            String.format("Message queue failure: %s - %s", queueName, errorMessage),
            Map.of(
                "queueName", queueName,
                "errorMessage", errorMessage
            )
        );
    }

    /**
     * Publish a high CPU usage alert
     * @param cpuUsagePercent the current CPU usage percentage
     * @param threshold the CPU usage threshold that was exceeded
     * @param duration the duration of high CPU usage in seconds
     */
    public void publishHighCPUUsageAlert(double cpuUsagePercent, double threshold, long duration) {
        publishSystemAlert(
            "HIGH_CPU_USAGE",
            6, // Medium severity
            String.format("High CPU usage detected: %.2f%% (threshold: %.2f%%) for %d seconds", 
                         cpuUsagePercent, threshold, duration),
            Map.of(
                "cpuUsagePercent", cpuUsagePercent,
                "threshold", threshold,
                "durationSeconds", duration
            )
        );
    }

    /**
     * Publish a high memory usage alert
     * @param memoryUsagePercent the current memory usage percentage
     * @param threshold the memory usage threshold that was exceeded
     * @param availableMemoryMB the available memory in MB
     */
    public void publishHighMemoryUsageAlert(double memoryUsagePercent, double threshold, long availableMemoryMB) {
        publishSystemAlert(
            "HIGH_MEMORY_USAGE",
            7, // Medium-high severity
            String.format("High memory usage detected: %.2f%% (threshold: %.2f%%), available: %dMB", 
                         memoryUsagePercent, threshold, availableMemoryMB),
            Map.of(
                "memoryUsagePercent", memoryUsagePercent,
                "threshold", threshold,
                "availableMemoryMB", availableMemoryMB
            )
        );
    }

    /**
     * Publish a disk space low alert
     * @param diskPath the disk path
     * @param freeSpaceGB the free space in GB
     * @param threshold the threshold in GB
     */
    public void publishDiskSpaceLowAlert(String diskPath, double freeSpaceGB, double threshold) {
        publishSystemAlert(
            "DISK_SPACE_LOW",
            8, // High severity
            String.format("Low disk space on %s: %.2fGB free (threshold: %.2fGB)", 
                         diskPath, freeSpaceGB, threshold),
            Map.of(
                "diskPath", diskPath,
                "freeSpaceGB", freeSpaceGB,
                "threshold", threshold
            )
        );
    }

    /**
     * Publish an external service unavailable alert
     * @param serviceName the name of the external service
     * @param serviceUrl the URL of the service
     * @param errorMessage the error message
     * @param responseTimeMs the response time in milliseconds (if available)
     */
    public void publishExternalServiceUnavailableAlert(String serviceName, String serviceUrl, 
                                                      String errorMessage, Long responseTimeMs) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("serviceName", serviceName);
        metadata.put("serviceUrl", serviceUrl);
        metadata.put("errorMessage", errorMessage);
        if (responseTimeMs != null) {
            metadata.put("responseTimeMs", responseTimeMs);
        }

        publishSystemAlert(
            "EXTERNAL_SERVICE_UNAVAILABLE",
            7, // Medium-high severity
            String.format("External service unavailable: %s (%s) - %s", serviceName, serviceUrl, errorMessage),
            metadata
        );
    }

    /**
     * Publish a high error rate alert
     * @param serviceName the name of the service
     * @param errorRate the current error rate percentage
     * @param threshold the error rate threshold
     * @param timeWindowMinutes the time window in minutes
     */
    public void publishHighErrorRateAlert(String serviceName, double errorRate, double threshold, int timeWindowMinutes) {
        publishSystemAlert(
            "HIGH_ERROR_RATE",
            8, // High severity
            String.format("High error rate in %s: %.2f%% (threshold: %.2f%%) over %d minutes", 
                         serviceName, errorRate, threshold, timeWindowMinutes),
            Map.of(
                "serviceName", serviceName,
                "errorRate", errorRate,
                "threshold", threshold,
                "timeWindowMinutes", timeWindowMinutes
            )
        );
    }

    /**
     * Publish a slow response time alert
     * @param serviceName the name of the service
     * @param averageResponseTimeMs the average response time in milliseconds
     * @param threshold the response time threshold in milliseconds
     * @param requestCount the number of requests in the measurement period
     */
    public void publishSlowResponseTimeAlert(String serviceName, long averageResponseTimeMs, 
                                           long threshold, int requestCount) {
        publishSystemAlert(
            "SLOW_RESPONSE_TIME",
            6, // Medium severity
            String.format("Slow response time in %s: %dms average (threshold: %dms) over %d requests", 
                         serviceName, averageResponseTimeMs, threshold, requestCount),
            Map.of(
                "serviceName", serviceName,
                "averageResponseTimeMs", averageResponseTimeMs,
                "threshold", threshold,
                "requestCount", requestCount
            )
        );
    }

    /**
     * Publish a security breach alert
     * @param alertType the type of security alert
     * @param sourceIP the source IP address (if available)
     * @param description the description of the security event
     * @param affectedResources the affected resources
     */
    public void publishSecurityBreachAlert(String alertType, String sourceIP, String description, String affectedResources) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("alertType", alertType);
        metadata.put("description", description);
        metadata.put("affectedResources", affectedResources);
        if (sourceIP != null) {
            metadata.put("sourceIP", sourceIP);
        }

        publishSystemAlert(
            "SECURITY_BREACH",
            10, // Critical severity
            String.format("Security breach detected: %s - %s", alertType, description),
            metadata
        );
    }

    /**
     * Publish a configuration error alert
     * @param configurationName the name of the configuration
     * @param errorMessage the error message
     * @param configValue the problematic configuration value
     */
    public void publishConfigurationErrorAlert(String configurationName, String errorMessage, String configValue) {
        publishSystemAlert(
            "CONFIGURATION_ERROR",
            7, // Medium-high severity
            String.format("Configuration error in %s: %s (value: %s)", configurationName, errorMessage, configValue),
            Map.of(
                "configurationName", configurationName,
                "errorMessage", errorMessage,
                "configValue", configValue
            )
        );
    }

    /**
     * Publish a license expiration alert
     * @param licenseName the name of the license
     * @param expirationDate the expiration date
     * @param daysUntilExpiration days until expiration
     */
    public void publishLicenseExpirationAlert(String licenseName, LocalDateTime expirationDate, int daysUntilExpiration) {
        int severity = daysUntilExpiration <= 7 ? 9 : (daysUntilExpiration <= 30 ? 7 : 5);
        
        publishSystemAlert(
            "LICENSE_EXPIRATION",
            severity,
            String.format("License expiring: %s expires on %s (%d days remaining)", 
                         licenseName, expirationDate, daysUntilExpiration),
            Map.of(
                "licenseName", licenseName,
                "expirationDate", expirationDate.toString(),
                "daysUntilExpiration", daysUntilExpiration
            )
        );
    }

    /**
     * Generic method to publish system alerts
     * @param alertType the type of alert
     * @param severity severity level (1-10, where 10 is critical)
     * @param message alert message
     * @param metadata additional alert metadata
     */
    private void publishSystemAlert(String alertType, int severity, String message, Map<String, Object> metadata) {
        try {
            // Create a location update event structure for system alerts
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventType("SYSTEM_ALERT")
                .vehicleId("SYSTEM")
                .source("SystemAlertEventPublisher")
                .latitude(BigDecimal.ZERO)
                .longitude(BigDecimal.ZERO)
                .speed(BigDecimal.ZERO)
                .previousZone(alertType)
                .currentZone(String.format("SEVERITY_%d", severity))
                .timestamp(LocalDateTime.now())
                .build();

            String routingKey = String.format("system.alert.%s.severity.%d", alertType.toLowerCase(), severity);

            rabbitTemplate.convertAndSend(
                "toll.system.exchange",
                routingKey,
                event
            );

            log.warn("Published system alert: type={}, severity={}, message={}, metadata={}", 
                    alertType, severity, message, metadata);

        } catch (Exception e) {
            log.error("Failed to publish system alert: type={}, message={}", alertType, message, e);
        }
    }
}