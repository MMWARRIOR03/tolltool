package com.example.tollTool.repository;

import com.example.tollTool.entity.SecurityAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository for SecurityAuditLog entity.
 * Provides methods for querying and managing security audit logs.
 */
@Repository
public interface SecurityAuditLogRepository extends JpaRepository<SecurityAuditLog, Long> {

    /**
     * Finds recent security events for a specific IP address.
     */
    List<SecurityAuditLog> findBySourceIpAndTimestampAfterOrderByTimestampDesc(
            String sourceIp, LocalDateTime timestamp);

    /**
     * Finds recent security events by event type.
     */
    List<SecurityAuditLog> findByEventTypeAndTimestampAfterOrderByTimestampDesc(
            String eventType, LocalDateTime timestamp);

    /**
     * Finds recent security events after a timestamp.
     */
    List<SecurityAuditLog> findByTimestampAfterOrderByTimestampDesc(LocalDateTime timestamp);

    /**
     * Finds security events by severity level.
     */
    List<SecurityAuditLog> findBySeverityAndTimestampAfterOrderByTimestampDesc(
            String severity, LocalDateTime timestamp);

    /**
     * Counts events by type within a time period.
     */
    @Query("SELECT COUNT(s) FROM SecurityAuditLog s WHERE s.eventType = :eventType " +
           "AND s.timestamp BETWEEN :startTime AND :endTime")
    long countByEventTypeAndTimestampBetween(
            @Param("eventType") String eventType,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Counts events by IP within a time period.
     */
    @Query("SELECT COUNT(s) FROM SecurityAuditLog s WHERE s.sourceIp = :sourceIp " +
           "AND s.timestamp BETWEEN :startTime AND :endTime")
    long countBySourceIpAndTimestampBetween(
            @Param("sourceIp") String sourceIp,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Finds top IP addresses by event count.
     */
    @Query("SELECT s.sourceIp, COUNT(s) as eventCount FROM SecurityAuditLog s " +
           "WHERE s.timestamp > :since " +
           "GROUP BY s.sourceIp ORDER BY eventCount DESC")
    List<Object[]> findTopSourceIpsByEventCount(@Param("since") LocalDateTime since);

    /**
     * Finds events by user ID.
     */
    List<SecurityAuditLog> findByUserIdAndTimestampAfterOrderByTimestampDesc(
            String userId, LocalDateTime timestamp);

    /**
     * Finds events by resource pattern.
     */
    @Query("SELECT s FROM SecurityAuditLog s WHERE s.resource LIKE :resourcePattern " +
           "AND s.timestamp > :since ORDER BY s.timestamp DESC")
    List<SecurityAuditLog> findByResourcePatternAndTimestampAfter(
            @Param("resourcePattern") String resourcePattern,
            @Param("since") LocalDateTime since);

    /**
     * Deletes old audit logs before a specific date.
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM SecurityAuditLog s WHERE s.timestamp < :cutoffDate")
    long deleteByTimestampBefore(@Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Gets event statistics by type for a time period.
     */
    @Query("SELECT s.eventType, COUNT(s) as eventCount FROM SecurityAuditLog s " +
           "WHERE s.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY s.eventType ORDER BY eventCount DESC")
    List<Object[]> getEventStatisticsByType(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Gets hourly event counts for monitoring charts.
     */
    @Query("SELECT FUNCTION('DATE_TRUNC', 'hour', s.timestamp) as hour, COUNT(s) as eventCount " +
           "FROM SecurityAuditLog s " +
           "WHERE s.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY FUNCTION('DATE_TRUNC', 'hour', s.timestamp) " +
           "ORDER BY hour")
    List<Object[]> getHourlyEventCounts(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Finds suspicious activity patterns.
     */
    @Query("SELECT s.sourceIp, s.eventType, COUNT(s) as eventCount " +
           "FROM SecurityAuditLog s " +
           "WHERE s.timestamp > :since " +
           "AND s.severity IN ('HIGH', 'CRITICAL') " +
           "GROUP BY s.sourceIp, s.eventType " +
           "HAVING COUNT(s) >= :threshold " +
           "ORDER BY eventCount DESC")
    List<Object[]> findSuspiciousActivityPatterns(
            @Param("since") LocalDateTime since,
            @Param("threshold") long threshold);
}