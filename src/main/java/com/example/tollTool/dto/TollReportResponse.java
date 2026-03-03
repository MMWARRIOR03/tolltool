package com.example.tollTool.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Response DTO for toll reporting operations.
 * Contains aggregated toll collection statistics and reports.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TollReportResponse {

    private String reportType;
    private LocalDateTime startDate;
    private LocalDateTime endDate;
    private LocalDateTime generatedAt;
    
    // Summary statistics
    private BigDecimal totalRevenue;
    private BigDecimal totalDistance;
    private long totalTransactions;
    private long uniqueVehicles;
    private long activeTollZones;
    
    // Detailed data
    private List<RevenueByPeriod> revenueByPeriod;
    private List<RevenueByZone> revenueByZone;
    private List<TrafficByZone> trafficByZone;
    private List<FraudStatistics> fraudStatistics;
    
    // Additional metadata
    private Map<String, Object> metadata;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RevenueByPeriod {
        private String period; // Date or period identifier
        private BigDecimal revenue;
        private long transactionCount;
        private BigDecimal averageAmount;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RevenueByZone {
        private String zoneId;
        private String zoneName;
        private BigDecimal revenue;
        private long transactionCount;
        private BigDecimal averageAmount;
        private BigDecimal totalDistance;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TrafficByZone {
        private String zoneId;
        private String zoneName;
        private long vehicleCount;
        private long transactionCount;
        private BigDecimal averageDistance;
        private BigDecimal peakHourMultiplier;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FraudStatistics {
        private String category;
        private long suspiciousTransactions;
        private BigDecimal averageFraudScore;
        private long blockedTransactions;
        private BigDecimal potentialLoss;
    }
}