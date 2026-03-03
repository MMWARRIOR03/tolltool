package com.example.tollTool.repository;

import com.example.tollTool.entity.FraudAlert;
import com.example.tollTool.entity.FraudType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Repository interface for FraudAlert entity operations.
 */
@Repository
public interface FraudAlertRepository extends JpaRepository<FraudAlert, UUID> {

    /**
     * Find all fraud alerts for a specific vehicle
     * @param vehicleId the vehicle ID
     * @param pageable pagination information
     * @return page of fraud alerts
     */
    Page<FraudAlert> findByVehicleIdOrderByDetectedAtDesc(String vehicleId, Pageable pageable);

    /**
     * Find unresolved fraud alerts for a specific vehicle
     * @param vehicleId the vehicle ID
     * @return list of unresolved fraud alerts
     */
    List<FraudAlert> findByVehicleIdAndResolvedFalseOrderByDetectedAtDesc(String vehicleId);

    /**
     * Find fraud alerts by type within a time range
     * @param fraudType the fraud type
     * @param startTime start of time range
     * @param endTime end of time range
     * @return list of fraud alerts
     */
    List<FraudAlert> findByFraudTypeAndDetectedAtBetweenOrderByDetectedAtDesc(
            FraudType fraudType, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Find high severity fraud alerts
     * @param minSeverity minimum severity level
     * @param pageable pagination information
     * @return page of high severity fraud alerts
     */
    Page<FraudAlert> findBySeverityGreaterThanEqualOrderByDetectedAtDesc(Integer minSeverity, Pageable pageable);

    /**
     * Find unresolved fraud alerts
     * @param pageable pagination information
     * @return page of unresolved fraud alerts
     */
    Page<FraudAlert> findByResolvedFalseOrderByDetectedAtDesc(Pageable pageable);

    /**
     * Count fraud alerts for a vehicle within a time period
     * @param vehicleId the vehicle ID
     * @param startTime start of time range
     * @param endTime end of time range
     * @return count of fraud alerts
     */
    @Query("SELECT COUNT(fa) FROM FraudAlert fa WHERE fa.vehicleId = :vehicleId " +
           "AND fa.detectedAt BETWEEN :startTime AND :endTime")
    Long countByVehicleIdAndTimeRange(@Param("vehicleId") String vehicleId,
                                     @Param("startTime") LocalDateTime startTime,
                                     @Param("endTime") LocalDateTime endTime);

    /**
     * Find recent fraud alerts for a vehicle (last 24 hours)
     * @param vehicleId the vehicle ID
     * @param since timestamp to search from
     * @return list of recent fraud alerts
     */
    @Query("SELECT fa FROM FraudAlert fa WHERE fa.vehicleId = :vehicleId " +
           "AND fa.detectedAt >= :since ORDER BY fa.detectedAt DESC")
    List<FraudAlert> findRecentAlertsByVehicleId(@Param("vehicleId") String vehicleId,
                                                @Param("since") LocalDateTime since);

    /**
     * Find fraud alerts by multiple fraud types
     * @param fraudTypes list of fraud types
     * @param startTime start of time range
     * @param endTime end of time range
     * @return list of fraud alerts
     */
    @Query("SELECT fa FROM FraudAlert fa WHERE fa.fraudType IN :fraudTypes " +
           "AND fa.detectedAt BETWEEN :startTime AND :endTime " +
           "ORDER BY fa.detectedAt DESC")
    List<FraudAlert> findByFraudTypesAndTimeRange(@Param("fraudTypes") List<FraudType> fraudTypes,
                                                 @Param("startTime") LocalDateTime startTime,
                                                 @Param("endTime") LocalDateTime endTime);

    /**
     * Find critical unresolved fraud alerts
     * @return list of critical unresolved fraud alerts
     */
    @Query("SELECT fa FROM FraudAlert fa WHERE fa.resolved = false " +
           "AND fa.severity = 10 ORDER BY fa.detectedAt DESC")
    List<FraudAlert> findCriticalUnresolvedAlerts();

    /**
     * Get fraud statistics by type for a time period
     * @param startTime start of time range
     * @param endTime end of time range
     * @return list of fraud type counts
     */
    @Query("SELECT fa.fraudType, COUNT(fa) FROM FraudAlert fa " +
           "WHERE fa.detectedAt BETWEEN :startTime AND :endTime " +
           "GROUP BY fa.fraudType ORDER BY COUNT(fa) DESC")
    List<Object[]> getFraudStatisticsByType(@Param("startTime") LocalDateTime startTime,
                                           @Param("endTime") LocalDateTime endTime);

    /**
     * Check if a vehicle has been flagged for fraud recently
     * @param vehicleId the vehicle ID
     * @param hours number of hours to look back
     * @return true if vehicle has recent fraud alerts
     */
    @Query("SELECT CASE WHEN COUNT(fa) > 0 THEN true ELSE false END FROM FraudAlert fa " +
           "WHERE fa.vehicleId = :vehicleId AND fa.detectedAt >= :since")
    boolean hasRecentFraudAlerts(@Param("vehicleId") String vehicleId,
                                @Param("since") LocalDateTime since);

    /**
     * Count unresolved fraud alerts
     * @return count of unresolved alerts
     */
    long countByResolvedFalse();

    /**
     * Count unresolved high-severity fraud alerts
     * @param minSeverity minimum severity level
     * @return count of high-severity unresolved alerts
     */
    long countByResolvedFalseAndSeverityGreaterThanEqual(Integer minSeverity);

    /**
     * Find unresolved high-severity fraud alerts for manual review
     * @param minSeverity minimum severity level
     * @param pageable pagination information
     * @return page of high-severity unresolved alerts
     */
    Page<FraudAlert> findByResolvedFalseAndSeverityGreaterThanEqual(Integer minSeverity, Pageable pageable);
}