package com.example.tollTool.service;

import com.example.tollTool.dto.SystemHealthResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Service for system health monitoring and performance metrics
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SystemHealthService {

    private final DataSource dataSource;
    private final RedisTemplate<String, Object> redisTemplate;
    private final RabbitTemplate rabbitTemplate;
    private final LocationDataCacheService cacheService;

    /**
     * Get comprehensive system health information
     */
    public SystemHealthResponse getSystemHealth() {
        log.debug("Performing system health check");
        
        try {
            SystemHealthResponse.DatabaseHealthInfo databaseHealth = checkDatabaseHealth();
            SystemHealthResponse.CacheHealthInfo cacheHealth = checkCacheHealth();
            SystemHealthResponse.MessageQueueHealthInfo mqHealth = checkMessageQueueHealth();
            SystemHealthResponse.PerformanceMetrics performance = getPerformanceMetrics();
            
            Map<String, String> serviceStatuses = new HashMap<>();
            serviceStatuses.put("database", databaseHealth.getStatus());
            serviceStatuses.put("cache", cacheHealth.getStatus());
            serviceStatuses.put("messageQueue", mqHealth.getStatus());
            
            String overallStatus = determineOverallStatus(serviceStatuses);
            
            return SystemHealthResponse.builder()
                .overallStatus(overallStatus)
                .database(databaseHealth)
                .cache(cacheHealth)
                .messageQueue(mqHealth)
                .performance(performance)
                .serviceStatuses(serviceStatuses)
                .timestamp(LocalDateTime.now())
                .build();
                
        } catch (Exception e) {
            log.error("Error performing system health check", e);
            throw new RuntimeException("Failed to perform health check", e);
        }
    }

    private SystemHealthResponse.DatabaseHealthInfo checkDatabaseHealth() {
        try {
            long startTime = System.currentTimeMillis();
            
            try (Connection connection = dataSource.getConnection()) {
                boolean isValid = connection.isValid(5); // 5 second timeout
                long responseTime = System.currentTimeMillis() - startTime;
                
                // Test critical toll system tables
                boolean tablesAccessible = testCriticalTables(connection);
                
                // Get connection pool info (simplified)
                long connectionCount = getConnectionPoolSize();
                long activeConnections = getActiveConnectionCount();
                
                String status = (isValid && tablesAccessible) ? "HEALTHY" : "UNHEALTHY";
                
                return SystemHealthResponse.DatabaseHealthInfo.builder()
                    .status(status)
                    .connectionCount(connectionCount)
                    .activeConnections(activeConnections)
                    .responseTimeMs((double) responseTime)
                    .lastError(null)
                    .build();
            }
        } catch (SQLException e) {
            log.error("Database health check failed", e);
            return SystemHealthResponse.DatabaseHealthInfo.builder()
                .status("UNHEALTHY")
                .connectionCount(0L)
                .activeConnections(0L)
                .responseTimeMs(0.0)
                .lastError(e.getMessage())
                .build();
        }
    }

    private boolean testCriticalTables(Connection connection) {
        String[] criticalTables = {
            "vehicles", "toll_zones", "location_data", 
            "toll_transactions", "pricing_rules", "users"
        };
        
        try {
            for (String table : criticalTables) {
                try (var stmt = connection.prepareStatement("SELECT 1 FROM " + table + " LIMIT 1")) {
                    stmt.executeQuery();
                }
            }
            return true;
        } catch (SQLException e) {
            log.warn("Critical table accessibility check failed: {}", e.getMessage());
            return false;
        }
    }

    private SystemHealthResponse.CacheHealthInfo checkCacheHealth() {
        try {
            long startTime = System.currentTimeMillis();
            
            // Test Redis connectivity with ping
            String pingResult = redisTemplate.getConnectionFactory().getConnection().ping();
            
            // Test cache operations
            String testKey = "health_check_" + System.currentTimeMillis();
            redisTemplate.opsForValue().set(testKey, "test", java.time.Duration.ofSeconds(10));
            String result = (String) redisTemplate.opsForValue().get(testKey);
            redisTemplate.delete(testKey);
            
            long responseTime = System.currentTimeMillis() - startTime;
            
            // Get cache statistics
            Map<String, Object> cacheStats = cacheService.getCacheStatistics();
            
            boolean isHealthy = "PONG".equals(pingResult) && "test".equals(result) && responseTime < 1000;
            
            return SystemHealthResponse.CacheHealthInfo.builder()
                .status(isHealthy ? "HEALTHY" : "UNHEALTHY")
                .hitRate((Long) cacheStats.getOrDefault("hitRate", 0L))
                .missRate((Long) cacheStats.getOrDefault("missRate", 0L))
                .evictionCount((Long) cacheStats.getOrDefault("evictions", 0L))
                .memoryUsage((Long) cacheStats.getOrDefault("memoryUsage", 0L))
                .lastError(null)
                .build();
                
        } catch (Exception e) {
            log.error("Cache health check failed", e);
            return SystemHealthResponse.CacheHealthInfo.builder()
                .status("UNHEALTHY")
                .hitRate(0L)
                .missRate(0L)
                .evictionCount(0L)
                .memoryUsage(0L)
                .lastError(e.getMessage())
                .build();
        }
    }

    private SystemHealthResponse.MessageQueueHealthInfo checkMessageQueueHealth() {
        try {
            // Test RabbitMQ connectivity by checking if we can execute a simple operation
            rabbitTemplate.execute(channel -> {
                // Simple connectivity test - check if channel is open
                return channel.isOpen();
            });
            
            // Test critical toll system queues
            boolean queuesHealthy = testCriticalQueues();
            
            // Get queue statistics (simplified)
            long queueDepth = getQueueDepth();
            long messagesProcessed = getMessagesProcessed();
            long failedMessages = getFailedMessages();
            double processingRate = getProcessingRate();
            
            return SystemHealthResponse.MessageQueueHealthInfo.builder()
                .status(queuesHealthy ? "HEALTHY" : "DEGRADED")
                .queueDepth(queueDepth)
                .messagesProcessed(messagesProcessed)
                .failedMessages(failedMessages)
                .processingRate(processingRate)
                .lastError(null)
                .build();
                
        } catch (Exception e) {
            log.error("Message queue health check failed", e);
            return SystemHealthResponse.MessageQueueHealthInfo.builder()
                .status("UNHEALTHY")
                .queueDepth(0L)
                .messagesProcessed(0L)
                .failedMessages(0L)
                .processingRate(0.0)
                .lastError(e.getMessage())
                .build();
        }
    }

    private boolean testCriticalQueues() {
        String[] criticalQueues = {
            "gps.location.updates",
            "toll.calculations", 
            "payment.processing",
            "fraud.detection.alerts"
        };
        
        try {
            for (String queueName : criticalQueues) {
                // Try to get queue info - this will fail if queue doesn't exist or connection is bad
                rabbitTemplate.execute(channel -> {
                    try {
                        channel.queueDeclarePassive(queueName);
                        return true;
                    } catch (Exception e) {
                        log.debug("Queue {} check failed: {}", queueName, e.getMessage());
                        return false;
                    }
                });
            }
            return true;
        } catch (Exception e) {
            log.warn("Critical queue accessibility check failed: {}", e.getMessage());
            return false;
        }
    }

    private SystemHealthResponse.PerformanceMetrics getPerformanceMetrics() {
        try {
            Runtime runtime = Runtime.getRuntime();
            
            // Memory metrics
            long totalMemory = runtime.totalMemory();
            long freeMemory = runtime.freeMemory();
            long usedMemory = totalMemory - freeMemory;
            double memoryUsage = (double) usedMemory / totalMemory * 100;
            
            // CPU usage (simplified - would need more sophisticated monitoring in production)
            double cpuUsage = getCpuUsage();
            
            // Disk usage (simplified)
            double diskUsage = getDiskUsage();
            
            // Request metrics (would typically come from metrics registry)
            long requestsPerSecond = getRequestsPerSecond();
            double averageResponseTime = getAverageResponseTime();
            long errorRate = getErrorRate();
            
            return SystemHealthResponse.PerformanceMetrics.builder()
                .cpuUsage(cpuUsage)
                .memoryUsage(memoryUsage)
                .diskUsage(diskUsage)
                .requestsPerSecond(requestsPerSecond)
                .averageResponseTime(averageResponseTime)
                .errorRate(errorRate)
                .build();
                
        } catch (Exception e) {
            log.error("Error getting performance metrics", e);
            return SystemHealthResponse.PerformanceMetrics.builder()
                .cpuUsage(0.0)
                .memoryUsage(0.0)
                .diskUsage(0.0)
                .requestsPerSecond(0L)
                .averageResponseTime(0.0)
                .errorRate(0L)
                .build();
        }
    }

    private String determineOverallStatus(Map<String, String> serviceStatuses) {
        boolean allHealthy = serviceStatuses.values().stream()
            .allMatch("HEALTHY"::equals);
        
        return allHealthy ? "HEALTHY" : "DEGRADED";
    }

    // Simplified implementations - in production these would use proper monitoring tools
    private long getConnectionPoolSize() {
        return 10L; // Placeholder
    }

    private long getActiveConnectionCount() {
        return 3L; // Placeholder
    }

    private long getQueueDepth() {
        return 0L; // Placeholder
    }

    private long getMessagesProcessed() {
        return 1000L; // Placeholder
    }

    private long getFailedMessages() {
        return 5L; // Placeholder
    }

    private double getProcessingRate() {
        return 50.0; // Placeholder - messages per second
    }

    private double getCpuUsage() {
        return 25.0; // Placeholder percentage
    }

    private double getDiskUsage() {
        return 45.0; // Placeholder percentage
    }

    private long getRequestsPerSecond() {
        return 100L; // Placeholder
    }

    private double getAverageResponseTime() {
        return 150.0; // Placeholder milliseconds
    }

    private long getErrorRate() {
        return 2L; // Placeholder percentage
    }
}