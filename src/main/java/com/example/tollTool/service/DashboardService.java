package com.example.tollTool.service;

import com.example.tollTool.dto.*;
import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.repository.LocationDataRepository;
import com.example.tollTool.repository.TollTransactionRepository;
import com.example.tollTool.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Service for dashboard and real-time monitoring functionality
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DashboardService {

    private final VehicleRepository vehicleRepository;
    private final LocationDataRepository locationDataRepository;
    private final TollTransactionRepository tollTransactionRepository;
    private final LocationDataCacheService cacheService;

    /**
     * Get real-time vehicle locations for dashboard
     */
    public List<VehicleLocationResponse> getActiveVehicleLocations() {
        log.debug("Retrieving active vehicle locations for dashboard");
        
        try {
            LocalDateTime cutoffTime = LocalDateTime.now().minusMinutes(5);
            List<LocationData> recentLocations = locationDataRepository
                .findRecentLocationsByTimestamp(cutoffTime, PageRequest.of(0, 1000));
            
            return recentLocations.stream()
                .collect(Collectors.groupingBy(LocationData::getVehicleId))
                .entrySet().stream()
                .map(entry -> {
                    String vehicleId = entry.getKey();
                    LocationData latestLocation = entry.getValue().stream()
                        .max((l1, l2) -> l1.getTimestamp().compareTo(l2.getTimestamp()))
                        .orElse(null);
                    
                    if (latestLocation == null) return null;
                    
                    Vehicle vehicle = vehicleRepository.findById(vehicleId).orElse(null);
                    String currentZone = getCurrentZoneForVehicle(vehicleId);
                    
                    return VehicleLocationResponse.builder()
                        .vehicleId(vehicleId)
                        .registrationNumber(vehicle != null ? vehicle.getRegistrationNumber() : "Unknown")
                        .latitude(latestLocation.getLatitude() != null ? latestLocation.getLatitude().doubleValue() : null)
                        .longitude(latestLocation.getLongitude() != null ? latestLocation.getLongitude().doubleValue() : null)
                        .speed(latestLocation.getSpeed() != null ? latestLocation.getSpeed().doubleValue() : null)
                        .heading(latestLocation.getHeading() != null ? latestLocation.getHeading().doubleValue() : null)
                        .lastUpdate(latestLocation.getTimestamp())
                        .currentZone(currentZone)
                        .status(vehicle != null ? vehicle.getStatus().toString() : "UNKNOWN")
                        .isActive(true)
                        .build();
                })
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toList());
                
        } catch (Exception e) {
            log.error("Error retrieving active vehicle locations", e);
            throw new RuntimeException("Failed to retrieve vehicle locations", e);
        }
    }

    /**
     * Get traffic metrics for dashboard
     */
    public TrafficMetricsResponse getTrafficMetrics() {
        log.debug("Retrieving traffic metrics for dashboard");
        
        try {
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime oneHourAgo = now.minusHours(1);
            LocalDateTime startOfDay = now.toLocalDate().atStartOfDay();
            
            // Count active vehicles
            int totalActiveVehicles = vehicleRepository.countActiveVehicles();
            int vehiclesInTollZones = locationDataRepository.countVehiclesInTollZones(now.minusMinutes(5));
            
            // Get vehicles by zone
            Map<String, Integer> vehiclesByZone = getVehicleCountByZone();
            
            // Get average speed by zone
            Map<String, Double> averageSpeedByZone = getAverageSpeedByZone();
            
            // Transaction metrics
            int transactionsLastHour = tollTransactionRepository.countTransactionsBetween(oneHourAgo, now);
            BigDecimal revenueLastHour = tollTransactionRepository.sumRevenueBetween(oneHourAgo, now);
            BigDecimal revenueToday = tollTransactionRepository.sumRevenueBetween(startOfDay, now);
            
            // System utilization (simplified calculation)
            double systemUtilization = Math.min(100.0, (totalActiveVehicles / 1000.0) * 100);
            
            return TrafficMetricsResponse.builder()
                .totalActiveVehicles(totalActiveVehicles)
                .vehiclesInTollZones(vehiclesInTollZones)
                .vehiclesByZone(vehiclesByZone)
                .averageSpeedByZone(averageSpeedByZone)
                .transactionsLastHour(transactionsLastHour)
                .revenueLastHour(revenueLastHour != null ? revenueLastHour : BigDecimal.ZERO)
                .revenueToday(revenueToday != null ? revenueToday : BigDecimal.ZERO)
                .systemUtilization(systemUtilization)
                .timestamp(now)
                .build();
                
        } catch (Exception e) {
            log.error("Error retrieving traffic metrics", e);
            throw new RuntimeException("Failed to retrieve traffic metrics", e);
        }
    }

    /**
     * Get revenue metrics for dashboard
     */
    public RevenueMetricsResponse getRevenueMetrics() {
        log.debug("Retrieving revenue metrics for dashboard");
        
        try {
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime startOfDay = now.toLocalDate().atStartOfDay();
            LocalDateTime startOfWeek = now.toLocalDate().atStartOfDay().minusDays(now.getDayOfWeek().getValue() - 1);
            LocalDateTime startOfMonth = now.toLocalDate().withDayOfMonth(1).atStartOfDay();
            
            // Revenue calculations
            BigDecimal revenueToday = tollTransactionRepository.sumRevenueBetween(startOfDay, now);
            BigDecimal revenueThisWeek = tollTransactionRepository.sumRevenueBetween(startOfWeek, now);
            BigDecimal revenueThisMonth = tollTransactionRepository.sumRevenueBetween(startOfMonth, now);
            
            // Transaction metrics
            int transactionsToday = tollTransactionRepository.countTransactionsBetween(startOfDay, now);
            BigDecimal avgTransactionValue = transactionsToday > 0 ? 
                (revenueToday != null ? revenueToday : BigDecimal.ZERO).divide(BigDecimal.valueOf(transactionsToday), 2, BigDecimal.ROUND_HALF_UP) : 
                BigDecimal.ZERO;
            
            // Revenue by zone
            Map<String, BigDecimal> revenueByZone = getRevenueByZone(startOfDay, now);
            
            // Hourly revenue trend
            List<RevenueMetricsResponse.HourlyRevenue> hourlyTrend = getHourlyRevenueTrend(startOfDay, now);
            
            // Revenue by hour map
            Map<String, BigDecimal> revenueByHour = hourlyTrend.stream()
                .collect(Collectors.toMap(
                    hr -> String.format("%02d:00", hr.getHour()),
                    RevenueMetricsResponse.HourlyRevenue::getRevenue
                ));
            
            // Projected daily revenue (simple projection based on current rate)
            BigDecimal projectedDailyRevenue = calculateProjectedDailyRevenue(revenueToday, now);
            
            // Growth rate (simplified - compare with yesterday)
            Double growthRate = calculateGrowthRate(startOfDay);
            
            return RevenueMetricsResponse.builder()
                .totalRevenueToday(revenueToday != null ? revenueToday : BigDecimal.ZERO)
                .totalRevenueThisWeek(revenueThisWeek != null ? revenueThisWeek : BigDecimal.ZERO)
                .totalRevenueThisMonth(revenueThisMonth != null ? revenueThisMonth : BigDecimal.ZERO)
                .averageTransactionValue(avgTransactionValue)
                .totalTransactionsToday(transactionsToday)
                .revenueByZone(revenueByZone)
                .revenueByHour(revenueByHour)
                .hourlyTrend(hourlyTrend)
                .projectedDailyRevenue(projectedDailyRevenue)
                .growthRate(growthRate)
                .timestamp(now)
                .build();
                
        } catch (Exception e) {
            log.error("Error retrieving revenue metrics", e);
            throw new RuntimeException("Failed to retrieve revenue metrics", e);
        }
    }

    private String getCurrentZoneForVehicle(String vehicleId) {
        try {
            // Try to get from cache first
            return cacheService.getCurrentZoneForVehicle(vehicleId);
        } catch (Exception e) {
            log.warn("Could not retrieve current zone for vehicle {}: {}", vehicleId, e.getMessage());
            return "Unknown";
        }
    }

    private Map<String, Integer> getVehicleCountByZone() {
        try {
            return locationDataRepository.getVehicleCountByZone(LocalDateTime.now().minusMinutes(5));
        } catch (Exception e) {
            log.warn("Could not retrieve vehicle count by zone: {}", e.getMessage());
            return Map.of();
        }
    }

    private Map<String, Double> getAverageSpeedByZone() {
        try {
            return locationDataRepository.getAverageSpeedByZone(LocalDateTime.now().minusMinutes(5));
        } catch (Exception e) {
            log.warn("Could not retrieve average speed by zone: {}", e.getMessage());
            return Map.of();
        }
    }

    private Map<String, BigDecimal> getRevenueByZone(LocalDateTime start, LocalDateTime end) {
        try {
            return tollTransactionRepository.getRevenueByZone(start, end);
        } catch (Exception e) {
            log.warn("Could not retrieve revenue by zone: {}", e.getMessage());
            return Map.of();
        }
    }

    private List<RevenueMetricsResponse.HourlyRevenue> getHourlyRevenueTrend(LocalDateTime start, LocalDateTime end) {
        try {
            return tollTransactionRepository.getHourlyRevenueTrend(start, end);
        } catch (Exception e) {
            log.warn("Could not retrieve hourly revenue trend: {}", e.getMessage());
            return List.of();
        }
    }

    private BigDecimal calculateProjectedDailyRevenue(BigDecimal currentRevenue, LocalDateTime now) {
        if (currentRevenue == null || currentRevenue.equals(BigDecimal.ZERO)) {
            return BigDecimal.ZERO;
        }
        
        int currentHour = now.getHour();
        if (currentHour == 0) currentHour = 1; // Avoid division by zero
        
        // Simple projection: (current revenue / hours passed) * 24
        return currentRevenue.multiply(BigDecimal.valueOf(24))
            .divide(BigDecimal.valueOf(currentHour), 2, BigDecimal.ROUND_HALF_UP);
    }

    private Double calculateGrowthRate(LocalDateTime startOfDay) {
        try {
            LocalDateTime yesterdayStart = startOfDay.minusDays(1);
            LocalDateTime yesterdayEnd = startOfDay;
            
            BigDecimal todayRevenue = tollTransactionRepository.sumRevenueBetween(startOfDay, LocalDateTime.now());
            BigDecimal yesterdayRevenue = tollTransactionRepository.sumRevenueBetween(yesterdayStart, yesterdayEnd);
            
            if (yesterdayRevenue == null || yesterdayRevenue.equals(BigDecimal.ZERO)) {
                return 0.0;
            }
            
            if (todayRevenue == null) {
                return -100.0;
            }
            
            return todayRevenue.subtract(yesterdayRevenue)
                .divide(yesterdayRevenue, 4, BigDecimal.ROUND_HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .doubleValue();
                
        } catch (Exception e) {
            log.warn("Could not calculate growth rate: {}", e.getMessage());
            return 0.0;
        }
    }
}