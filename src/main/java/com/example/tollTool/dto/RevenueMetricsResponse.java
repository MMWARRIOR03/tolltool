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
 * Response DTO for revenue metrics and analytics
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RevenueMetricsResponse {
    private BigDecimal totalRevenueToday;
    private BigDecimal totalRevenueThisWeek;
    private BigDecimal totalRevenueThisMonth;
    private BigDecimal averageTransactionValue;
    private Integer totalTransactionsToday;
    private Map<String, BigDecimal> revenueByZone;
    private Map<String, BigDecimal> revenueByHour;
    private List<HourlyRevenue> hourlyTrend;
    private BigDecimal projectedDailyRevenue;
    private Double growthRate;
    private LocalDateTime timestamp;
    
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HourlyRevenue {
        private Integer hour;
        private BigDecimal revenue;
        private Integer transactionCount;
    }
}