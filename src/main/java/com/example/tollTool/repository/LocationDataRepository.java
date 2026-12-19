package com.example.tollTool.repository;

import com.example.tollTool.entity.LocationData;
import org.locationtech.jts.geom.Polygon;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Repository interface for LocationData entity with time-based and spatial queries.
 * Provides methods for GPS data retrieval, validation, and spatial operations.
 */
@Repository
public interface LocationDataRepository extends JpaRepository<LocationData, UUID> {

    Optional<LocationData> findByVehicleIdAndReplayDeviceIdAndSequenceEpochAndSequenceNumber(
            String vehicleId, String deviceId, UUID sequenceEpoch, Long sequenceNumber);

    Optional<LocationData> findTopByVehicleIdAndReplayDeviceIdAndSequenceEpochOrderBySequenceNumberDesc(
            String vehicleId, String deviceId, UUID sequenceEpoch);

    @Query("SELECT l FROM LocationData l WHERE l.vehicleId = :vehicleId AND l.timestamp >= :start " +
           "AND (l.timestamp < :holdTime OR l.locationId = :holdId) ORDER BY l.timestamp ASC, l.locationId ASC")
    Page<LocationData> findRouteHoldEvidence(@Param("vehicleId") String vehicleId, @Param("start") LocalDateTime start,
            @Param("holdTime") LocalDateTime holdTime, @Param("holdId") UUID holdId, Pageable pageable);

    @Query("SELECT l FROM LocationData l WHERE l.vehicleId = :vehicleId AND l.timestamp BETWEEN :start AND :end " +
            "ORDER BY l.timestamp ASC, l.locationId ASC")
    Page<LocationData> findRepairWindow(@Param("vehicleId") String vehicleId, @Param("start") LocalDateTime start,
                                        @Param("end") LocalDateTime end, Pageable pageable);

    @Query("SELECT COUNT(l) FROM LocationData l WHERE l.vehicleId <> :vehicleId AND l.latitude = :latitude " +
           "AND l.longitude = :longitude AND l.timestamp BETWEEN :start AND :end")
    long countHistoricalCoordinateDuplicates(@Param("vehicleId") String vehicleId, @Param("latitude") BigDecimal latitude,
            @Param("longitude") BigDecimal longitude, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    // ===== Time-based Queries =====

    /**
     * Find all location data for a vehicle within a time range
     */
    @Query("SELECT l FROM LocationData l WHERE l.vehicleId = :vehicleId " +
           "AND l.timestamp BETWEEN :startTime AND :endTime " +
           "ORDER BY l.timestamp ASC")
    List<LocationData> findByVehicleIdAndTimestampBetween(
        @Param("vehicleId") String vehicleId,
        @Param("startTime") LocalDateTime startTime,
        @Param("endTime") LocalDateTime endTime
    );

    /**
     * Find the most recent location data for a vehicle
     */
    @Query("SELECT l FROM LocationData l WHERE l.vehicleId = :vehicleId " +
           "ORDER BY l.timestamp DESC LIMIT 1")
    Optional<LocationData> findLatestByVehicleId(@Param("vehicleId") String vehicleId);

    /**
     * Find the most recent location data for a vehicle (alternative method name)
     */
    LocationData findTopByVehicleIdOrderByTimestampDesc(String vehicleId);

    LocationData findTopByVehicleIdAndIsValidTrueOrderByTimestampDesc(String vehicleId);

    List<LocationData> findTop5ByVehicleIdAndIsValidTrueAndTimestampBeforeOrderByTimestampDesc(String vehicleId, LocalDateTime timestamp);

    Optional<LocationData> findFirstByVehicleIdAndIsValidTrueAndTimestampAfterOrderByTimestampAsc(String vehicleId, LocalDateTime timestamp);

    boolean existsByVehicleIdAndIsValidTrueAndTimestamp(String vehicleId, LocalDateTime timestamp);

    /**
     * Find top N location data points for a vehicle ordered by timestamp descending
     */
    @Query("SELECT l FROM LocationData l WHERE l.vehicleId = :vehicleId " +
           "ORDER BY l.timestamp DESC LIMIT :limit")
    List<LocationData> findTopNByVehicleIdOrderByTimestampDesc(
        @Param("vehicleId") String vehicleId, 
        @Param("limit") int limit
    );

    /**
     * Find location data for a vehicle after a specific timestamp
     */
    @Query("SELECT l FROM LocationData l WHERE l.vehicleId = :vehicleId " +
           "AND l.timestamp > :afterTime ORDER BY l.timestamp ASC")
    List<LocationData> findByVehicleIdAfterTimestamp(
        @Param("vehicleId") String vehicleId,
        @Param("afterTime") LocalDateTime afterTime
    );

    /**
     * Find location data for multiple vehicles within a time range
     */
    @Query("SELECT l FROM LocationData l WHERE l.vehicleId IN :vehicleIds " +
           "AND l.timestamp BETWEEN :startTime AND :endTime " +
           "ORDER BY l.vehicleId, l.timestamp ASC")
    List<LocationData> findByVehicleIdsAndTimestampBetween(
        @Param("vehicleIds") List<String> vehicleIds,
        @Param("startTime") LocalDateTime startTime,
        @Param("endTime") LocalDateTime endTime
    );

    /**
     * Find location data with pagination for a vehicle
     */
    @Query("SELECT l FROM LocationData l WHERE l.vehicleId = :vehicleId " +
           "ORDER BY l.timestamp DESC")
    Page<LocationData> findByVehicleIdOrderByTimestampDesc(
        @Param("vehicleId") String vehicleId,
        Pageable pageable
    );

    // ===== Spatial Queries =====

    /**
     * Find location data within a geographical bounding box
     */
    @Query("SELECT l FROM LocationData l WHERE " +
           "l.latitude BETWEEN :minLat AND :maxLat " +
           "AND l.longitude BETWEEN :minLon AND :maxLon " +
           "AND l.timestamp BETWEEN :startTime AND :endTime")
    List<LocationData> findWithinBoundingBox(
        @Param("minLat") BigDecimal minLatitude,
        @Param("maxLat") BigDecimal maxLatitude,
        @Param("minLon") BigDecimal minLongitude,
        @Param("maxLon") BigDecimal maxLongitude,
        @Param("startTime") LocalDateTime startTime,
        @Param("endTime") LocalDateTime endTime
    );

    /**
     * Find location data within a circular radius from a center point
     */
    @Query(value = "SELECT l.* FROM location_data l WHERE " +
           "ST_DWithin(ST_MakePoint(l.longitude, l.latitude)::geography, " +
           "ST_MakePoint(:centerLon, :centerLat)::geography, :radiusMeters) = true " +
           "AND l.timestamp BETWEEN :startTime AND :endTime",
           nativeQuery = true)
    List<LocationData> findWithinRadius(
        @Param("centerLat") BigDecimal centerLatitude,
        @Param("centerLon") BigDecimal centerLongitude,
        @Param("radiusMeters") double radiusMeters,
        @Param("startTime") LocalDateTime startTime,
        @Param("endTime") LocalDateTime endTime
    );

    /**
     * Find vehicles currently within a specific toll zone (polygon)
     */
    @Query(value = "SELECT l.* FROM location_data l " +
           "WHERE ST_Within(ST_MakePoint(l.longitude, l.latitude), :tollZoneGeometry) = true " +
           "AND l.timestamp > :sinceTime " +
           "AND l.is_valid = true",
           nativeQuery = true)
    List<LocationData> findVehiclesInTollZone(
        @Param("tollZoneGeometry") Polygon tollZoneGeometry,
        @Param("sinceTime") LocalDateTime sinceTime
    );

    /**
     * Find the closest location data points to a given coordinate
     */
    @Query(value = "SELECT l.*, " +
           "ST_Distance(ST_MakePoint(l.longitude, l.latitude)::geography, " +
           "ST_MakePoint(:targetLon, :targetLat)::geography) as distance " +
           "FROM location_data l " +
           "WHERE l.timestamp BETWEEN :startTime AND :endTime " +
           "ORDER BY distance ASC " +
           "LIMIT :limit",
           nativeQuery = true)
    List<LocationData> findClosestToPoint(
        @Param("targetLat") BigDecimal targetLatitude,
        @Param("targetLon") BigDecimal targetLongitude,
        @Param("startTime") LocalDateTime startTime,
        @Param("endTime") LocalDateTime endTime,
        @Param("limit") int limit
    );

    // ===== Data Quality and Validation Queries =====

    /**
     * Find only valid location data for a vehicle within time range
     */
    @Query("SELECT l FROM LocationData l WHERE l.vehicleId = :vehicleId " +
           "AND l.timestamp BETWEEN :startTime AND :endTime " +
           "AND l.isValid = true " +
           "ORDER BY l.timestamp ASC")
    List<LocationData> findValidLocationsByVehicleAndTimeRange(
        @Param("vehicleId") String vehicleId,
        @Param("startTime") LocalDateTime startTime,
        @Param("endTime") LocalDateTime endTime
    );

    /**
     * Find location data with poor GPS accuracy
     */
    @Query("SELECT l FROM LocationData l WHERE l.accuracy > :maxAccuracy " +
           "AND l.timestamp > :sinceTime")
    List<LocationData> findLocationDataWithPoorAccuracy(
        @Param("maxAccuracy") BigDecimal maxAccuracy,
        @Param("sinceTime") LocalDateTime sinceTime
    );

    /**
     * Find location data with insufficient satellite coverage
     */
    @Query("SELECT l FROM LocationData l WHERE l.satellites < :minSatellites " +
           "AND l.timestamp > :sinceTime")
    List<LocationData> findLocationDataWithInsufficientSatellites(
        @Param("minSatellites") Integer minSatellites,
        @Param("sinceTime") LocalDateTime sinceTime
    );

    /**
     * Find location data with anomalous speeds
     */
    @Query("SELECT l FROM LocationData l WHERE l.speed > :maxSpeed " +
           "AND l.timestamp > :sinceTime")
    List<LocationData> findLocationDataWithAnomalousSpeed(
        @Param("maxSpeed") BigDecimal maxSpeed,
        @Param("sinceTime") LocalDateTime sinceTime
    );

    /**
     * Count valid location data points for a vehicle in a time range
     */
    @Query("SELECT COUNT(l) FROM LocationData l WHERE l.vehicleId = :vehicleId " +
           "AND l.timestamp BETWEEN :startTime AND :endTime " +
           "AND l.isValid = true")
    long countValidLocationsByVehicleAndTimeRange(
        @Param("vehicleId") String vehicleId,
        @Param("startTime") LocalDateTime startTime,
        @Param("endTime") LocalDateTime endTime
    );

    // ===== Route Analysis Queries =====

    /**
     * Find location data for route reconstruction between two points
     */
    @Query("SELECT l FROM LocationData l WHERE l.vehicleId = :vehicleId " +
           "AND l.timestamp BETWEEN :startTime AND :endTime " +
           "AND l.isValid = true " +
           "ORDER BY l.timestamp ASC")
    List<LocationData> findRouteDataForVehicle(
        @Param("vehicleId") String vehicleId,
        @Param("startTime") LocalDateTime startTime,
        @Param("endTime") LocalDateTime endTime
    );

    /**
     * Find the first location data point for a vehicle on a specific date
     */
    @Query("SELECT l FROM LocationData l WHERE l.vehicleId = :vehicleId " +
           "AND DATE(l.timestamp) = DATE(:targetDate) " +
           "ORDER BY l.timestamp ASC LIMIT 1")
    Optional<LocationData> findFirstLocationOnDate(
        @Param("vehicleId") String vehicleId,
        @Param("targetDate") LocalDateTime targetDate
    );

    /**
     * Find the last location data point for a vehicle on a specific date
     */
    @Query("SELECT l FROM LocationData l WHERE l.vehicleId = :vehicleId " +
           "AND DATE(l.timestamp) = DATE(:targetDate) " +
           "ORDER BY l.timestamp DESC LIMIT 1")
    Optional<LocationData> findLastLocationOnDate(
        @Param("vehicleId") String vehicleId,
        @Param("targetDate") LocalDateTime targetDate
    );

    // ===== Data Maintenance Queries =====

    /**
     * Delete old location data beyond retention period
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM LocationData l WHERE l.timestamp < :cutoffDate")
    int deleteLocationDataOlderThan(@Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Mark invalid location data based on accuracy threshold
     */
    @Modifying
    @Transactional
    @Query("UPDATE LocationData l SET l.isValid = false " +
           "WHERE l.accuracy > :maxAccuracy AND l.isValid = true")
    int markInvalidByAccuracy(@Param("maxAccuracy") BigDecimal maxAccuracy);

    /**
     * Mark invalid location data based on satellite count
     */
    @Modifying
    @Transactional
    @Query("UPDATE LocationData l SET l.isValid = false " +
           "WHERE l.satellites < :minSatellites AND l.isValid = true")
    int markInvalidBySatelliteCount(@Param("minSatellites") Integer minSatellites);

    // ===== Statistics and Aggregation Queries =====

    /**
     * Get location data statistics for a vehicle in a time range
     */
    @Query("SELECT " +
           "COUNT(l) as totalPoints, " +
           "COUNT(CASE WHEN l.isValid = true THEN 1 END) as validPoints, " +
           "AVG(l.accuracy) as avgAccuracy, " +
           "AVG(l.satellites) as avgSatellites, " +
           "MAX(l.speed) as maxSpeed " +
           "FROM LocationData l WHERE l.vehicleId = :vehicleId " +
           "AND l.timestamp BETWEEN :startTime AND :endTime")
    Object[] getLocationStatistics(
        @Param("vehicleId") String vehicleId,
        @Param("startTime") LocalDateTime startTime,
        @Param("endTime") LocalDateTime endTime
    );

    /**
     * Find vehicles with recent location updates
     */
    @Query("SELECT DISTINCT l.vehicleId FROM LocationData l " +
           "WHERE l.timestamp > :sinceTime AND l.isValid = true")
    List<String> findActiveVehicleIds(@Param("sinceTime") LocalDateTime sinceTime);

    /**
     * Count location data points by vehicle in a time range
     */
    @Query("SELECT l.vehicleId, COUNT(l) FROM LocationData l " +
           "WHERE l.timestamp BETWEEN :startTime AND :endTime " +
           "GROUP BY l.vehicleId")
    List<Object[]> countLocationDataByVehicle(
        @Param("startTime") LocalDateTime startTime,
        @Param("endTime") LocalDateTime endTime
    );

    /**
     * Find location data by exact coordinates and timestamp after a certain time
     * Used for fraud detection to identify coordinate duplication
     */
    @Query("SELECT l FROM LocationData l WHERE l.latitude = :latitude " +
           "AND l.longitude = :longitude AND l.timestamp >= :afterTime " +
           "ORDER BY l.timestamp DESC")
    List<LocationData> findByLatitudeAndLongitudeAndTimestampAfter(
        @Param("latitude") BigDecimal latitude,
        @Param("longitude") BigDecimal longitude,
        @Param("afterTime") LocalDateTime afterTime
    );

    // ===== Dashboard and Monitoring Queries =====

    /**
     * Find recent location data for dashboard monitoring
     */
    @Query("SELECT l FROM LocationData l WHERE l.timestamp > :cutoffTime " +
           "AND l.isValid = true ORDER BY l.timestamp DESC")
    List<LocationData> findRecentLocationsByTimestamp(
        @Param("cutoffTime") LocalDateTime cutoffTime,
        Pageable pageable
    );

    /**
     * Count vehicles currently in toll zones
     */
    @Query("SELECT COUNT(DISTINCT l.vehicleId) FROM LocationData l " +
           "WHERE l.timestamp > :cutoffTime AND l.isValid = true")
    int countVehiclesInTollZones(@Param("cutoffTime") LocalDateTime cutoffTime);

    /**
     * Get vehicle count by zone for dashboard
     */
    @Query(value = "SELECT 'Zone_' || FLOOR(l.latitude * 100) || '_' || FLOOR(l.longitude * 100) as zone, " +
           "COUNT(DISTINCT l.vehicle_id) as count " +
           "FROM location_data l " +
           "WHERE l.timestamp > :cutoffTime AND l.is_valid = true " +
           "GROUP BY zone",
           nativeQuery = true)
    List<Object[]> getVehicleCountByZoneRaw(@Param("cutoffTime") LocalDateTime cutoffTime);

    /**
     * Get average speed by zone for dashboard
     */
    @Query(value = "SELECT 'Zone_' || FLOOR(l.latitude * 100) || '_' || FLOOR(l.longitude * 100) as zone, " +
           "AVG(l.speed) as avg_speed " +
           "FROM location_data l " +
           "WHERE l.timestamp > :cutoffTime AND l.is_valid = true AND l.speed > 0 " +
           "GROUP BY zone",
           nativeQuery = true)
    List<Object[]> getAverageSpeedByZoneRaw(@Param("cutoffTime") LocalDateTime cutoffTime);

    /**
     * Get vehicle count by zone - Java Map conversion
     */
    default Map<String, Integer> getVehicleCountByZone(LocalDateTime cutoffTime) {
        List<Object[]> results = getVehicleCountByZoneRaw(cutoffTime);
        return results.stream()
            .collect(Collectors.toMap(
                row -> (String) row[0],
                row -> ((Number) row[1]).intValue()
            ));
    }

    /**
     * Get average speed by zone - Java Map conversion
     */
    default Map<String, Double> getAverageSpeedByZone(LocalDateTime cutoffTime) {
        List<Object[]> results = getAverageSpeedByZoneRaw(cutoffTime);
        return results.stream()
            .collect(Collectors.toMap(
                row -> (String) row[0],
                row -> ((Number) row[1]).doubleValue()
            ));
    }

    // ===== Health Monitoring Queries =====

    /**
     * Count location data points after a specific timestamp for health monitoring
     */
    @Query("SELECT COUNT(l) FROM LocationData l WHERE l.timestamp > :afterTime")
    long countByTimestampAfter(@Param("afterTime") LocalDateTime afterTime);
}
