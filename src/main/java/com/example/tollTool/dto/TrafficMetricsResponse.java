package com.example.tollTool.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Response DTO for traffic volume and metrics data
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrafficMetricsResponse {
    private Integer totalActiveVehicles;
    private Integer vehiclesInTollZones;
    private Map<String, Integer> vehiclesByZone;
    private Map<String, Double> averageSpeedByZone;
    private Integer transactionsLastHour;
    private BigDecimal revenueLastHour;
    private BigDecimal revenueToday;
    private Double systemUtilization;
    private LocalDateTime timestamp;
}