package com.example.tollTool.dto;

import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.entity.SegmentStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Response DTO for trip history information.
 * Contains paginated trip history data with summary statistics.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TripHistoryResponse {

    // Pagination info
    private Integer currentPage;
    private Integer totalPages;
    private Long totalElements;
    private Integer pageSize;
    private Boolean hasNext;
    private Boolean hasPrevious;

    // Trip data
    private List<TripHistoryItem> trips;

    // Summary statistics
    private TripSummaryStats summary;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TripHistoryItem {
        private String transactionId;
        private String segmentId;
        private String vehicleId;
        private String registrationNumber;
        private String tollZoneId;
        private String tollZoneName;

        // Trip details
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
        private LocalDateTime entryTime;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
        private LocalDateTime exitTime;

        private Long durationMinutes;
        private String formattedDuration;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.000")
        private BigDecimal distanceKm;

        private String formattedDistance;

        // Location details
        private Double entryLatitude;
        private Double entryLongitude;
        private Double exitLatitude;
        private Double exitLongitude;
        private String entryCoordinatesString;
        private String exitCoordinatesString;

        // Speed information
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal averageSpeed;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal maxSpeed;

        // Toll and payment information
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal baseAmount;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.000")
        private BigDecimal dynamicMultiplier;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal totalAmount;

        private String formattedAmount;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal ratePerKm;

        private PaymentStatus paymentStatus;
        private String paymentStatusDisplayName;
        private String paymentMethod;
        private String paymentReference;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
        private LocalDateTime paymentProcessedAt;

        // Trip status and quality
        private SegmentStatus tripStatus;
        private String tripStatusDisplayName;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal dataQualityScore;

        private Integer gpsPointsCount;
        private Boolean hasFraudIndicators;
        private String fraudFlags;

        // Dispute information
        private Boolean isDisputed;
        private String disputeReason;

        // Pricing context
        private String pricingContext;
        private Boolean isDiscounted;
        private Boolean isSurgePrice;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal surchargeAmount;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal percentageChange;

        private String notes;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
        private LocalDateTime createdAt;

        /**
         * Get formatted trip duration
         */
        public String getFormattedTripDuration() {
            if (durationMinutes == null) {
                return "N/A";
            }

            long hours = durationMinutes / 60;
            long minutes = durationMinutes % 60;

            if (hours > 0) {
                return String.format("%dh %dm", hours, minutes);
            } else {
                return String.format("%dm", minutes);
            }
        }

        /**
         * Check if trip was successful
         */
        public Boolean isSuccessful() {
            return paymentStatus == PaymentStatus.COMPLETED && 
                   tripStatus == SegmentStatus.COMPLETED;
        }

        /**
         * Get trip type description
         */
        public String getTripType() {
            if (isDisputed) {
                return "Disputed";
            }
            if (paymentStatus == PaymentStatus.REFUNDED) {
                return "Refunded";
            }
            if (paymentStatus == PaymentStatus.FAILED) {
                return "Failed";
            }
            if (isSurgePrice) {
                return "Surge Pricing";
            }
            if (isDiscounted) {
                return "Discounted";
            }
            return "Regular";
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TripSummaryStats {
        private Integer totalTrips;
        private Integer successfulTrips;
        private Integer failedTrips;
        private Integer disputedTrips;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.000")
        private BigDecimal totalDistanceKm;

        private String formattedTotalDistance;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal totalAmountPaid;

        private String formattedTotalAmount;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal averageAmountPerTrip;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal averageRatePerKm;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal averageSpeed;

        private Long totalTripTimeMinutes;
        private String formattedTotalTripTime;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal totalSavings;

        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
        private BigDecimal totalSurcharges;

        private String formattedSavings;
        private String formattedSurcharges;

        private Integer discountedTrips;
        private Integer surgeTrips;

        /**
         * Get formatted total trip time
         */
        public String getFormattedTotalTime() {
            if (totalTripTimeMinutes == null) {
                return "N/A";
            }

            long hours = totalTripTimeMinutes / 60;
            long minutes = totalTripTimeMinutes % 60;

            if (hours > 24) {
                long days = hours / 24;
                hours = hours % 24;
                return String.format("%dd %dh %dm", days, hours, minutes);
            } else if (hours > 0) {
                return String.format("%dh %dm", hours, minutes);
            } else {
                return String.format("%dm", minutes);
            }
        }

        /**
         * Get success rate percentage
         */
        public Double getSuccessRate() {
            if (totalTrips == null || totalTrips == 0) {
                return 0.0;
            }
            return (successfulTrips.doubleValue() / totalTrips.doubleValue()) * 100.0;
        }

        /**
         * Get dispute rate percentage
         */
        public Double getDisputeRate() {
            if (totalTrips == null || totalTrips == 0) {
                return 0.0;
            }
            return (disputedTrips.doubleValue() / totalTrips.doubleValue()) * 100.0;
        }
    }
}