package com.example.tollTool.repository;

import com.example.tollTool.entity.SystemEventLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository for SystemEventLog entity.
 * Provides methods for querying and managing system event logs.
 */
@Repository
public interface SystemEventLogRepository extends JpaRepository<SystemEventLog, Long> {

    /**
     * Finds system events by event type.
     */
    List<SystemEventLog> findByEventTypeAndTimestampBetweenOrderByTimestampDesc(
            String eventType, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Finds system events by component.
     */
    List<SystemEventLog> findByComponentAndTimestampBetweenOrderByTimestampDesc(
            String component, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Finds system events by severity level.
     */
    List<SystemEventLog> findBySeverityAndTimestampAfterOrderByTimestampDesc(
            String severity, LocalDateTime timestamp);

    /**
     * Finds unresolved system events.
     */
    List<SystemEventLog> findByIsResolvedAndSeverityInAndTimestampAfterOrderByTimestampDesc(
            Boolean isResolved, List<String> severities, LocalDateTime timestamp);

    /**
     * Finds system events by correlation ID.
     */
    List<SystemEventLog> findByCorrelationIdOrderByTimestampDesc(String correlationId);

    /**
     * Gets system event statistics by component.
     */
    @Query("SELECT s.component, s.severity, COUNT(s) as eventCount " +
           "FROM SystemEventLog s " +
           "WHERE s.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY s.component, s.severity " +
           "ORDER BY eventCount DESC")
    List<Object[]> getSystemEventStatisticsByComponent(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Gets system event statistics by event type.
     */
    @Query("SELECT s.eventType, COUNT(s) as eventCount " +
           "FROM SystemEventLog s " +
           "WHERE s.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY s.eventType " +
           "ORDER BY eventCount DESC")
    List<Object[]> getSystemEventStatisticsByType(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Gets hourly system event counts.
     */
    @Query("SELECT FUNCTION('DATE_TRUNC', 'hour', s.timestamp) as hour, " +
           "COUNT(s) as eventCount, " +
           "COUNT(CASE WHEN s.severity IN ('HIGH', 'CRITICAL') THEN 1 END) as criticalCount " +
           "FROM SystemEventLog s " +
           "WHERE s.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY FUNCTION('DATE_TRUNC', 'hour', s.timestamp) " +
           "ORDER BY hour")
    List<Object[]> getHourlySystemEventCounts(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Gets performance metrics from system events.
     */
    @Query("SELECT s.component, " +
           "AVG(s.processingTimeMs) as avgProcessingTime, " +
           "MAX(s.processingTimeMs) as maxProcessingTime, " +
           "AVG(s.memoryUsageMb) as avgMemoryUsage, " +
           "AVG(s.cpuUsagePercent) as avgCpuUsage " +
           "FROM SystemEventLog s " +
           "WHERE s.processingTimeMs IS NOT NULL " +
           "AND s.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY s.component " +
           "ORDER BY avgProcessingTime DESC")
    List<Object[]> getPerformanceMetricsByComponent(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Finds critical system events.
     */
    @Query("SELECT s FROM SystemEventLog s WHERE s.severity = 'CRITICAL' " +
           "AND s.isResolved = false " +
           "ORDER BY s.timestamp DESC")
    List<SystemEventLog> findUnresolvedCriticalEvents();

    /**
     * Finds system events with high processing time.
     */
    @Query("SELECT s FROM SystemEventLog s WHERE s.processingTimeMs > :threshold " +
           "AND s.timestamp > :since " +
           "ORDER BY s.processingTimeMs DESC")
    List<SystemEventLog> findHighProcessingTimeEvents(
            @Param("threshold") Long threshold,
            @Param("since") LocalDateTime since);

    /**
     * Gets error frequency by component.
     */
    @Query("SELECT s.component, COUNT(s) as errorCount " +
           "FROM SystemEventLog s " +
           "WHERE s.eventType = 'ERROR' " +
           "AND s.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY s.component " +
           "ORDER BY errorCount DESC")
    List<Object[]> getErrorFrequencyByComponent(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Finds system events by hostname.
     */
    List<SystemEventLog> findByHostnameAndTimestampBetweenOrderByTimestampDesc(
            String hostname, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Gets system health trends.
     */
    @Query("SELECT FUNCTION('DATE_TRUNC', 'hour', s.timestamp) as hour, " +
           "AVG(s.memoryUsageMb) as avgMemoryUsage, " +
           "AVG(s.cpuUsagePercent) as avgCpuUsage, " +
           "AVG(s.threadCount) as avgThreadCount " +
           "FROM SystemEventLog s " +
           "WHERE s.memoryUsageMb IS NOT NULL " +
           "AND s.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY FUNCTION('DATE_TRUNC', 'hour', s.timestamp) " +
           "ORDER BY hour")
    List<Object[]> getSystemHealthTrends(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Counts unresolved events by severity.
     */
    @Query("SELECT s.severity, COUNT(s) as eventCount " +
           "FROM SystemEventLog s " +
           "WHERE s.isResolved = false " +
           "GROUP BY s.severity " +
           "ORDER BY eventCount DESC")
    List<Object[]> countUnresolvedEventsBySeverity();

    /**
     * Deletes old system event logs before a specific date.
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM SystemEventLog s WHERE s.timestamp < :cutoffDate")
    long deleteByTimestampBefore(@Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Finds events by trace ID for distributed tracing.
     */
    List<SystemEventLog> findByTraceIdOrderByTimestampAsc(String traceId);

    /**
     * Gets resolution time statistics.
     * Note: Resolution time calculation is simplified to avoid complex temporal arithmetic in HQL
     */
    @Query("SELECT s.component, s.severity, COUNT(s) as resolvedCount " +
           "FROM SystemEventLog s " +
           "WHERE s.isResolved = true " +
           "AND s.resolvedAt IS NOT NULL " +
           "AND s.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY s.component, s.severity " +
           "ORDER BY resolvedCount DESC")
    List<Object[]> getResolutionTimeStatistics(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);
}