package com.example.tollTool.repository;

import com.example.tollTool.entity.TollTransactionAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository for TollTransactionAuditLog entity.
 * Provides methods for querying and managing toll transaction audit logs.
 */
@Repository
public interface TollTransactionAuditLogRepository extends JpaRepository<TollTransactionAuditLog, Long> {

    /**
     * Finds audit logs for a specific transaction.
     */
    List<TollTransactionAuditLog> findByTransactionIdOrderByTimestampDesc(String transactionId);

    /**
     * Finds audit logs for a specific vehicle.
     */
    List<TollTransactionAuditLog> findByVehicleIdAndTimestampBetweenOrderByTimestampDesc(
            String vehicleId, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Finds audit logs by event type within a time period.
     */
    List<TollTransactionAuditLog> findByEventTypeAndTimestampBetweenOrderByTimestampDesc(
            String eventType, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Finds audit logs by transaction status.
     */
    List<TollTransactionAuditLog> findByTransactionStatusAndTimestampAfterOrderByTimestampDesc(
            String transactionStatus, LocalDateTime timestamp);

    /**
     * Finds failed transactions for analysis.
     */
    @Query("SELECT t FROM TollTransactionAuditLog t WHERE t.transactionStatus = 'FAILED' " +
           "AND t.timestamp BETWEEN :startTime AND :endTime ORDER BY t.timestamp DESC")
    List<TollTransactionAuditLog> findFailedTransactions(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Gets transaction statistics by event type.
     */
    @Query("SELECT t.eventType, COUNT(t) as eventCount, SUM(t.amount) as totalAmount " +
           "FROM TollTransactionAuditLog t " +
           "WHERE t.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY t.eventType ORDER BY eventCount DESC")
    List<Object[]> getTransactionStatisticsByEventType(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Gets revenue statistics by payment method.
     */
    @Query("SELECT t.paymentMethod, COUNT(t) as transactionCount, SUM(t.amount) as totalRevenue " +
           "FROM TollTransactionAuditLog t " +
           "WHERE t.eventType = 'PAYMENT_COMPLETED' " +
           "AND t.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY t.paymentMethod ORDER BY totalRevenue DESC")
    List<Object[]> getRevenueStatisticsByPaymentMethod(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Gets hourly transaction volume.
     */
    @Query("SELECT FUNCTION('DATE_TRUNC', 'hour', t.timestamp) as hour, " +
           "COUNT(t) as transactionCount, SUM(t.amount) as totalAmount " +
           "FROM TollTransactionAuditLog t " +
           "WHERE t.eventType = 'TOLL_CALCULATED' " +
           "AND t.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY FUNCTION('DATE_TRUNC', 'hour', t.timestamp) " +
           "ORDER BY hour")
    List<Object[]> getHourlyTransactionVolume(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Finds transactions with high amounts for fraud analysis.
     */
    @Query("SELECT t FROM TollTransactionAuditLog t WHERE t.amount > :threshold " +
           "AND t.timestamp > :since ORDER BY t.amount DESC")
    List<TollTransactionAuditLog> findHighValueTransactions(
            @Param("threshold") BigDecimal threshold,
            @Param("since") LocalDateTime since);

    /**
     * Finds transactions by toll zone.
     */
    List<TollTransactionAuditLog> findByTollZoneIdAndTimestampBetweenOrderByTimestampDesc(
            String tollZoneId, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Counts transactions by correlation ID.
     */
    long countByCorrelationId(String correlationId);

    /**
     * Finds transactions by user ID.
     */
    List<TollTransactionAuditLog> findByUserIdAndTimestampBetweenOrderByTimestampDesc(
            String userId, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Gets payment failure analysis.
     */
    @Query("SELECT t.paymentMethod, t.errorDetails, COUNT(t) as failureCount " +
           "FROM TollTransactionAuditLog t " +
           "WHERE t.transactionStatus = 'FAILED' " +
           "AND t.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY t.paymentMethod, t.errorDetails " +
           "ORDER BY failureCount DESC")
    List<Object[]> getPaymentFailureAnalysis(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Deletes old audit logs before a specific date.
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM TollTransactionAuditLog t WHERE t.timestamp < :cutoffDate")
    long deleteByTimestampBefore(@Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Gets average transaction processing time.
     */
    @Query("SELECT COUNT(t) as completedTransactionCount " +
           "FROM TollTransactionAuditLog t " +
           "WHERE t.eventType = 'PAYMENT_COMPLETED' " +
           "AND t.entryTime IS NOT NULL " +
           "AND t.timestamp BETWEEN :startTime AND :endTime")
    Double getAverageTransactionProcessingTime(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime);

    /**
     * Finds suspicious transaction patterns.
     */
    @Query("SELECT t.vehicleId, COUNT(t) as transactionCount, SUM(t.amount) as totalAmount " +
           "FROM TollTransactionAuditLog t " +
           "WHERE t.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY t.vehicleId " +
           "HAVING COUNT(t) > :transactionThreshold OR SUM(t.amount) > :amountThreshold " +
           "ORDER BY transactionCount DESC, totalAmount DESC")
    List<Object[]> findSuspiciousTransactionPatterns(
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime,
            @Param("transactionThreshold") long transactionThreshold,
            @Param("amountThreshold") BigDecimal amountThreshold);
}