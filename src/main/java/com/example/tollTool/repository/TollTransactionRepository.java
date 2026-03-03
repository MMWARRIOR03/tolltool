package com.example.tollTool.repository;

import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.entity.PaymentMethod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Repository interface for TollTransaction entity operations.
 * Provides custom query methods for transaction management, payment tracking, and reporting.
 */
@Repository
public interface TollTransactionRepository extends JpaRepository<TollTransaction, UUID> {

    /**
     * Find all transactions for a specific vehicle
     * @param vehicleId the vehicle ID
     * @return list of transactions ordered by transaction time descending
     */
    List<TollTransaction> findByVehicleIdOrderByTransactionTimeDesc(String vehicleId);

    /**
     * Find transactions by payment status
     * @param paymentStatus the payment status
     * @return list of transactions with the specified status
     */
    List<TollTransaction> findByPaymentStatusOrderByTransactionTimeDesc(PaymentStatus paymentStatus);

    /**
     * Find transactions by route segment
     * @param routeSegmentId the route segment ID
     * @return list of transactions for the route segment
     */
    List<TollTransaction> findByRouteSegmentIdOrderByTransactionTimeDesc(UUID routeSegmentId);

    /**
     * Find transactions by toll zone
     * @param tollZoneId the toll zone ID
     * @return list of transactions for the toll zone
     */
    List<TollTransaction> findByTollZoneIdOrderByTransactionTimeDesc(UUID tollZoneId);

    /**
     * Find transaction by payment reference
     * @param paymentReference the payment reference
     * @return optional transaction
     */
    Optional<TollTransaction> findByPaymentReference(String paymentReference);

    /**
     * Find transaction by gateway transaction ID
     * @param gatewayTransactionId the gateway transaction ID
     * @return optional transaction
     */
    Optional<TollTransaction> findByGatewayTransactionId(String gatewayTransactionId);

    /**
     * Find transactions within a date range
     * @param startDate the start date
     * @param endDate the end date
     * @return list of transactions within the date range
     */
    @Query("SELECT t FROM TollTransaction t WHERE t.transactionTime BETWEEN :startDate AND :endDate ORDER BY t.transactionTime DESC")
    List<TollTransaction> findTransactionsBetween(@Param("startDate") LocalDateTime startDate, 
                                                 @Param("endDate") LocalDateTime endDate);

    /**
     * Find transactions for a vehicle within a date range
     * @param vehicleId the vehicle ID
     * @param startDate the start date
     * @param endDate the end date
     * @return list of transactions for the vehicle within the date range
     */
    List<TollTransaction> findByVehicleIdAndTransactionTimeBetween(String vehicleId, LocalDateTime startDate, LocalDateTime endDate);

    /**
     * Find pending transactions that need processing
     * @return list of pending transactions
     */
    List<TollTransaction> findByPaymentStatusInOrderByTransactionTimeAsc(List<PaymentStatus> statuses);

    /**
     * Find failed transactions that can be retried
     * @param maxRetryCount maximum retry count
     * @return list of failed transactions eligible for retry
     */
    @Query("SELECT t FROM TollTransaction t WHERE t.paymentStatus = 'FAILED' AND t.retryCount < :maxRetryCount ORDER BY t.transactionTime ASC")
    List<TollTransaction> findRetryableTransactions(@Param("maxRetryCount") int maxRetryCount);

    /**
     * Find disputed transactions
     * @return list of disputed transactions
     */
    List<TollTransaction> findByIsDisputedTrueOrderByTransactionTimeDesc();

    /**
     * Find transactions with high fraud scores
     * @param minFraudScore minimum fraud score threshold
     * @return list of transactions with high fraud scores
     */
    @Query("SELECT t FROM TollTransaction t WHERE t.fraudScore >= :minFraudScore ORDER BY t.fraudScore DESC, t.transactionTime DESC")
    List<TollTransaction> findHighFraudRiskTransactions(@Param("minFraudScore") BigDecimal minFraudScore);

    /**
     * Find transactions by payment method
     * @param paymentMethod the payment method
     * @return list of transactions using the specified payment method
     */
    List<TollTransaction> findByPaymentMethodOrderByTransactionTimeDesc(PaymentMethod paymentMethod);

    /**
     * Find transactions above a certain amount
     * @param minAmount minimum transaction amount
     * @return list of high-value transactions
     */
    @Query("SELECT t FROM TollTransaction t WHERE t.totalAmount >= :minAmount ORDER BY t.totalAmount DESC, t.transactionTime DESC")
    List<TollTransaction> findHighValueTransactions(@Param("minAmount") BigDecimal minAmount);

    /**
     * Count transactions by status
     * @param paymentStatus the payment status
     * @return count of transactions with the specified status
     */
    long countByPaymentStatus(PaymentStatus paymentStatus);

    /**
     * Count transactions for a vehicle
     * @param vehicleId the vehicle ID
     * @return count of transactions for the vehicle
     */
    long countByVehicleId(String vehicleId);

    /**
     * Count transactions in a toll zone
     * @param tollZoneId the toll zone ID
     * @return count of transactions in the toll zone
     */
    long countByTollZoneId(UUID tollZoneId);

    /**
     * Calculate total revenue for a date range
     * @param startDate the start date
     * @param endDate the end date
     * @return total revenue for completed transactions
     */
    @Query("SELECT COALESCE(SUM(t.totalAmount), 0) FROM TollTransaction t WHERE t.paymentStatus = 'COMPLETED' AND t.transactionTime BETWEEN :startDate AND :endDate")
    BigDecimal calculateTotalRevenue(@Param("startDate") LocalDateTime startDate, 
                                   @Param("endDate") LocalDateTime endDate);

    /**
     * Calculate total revenue for a specific toll zone
     * @param tollZoneId the toll zone ID
     * @param startDate the start date
     * @param endDate the end date
     * @return total revenue for the toll zone
     */
    @Query("SELECT COALESCE(SUM(t.totalAmount), 0) FROM TollTransaction t WHERE t.tollZoneId = :tollZoneId AND t.paymentStatus = 'COMPLETED' AND t.transactionTime BETWEEN :startDate AND :endDate")
    BigDecimal calculateZoneRevenue(@Param("tollZoneId") UUID tollZoneId,
                                  @Param("startDate") LocalDateTime startDate, 
                                  @Param("endDate") LocalDateTime endDate);

    /**
     * Calculate total distance traveled for a vehicle
     * @param vehicleId the vehicle ID
     * @param startDate the start date
     * @param endDate the end date
     * @return total distance traveled
     */
    @Query("SELECT COALESCE(SUM(t.distanceKm), 0) FROM TollTransaction t WHERE t.vehicleId = :vehicleId AND t.paymentStatus = 'COMPLETED' AND t.transactionTime BETWEEN :startDate AND :endDate")
    BigDecimal calculateVehicleDistance(@Param("vehicleId") String vehicleId,
                                      @Param("startDate") LocalDateTime startDate, 
                                      @Param("endDate") LocalDateTime endDate);

    /**
     * Get revenue statistics by payment method
     * @param startDate the start date
     * @param endDate the end date
     * @return list of payment method and revenue pairs
     */
    @Query("SELECT t.paymentMethod, COALESCE(SUM(t.totalAmount), 0) FROM TollTransaction t WHERE t.paymentStatus = 'COMPLETED' AND t.transactionTime BETWEEN :startDate AND :endDate GROUP BY t.paymentMethod")
    List<Object[]> getRevenueByPaymentMethod(@Param("startDate") LocalDateTime startDate, 
                                           @Param("endDate") LocalDateTime endDate);

    /**
     * Get transaction statistics by toll zone
     * @param startDate the start date
     * @param endDate the end date
     * @return list of toll zone ID, transaction count, and revenue
     */
    @Query("SELECT t.tollZoneId, COUNT(t), COALESCE(SUM(t.totalAmount), 0) FROM TollTransaction t WHERE t.paymentStatus = 'COMPLETED' AND t.transactionTime BETWEEN :startDate AND :endDate GROUP BY t.tollZoneId")
    List<Object[]> getTransactionStatsByZone(@Param("startDate") LocalDateTime startDate, 
                                           @Param("endDate") LocalDateTime endDate);

    /**
     * Get daily transaction summary
     * @param startDate the start date
     * @param endDate the end date
     * @return list of date, transaction count, and revenue
     */
    @Query("SELECT DATE(t.transactionTime), COUNT(t), COALESCE(SUM(t.totalAmount), 0) FROM TollTransaction t WHERE t.paymentStatus = 'COMPLETED' AND t.transactionTime BETWEEN :startDate AND :endDate GROUP BY DATE(t.transactionTime) ORDER BY DATE(t.transactionTime)")
    List<Object[]> getDailyTransactionSummary(@Param("startDate") LocalDateTime startDate, 
                                            @Param("endDate") LocalDateTime endDate);

    /**
     * Find transactions with dynamic pricing applied
     * @return list of transactions where dynamic multiplier is not 1.0
     */
    @Query("SELECT t FROM TollTransaction t WHERE t.dynamicMultiplier != 1.0 ORDER BY t.transactionTime DESC")
    List<TollTransaction> findTransactionsWithDynamicPricing();

    /**
     * Find recent transactions for a vehicle
     * @param vehicleId the vehicle ID
     * @param hours number of hours to look back
     * @return list of recent transactions
     */
    @Query("SELECT t FROM TollTransaction t WHERE t.vehicleId = :vehicleId AND t.transactionTime >= :cutoffTime ORDER BY t.transactionTime DESC")
    List<TollTransaction> findRecentTransactionsForVehicle(@Param("vehicleId") String vehicleId, 
                                                          @Param("cutoffTime") LocalDateTime cutoffTime);

    /**
     * Find transactions that took too long to process
     * @param maxProcessingMinutes maximum processing time in minutes
     * @return list of slow transactions
     */
    @Query("SELECT t FROM TollTransaction t WHERE t.paymentStatus = 'COMPLETED' AND t.paymentProcessedAt IS NOT NULL AND TIMESTAMPDIFF(MINUTE, t.transactionTime, t.paymentProcessedAt) > :maxProcessingMinutes ORDER BY t.transactionTime DESC")
    List<TollTransaction> findSlowProcessingTransactions(@Param("maxProcessingMinutes") int maxProcessingMinutes);

    /**
     * Find transactions by vehicle and status
     * @param vehicleId the vehicle ID
     * @param paymentStatus the payment status
     * @return list of transactions
     */
    List<TollTransaction> findByVehicleIdAndPaymentStatusOrderByTransactionTimeDesc(String vehicleId, PaymentStatus paymentStatus);

    /**
     * Find transactions that need manual review
     * @return list of transactions requiring manual review
     */
    @Query("SELECT t FROM TollTransaction t WHERE t.isDisputed = true OR t.fraudScore >= 0.8 OR t.retryCount >= 3 ORDER BY t.transactionTime DESC")
    List<TollTransaction> findTransactionsNeedingReview();

    /**
     * Calculate average transaction amount for a toll zone
     * @param tollZoneId the toll zone ID
     * @param startDate the start date
     * @param endDate the end date
     * @return average transaction amount
     */
    @Query("SELECT AVG(t.totalAmount) FROM TollTransaction t WHERE t.tollZoneId = :tollZoneId AND t.paymentStatus = 'COMPLETED' AND t.transactionTime BETWEEN :startDate AND :endDate")
    Optional<BigDecimal> calculateAverageTransactionAmount(@Param("tollZoneId") UUID tollZoneId,
                                                         @Param("startDate") LocalDateTime startDate, 
                                                         @Param("endDate") LocalDateTime endDate);

    /**
     * Find transactions with specific pricing context
     * @param pricingContextPattern the pricing context pattern to search for
     * @return list of transactions with matching pricing context
     */
    @Query("SELECT t FROM TollTransaction t WHERE t.pricingContext LIKE %:pricingContextPattern% ORDER BY t.transactionTime DESC")
    List<TollTransaction> findTransactionsByPricingContext(@Param("pricingContextPattern") String pricingContextPattern);

    /**
     * Get payment failure statistics
     * @param startDate the start date
     * @param endDate the end date
     * @return list of failure reason and count pairs
     */
    @Query("SELECT t.failureReason, COUNT(t) FROM TollTransaction t WHERE t.paymentStatus = 'FAILED' AND t.transactionTime BETWEEN :startDate AND :endDate GROUP BY t.failureReason ORDER BY COUNT(t) DESC")
    List<Object[]> getPaymentFailureStats(@Param("startDate") LocalDateTime startDate, 
                                        @Param("endDate") LocalDateTime endDate);

    /**
     * Find transactions that were refunded
     * @return list of refunded transactions
     */
    List<TollTransaction> findByPaymentStatusOrderByPaymentProcessedAtDesc(PaymentStatus paymentStatus);

    /**
     * Check if a vehicle has any pending transactions
     * @param vehicleId the vehicle ID
     * @return true if vehicle has pending transactions
     */
    boolean existsByVehicleIdAndPaymentStatusIn(String vehicleId, List<PaymentStatus> statuses);

    /**
     * Find the most recent transaction for a vehicle
     * @param vehicleId the vehicle ID
     * @return optional most recent transaction
     */
    Optional<TollTransaction> findFirstByVehicleIdOrderByTransactionTimeDesc(String vehicleId);

    /**
     * Find transactions with notes containing specific text
     * @param notePattern the text pattern to search for in notes
     * @return list of transactions with matching notes
     */
    @Query("SELECT t FROM TollTransaction t WHERE t.notes LIKE %:notePattern% ORDER BY t.transactionTime DESC")
    List<TollTransaction> findTransactionsByNotes(@Param("notePattern") String notePattern);

    /**
     * Find transactions by payment status and retry count less than specified value
     * @param paymentStatus the payment status
     * @param maxRetryCount maximum retry count
     * @return list of transactions that can be retried
     */
    List<TollTransaction> findByPaymentStatusAndRetryCountLessThan(PaymentStatus paymentStatus, int maxRetryCount);

    /**
     * Count transactions by payment status and retry count less than specified value
     * @param paymentStatus the payment status
     * @param maxRetryCount maximum retry count
     * @return count of transactions that can be retried
     */
    long countByPaymentStatusAndRetryCountLessThan(PaymentStatus paymentStatus, int maxRetryCount);

    /**
     * Count transactions by payment status and retry count greater than or equal to specified value
     * @param paymentStatus the payment status
     * @param minRetryCount minimum retry count
     * @return count of transactions that have reached max retries
     */
    long countByPaymentStatusAndRetryCountGreaterThanEqual(PaymentStatus paymentStatus, int minRetryCount);

    /**
     * Find transactions by payment status and updated before specified time
     * @param paymentStatuses list of payment statuses
     * @param updatedBefore the cutoff time for last update
     * @return list of transactions matching criteria
     */
    List<TollTransaction> findByPaymentStatusInAndUpdatedAtBefore(List<PaymentStatus> paymentStatuses, LocalDateTime updatedBefore);

    /**
     * Find transactions by payment status and created before specified time
     * @param paymentStatuses list of payment statuses
     * @param createdBefore the cutoff time for creation
     * @return list of transactions matching criteria
     */
    List<TollTransaction> findByPaymentStatusInAndCreatedAtBefore(List<PaymentStatus> paymentStatuses, LocalDateTime createdBefore);

    /**
     * Count transactions created after specified time
     * @param createdAfter the cutoff time
     * @return count of transactions
     */
    long countByCreatedAtAfter(LocalDateTime createdAfter);

    /**
     * Count transactions by payment status and created after specified time
     * @param paymentStatus the payment status
     * @param createdAfter the cutoff time
     * @return count of transactions
     */
    long countByPaymentStatusAndCreatedAtAfter(PaymentStatus paymentStatus, LocalDateTime createdAfter);

    /**
     * Count transactions by payment status list and created after specified time
     * @param paymentStatuses list of payment statuses
     * @param createdAfter the cutoff time
     * @return count of transactions
     */
    long countByPaymentStatusInAndCreatedAtAfter(List<PaymentStatus> paymentStatuses, LocalDateTime createdAfter);

    /**
     * Find transaction history with filtering and pagination
     * @param vehicleId the vehicle ID (optional)
     * @param tollZoneId the toll zone ID (optional)
     * @param paymentStatuses list of payment statuses (optional)
     * @param startDate the start date (optional)
     * @param endDate the end date (optional)
     * @param includeDisputed whether to include disputed transactions
     * @param includeHighFraudRisk whether to include high fraud risk transactions
     * @param pageable pagination information
     * @return page of transactions matching criteria
     */
    @Query("SELECT t FROM TollTransaction t WHERE " +
           "(:vehicleId IS NULL OR t.vehicleId = :vehicleId) AND " +
           "(:tollZoneId IS NULL OR t.tollZoneId = :tollZoneId) AND " +
           "(:paymentStatuses IS NULL OR t.paymentStatus IN :paymentStatuses) AND " +
           "(:startDate IS NULL OR t.transactionTime >= :startDate) AND " +
           "(:endDate IS NULL OR t.transactionTime <= :endDate) AND " +
           "(:includeDisputed = true OR t.isDisputed = false) AND " +
           "(:includeHighFraudRisk = true OR t.fraudScore < 0.8)")
    org.springframework.data.domain.Page<TollTransaction> findTransactionHistory(
        @Param("vehicleId") String vehicleId,
        @Param("tollZoneId") UUID tollZoneId,
        @Param("paymentStatuses") List<PaymentStatus> paymentStatuses,
        @Param("startDate") LocalDateTime startDate,
        @Param("endDate") LocalDateTime endDate,
        @Param("includeDisputed") boolean includeDisputed,
        @Param("includeHighFraudRisk") boolean includeHighFraudRisk,
        org.springframework.data.domain.Pageable pageable
    );

    // ===== Dashboard and Monitoring Methods =====

    /**
     * Count transactions between two dates
     */
    @Query("SELECT COUNT(t) FROM TollTransaction t WHERE t.transactionTime BETWEEN :startDate AND :endDate")
    int countTransactionsBetween(@Param("startDate") LocalDateTime startDate, 
                                @Param("endDate") LocalDateTime endDate);

    /**
     * Sum revenue between two dates for completed transactions
     */
    @Query("SELECT COALESCE(SUM(t.totalAmount), 0) FROM TollTransaction t WHERE t.paymentStatus = 'COMPLETED' AND t.transactionTime BETWEEN :startDate AND :endDate")
    BigDecimal sumRevenueBetween(@Param("startDate") LocalDateTime startDate, 
                                @Param("endDate") LocalDateTime endDate);

    /**
     * Get revenue by zone for dashboard
     */
    @Query("SELECT tz.zoneName, COALESCE(SUM(t.totalAmount), 0) " +
           "FROM TollTransaction t JOIN TollZone tz ON t.tollZoneId = tz.id " +
           "WHERE t.paymentStatus = 'COMPLETED' AND t.transactionTime BETWEEN :startDate AND :endDate " +
           "GROUP BY tz.zoneName")
    List<Object[]> getRevenueByZoneRaw(@Param("startDate") LocalDateTime startDate, 
                                      @Param("endDate") LocalDateTime endDate);

    /**
     * Get hourly revenue trend
     */
    @Query("SELECT HOUR(t.transactionTime) as hour, COALESCE(SUM(t.totalAmount), 0) as revenue, COUNT(t) as transactionCount " +
           "FROM TollTransaction t " +
           "WHERE t.paymentStatus = 'COMPLETED' AND t.transactionTime BETWEEN :startDate AND :endDate " +
           "GROUP BY HOUR(t.transactionTime) " +
           "ORDER BY hour")
    List<Object[]> getHourlyRevenueTrendRaw(@Param("startDate") LocalDateTime startDate, 
                                           @Param("endDate") LocalDateTime endDate);

    /**
     * Get revenue by zone - Java Map conversion
     */
    default Map<String, BigDecimal> getRevenueByZone(LocalDateTime startDate, LocalDateTime endDate) {
        List<Object[]> results = getRevenueByZoneRaw(startDate, endDate);
        return results.stream()
            .collect(Collectors.toMap(
                row -> (String) row[0],
                row -> (BigDecimal) row[1]
            ));
    }

    /**
     * Get hourly revenue trend - Java List conversion
     */
    default List<com.example.tollTool.dto.RevenueMetricsResponse.HourlyRevenue> getHourlyRevenueTrend(LocalDateTime startDate, LocalDateTime endDate) {
        List<Object[]> results = getHourlyRevenueTrendRaw(startDate, endDate);
        return results.stream()
            .map(row -> com.example.tollTool.dto.RevenueMetricsResponse.HourlyRevenue.builder()
                .hour((Integer) row[0])
                .revenue((BigDecimal) row[1])
                .transactionCount(((Number) row[2]).intValue())
                .build())
            .collect(Collectors.toList());
    }

    /**
     * Find user trip history with complex filtering
     */
    @Query("SELECT t FROM TollTransaction t WHERE " +
           "t.vehicleId IN :vehicleIds AND " +
           "(:startDate IS NULL OR t.transactionTime >= :startDate) AND " +
           "(:endDate IS NULL OR t.transactionTime <= :endDate) AND " +
           "(:minDistance IS NULL OR t.distanceKm >= :minDistance) AND " +
           "(:maxDistance IS NULL OR t.distanceKm <= :maxDistance) AND " +
           "(:minAmount IS NULL OR t.totalAmount >= :minAmount) AND " +
           "(:maxAmount IS NULL OR t.totalAmount <= :maxAmount) AND " +
           "(:tollZoneId IS NULL OR t.tollZoneId = :tollZoneId) AND " +
           "(:includeDisputed = true OR t.isDisputed = false) AND " +
           "(:includeRefunded = true OR t.paymentStatus != 'REFUNDED') AND " +
           "(:includeFailed = true OR t.paymentStatus != 'FAILED')")
    org.springframework.data.domain.Page<TollTransaction> findUserTripHistory(
        @Param("vehicleIds") List<String> vehicleIds,
        @Param("startDate") LocalDateTime startDate,
        @Param("endDate") LocalDateTime endDate,
        @Param("minDistance") BigDecimal minDistance,
        @Param("maxDistance") BigDecimal maxDistance,
        @Param("minAmount") BigDecimal minAmount,
        @Param("maxAmount") BigDecimal maxAmount,
        @Param("tollZoneId") String tollZoneId,
        @Param("includeDisputed") Boolean includeDisputed,
        @Param("includeRefunded") Boolean includeRefunded,
        @Param("includeFailed") Boolean includeFailed,
        org.springframework.data.domain.Pageable pageable
    );

    /**
     * Find transactions by vehicle IDs and date range
     */
    List<TollTransaction> findByVehicleIdInAndTransactionTimeBetween(List<String> vehicleIds, 
                                                                    LocalDateTime startDate, 
                                                                    LocalDateTime endDate);

    /**
     * Find transaction by transaction ID string
     * @param transactionId the transaction ID as string
     * @return optional transaction
     */
    @Query("SELECT t FROM TollTransaction t WHERE CAST(t.transactionId AS string) = :transactionId")
    Optional<TollTransaction> findByTransactionId(@Param("transactionId") String transactionId);

    // ===== Compliance Reporting Methods =====

    /**
     * Count transactions between dates
     */
    long countByTransactionTimeBetween(LocalDateTime startDate, LocalDateTime endDate);

    /**
     * Sum amount between dates for completed transactions
     */
    @Query("SELECT COALESCE(SUM(t.totalAmount), 0) FROM TollTransaction t WHERE t.paymentStatus = 'COMPLETED' AND t.transactionTime BETWEEN :startDate AND :endDate")
    BigDecimal sumAmountByTransactionTimeBetween(@Param("startDate") LocalDateTime startDate, 
                                          @Param("endDate") LocalDateTime endDate);

    /**
     * Count transactions by status between dates
     */
    @Query("SELECT COUNT(t) FROM TollTransaction t WHERE t.transactionTime BETWEEN :startDate AND :endDate AND t.paymentStatus = :status")
    long countByTransactionTimeBetweenAndStatus(@Param("startDate") LocalDateTime startDate, 
                                         @Param("endDate") LocalDateTime endDate, 
                                         @Param("status") String status);

    /**
     * Count distinct vehicles between dates
     */
    @Query("SELECT COUNT(DISTINCT t.vehicleId) FROM TollTransaction t WHERE t.transactionTime BETWEEN :startDate AND :endDate")
    long countDistinctVehiclesByTransactionTimeBetween(@Param("startDate") LocalDateTime startDate, 
                                                @Param("endDate") LocalDateTime endDate);
}