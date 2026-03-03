package com.example.tollTool.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Response DTO for system health status
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemHealthResponse {
    
    /**
     * Overall system status (HEALTHY/DEGRADED/UNHEALTHY)
     */
    private String overallStatus;
    
    /**
     * Timestamp when health check was performed
     */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;
    
    /**
     * Database health information
     */
    private DatabaseHealthInfo database;
    
    /**
     * Cache health information
     */
    private CacheHealthInfo cache;
    
    /**
     * Message queue health information
     */
    private MessageQueueHealthInfo messageQueue;
    
    /**
     * Performance metrics
     */
    private PerformanceMetrics performance;
    
    /**
     * Service status map
     */
    private Map<String, String> serviceStatuses;
    
    /**
     * Health status of individual system components
     */
    private Map<String, Object> components;
    
    /**
     * Additional system information
     */
    private Map<String, Object> info;
    
    /**
     * System uptime in milliseconds
     */
    private Long uptimeMillis;
    
    /**
     * System version information
     */
    private String version;
    
    /**
     * Environment information
     */
    private String environment;

    /**
     * Database health information
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DatabaseHealthInfo {
        private String status;
        private Long connectionCount;
        private Long activeConnections;
        private Double responseTimeMs;
        private String lastError;
    }

    /**
     * Cache health information
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CacheHealthInfo {
        private String status;
        private Long hitRate;
        private Long missRate;
        private Long evictionCount;
        private Long memoryUsage;
        private String lastError;
    }

    /**
     * Message queue health information
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MessageQueueHealthInfo {
        private String status;
        private Long queueDepth;
        private Long messagesProcessed;
        private Long failedMessages;
        private Double processingRate;
        private String lastError;
    }

    /**
     * Performance metrics
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PerformanceMetrics {
        private Double cpuUsage;
        private Double memoryUsage;
        private Double diskUsage;
        private Long requestsPerSecond;
        private Double averageResponseTime;
        private Long errorRate;
    }
}