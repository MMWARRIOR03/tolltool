package com.example.tollTool.dto;

import com.example.tollTool.entity.SegmentStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Response DTO for current trip status information.
 * Used in mobile app to display ongoing trip details.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CurrentTripStatusResponse {

    private String vehicleId;
    private String registrationNumber;
    private String segmentId;
    private String tollZoneId;
    private String tollZoneName;
    
    private Boolean hasActiveTrip;
    private SegmentStatus tripStatus;
    private String tripStatusDisplayName;
    
    // Entry information
    private Double entryLatitude;
    private Double entryLongitude;
    private String entryCoordinatesString;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime entryTime;
    
    // Current trip metrics
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.000")
    private BigDecimal currentDistanceKm;
    
    private String formattedDistance;
    private Long tripDurationMinutes;
    private String formattedDuration;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
    private BigDecimal averageSpeed;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
    private BigDecimal maxSpeed;
    
    // Toll estimation
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
    private BigDecimal estimatedTollAmount;
    
    private String formattedEstimatedToll;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
    private BigDecimal baseTollRate;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.000")
    private BigDecimal dynamicMultiplier;
    
    private String pricingContext;
    
    // Data quality and fraud indicators
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
    private BigDecimal dataQualityScore;
    
    private Integer gpsPointsCount;
    private Boolean hasFraudIndicators;
    private String fraudFlags;
    
    // Account balance check
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
    private BigDecimal accountBalance;
    
    private String formattedAccountBalance;
    private Boolean hasSufficientBalance;
    private Boolean hasLowBalance;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime lastUpdated;
    
    /**
     * Create response for no active trip
     */
    public static CurrentTripStatusResponse noActiveTrip(String vehicleId, String registrationNumber, 
                                                        BigDecimal accountBalance) {
        return CurrentTripStatusResponse.builder()
                .vehicleId(vehicleId)
                .registrationNumber(registrationNumber)
                .hasActiveTrip(false)
                .tripStatus(null)
                .tripStatusDisplayName("No Active Trip")
                .accountBalance(accountBalance)
                .formattedAccountBalance(String.format("₹%.2f", accountBalance.doubleValue()))
                .hasSufficientBalance(accountBalance.compareTo(BigDecimal.ZERO) > 0)
                .hasLowBalance(false) // This should be set based on user's threshold
                .lastUpdated(LocalDateTime.now())
                .build();
    }

    /**
     * Get formatted trip duration string
     */
    public String getFormattedTripDuration() {
        if (tripDurationMinutes == null) {
            return "N/A";
        }
        
        long hours = tripDurationMinutes / 60;
        long minutes = tripDurationMinutes % 60;
        
        if (hours > 0) {
            return String.format("%dh %dm", hours, minutes);
        } else {
            return String.format("%dm", minutes);
        }
    }

    /**
     * Get estimated time to complete trip (placeholder logic)
     */
    public String getEstimatedTimeToComplete() {
        if (!hasActiveTrip || averageSpeed == null || averageSpeed.compareTo(BigDecimal.ZERO) <= 0) {
            return "N/A";
        }
        
        // This is a simplified estimation - in real implementation, 
        // this would use route planning and traffic data
        return "Calculating...";
    }

    /**
     * Check if trip has any warnings
     */
    public Boolean hasWarnings() {
        return hasFraudIndicators || 
               !hasSufficientBalance || 
               (dataQualityScore != null && dataQualityScore.compareTo(BigDecimal.valueOf(0.7)) < 0);
    }

    /**
     * Get warning messages
     */
    public String getWarningMessage() {
        if (!hasSufficientBalance) {
            return "Insufficient account balance for toll payment";
        }
        if (hasFraudIndicators) {
            return "GPS data anomalies detected";
        }
        if (dataQualityScore != null && dataQualityScore.compareTo(BigDecimal.valueOf(0.7)) < 0) {
            return "Poor GPS signal quality";
        }
        return null;
    }

    /**
     * Get trip progress percentage (placeholder)
     */
    public Integer getTripProgressPercentage() {
        // This would be calculated based on route planning in real implementation
        return null;
    }
}