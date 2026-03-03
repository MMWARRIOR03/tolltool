package com.example.tollTool.repository;

import com.example.tollTool.entity.BlacklistReason;
import com.example.tollTool.entity.VehicleBlacklist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository interface for VehicleBlacklist entity operations.
 * Provides methods for managing vehicle blacklisting and access control.
 */
@Repository
public interface VehicleBlacklistRepository extends JpaRepository<VehicleBlacklist, String> {

    /**
     * Find active blacklist entry for a vehicle
     */
    @Query("SELECT b FROM VehicleBlacklist b WHERE b.vehicleId = :vehicleId AND b.isActive = true AND (b.isPermanent = true OR b.expiresAt IS NULL OR b.expiresAt > CURRENT_TIMESTAMP)")
    Optional<VehicleBlacklist> findActiveBlacklistByVehicleId(@Param("vehicleId") String vehicleId);

    /**
     * Find all blacklist entries for a vehicle (including inactive)
     */
    List<VehicleBlacklist> findByVehicleIdOrderByBlacklistedAtDesc(String vehicleId);

    /**
     * Find blacklist entries by reason
     */
    List<VehicleBlacklist> findByBlacklistReasonOrderByBlacklistedAtDesc(BlacklistReason blacklistReason);

    /**
     * Find all active blacklist entries
     */
    @Query("SELECT b FROM VehicleBlacklist b WHERE b.isActive = true AND (b.isPermanent = true OR b.expiresAt IS NULL OR b.expiresAt > CURRENT_TIMESTAMP) ORDER BY b.blacklistedAt DESC")
    List<VehicleBlacklist> findAllActiveBlacklists();

    /**
     * Find expired blacklist entries that are still marked as active
     */
    @Query("SELECT b FROM VehicleBlacklist b WHERE b.isActive = true AND b.isPermanent = false AND b.expiresAt IS NOT NULL AND b.expiresAt <= CURRENT_TIMESTAMP")
    List<VehicleBlacklist> findExpiredActiveBlacklists();

    /**
     * Find permanent blacklist entries
     */
    List<VehicleBlacklist> findByIsPermanentTrueOrderByBlacklistedAtDesc();

    /**
     * Find temporary blacklist entries
     */
    List<VehicleBlacklist> findByIsPermanentFalseOrderByBlacklistedAtDesc();

    /**
     * Find blacklist entries expiring soon
     */
    @Query("SELECT b FROM VehicleBlacklist b WHERE b.isActive = true AND b.isPermanent = false AND b.expiresAt BETWEEN CURRENT_TIMESTAMP AND :cutoffDate ORDER BY b.expiresAt ASC")
    List<VehicleBlacklist> findBlacklistsExpiringSoon(@Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Check if vehicle is currently blacklisted
     */
    @Query("SELECT COUNT(b) > 0 FROM VehicleBlacklist b WHERE b.vehicleId = :vehicleId AND b.isActive = true AND (b.isPermanent = true OR b.expiresAt IS NULL OR b.expiresAt > CURRENT_TIMESTAMP)")
    boolean isVehicleBlacklisted(@Param("vehicleId") String vehicleId);

    /**
     * Find blacklist entries by who blacklisted them
     */
    List<VehicleBlacklist> findByBlacklistedByOrderByBlacklistedAtDesc(String blacklistedBy);

    /**
     * Find blacklist entries within date range
     */
    @Query("SELECT b FROM VehicleBlacklist b WHERE b.blacklistedAt BETWEEN :startDate AND :endDate ORDER BY b.blacklistedAt DESC")
    List<VehicleBlacklist> findBlacklistsBetween(@Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    /**
     * Count active blacklists
     */
    @Query("SELECT COUNT(b) FROM VehicleBlacklist b WHERE b.isActive = true AND (b.isPermanent = true OR b.expiresAt IS NULL OR b.expiresAt > CURRENT_TIMESTAMP)")
    long countActiveBlacklists();

    /**
     * Count blacklists by reason
     */
    long countByBlacklistReason(BlacklistReason blacklistReason);

    /**
     * Find recently blacklisted vehicles
     */
    @Query("SELECT b FROM VehicleBlacklist b WHERE b.blacklistedAt >= :cutoffDate ORDER BY b.blacklistedAt DESC")
    List<VehicleBlacklist> findRecentlyBlacklisted(@Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Find blacklist entries removed by specific user
     */
    List<VehicleBlacklist> findByRemovedByOrderByRemovedAtDesc(String removedBy);

    /**
     * Get blacklist statistics by reason
     */
    @Query("SELECT b.blacklistReason, COUNT(b) FROM VehicleBlacklist b WHERE b.isActive = true GROUP BY b.blacklistReason")
    List<Object[]> getActiveBlacklistCountByReason();

    /**
     * Find vehicles with multiple blacklist entries
     */
    @Query("SELECT b.vehicleId, COUNT(b) FROM VehicleBlacklist b GROUP BY b.vehicleId HAVING COUNT(b) > 1 ORDER BY COUNT(b) DESC")
    List<Object[]> findVehiclesWithMultipleBlacklists();

    /**
     * Find blacklist entries that need review (expiring soon or old)
     */
    @Query("SELECT b FROM VehicleBlacklist b WHERE b.isActive = true AND ((b.isPermanent = false AND b.expiresAt BETWEEN CURRENT_TIMESTAMP AND :soonCutoff) OR b.blacklistedAt <= :oldCutoff) ORDER BY b.expiresAt ASC, b.blacklistedAt ASC")
    List<VehicleBlacklist> findBlacklistsNeedingReview(@Param("soonCutoff") LocalDateTime soonCutoff,
            @Param("oldCutoff") LocalDateTime oldCutoff);

    /**
     * Find all blacklisted vehicle IDs (for quick lookup)
     */
    @Query("SELECT DISTINCT b.vehicleId FROM VehicleBlacklist b WHERE b.isActive = true AND (b.isPermanent = true OR b.expiresAt IS NULL OR b.expiresAt > CURRENT_TIMESTAMP)")
    List<String> findAllBlacklistedVehicleIds();
}