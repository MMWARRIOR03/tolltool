package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.DayOfWeek;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;

/**
 * PricingRule entity representing dynamic pricing configuration for toll zones.
 * Maps to the pricing_rules table with support for time-based, traffic-based, and condition-based pricing.
 */
@Entity
@Table(name = "pricing_rules", indexes = {
    @Index(name = "idx_pricing_rules_toll_zone", columnList = "tollZoneId"),
    @Index(name = "idx_pricing_rules_type_active", columnList = "pricingType, isActive"),
    @Index(name = "idx_pricing_rules_priority", columnList = "priority"),
    @Index(name = "idx_pricing_rules_time_range", columnList = "startTime, endTime"),
    @Index(name = "idx_pricing_rules_effective_dates", columnList = "effectiveFrom, effectiveTo")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PricingRule {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "rule_id")
    private UUID ruleId;

    @Column(name = "rule_name", length = 100, nullable = false)
    @NotBlank(message = "Rule name cannot be blank")
    @Size(max = 100, message = "Rule name cannot exceed 100 characters")
    private String ruleName;

    @Column(name = "rule_code", length = 50, unique = true)
    @Size(max = 50, message = "Rule code cannot exceed 50 characters")
    @Pattern(regexp = "^[A-Z0-9_]+$", message = "Rule code must contain only uppercase letters, numbers, and underscores")
    private String ruleCode;

    @Column(name = "description", length = 500)
    @Size(max = 500, message = "Description cannot exceed 500 characters")
    private String description;

    @Column(name = "toll_zone_id")
    private UUID tollZoneId; // Null means applies to all zones

    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_type", nullable = false)
    @NotNull(message = "Pricing type cannot be null")
    private PricingType pricingType;

    @Column(name = "multiplier", precision = 5, scale = 3, nullable = false)
    @NotNull(message = "Multiplier cannot be null")
    @DecimalMin(value = "0.1", message = "Multiplier cannot be less than 0.1")
    @DecimalMax(value = "10.0", message = "Multiplier cannot exceed 10.0")
    private BigDecimal multiplier;

    @Column(name = "condition_expression", columnDefinition = "TEXT")
    private String conditionExpression; // JSON or expression string for complex conditions

    @Column(name = "start_time")
    private LocalTime startTime;

    @Column(name = "end_time")
    private LocalTime endTime;

    @ElementCollection(targetClass = DayOfWeek.class)
    @Enumerated(EnumType.STRING)
    @CollectionTable(name = "pricing_rule_days", joinColumns = @JoinColumn(name = "rule_id"))
    @Column(name = "day_of_week")
    @Builder.Default
    private Set<DayOfWeek> applicableDays = new HashSet<>();

    @Column(name = "effective_from", nullable = false)
    @NotNull(message = "Effective from date cannot be null")
    private LocalDateTime effectiveFrom;

    @Column(name = "effective_to")
    private LocalDateTime effectiveTo;

    @Column(name = "priority", nullable = false)
    @NotNull(message = "Priority cannot be null")
    @Min(value = 1, message = "Priority must be at least 1")
    @Max(value = 100, message = "Priority cannot exceed 100")
    @Builder.Default
    private Integer priority = 50;

    @Column(name = "is_active", nullable = false)
    @NotNull(message = "Active status cannot be null")
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "min_traffic_density")
    @Min(value = 0, message = "Minimum traffic density cannot be negative")
    @Max(value = 100, message = "Minimum traffic density cannot exceed 100%")
    private Integer minTrafficDensity;

    @Column(name = "max_traffic_density")
    @Min(value = 0, message = "Maximum traffic density cannot be negative")
    @Max(value = 100, message = "Maximum traffic density cannot exceed 100%")
    private Integer maxTrafficDensity;

    @ElementCollection
    @CollectionTable(name = "pricing_rule_vehicle_types", joinColumns = @JoinColumn(name = "rule_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type")
    @Builder.Default
    private Set<VehicleType> applicableVehicleTypes = new HashSet<>();

    @Column(name = "weather_conditions", length = 200)
    @Size(max = 200, message = "Weather conditions cannot exceed 200 characters")
    private String weatherConditions; // Comma-separated list of weather conditions

    @Column(name = "usage_count", nullable = false)
    @Min(value = 0, message = "Usage count cannot be negative")
    @Builder.Default
    private Long usageCount = 0L;

    @Column(name = "total_revenue_impact", precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal totalRevenueImpact = BigDecimal.ZERO;

    @Column(name = "last_applied_at")
    private LocalDateTime lastAppliedAt;

    @Column(name = "notes", length = 1000)
    @Size(max = 1000, message = "Notes cannot exceed 1000 characters")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "created_by", length = 50)
    @Size(max = 50, message = "Created by cannot exceed 50 characters")
    private String createdBy;

    @Column(name = "updated_by", length = 50)
    @Size(max = 50, message = "Updated by cannot exceed 50 characters")
    private String updatedBy;

    // Relationships
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "toll_zone_id", referencedColumnName = "zone_id", insertable = false, updatable = false)
    private TollZone tollZone;

    /**
     * Check if the pricing rule is currently effective
     * @return true if the rule is active and within effective date range
     */
    public boolean isCurrentlyEffective() {
        if (!isActive) {
            return false;
        }
        
        LocalDateTime now = LocalDateTime.now();
        
        if (effectiveFrom != null && now.isBefore(effectiveFrom)) {
            return false;
        }
        
        if (effectiveTo != null && now.isAfter(effectiveTo)) {
            return false;
        }
        
        return true;
    }

    /**
     * Check if the rule applies to the current time
     * @return true if the current time falls within the rule's time range
     */
    public boolean appliesToCurrentTime() {
        if (!isCurrentlyEffective()) {
            return false;
        }
        
        LocalTime now = LocalTime.now();
        DayOfWeek today = LocalDateTime.now().getDayOfWeek();
        
        // Check day of week
        if (!applicableDays.isEmpty() && !applicableDays.contains(today)) {
            return false;
        }
        
        // Check time range
        if (startTime != null && endTime != null) {
            if (startTime.isBefore(endTime)) {
                // Same day range
                return !now.isBefore(startTime) && !now.isAfter(endTime);
            } else {
                // Overnight range (e.g., 22:00 to 06:00)
                return !now.isBefore(startTime) || !now.isAfter(endTime);
            }
        }
        
        return true;
    }

    /**
     * Check if the rule applies to a specific vehicle type
     * @param vehicleType the vehicle type to check
     * @return true if the rule applies to the vehicle type
     */
    public boolean appliesToVehicleType(VehicleType vehicleType) {
        if (applicableVehicleTypes.isEmpty()) {
            return true; // Applies to all vehicle types
        }
        return applicableVehicleTypes.contains(vehicleType);
    }

    /**
     * Check if the rule applies to a specific traffic density
     * @param trafficDensity the current traffic density percentage
     * @return true if the rule applies to the traffic density
     */
    public boolean appliesToTrafficDensity(int trafficDensity) {
        if (minTrafficDensity != null && trafficDensity < minTrafficDensity) {
            return false;
        }
        if (maxTrafficDensity != null && trafficDensity > maxTrafficDensity) {
            return false;
        }
        return true;
    }

    /**
     * Check if the rule applies to specific weather conditions
     * @param currentWeather the current weather condition
     * @return true if the rule applies to the weather condition
     */
    public boolean appliesToWeather(String currentWeather) {
        if (weatherConditions == null || weatherConditions.trim().isEmpty()) {
            return true; // Applies to all weather conditions
        }
        
        if (currentWeather == null) {
            return false;
        }
        
        String[] conditions = weatherConditions.toLowerCase().split(",");
        String weather = currentWeather.toLowerCase().trim();
        
        for (String condition : conditions) {
            if (weather.contains(condition.trim())) {
                return true;
            }
        }
        
        return false;
    }

    /**
     * Record usage of this pricing rule
     * @param revenueImpact the revenue impact of applying this rule
     */
    public void recordUsage(BigDecimal revenueImpact) {
        this.usageCount++;
        this.lastAppliedAt = LocalDateTime.now();
        
        if (revenueImpact != null) {
            if (this.totalRevenueImpact == null) {
                this.totalRevenueImpact = revenueImpact;
            } else {
                this.totalRevenueImpact = this.totalRevenueImpact.add(revenueImpact);
            }
        }
    }

    /**
     * Calculate the average revenue impact per usage
     * @return average revenue impact
     */
    public BigDecimal getAverageRevenueImpact() {
        if (usageCount == 0 || totalRevenueImpact == null) {
            return BigDecimal.ZERO;
        }
        return totalRevenueImpact.divide(BigDecimal.valueOf(usageCount), 2, java.math.RoundingMode.HALF_UP);
    }

    /**
     * Check if this is a high-priority rule
     * @return true if priority is above 80
     */
    public boolean isHighPriority() {
        return priority != null && priority > 80;
    }

    /**
     * Check if this rule increases toll rates
     * @return true if multiplier is greater than 1.0
     */
    public boolean increasesTollRates() {
        return multiplier != null && multiplier.compareTo(BigDecimal.ONE) > 0;
    }

    /**
     * Check if this rule decreases toll rates
     * @return true if multiplier is less than 1.0
     */
    public boolean decreasesTollRates() {
        return multiplier != null && multiplier.compareTo(BigDecimal.ONE) < 0;
    }

    /**
     * Get the percentage change this rule applies
     * @return percentage change (positive for increase, negative for decrease)
     */
    public BigDecimal getPercentageChange() {
        if (multiplier == null) {
            return BigDecimal.ZERO;
        }
        return multiplier.subtract(BigDecimal.ONE).multiply(BigDecimal.valueOf(100));
    }

    /**
     * Activate the pricing rule
     */
    public void activate() {
        this.isActive = true;
    }

    /**
     * Deactivate the pricing rule
     */
    public void deactivate() {
        this.isActive = false;
    }

    /**
     * Extend the effective period
     * @param newEffectiveTo the new end date
     */
    public void extendEffectivePeriod(LocalDateTime newEffectiveTo) {
        if (newEffectiveTo != null && (effectiveTo == null || newEffectiveTo.isAfter(effectiveTo))) {
            this.effectiveTo = newEffectiveTo;
        }
    }

    /**
     * Add a day of week to applicable days
     * @param dayOfWeek the day to add
     */
    public void addApplicableDay(DayOfWeek dayOfWeek) {
        if (applicableDays == null) {
            applicableDays = new HashSet<>();
        }
        applicableDays.add(dayOfWeek);
    }

    /**
     * Remove a day of week from applicable days
     * @param dayOfWeek the day to remove
     */
    public void removeApplicableDay(DayOfWeek dayOfWeek) {
        if (applicableDays != null) {
            applicableDays.remove(dayOfWeek);
        }
    }

    /**
     * Add a vehicle type to applicable types
     * @param vehicleType the vehicle type to add
     */
    public void addApplicableVehicleType(VehicleType vehicleType) {
        if (applicableVehicleTypes == null) {
            applicableVehicleTypes = new HashSet<>();
        }
        applicableVehicleTypes.add(vehicleType);
    }

    /**
     * Remove a vehicle type from applicable types
     * @param vehicleType the vehicle type to remove
     */
    public void removeApplicableVehicleType(VehicleType vehicleType) {
        if (applicableVehicleTypes != null) {
            applicableVehicleTypes.remove(vehicleType);
        }
    }

    /**
     * Check if the rule has expired
     * @return true if the rule has passed its effective end date
     */
    public boolean hasExpired() {
        return effectiveTo != null && LocalDateTime.now().isAfter(effectiveTo);
    }

    /**
     * Check if the rule is scheduled to start in the future
     * @return true if the rule's effective start date is in the future
     */
    public boolean isScheduledForFuture() {
        return effectiveFrom != null && LocalDateTime.now().isBefore(effectiveFrom);
    }

    /**
     * Get formatted rule information
     * @return formatted string with rule details
     */
    public String getRuleInfo() {
        return String.format("Rule %s (%s): %s - %.1f%% %s - Priority %d - %s", 
            ruleName,
            ruleCode != null ? ruleCode : "N/A",
            pricingType.getDisplayName(),
            getPercentageChange().doubleValue(),
            increasesTollRates() ? "increase" : (decreasesTollRates() ? "decrease" : "no change"),
            priority,
            isActive ? "Active" : "Inactive"
        );
    }

    /**
     * Add a note to the pricing rule
     * @param note the note to add
     */
    public void addNote(String note) {
        if (note != null && !note.trim().isEmpty()) {
            if (this.notes == null || this.notes.trim().isEmpty()) {
                this.notes = note;
            } else {
                this.notes += "; " + note;
            }
        }
    }

    /**
     * Check if this rule conflicts with another rule (same zone, overlapping time)
     * @param otherRule the other rule to check
     * @return true if rules conflict
     */
    public boolean conflictsWith(PricingRule otherRule) {
        if (otherRule == null || !isCurrentlyEffective() || !otherRule.isCurrentlyEffective()) {
            return false;
        }
        
        // Check if they apply to the same zone (or both are global)
        if (tollZoneId != null && otherRule.tollZoneId != null && !tollZoneId.equals(otherRule.tollZoneId)) {
            return false;
        }
        
        // Check if they have overlapping time ranges
        if (startTime != null && endTime != null && otherRule.startTime != null && otherRule.endTime != null) {
            return timeRangesOverlap(startTime, endTime, otherRule.startTime, otherRule.endTime);
        }
        
        // Check if they have overlapping days
        if (!applicableDays.isEmpty() && !otherRule.applicableDays.isEmpty()) {
            return applicableDays.stream().anyMatch(otherRule.applicableDays::contains);
        }
        
        return true; // Potential conflict if we can't determine otherwise
    }

    /**
     * Helper method to check if two time ranges overlap
     */
    private boolean timeRangesOverlap(LocalTime start1, LocalTime end1, LocalTime start2, LocalTime end2) {
        // Handle overnight ranges
        boolean range1Overnight = start1.isAfter(end1);
        boolean range2Overnight = start2.isAfter(end2);
        
        if (!range1Overnight && !range2Overnight) {
            // Both are same-day ranges
            return start1.isBefore(end2) && start2.isBefore(end1);
        } else if (range1Overnight && range2Overnight) {
            // Both are overnight ranges - they always overlap
            return true;
        } else {
            // One is overnight, one is not - complex logic needed
            return true; // Simplified - assume they overlap
        }
    }
}