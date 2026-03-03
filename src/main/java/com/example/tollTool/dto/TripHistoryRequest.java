package com.example.tollTool.dto;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Request DTO for trip history queries.
 * Used to filter and paginate trip history data.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TripHistoryRequest {

    private String vehicleId;

    @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime startDate;

    @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime endDate;

    @Min(value = 0, message = "Page number cannot be negative")
    @Builder.Default
    private Integer page = 0;

    @Min(value = 1, message = "Page size must be at least 1")
    @Max(value = 100, message = "Page size cannot exceed 100")
    @Builder.Default
    private Integer size = 20;

    private String sortBy; // entryTime, exitTime, distanceKm, totalAmount

    @Pattern(regexp = "^(asc|desc)$", message = "Sort direction must be 'asc' or 'desc'")
    @Builder.Default
    private String sortDirection = "desc";

    // Filters
    @DecimalMin(value = "0.0", message = "Minimum distance cannot be negative")
    private BigDecimal minDistance;

    @DecimalMax(value = "10000.0", message = "Maximum distance cannot exceed 10,000 km")
    private BigDecimal maxDistance;

    @DecimalMin(value = "0.0", message = "Minimum amount cannot be negative")
    private BigDecimal minAmount;

    @DecimalMax(value = "50000.0", message = "Maximum amount cannot exceed ₹50,000")
    private BigDecimal maxAmount;

    private String tollZoneId;
    private String tollZoneName;

    @Builder.Default
    private Boolean includeDisputed = true;

    @Builder.Default
    private Boolean includeRefunded = true;

    @Builder.Default
    private Boolean includeFailed = false;

    /**
     * Validate date range
     */
    @AssertTrue(message = "End date must be after start date")
    public boolean isValidDateRange() {
        if (startDate == null || endDate == null) {
            return true; // Allow null dates
        }
        return endDate.isAfter(startDate);
    }

    /**
     * Validate amount range
     */
    @AssertTrue(message = "Maximum amount must be greater than minimum amount")
    public boolean isValidAmountRange() {
        if (minAmount == null || maxAmount == null) {
            return true; // Allow null amounts
        }
        return maxAmount.compareTo(minAmount) >= 0;
    }

    /**
     * Validate distance range
     */
    @AssertTrue(message = "Maximum distance must be greater than minimum distance")
    public boolean isValidDistanceRange() {
        if (minDistance == null || maxDistance == null) {
            return true; // Allow null distances
        }
        return maxDistance.compareTo(minDistance) >= 0;
    }

    /**
     * Get default date range if not specified (last 90 days)
     */
    public void setDefaultDateRange() {
        if (startDate == null && endDate == null) {
            endDate = LocalDateTime.now();
            startDate = endDate.minusDays(90);
        } else if (startDate == null) {
            startDate = endDate.minusDays(90);
        } else if (endDate == null) {
            endDate = LocalDateTime.now();
        }
    }

    /**
     * Get valid sort field
     */
    public String getValidSortBy() {
        if (sortBy == null || sortBy.trim().isEmpty()) {
            return "entryTime";
        }
        
        switch (sortBy.toLowerCase()) {
            case "entrytime":
            case "entry_time":
                return "entryTime";
            case "exittime":
            case "exit_time":
                return "exitTime";
            case "distance":
            case "distancekm":
            case "distance_km":
                return "distanceKm";
            case "amount":
            case "totalamount":
            case "total_amount":
                return "totalAmount";
            case "createdat":
            case "created_at":
                return "createdAt";
            default:
                return "entryTime";
        }
    }

    /**
     * Check if any filters are applied
     */
    public boolean hasFilters() {
        return vehicleId != null ||
               minDistance != null ||
               maxDistance != null ||
               minAmount != null ||
               maxAmount != null ||
               tollZoneId != null ||
               tollZoneName != null ||
               !includeDisputed ||
               !includeRefunded ||
               !includeFailed;
    }
}