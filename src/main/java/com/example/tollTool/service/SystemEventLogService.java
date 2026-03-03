package com.example.tollTool.service;

import com.example.tollTool.entity.SystemEventLog;
import com.example.tollTool.repository.SystemEventLogRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.ThreadMXBean;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Service for logging system events and operational activities.
 * Provides comprehensive system monitoring and event tracking.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SystemEventLogService {

    private final SystemEventLogRepository systemEventLogRepository;
    private final ObjectMapper objectMapper;

    @Value("${spring.application.name:toll-system}")
    private String applicationName;

    @Value("${spring.profiles.active:production}")
    private String environment;

    private final MemoryMXBean memoryMXBean = ManagementFactory.getMemoryMXBean();
    private final ThreadMXBean threadMXBean = ManagementFactory.getThreadMXBean();

    /**
     * Logs a system event.
     */
    @Async("auditExecutor")
    public void logSystemEvent(String eventType, String component, String severity,
                              String message, String details, Map<String, Object> metadata) {
        try {
            String correlationId = generateCorrelationId();
            
            SystemEventLog eventLog = SystemEventLog.builder()
                    .eventType(eventType)
                    .component(component)
                    .severity(severity)
                    .message(message)
                    .details(details)
                    .correlationId(correlationId)
                    .metadata(serializeToJson(metadata))
                    .hostname(getHostname())
                    .environment(environment)
                    .version(getApplicationVersion())
                    .memoryUsageMb(getCurrentMemoryUsageMb())
                    .cpuUsagePercent(getCurrentCpuUsage())
                    .threadCount(getCurrentThreadCount())
                    .timestamp(LocalDateTime.now())
                    .build();

            systemEventLogRepository.save(eventLog);

            // Log to application logs based on severity
            switch (severity) {
                case "CRITICAL" -> log.error("SYSTEM EVENT [{}]: {} - {} | {}", component, eventType, message, details);
                case "HIGH" -> log.warn("SYSTEM EVENT [{}]: {} - {} | {}", component, eventType, message, details);
                case "MEDIUM" -> log.info("SYSTEM EVENT [{}]: {} - {} | {}", component, eventType, message, details);
                default -> log.debug("SYSTEM EVENT [{}]: {} - {} | {}", component, eventType, message, details);
            }

        } catch (Exception e) {
            log.error("Failed to log system event: eventType={}, component={}, message={}", eventType, component, message, e);
        }
    }

    /**
     * Logs a system startup event.
     */
    @Async("auditExecutor")
    public void logSystemStartup() {
        Map<String, Object> metadata = Map.of(
                "javaVersion", System.getProperty("java.version"),
                "osName", System.getProperty("os.name"),
                "osVersion", System.getProperty("os.version"),
                "availableProcessors", Runtime.getRuntime().availableProcessors(),
                "maxMemoryMb", Runtime.getRuntime().maxMemory() / (1024 * 1024)
        );

        logSystemEvent("SYSTEM_START", "APPLICATION", "MEDIUM",
                "System startup completed", "Application started successfully", metadata);
    }

    /**
     * Logs a system shutdown event.
     */
    @Async("auditExecutor")
    public void logSystemShutdown(String reason) {
        Map<String, Object> metadata = Map.of(
                "shutdownReason", reason,
                "uptime", getUptimeMillis()
        );

        logSystemEvent("SYSTEM_STOP", "APPLICATION", "MEDIUM",
                "System shutdown initiated", "Application shutdown: " + reason, metadata);
    }

    /**
     * Logs an error event.
     */
    @Async("auditExecutor")
    public void logError(String component, String message, String details, Throwable throwable) {
        Map<String, Object> metadata = Map.of(
                "exceptionClass", throwable != null ? throwable.getClass().getSimpleName() : "Unknown",
                "stackTrace", throwable != null ? getStackTrace(throwable) : "No stack trace available"
        );

        logSystemEvent("ERROR", component, "HIGH", message, details, metadata);
    }

    /**
     * Logs a warning event.
     */
    @Async("auditExecutor")
    public void logWarning(String component, String message, String details) {
        logSystemEvent("WARNING", component, "MEDIUM", message, details, null);
    }

    /**
     * Logs an info event.
     */
    @Async("auditExecutor")
    public void logInfo(String component, String message, String details) {
        logSystemEvent("INFO", component, "LOW", message, details, null);
    }

    /**
     * Logs a performance alert.
     */
    @Async("auditExecutor")
    public void logPerformanceAlert(String component, String metric, double value, double threshold,
                                  long processingTimeMs) {
        Map<String, Object> metadata = Map.of(
                "metric", metric,
                "value", value,
                "threshold", threshold,
                "processingTimeMs", processingTimeMs
        );

        String message = String.format("Performance threshold exceeded: %s = %.2f (threshold: %.2f)", metric, value, threshold);
        
        SystemEventLog eventLog = SystemEventLog.builder()
                .eventType("PERFORMANCE_ALERT")
                .component(component)
                .severity("HIGH")
                .message(message)
                .details("Performance metric exceeded configured threshold")
                .correlationId(generateCorrelationId())
                .metadata(serializeToJson(metadata))
                .hostname(getHostname())
                .environment(environment)
                .version(getApplicationVersion())
                .processingTimeMs(processingTimeMs)
                .memoryUsageMb(getCurrentMemoryUsageMb())
                .cpuUsagePercent(getCurrentCpuUsage())
                .threadCount(getCurrentThreadCount())
                .timestamp(LocalDateTime.now())
                .build();

        systemEventLogRepository.save(eventLog);

        log.warn("PERFORMANCE ALERT [{}]: {}", component, message);
    }

    /**
     * Logs a health check event.
     */
    @Async("auditExecutor")
    public void logHealthCheck(String component, boolean isHealthy, String details, long responseTimeMs) {
        String eventType = "HEALTH_CHECK";
        String severity = isHealthy ? "LOW" : "HIGH";
        String message = String.format("Health check %s for %s (response time: %dms)", 
                isHealthy ? "passed" : "failed", component, responseTimeMs);

        Map<String, Object> metadata = Map.of(
                "isHealthy", isHealthy,
                "responseTimeMs", responseTimeMs,
                "component", component
        );

        SystemEventLog eventLog = SystemEventLog.builder()
                .eventType(eventType)
                .component(component)
                .severity(severity)
                .message(message)
                .details(details)
                .correlationId(generateCorrelationId())
                .metadata(serializeToJson(metadata))
                .hostname(getHostname())
                .environment(environment)
                .version(getApplicationVersion())
                .processingTimeMs(responseTimeMs)
                .memoryUsageMb(getCurrentMemoryUsageMb())
                .cpuUsagePercent(getCurrentCpuUsage())
                .threadCount(getCurrentThreadCount())
                .timestamp(LocalDateTime.now())
                .build();

        systemEventLogRepository.save(eventLog);

        if (!isHealthy) {
            log.warn("HEALTH CHECK FAILED [{}]: {} | {}", component, message, details);
        } else {
            log.debug("HEALTH CHECK PASSED [{}]: {}", component, message);
        }
    }

    /**
     * Marks a system event as resolved.
     */
    public void markEventAsResolved(Long eventId, String resolvedBy, String resolutionNotes) {
        try {
            SystemEventLog eventLog = systemEventLogRepository.findById(eventId).orElse(null);
            if (eventLog != null) {
                eventLog.markAsResolved(resolvedBy, resolutionNotes);
                systemEventLogRepository.save(eventLog);
                
                log.info("System event {} marked as resolved by {}: {}", eventId, resolvedBy, resolutionNotes);
            }
        } catch (Exception e) {
            log.error("Failed to mark system event {} as resolved", eventId, e);
        }
    }

    /**
     * Gets system event statistics.
     */
    public Map<String, Object> getSystemEventStatistics(LocalDateTime startTime, LocalDateTime endTime) {
        try {
            List<Object[]> componentStats = systemEventLogRepository.getSystemEventStatisticsByComponent(startTime, endTime);
            List<Object[]> typeStats = systemEventLogRepository.getSystemEventStatisticsByType(startTime, endTime);
            List<Object[]> hourlyStats = systemEventLogRepository.getHourlySystemEventCounts(startTime, endTime);
            List<Object[]> performanceStats = systemEventLogRepository.getPerformanceMetricsByComponent(startTime, endTime);
            List<Object[]> errorStats = systemEventLogRepository.getErrorFrequencyByComponent(startTime, endTime);
            List<Object[]> healthTrends = systemEventLogRepository.getSystemHealthTrends(startTime, endTime);
            List<Object[]> unresolvedCounts = systemEventLogRepository.countUnresolvedEventsBySeverity();

            return Map.of(
                    "componentStatistics", componentStats,
                    "typeStatistics", typeStats,
                    "hourlyStatistics", hourlyStats,
                    "performanceStatistics", performanceStats,
                    "errorStatistics", errorStats,
                    "healthTrends", healthTrends,
                    "unresolvedEventCounts", unresolvedCounts
            );
        } catch (Exception e) {
            log.error("Failed to get system event statistics", e);
            return Map.of("error", "Failed to retrieve statistics");
        }
    }

    /**
     * Gets unresolved critical events.
     */
    public List<SystemEventLog> getUnresolvedCriticalEvents() {
        return systemEventLogRepository.findUnresolvedCriticalEvents();
    }

    /**
     * Gets events with high processing time.
     */
    public List<SystemEventLog> getHighProcessingTimeEvents(long thresholdMs, int hours) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        return systemEventLogRepository.findHighProcessingTimeEvents(thresholdMs, since);
    }

    /**
     * Gets events by trace ID for distributed tracing.
     */
    public List<SystemEventLog> getEventsByTraceId(String traceId) {
        return systemEventLogRepository.findByTraceIdOrderByTimestampAsc(traceId);
    }

    /**
     * Cleans up old system event logs.
     */
    public long cleanupOldEventLogs(int daysToKeep) {
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(daysToKeep);
        long deletedCount = systemEventLogRepository.deleteByTimestampBefore(cutoffDate);
        
        log.info("Cleaned up {} old system event logs older than {} days", deletedCount, daysToKeep);
        return deletedCount;
    }

    /**
     * Gets current memory usage in MB.
     */
    private Long getCurrentMemoryUsageMb() {
        try {
            return memoryMXBean.getHeapMemoryUsage().getUsed() / (1024 * 1024);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Gets current CPU usage percentage (approximation).
     */
    private Double getCurrentCpuUsage() {
        try {
            // This is a simplified CPU usage calculation
            // In production, you might want to use a more sophisticated approach
            return (double) Runtime.getRuntime().availableProcessors() * 100.0 / 
                   Runtime.getRuntime().totalMemory() * Runtime.getRuntime().freeMemory();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Gets current thread count.
     */
    private Integer getCurrentThreadCount() {
        try {
            return threadMXBean.getThreadCount();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Gets hostname.
     */
    private String getHostname() {
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "unknown";
        }
    }

    /**
     * Gets application version.
     */
    private String getApplicationVersion() {
        return getClass().getPackage().getImplementationVersion() != null ? 
               getClass().getPackage().getImplementationVersion() : "unknown";
    }

    /**
     * Gets application uptime in milliseconds.
     */
    private long getUptimeMillis() {
        return ManagementFactory.getRuntimeMXBean().getUptime();
    }

    /**
     * Gets stack trace as string.
     */
    private String getStackTrace(Throwable throwable) {
        java.io.StringWriter sw = new java.io.StringWriter();
        java.io.PrintWriter pw = new java.io.PrintWriter(sw);
        throwable.printStackTrace(pw);
        return sw.toString();
    }

    /**
     * Generates a correlation ID for tracking related events.
     */
    private String generateCorrelationId() {
        return "SYS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /**
     * Serializes object to JSON string.
     */
    private String serializeToJson(Object object) {
        if (object == null) return null;
        
        try {
            return objectMapper.writeValueAsString(object);
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize object to JSON: {}", e.getMessage());
            return object.toString();
        }
    }
}