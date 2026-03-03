package com.example.tollTool.repository;

import com.example.tollTool.entity.GeofenceViolation;
import com.example.tollTool.entity.GeofenceViolationType;
import com.example.tollTool.entity.ViolationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository interface for GeofenceViolation entity operations.
 * Provides methods for managing geofence violations and penalties.
 */
@Repository
public interface GeofenceViolationRepository extends JpaRepository<GeofenceViolation, String> {

    /**
     * Find all violations for a specific vehicle
     */
    List<GeofenceViolation> findByVehicleIdOrderByDetectedAtDesc(String vehicleId);

    /**
     * Find violations by type
     */
    List<GeofenceViolation> findByViolationTypeOrderByDetectedAtDesc(GeofenceViolationType violationType);

    /**
     * Find violations by status
     */
    List<GeofenceViolation> findByStatusOrderByDetectedAtDesc(ViolationStatus status);

    /**
     * Find pending violations for a vehicle
     */
    List<GeofenceViolation> findByVehicleIdAndStatusOrderByDetectedAtDesc(String vehicleId, ViolationStatus status);

    /**
     * Find violations within a date range
     */
    @Query("SELECT v FROM GeofenceViolation v WHERE v.detectedAt BETWEEN :startDate AND :endDate ORDER BY v.detectedAt DESC")
    List<GeofenceViolation> findViolationsBetween(@Param("startDate") LocalDateTime startDate, 
                                                  @Param("endDate") LocalDateTime endDate);

    /**
     * Find unresolved violations
     */
    @Query("SELECT v FROM GeofenceViolation v WHERE v.status IN ('PENDING', 'UNDER_INVESTIGATION') ORDER BY v.detectedAt DESC")
    List<GeofenceViolation> findUnresolvedViolations();

    /**
     * Find violations with penalties
     */
    @Query("SELECT v FROM GeofenceViolation v WHERE v.penaltyAmount IS NOT NULL AND v.penaltyAmount > 0 ORDER BY v.detectedAt DESC")
    List<GeofenceViolation> findViolationsWithPenalties();

    /**
     * Count violations by vehicle
     */
    long countByVehicleId(String vehicleId);

    /**
     * Count violations by type
     */
    long countByViolationType(GeofenceViolationType violationType);

    /**
     * Count violations by status
     */
    long countByStatus(ViolationStatus status);

    /**
     * Find recent violations for a vehicle (within last N days)
     */
    @Query("SELECT v FROM GeofenceViolation v WHERE v.vehicleId = :vehicleId AND v.detectedAt >= :cutoffDate ORDER BY v.detectedAt DESC")
    List<GeofenceViolation> findRecentViolationsByVehicle(@Param("vehicleId") String vehicleId, 
                                                          @Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Find vehicles with multiple violations
     */
    @Query("SELECT v.vehicleId, COUNT(v) FROM GeofenceViolation v WHERE v.detectedAt >= :cutoffDate GROUP BY v.vehicleId HAVING COUNT(v) >= :minCount ORDER BY COUNT(v) DESC")
    List<Object[]> findVehiclesWithMultipleViolations(@Param("cutoffDate") LocalDateTime cutoffDate, 
                                                      @Param("minCount") long minCount);

    /**
     * Find violations in a specific restricted area
     */
    List<GeofenceViolation> findByRestrictedAreaNameOrderByDetectedAtDesc(String restrictedAreaName);

    /**
     * Find violations by vehicle and type
     */
    List<GeofenceViolation> findByVehicleIdAndViolationTypeOrderByDetectedAtDesc(String vehicleId, 
                                                                                 GeofenceViolationType violationType);

    /**
     * Check if vehicle has recent violations of specific type
     */
    @Query("SELECT COUNT(v) > 0 FROM GeofenceViolation v WHERE v.vehicleId = :vehicleId AND v.violationType = :violationType AND v.detectedAt >= :cutoffDate")
    boolean hasRecentViolations(@Param("vehicleId") String vehicleId, 
                               @Param("violationType") GeofenceViolationType violationType, 
                               @Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Get violation statistics by type
     */
    @Query("SELECT v.violationType, COUNT(v) FROM GeofenceViolation v GROUP BY v.violationType")
    List<Object[]> getViolationCountByType();

    /**
     * Get violation statistics by status
     */
    @Query("SELECT v.status, COUNT(v) FROM GeofenceViolation v GROUP BY v.status")
    List<Object[]> getViolationCountByStatus();

    /**
     * Find high-frequency violators
     */
    @Query("SELECT v.vehicleId FROM GeofenceViolation v WHERE v.detectedAt >= :cutoffDate GROUP BY v.vehicleId HAVING COUNT(v) >= :threshold ORDER BY COUNT(v) DESC")
    List<String> findHighFrequencyViolators(@Param("cutoffDate") LocalDateTime cutoffDate, 
                                           @Param("threshold") long threshold);

    /**
     * Find violations that need penalty application
     */
    @Query("SELECT v FROM GeofenceViolation v WHERE v.status = 'PENDING' AND v.penaltyAmount IS NULL AND v.violationType IN :penalizableTypes ORDER BY v.detectedAt DESC")
    List<GeofenceViolation> findViolationsNeedingPenalty(@Param("penalizableTypes") List<GeofenceViolationType> penalizableTypes);
}