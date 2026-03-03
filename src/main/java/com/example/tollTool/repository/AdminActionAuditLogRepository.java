package com.example.tollTool.repository;

import com.example.tollTool.entity.AdminActionAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository for AdminActionAuditLog entity.
 * Provides methods for querying and managing administrative action audit logs.
 */
@Repository
public interface AdminActionAuditLogRepository extends JpaRepository<AdminActionAuditLog, Long> {

    /**
     * Finds audit logs for a specific admin user.
     */
    List<AdminActionAuditLog> findByAdminUserIdAndTimestampBetweenOrderByTimestampDesc(
            String adminUserId, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Finds audit logs by action type.
     */
    List<AdminActionAuditLog> findByActionTypeAndTimestampBetweenOrderByTimestampDesc(
            String actionType, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Finds audit logs by resource type.
     */
    List<AdminActionAuditLog> findByResourceTypeAndTimestampBetweenOrderByTimestampDesc(
            String resourceType, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Finds audit logs for a specific resource.
     */
    List<AdminActionAuditLog> findByResourceTypeAndResourceIdOrderByTimestampDesc(
            String resourceType, String resourceId);

    /**
     * Finds audit logs by severity level.
     */
    List<AdminActionAuditLog> findBySeverityAndTimestampAfterOrderByTimestampDesc(
            String severity, LocalDateTime timestamp);

    /**
     * Finds failed admin actions.
     */
    List<AdminActionAuditLog> findByIsSuccessfulAndTimestampBetweenOrderByTimestampDesc(
            Boolean isSuccessful, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Gets admin action statistics by user.
     */
    @Query("SELECT a.adminUserId, a.adminUserName, COUNT(a) as actionCount " +
           "FROM AdminActionAuditLog a " +
           "WHERE a.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY a.adminUserId, a.adminUserName " +
           "ORDER BY actionCount DESC")
    List<Object[]> getAdminActionStatisticsByUser(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Gets admin action statistics by action type.
     */
    @Query("SELECT a.actionType, COUNT(a) as actionCount " +
           "FROM AdminActionAuditLog a " +
           "WHERE a.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY a.actionType " +
           "ORDER BY actionCount DESC")
    List<Object[]> getAdminActionStatisticsByType(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Gets admin action statistics by resource type.
     */
    @Query("SELECT a.resourceType, COUNT(a) as actionCount " +
           "FROM AdminActionAuditLog a " +
           "WHERE a.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY a.resourceType " +
           "ORDER BY actionCount DESC")
    List<Object[]> getAdminActionStatisticsByResourceType(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Gets hourly admin activity.
     */
    @Query("SELECT FUNCTION('DATE_TRUNC', 'hour', a.timestamp) as hour, COUNT(a) as actionCount " +
           "FROM AdminActionAuditLog a " +
           "WHERE a.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY FUNCTION('DATE_TRUNC', 'hour', a.timestamp) " +
           "ORDER BY hour")
    List<Object[]> getHourlyAdminActivity(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Finds critical admin actions.
     */
    @Query("SELECT a FROM AdminActionAuditLog a WHERE a.severity IN ('HIGH', 'CRITICAL') " +
           "AND a.timestamp > :since ORDER BY a.timestamp DESC")
    List<AdminActionAuditLog> findCriticalAdminActions(@Param("since") LocalDateTime since);

    /**
     * Finds admin actions requiring approval.
     */
    List<AdminActionAuditLog> findByApprovedByIsNullAndSeverityInOrderByTimestampDesc(List<String> severities);

    /**
     * Finds admin actions by correlation ID.
     */
    List<AdminActionAuditLog> findByCorrelationIdOrderByTimestampDesc(String correlationId);

    /**
     * Counts actions by admin user within time period.
     */
    @Query("SELECT COUNT(a) FROM AdminActionAuditLog a WHERE a.adminUserId = :adminUserId " +
           "AND a.timestamp BETWEEN :startTime AND :endTime")
    long countByAdminUserIdAndTimestampBetween(
            @Param("adminUserId") String adminUserId,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Finds suspicious admin activity patterns.
     */
    @Query("SELECT a.adminUserId, a.sourceIp, COUNT(a) as actionCount " +
           "FROM AdminActionAuditLog a " +
           "WHERE a.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY a.adminUserId, a.sourceIp " +
           "HAVING COUNT(a) > :threshold " +
           "ORDER BY actionCount DESC")
    List<Object[]> findSuspiciousAdminActivityPatterns(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime,
            @Param("threshold") long threshold);

    /**
     * Gets failure rate by admin user.
     */
    @Query("SELECT a.adminUserId, " +
           "COUNT(CASE WHEN a.isSuccessful = false THEN 1 END) as failureCount, " +
           "COUNT(a) as totalCount " +
           "FROM AdminActionAuditLog a " +
           "WHERE a.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY a.adminUserId " +
           "ORDER BY failureCount DESC")
    List<Object[]> getFailureRateByAdminUser(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Deletes old audit logs before a specific date.
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM AdminActionAuditLog a WHERE a.timestamp < :cutoffDate")
    long deleteByTimestampBefore(@Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Finds recent actions on a specific resource.
     */
    @Query("SELECT a FROM AdminActionAuditLog a WHERE a.resourceType = :resourceType " +
           "AND a.resourceId = :resourceId " +
           "AND a.timestamp > :since " +
           "ORDER BY a.timestamp DESC")
    List<AdminActionAuditLog> findRecentActionsOnResource(
            @Param("resourceType") String resourceType,
            @Param("resourceId") String resourceId,
            @Param("since") LocalDateTime since);
}