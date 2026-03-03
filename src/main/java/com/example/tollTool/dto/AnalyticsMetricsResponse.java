package com.example.tollTool.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Response DTO for advanced analytics metrics
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnalyticsMetricsResponse {
    private LocalDateTime timestamp;
    private String period;
    private PerformanceMetrics performance;
    private UsageMetrics usage;
    private QualityMetrics quality;
    private TrendAnalysis trends;
    private List<Insight> insights;
    private Map<String, Object> customMetrics;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PerformanceMetrics {
        private BigDecimal totalRevenue;
        private BigDecimal averageRevenuePerVehicle;
        private BigDecimal averageRevenuePerKm;
        private Double revenueGrowthRate;
        private Integer transactionThroughput;
        private Double systemUptime;
        private Long averageProcessingTime;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UsageMetrics {
        private Long totalVehicles;
        private Long activeVehicles;
        private Long newVehicleRegistrations;
        private BigDecimal totalDistanceTraveled;
        private Double averageDistancePerTrip;
        private Integer peakHourTransactions;
        private Map<String, Integer> usageByTimeOfDay;
        private Map<String, Integer> usageByDayOfWeek;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QualityMetrics {
        private Double gpsAccuracyRate;
        private Double paymentSuccessRate;
        private Double fraudDetectionRate;
        private Integer disputeRate;
        private Double customerSatisfactionScore;
        private Long averageDisputeResolutionTime;
        private Integer systemErrorRate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrendAnalysis {
        private List<DataPoint> revenuetrend;
        private List<DataPoint> trafficTrend;
        private List<DataPoint> fraudTrend;
        private String trendDirection; // INCREASING, DECREASING, STABLE
        private Double trendStrength; // 0.0 to 1.0
        private String seasonalPattern;
        private List<String> anomalies;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DataPoint {
        private LocalDateTime timestamp;
        private BigDecimal value;
        private String label;
        private Map<String, Object> metadata;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Insight {
        private String type; // OPPORTUNITY, WARNING, INFO, CRITICAL
        private String title;
        private String description;
        private String recommendation;
        private Double confidence; // 0.0 to 1.0
        private Map<String, Object> supportingData;
        private LocalDateTime detectedAt;
    }
}