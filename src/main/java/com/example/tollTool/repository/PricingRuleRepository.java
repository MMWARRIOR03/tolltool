package com.example.tollTool.repository;

import com.example.tollTool.entity.PricingRule;
import com.example.tollTool.entity.PricingType;
import com.example.tollTool.entity.VehicleType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository interface for PricingRule entity operations.
 * Provides custom query methods for dynamic pricing rule management and evaluation.
 */
@Repository
public interface PricingRuleRepository extends JpaRepository<PricingRule, UUID> {

    /**
     * Find all active pricing rules
     * @return list of active pricing rules ordered by priority descending
     */
    List<PricingRule> findByIsActiveTrueOrderByPriorityDesc();

    /**
     * Find active pricing rules by type
     * @param pricingType the pricing type
     * @return list of active pricing rules of the specified type
     */
    List<PricingRule> findByPricingTypeAndIsActiveTrueOrderByPriorityDesc(PricingType pricingType);

    /**
     * Find active pricing rules for a specific toll zone
     * @param tollZoneId the toll zone ID
     * @return list of active pricing rules for the toll zone
     */
    List<PricingRule> findByTollZoneIdAndIsActiveTrueOrderByPriorityDesc(UUID tollZoneId);

    /**
     * Find global pricing rules (applicable to all zones)
     * @return list of global active pricing rules
     */
    List<PricingRule> findByTollZoneIdIsNullAndIsActiveTrueOrderByPriorityDesc();

    /**
     * Find pricing rule by rule code
     * @param ruleCode the unique rule code
     * @return optional pricing rule
     */
    Optional<PricingRule> findByRuleCodeAndIsActiveTrue(String ruleCode);

    /**
     * Find currently effective pricing rules
     * @param currentTime the current date and time
     * @return list of currently effective pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND pr.effectiveFrom <= :currentTime AND (pr.effectiveTo IS NULL OR pr.effectiveTo >= :currentTime) ORDER BY pr.priority DESC")
    List<PricingRule> findCurrentlyEffectiveRules(@Param("currentTime") LocalDateTime currentTime);

    /**
     * Find pricing rules applicable to current time and day
     * @param currentTime the current date and time
     * @param currentTimeOfDay the current time of day
     * @param currentDayOfWeek the current day of week
     * @return list of applicable pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND pr.effectiveFrom <= :currentTime AND (pr.effectiveTo IS NULL OR pr.effectiveTo >= :currentTime) AND (pr.startTime IS NULL OR pr.endTime IS NULL OR (:currentTimeOfDay BETWEEN pr.startTime AND pr.endTime)) ORDER BY pr.priority DESC")
    List<PricingRule> findApplicableRulesForTime(@Param("currentTime") LocalDateTime currentTime,
                                                @Param("currentTimeOfDay") LocalTime currentTimeOfDay,
                                                @Param("currentDayOfWeek") DayOfWeek currentDayOfWeek);

    /**
     * Find pricing rules for a specific toll zone and time
     * @param tollZoneId the toll zone ID (null for global rules)
     * @param currentTime the current date and time
     * @return list of applicable pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND (pr.tollZoneId = :tollZoneId OR pr.tollZoneId IS NULL) AND pr.effectiveFrom <= :currentTime AND (pr.effectiveTo IS NULL OR pr.effectiveTo >= :currentTime) ORDER BY pr.priority DESC")
    List<PricingRule> findApplicableRulesForZoneAndTime(@Param("tollZoneId") UUID tollZoneId,
                                                       @Param("currentTime") LocalDateTime currentTime);

    /**
     * Find pricing rules by priority range
     * @param minPriority minimum priority
     * @param maxPriority maximum priority
     * @return list of pricing rules within the priority range
     */
    List<PricingRule> findByIsActiveTrueAndPriorityBetweenOrderByPriorityDesc(Integer minPriority, Integer maxPriority);

    /**
     * Find pricing rules with multiplier in a specific range
     * @param minMultiplier minimum multiplier
     * @param maxMultiplier maximum multiplier
     * @return list of pricing rules within the multiplier range
     */
    List<PricingRule> findByIsActiveTrueAndMultiplierBetweenOrderByMultiplierDesc(BigDecimal minMultiplier, BigDecimal maxMultiplier);

    /**
     * Find pricing rules that increase toll rates (multiplier > 1.0)
     * @return list of pricing rules that increase rates
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND pr.multiplier > 1.0 ORDER BY pr.multiplier DESC")
    List<PricingRule> findRulesThatIncreaseRates();

    /**
     * Find pricing rules that decrease toll rates (multiplier < 1.0)
     * @return list of pricing rules that decrease rates
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND pr.multiplier < 1.0 ORDER BY pr.multiplier ASC")
    List<PricingRule> findRulesThatDecreaseRates();

    /**
     * Find pricing rules applicable to a specific vehicle type
     * @param vehicleType the vehicle type
     * @return list of pricing rules applicable to the vehicle type
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND (SIZE(pr.applicableVehicleTypes) = 0 OR :vehicleType MEMBER OF pr.applicableVehicleTypes) ORDER BY pr.priority DESC")
    List<PricingRule> findRulesForVehicleType(@Param("vehicleType") VehicleType vehicleType);

    /**
     * Find pricing rules applicable to specific traffic density
     * @param trafficDensity the current traffic density percentage
     * @return list of applicable pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND (pr.minTrafficDensity IS NULL OR pr.minTrafficDensity <= :trafficDensity) AND (pr.maxTrafficDensity IS NULL OR pr.maxTrafficDensity >= :trafficDensity) ORDER BY pr.priority DESC")
    List<PricingRule> findRulesForTrafficDensity(@Param("trafficDensity") Integer trafficDensity);

    /**
     * Find pricing rules that will expire soon
     * @param cutoffTime the cutoff time for expiration
     * @return list of pricing rules expiring soon
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND pr.effectiveTo IS NOT NULL AND pr.effectiveTo <= :cutoffTime ORDER BY pr.effectiveTo ASC")
    List<PricingRule> findRulesExpiringSoon(@Param("cutoffTime") LocalDateTime cutoffTime);

    /**
     * Find pricing rules scheduled to start in the future
     * @param currentTime the current time
     * @return list of future pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND pr.effectiveFrom > :currentTime ORDER BY pr.effectiveFrom ASC")
    List<PricingRule> findFutureRules(@Param("currentTime") LocalDateTime currentTime);

    /**
     * Find expired pricing rules
     * @param currentTime the current time
     * @return list of expired pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.effectiveTo IS NOT NULL AND pr.effectiveTo < :currentTime ORDER BY pr.effectiveTo DESC")
    List<PricingRule> findExpiredRules(@Param("currentTime") LocalDateTime currentTime);

    /**
     * Find most frequently used pricing rules
     * @param minUsageCount minimum usage count
     * @return list of frequently used pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.usageCount >= :minUsageCount ORDER BY pr.usageCount DESC")
    List<PricingRule> findFrequentlyUsedRules(@Param("minUsageCount") Long minUsageCount);

    /**
     * Find pricing rules with highest revenue impact
     * @param minRevenueImpact minimum revenue impact
     * @return list of high-impact pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.totalRevenueImpact >= :minRevenueImpact ORDER BY pr.totalRevenueImpact DESC")
    List<PricingRule> findHighRevenueImpactRules(@Param("minRevenueImpact") BigDecimal minRevenueImpact);

    /**
     * Find pricing rules created by a specific user
     * @param createdBy the user who created the rules
     * @return list of pricing rules created by the user
     */
    List<PricingRule> findByCreatedByAndIsActiveTrueOrderByCreatedAtDesc(String createdBy);

    /**
     * Find pricing rules by name pattern
     * @param namePattern the name pattern to search for
     * @return list of matching pricing rules
     */
    List<PricingRule> findByIsActiveTrueAndRuleNameContainingIgnoreCaseOrderByPriorityDesc(String namePattern);

    /**
     * Count active pricing rules by type
     * @param pricingType the pricing type
     * @return count of active pricing rules of the specified type
     */
    long countByPricingTypeAndIsActiveTrue(PricingType pricingType);

    /**
     * Count pricing rules for a toll zone
     * @param tollZoneId the toll zone ID
     * @return count of active pricing rules for the toll zone
     */
    long countByTollZoneIdAndIsActiveTrue(UUID tollZoneId);

    /**
     * Find pricing rules that haven't been used recently
     * @param cutoffTime the cutoff time for recent usage
     * @return list of unused pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND (pr.lastAppliedAt IS NULL OR pr.lastAppliedAt < :cutoffTime) ORDER BY pr.lastAppliedAt ASC NULLS FIRST")
    List<PricingRule> findUnusedRules(@Param("cutoffTime") LocalDateTime cutoffTime);

    /**
     * Find pricing rules with specific weather conditions
     * @param weatherCondition the weather condition to search for
     * @return list of pricing rules applicable to the weather condition
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND (pr.weatherConditions IS NULL OR pr.weatherConditions LIKE %:weatherCondition%) ORDER BY pr.priority DESC")
    List<PricingRule> findRulesForWeatherCondition(@Param("weatherCondition") String weatherCondition);

    /**
     * Find overlapping pricing rules for a specific time range
     * @param startTime the start time
     * @param endTime the end time
     * @param tollZoneId the toll zone ID (optional)
     * @return list of overlapping pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND (pr.tollZoneId = :tollZoneId OR pr.tollZoneId IS NULL) AND ((pr.startTime IS NULL AND pr.endTime IS NULL) OR (pr.startTime <= :endTime AND pr.endTime >= :startTime)) ORDER BY pr.priority DESC")
    List<PricingRule> findOverlappingRules(@Param("startTime") LocalTime startTime,
                                         @Param("endTime") LocalTime endTime,
                                         @Param("tollZoneId") UUID tollZoneId);

    /**
     * Get pricing rule usage statistics
     * @param startDate the start date for statistics
     * @param endDate the end date for statistics
     * @return list of rule ID, usage count, and revenue impact
     */
    @Query("SELECT pr.ruleId, pr.ruleName, pr.usageCount, pr.totalRevenueImpact FROM PricingRule pr WHERE pr.lastAppliedAt BETWEEN :startDate AND :endDate ORDER BY pr.usageCount DESC")
    List<Object[]> getPricingRuleUsageStats(@Param("startDate") LocalDateTime startDate,
                                          @Param("endDate") LocalDateTime endDate);

    /**
     * Find pricing rules that need review (high usage but low revenue impact)
     * @param minUsageCount minimum usage count
     * @param maxAverageImpact maximum average revenue impact
     * @return list of pricing rules needing review
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND pr.usageCount >= :minUsageCount AND (pr.totalRevenueImpact / pr.usageCount) <= :maxAverageImpact ORDER BY pr.usageCount DESC")
    List<PricingRule> findRulesNeedingReview(@Param("minUsageCount") Long minUsageCount,
                                           @Param("maxAverageImpact") BigDecimal maxAverageImpact);

    /**
     * Find the highest priority rule for a specific context
     * @param tollZoneId the toll zone ID
     * @param currentTime the current time
     * @param vehicleType the vehicle type
     * @return optional highest priority applicable rule
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND (pr.tollZoneId = :tollZoneId OR pr.tollZoneId IS NULL) AND pr.effectiveFrom <= :currentTime AND (pr.effectiveTo IS NULL OR pr.effectiveTo >= :currentTime) AND (SIZE(pr.applicableVehicleTypes) = 0 OR :vehicleType MEMBER OF pr.applicableVehicleTypes) ORDER BY pr.priority DESC LIMIT 1")
    Optional<PricingRule> findHighestPriorityRule(@Param("tollZoneId") UUID tollZoneId,
                                                @Param("currentTime") LocalDateTime currentTime,
                                                @Param("vehicleType") VehicleType vehicleType);

    /**
     * Find pricing rules that conflict with a given rule
     * @param ruleId the rule ID to check for conflicts
     * @param tollZoneId the toll zone ID
     * @param startTime the start time
     * @param endTime the end time
     * @return list of conflicting pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.isActive = true AND pr.ruleId != :ruleId AND (pr.tollZoneId = :tollZoneId OR pr.tollZoneId IS NULL) AND ((pr.startTime IS NULL AND pr.endTime IS NULL) OR (pr.startTime <= :endTime AND pr.endTime >= :startTime)) ORDER BY pr.priority DESC")
    List<PricingRule> findConflictingRules(@Param("ruleId") UUID ruleId,
                                         @Param("tollZoneId") UUID tollZoneId,
                                         @Param("startTime") LocalTime startTime,
                                         @Param("endTime") LocalTime endTime);

    /**
     * Check if a rule code already exists
     * @param ruleCode the rule code to check
     * @return true if rule code exists
     */
    boolean existsByRuleCode(String ruleCode);

    /**
     * Find recently updated pricing rules
     * @param cutoffTime the cutoff time for recent updates
     * @return list of recently updated pricing rules
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.updatedAt >= :cutoffTime ORDER BY pr.updatedAt DESC")
    List<PricingRule> findRecentlyUpdatedRules(@Param("cutoffTime") LocalDateTime cutoffTime);

    /**
     * Find pricing rules with notes containing specific text
     * @param notePattern the text pattern to search for in notes
     * @return list of pricing rules with matching notes
     */
    @Query("SELECT pr FROM PricingRule pr WHERE pr.notes LIKE %:notePattern% ORDER BY pr.priority DESC")
    List<PricingRule> findRulesByNotes(@Param("notePattern") String notePattern);

    /**
     * Find active pricing rules by toll zone ID and pricing type
     * @param tollZoneId the toll zone ID
     * @param pricingType the pricing type
     * @return list of active pricing rules
     */
    List<PricingRule> findByTollZoneIdAndPricingTypeAndIsActiveTrue(UUID tollZoneId, PricingType pricingType);

    /**
     * Find active global pricing rules by pricing type (null toll zone ID)
     * @param pricingType the pricing type
     * @return list of active global pricing rules
     */
    List<PricingRule> findByTollZoneIdIsNullAndPricingTypeAndIsActiveTrue(PricingType pricingType);
}