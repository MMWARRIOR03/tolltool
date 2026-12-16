package com.example.tollTool.repository;

import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.VehicleStatus;
import com.example.tollTool.entity.VehicleType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository interface for Vehicle entity operations.
 * Provides custom query methods for vehicle management and status tracking.
 */
@Repository
public interface VehicleRepository extends JpaRepository<Vehicle, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Vehicle v WHERE v.vehicleId = :vehicleId")
    Optional<Vehicle> findByIdForUpdate(@Param("vehicleId") String vehicleId);

    /**
     * Find vehicle by registration number
     */
    Optional<Vehicle> findByRegistrationNumber(String registrationNumber);

    boolean existsByVehicleIdAndOwnerId(String vehicleId, String ownerId);

    /**
     * Find all vehicles by owner ID
     */
    List<Vehicle> findByOwnerIdOrderByRegisteredAtDesc(String ownerId);

    /**
     * Find all vehicles by owner ID (simple method)
     */
    List<Vehicle> findByOwnerId(String ownerId);

    /**
     * Find all vehicles by status
     */
    List<Vehicle> findByStatusOrderByRegisteredAtDesc(VehicleStatus status);


    /**
     * Find vehicles by type and status
     */
    List<Vehicle> findByVehicleTypeAndStatusOrderByRegisteredAtDesc(VehicleType vehicleType, VehicleStatus status);

    /**
     * Find vehicle by device ID
     */
    Optional<Vehicle> findByDeviceId(String deviceId);

    /**
     * Find vehicle by device IMEI
     */
    Optional<Vehicle> findByDeviceImei(String deviceImei);

    /**
     * Check if registration number exists
     */
    boolean existsByRegistrationNumber(String registrationNumber);

    /**
     * Check if device ID is already registered
     */
    boolean existsByDeviceId(String deviceId);

    /**
     * Check if device IMEI is already registered
     */
    boolean existsByDeviceImei(String deviceImei);

    /**
     * Find vehicles registered within a date range
     */
    @Query("SELECT v FROM Vehicle v WHERE v.registeredAt BETWEEN :startDate AND :endDate ORDER BY v.registeredAt DESC")
    List<Vehicle> findVehiclesRegisteredBetween(@Param("startDate") LocalDateTime startDate, 
                                               @Param("endDate") LocalDateTime endDate);

    /**
     * Find vehicles without registered devices
     */
    @Query("SELECT v FROM Vehicle v WHERE v.deviceId IS NULL OR v.deviceImei IS NULL ORDER BY v.registeredAt DESC")
    List<Vehicle> findVehiclesWithoutDevices();

    /**
     * Find vehicles with registered devices
     */
    @Query("SELECT v FROM Vehicle v WHERE v.deviceId IS NOT NULL AND v.deviceImei IS NOT NULL ORDER BY v.registeredAt DESC")
    List<Vehicle> findVehiclesWithDevices();

    /**
     * Count vehicles by status
     */
    long countByStatus(VehicleStatus status);

    /**
     * Count vehicles by type
     */
    long countByVehicleType(VehicleType vehicleType);

    /**
     * Count vehicles by owner
     */
    long countByOwnerId(String ownerId);

    /**
     * Find vehicles that need device registration (active vehicles without devices)
     */
    @Query("SELECT v FROM Vehicle v WHERE v.status = 'ACTIVE' AND (v.deviceId IS NULL OR v.deviceImei IS NULL) ORDER BY v.registeredAt DESC")
    List<Vehicle> findActiveVehiclesWithoutDevices();

    /**
     * Find recently registered vehicles (within last N days)
     */
    @Query("SELECT v FROM Vehicle v WHERE v.registeredAt >= :cutoffDate ORDER BY v.registeredAt DESC")
    List<Vehicle> findRecentlyRegisteredVehicles(@Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Find vehicles by owner and status
     */
    List<Vehicle> findByOwnerIdAndStatusOrderByRegisteredAtDesc(String ownerId, VehicleStatus status);

    /**
     * Search vehicles by registration number pattern (case-insensitive)
     */
    @Query("SELECT v FROM Vehicle v WHERE UPPER(v.registrationNumber) LIKE UPPER(CONCAT('%', :pattern, '%')) ORDER BY v.registrationNumber")
    List<Vehicle> searchByRegistrationNumberPattern(@Param("pattern") String pattern);

    /**
     * Find vehicles that were updated recently
     */
    @Query("SELECT v FROM Vehicle v WHERE v.updatedAt >= :cutoffDate ORDER BY v.updatedAt DESC")
    List<Vehicle> findRecentlyUpdatedVehicles(@Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Get vehicle statistics by type
     */
    @Query("SELECT v.vehicleType, COUNT(v) FROM Vehicle v GROUP BY v.vehicleType")
    List<Object[]> getVehicleCountByType();

    /**
     * Get vehicle statistics by status
     */
    @Query("SELECT v.status, COUNT(v) FROM Vehicle v GROUP BY v.status")
    List<Object[]> getVehicleCountByStatus();

    /**
     * Find vehicles eligible for toll collection (active with devices)
     */
    @Query("SELECT v FROM Vehicle v WHERE v.status = 'ACTIVE' AND v.deviceId IS NOT NULL AND v.deviceImei IS NOT NULL ORDER BY v.registeredAt DESC")
    List<Vehicle> findEligibleVehicles();

    /**
     * Find suspended or blacklisted vehicles for review
     */
    @Query("SELECT v FROM Vehicle v WHERE v.status IN ('SUSPENDED', 'BLACKLISTED') ORDER BY v.updatedAt DESC")
    List<Vehicle> findVehiclesForReview();

    /**
     * Count active vehicles for dashboard monitoring
     */
    @Query("SELECT COUNT(v) FROM Vehicle v WHERE v.status = 'ACTIVE'")
    int countActiveVehicles();
}
