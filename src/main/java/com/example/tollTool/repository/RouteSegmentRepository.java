package com.example.tollTool.repository;

import com.example.tollTool.entity.RouteSegment;
import com.example.tollTool.entity.SegmentStatus;
import org.locationtech.jts.geom.Point;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository interface for RouteSegment entity with spatial and temporal query support.
 * Provides methods for route tracking, journey analysis, and spatial operations.
 */
@Repository
public interface RouteSegmentRepository extends JpaRepository<RouteSegment, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rs FROM RouteSegment rs WHERE rs.segmentId = :segmentId")
    Optional<RouteSegment> findByIdForUpdate(@Param("segmentId") UUID segmentId);

    Page<RouteSegment> findByStatus(SegmentStatus status, Pageable pageable);

    /**
     * Find active route segments for a specific vehicle
     * @param vehicleId the vehicle ID
     * @return list of active route segments
     */
    List<RouteSegment> findByVehicleIdAndStatus(String vehicleId, SegmentStatus status);

    /**
     * Find the current active segment for a vehicle
     * @param vehicleId the vehicle ID
     * @return optional active route segment
     */
    Optional<RouteSegment> findByVehicleIdAndStatusOrderByEntryTimeDesc(String vehicleId, SegmentStatus status);

    /**
     * Find active route segment for a vehicle (convenience method)
     * @param vehicleId the vehicle ID
     * @return optional active route segment
     */
    default Optional<RouteSegment> findActiveSegmentByVehicleId(String vehicleId) {
        return findByVehicleIdAndStatusOrderByEntryTimeDesc(vehicleId, SegmentStatus.ACTIVE);
    }

    /**
     * Find all route segments for a vehicle within a time range
     * @param vehicleId the vehicle ID
     * @param startTime the start time
     * @param endTime the end time
     * @return list of route segments within the time range
     */
    List<RouteSegment> findByVehicleIdAndEntryTimeBetweenOrderByEntryTimeDesc(String vehicleId, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Find route segments in a specific toll zone
     * @param tollZoneId the toll zone ID
     * @param startTime the start time
     * @param endTime the end time
     * @return list of route segments in the toll zone
     */
    List<RouteSegment> findByTollZoneIdAndEntryTimeBetweenOrderByEntryTimeDesc(UUID tollZoneId, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Find completed route segments for toll calculation
     * @param vehicleId the vehicle ID
     * @param startTime the start time
     * @param endTime the end time
     * @return list of completed route segments
     */
    List<RouteSegment> findByVehicleIdAndStatusAndEntryTimeBetweenOrderByEntryTimeDesc(String vehicleId, SegmentStatus status, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Find route segments that require manual review
     * @return list of route segments requiring review
     */
    @Query("SELECT rs FROM RouteSegment rs WHERE rs.status IN ('FRAUD_SUSPECTED', 'DISPUTED', 'ERROR') ORDER BY rs.createdAt DESC")
    List<RouteSegment> findSegmentsRequiringReview();

    /**
     * Find route segments with fraud indicators
     * @return list of route segments with fraud flags
     */
    @Query("SELECT rs FROM RouteSegment rs WHERE rs.fraudFlags IS NOT NULL AND rs.fraudFlags != '' ORDER BY rs.createdAt DESC")
    List<RouteSegment> findSegmentsWithFraudFlags();

    /**
     * Find route segments with poor data quality
     * @param minQualityScore minimum acceptable quality score
     * @return list of route segments with poor data quality
     */
    List<RouteSegment> findByDataQualityScoreLessThanOrderByDataQualityScoreAsc(BigDecimal minQualityScore);

    /**
     * Find route segments by distance range
     * @param minDistance minimum distance in km
     * @param maxDistance maximum distance in km
     * @return list of route segments within the distance range
     */
    List<RouteSegment> findByDistanceKmBetweenOrderByDistanceKmDesc(BigDecimal minDistance, BigDecimal maxDistance);

    /**
     * Find route segments with average speed within a range
     * @param minSpeed minimum average speed
     * @param maxSpeed maximum average speed
     * @return list of route segments within the speed range
     */
    List<RouteSegment> findByAverageSpeedBetweenOrderByAverageSpeedDesc(BigDecimal minSpeed, BigDecimal maxSpeed);

    /**
     * Find route segments that started near a specific point
     * @param longitude the longitude coordinate
     * @param latitude the latitude coordinate
     * @param distanceMeters the distance in meters
     * @return list of route segments that started near the point
     */
    @Query(value = "SELECT * FROM route_segments rs WHERE ST_DWithin(rs.entry_point, ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326), :distanceMeters) = true ORDER BY rs.entry_time DESC", 
           nativeQuery = true)
    List<RouteSegment> findSegmentsStartingNearPoint(@Param("longitude") double longitude, @Param("latitude") double latitude, @Param("distanceMeters") double distanceMeters);

    /**
     * Find route segments that ended near a specific point
     * @param longitude the longitude coordinate
     * @param latitude the latitude coordinate
     * @param distanceMeters the distance in meters
     * @return list of route segments that ended near the point
     */
    @Query(value = "SELECT * FROM route_segments rs WHERE rs.exit_point IS NOT NULL AND ST_DWithin(rs.exit_point, ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326), :distanceMeters) = true ORDER BY rs.exit_time DESC", 
           nativeQuery = true)
    List<RouteSegment> findSegmentsEndingNearPoint(@Param("longitude") double longitude, @Param("latitude") double latitude, @Param("distanceMeters") double distanceMeters);

    /**
     * Find route segments that passed through a specific area
     * @param longitude the longitude coordinate
     * @param latitude the latitude coordinate
     * @param radiusMeters the radius in meters
     * @return list of route segments that passed through the area
     */
    @Query(value = "SELECT * FROM route_segments rs WHERE rs.route_path IS NOT NULL AND ST_DWithin(rs.route_path, ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326), :radiusMeters) = true ORDER BY rs.entry_time DESC", 
           nativeQuery = true)
    List<RouteSegment> findSegmentsPassingThroughArea(@Param("longitude") double longitude, @Param("latitude") double latitude, @Param("radiusMeters") double radiusMeters);

    /**
     * Calculate total distance traveled by a vehicle in a time period
     * @param vehicleId the vehicle ID
     * @param startTime the start time
     * @param endTime the end time
     * @return total distance in kilometers
     */
    @Query("SELECT COALESCE(SUM(rs.distanceKm), 0) FROM RouteSegment rs WHERE rs.vehicleId = :vehicleId AND rs.status = 'COMPLETED' AND rs.entryTime BETWEEN :startTime AND :endTime")
    BigDecimal calculateTotalDistanceByVehicle(@Param("vehicleId") String vehicleId, @Param("startTime") LocalDateTime startTime, @Param("endTime") LocalDateTime endTime);

    /**
     * Calculate average speed for a vehicle in a time period
     * @param vehicleId the vehicle ID
     * @param startTime the start time
     * @param endTime the end time
     * @return average speed in km/h
     */
    @Query("SELECT AVG(rs.averageSpeed) FROM RouteSegment rs WHERE rs.vehicleId = :vehicleId AND rs.status = 'COMPLETED' AND rs.averageSpeed IS NOT NULL AND rs.entryTime BETWEEN :startTime AND :endTime")
    Optional<BigDecimal> calculateAverageSpeedByVehicle(@Param("vehicleId") String vehicleId, @Param("startTime") LocalDateTime startTime, @Param("endTime") LocalDateTime endTime);

    /**
     * Count route segments by status
     * @param status the segment status
     * @return count of segments with the specified status
     */
    long countByStatus(SegmentStatus status);

    /**
     * Count route segments for a vehicle by status
     * @param vehicleId the vehicle ID
     * @param status the segment status
     * @return count of segments for the vehicle with the specified status
     */
    long countByVehicleIdAndStatus(String vehicleId, SegmentStatus status);

    /**
     * Find the longest route segments by distance
     * @param limit maximum number of results
     * @return list of longest route segments
     */
    @Query("SELECT rs FROM RouteSegment rs WHERE rs.distanceKm IS NOT NULL ORDER BY rs.distanceKm DESC LIMIT :limit")
    List<RouteSegment> findLongestRouteSegments(@Param("limit") int limit);

    /**
     * Find the fastest route segments by average speed
     * @param limit maximum number of results
     * @return list of fastest route segments
     */
    @Query("SELECT rs FROM RouteSegment rs WHERE rs.averageSpeed IS NOT NULL ORDER BY rs.averageSpeed DESC LIMIT :limit")
    List<RouteSegment> findFastestRouteSegments(@Param("limit") int limit);

    /**
     * Find route segments with journey duration longer than specified hours
     * @param maxHours maximum journey duration in hours
     * @return list of route segments with long journey duration
     */
    @Query("SELECT rs FROM RouteSegment rs WHERE rs.exitTime IS NOT NULL AND TIMESTAMPDIFF(HOUR, rs.entryTime, rs.exitTime) > :maxHours ORDER BY rs.entryTime DESC")
    List<RouteSegment> findLongJourneySegments(@Param("maxHours") double maxHours);

    /**
     * Find route segments with journey duration shorter than specified minutes
     * @param minMinutes minimum journey duration in minutes
     * @return list of route segments with short journey duration
     */
    @Query("SELECT rs FROM RouteSegment rs WHERE rs.exitTime IS NOT NULL AND TIMESTAMPDIFF(MINUTE, rs.entryTime, rs.exitTime) < :minMinutes ORDER BY rs.entryTime DESC")
    List<RouteSegment> findShortJourneySegments(@Param("minMinutes") double minMinutes);

    /**
     * Find route segments in a toll zone within a time range
     * @param tollZoneId the toll zone ID
     * @param startTime the start time
     * @param endTime the end time
     * @return count of route segments in the toll zone
     */
    long countByTollZoneIdAndEntryTimeBetween(UUID tollZoneId, LocalDateTime startTime, LocalDateTime endTime);

    /**
     * Find recent route segments for a vehicle
     * @param vehicleId the vehicle ID
     * @param hours number of hours to look back
     * @return list of recent route segments
     */
    @Query("SELECT rs FROM RouteSegment rs WHERE rs.vehicleId = :vehicleId AND rs.entryTime >= :sinceTime ORDER BY rs.entryTime DESC")
    List<RouteSegment> findRecentSegmentsByVehicle(@Param("vehicleId") String vehicleId, @Param("sinceTime") LocalDateTime sinceTime);

    /**
     * Find overlapping route segments (same vehicle, overlapping time periods)
     * @param vehicleId the vehicle ID
     * @return list of potentially overlapping route segments
     */
    @Query("SELECT rs1 FROM RouteSegment rs1, RouteSegment rs2 WHERE rs1.vehicleId = :vehicleId AND rs2.vehicleId = :vehicleId AND rs1.segmentId != rs2.segmentId AND rs1.entryTime <= rs2.exitTime AND rs1.exitTime >= rs2.entryTime ORDER BY rs1.entryTime DESC")
    List<RouteSegment> findOverlappingSegmentsByVehicle(@Param("vehicleId") String vehicleId);

    /**
     * Find route segments with insufficient GPS points
     * @param minGpsPoints minimum required GPS points
     * @return list of route segments with insufficient GPS data
     */
    List<RouteSegment> findByGpsPointsCountLessThanOrderByGpsPointsCountAsc(Integer minGpsPoints);

    /**
     * Get traffic statistics for a toll zone in a time period
     * @param tollZoneId the toll zone ID
     * @param startTime the start time
     * @param endTime the end time
     * @return traffic statistics
     */
    @Query("SELECT COUNT(rs), AVG(rs.averageSpeed), SUM(rs.distanceKm) FROM RouteSegment rs WHERE rs.tollZoneId = :tollZoneId AND rs.status = 'COMPLETED' AND rs.entryTime BETWEEN :startTime AND :endTime")
    Object[] getTrafficStatistics(@Param("tollZoneId") UUID tollZoneId, @Param("startTime") LocalDateTime startTime, @Param("endTime") LocalDateTime endTime);

    /**
     * Find route segments that may indicate route manipulation
     * @param maxReasonableSpeed maximum reasonable speed in km/h
     * @return list of potentially manipulated route segments
     */
    @Query("SELECT rs FROM RouteSegment rs WHERE rs.averageSpeed > :maxReasonableSpeed OR rs.maxSpeed > :maxReasonableSpeed * 1.5 OR rs.fraudFlags IS NOT NULL ORDER BY rs.createdAt DESC")
    List<RouteSegment> findPotentiallyManipulatedSegments(@Param("maxReasonableSpeed") BigDecimal maxReasonableSpeed);

    /**
     * Delete old route segments older than specified days
     * @param cutoffDate the cutoff date
     * @return number of deleted segments
     */
    @Query("DELETE FROM RouteSegment rs WHERE rs.createdAt < :cutoffDate AND rs.status IN ('COMPLETED', 'VALIDATED', 'CANCELLED')")
    int deleteOldSegments(@Param("cutoffDate") LocalDateTime cutoffDate);
}
