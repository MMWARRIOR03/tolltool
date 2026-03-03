package com.example.tollTool.controller;

import com.example.tollTool.dto.*;
import com.example.tollTool.service.DashboardService;
import com.example.tollTool.service.SystemHealthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Controller for real-time monitoring and dashboard APIs.
 * Provides endpoints for vehicle tracking, traffic metrics, revenue analytics, and system health monitoring.
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
@Slf4j
@PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
public class DashboardController {

    private final DashboardService dashboardService;
    private final SystemHealthService systemHealthService;

    /**
     * Get real-time vehicle locations for dashboard map
     */
    @GetMapping("/vehicles/locations")
    public ResponseEntity<List<VehicleLocationResponse>> getActiveVehicleLocations() {
        log.info("Dashboard request for active vehicle locations");
        
        try {
            List<VehicleLocationResponse> locations = dashboardService.getActiveVehicleLocations();
            log.debug("Retrieved {} active vehicle locations", locations.size());
            return ResponseEntity.ok(locations);
            
        } catch (Exception e) {
            log.error("Error retrieving active vehicle locations", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get traffic volume and metrics for dashboard
     */
    @GetMapping("/traffic/metrics")
    public ResponseEntity<TrafficMetricsResponse> getTrafficMetrics() {
        log.info("Dashboard request for traffic metrics");
        
        try {
            TrafficMetricsResponse metrics = dashboardService.getTrafficMetrics();
            log.debug("Retrieved traffic metrics: {} active vehicles, {} in toll zones", 
                metrics.getTotalActiveVehicles(), metrics.getVehiclesInTollZones());
            return ResponseEntity.ok(metrics);
            
        } catch (Exception e) {
            log.error("Error retrieving traffic metrics", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get revenue metrics and analytics for dashboard
     */
    @GetMapping("/revenue/metrics")
    public ResponseEntity<RevenueMetricsResponse> getRevenueMetrics() {
        log.info("Dashboard request for revenue metrics");
        
        try {
            RevenueMetricsResponse metrics = dashboardService.getRevenueMetrics();
            log.debug("Retrieved revenue metrics: {} today, {} transactions", 
                metrics.getTotalRevenueToday(), metrics.getTotalTransactionsToday());
            return ResponseEntity.ok(metrics);
            
        } catch (Exception e) {
            log.error("Error retrieving revenue metrics", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get comprehensive system health information
     */
    @GetMapping("/system/health")
    public ResponseEntity<SystemHealthResponse> getSystemHealth() {
        log.info("Dashboard request for system health");
        
        try {
            SystemHealthResponse health = systemHealthService.getSystemHealth();
            log.debug("Retrieved system health: {} status", health.getOverallStatus());
            return ResponseEntity.ok(health);
            
        } catch (Exception e) {
            log.error("Error retrieving system health", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get real-time vehicle tracking data for a specific vehicle
     */
    @GetMapping("/vehicles/{vehicleId}/tracking")
    public ResponseEntity<VehicleLocationResponse> getVehicleTracking(@PathVariable String vehicleId) {
        log.info("Dashboard request for vehicle tracking: {}", vehicleId);
        
        try {
            List<VehicleLocationResponse> locations = dashboardService.getActiveVehicleLocations();
            VehicleLocationResponse vehicleLocation = locations.stream()
                .filter(loc -> vehicleId.equals(loc.getVehicleId()))
                .findFirst()
                .orElse(null);
            
            if (vehicleLocation != null) {
                log.debug("Retrieved tracking data for vehicle: {}", vehicleId);
                return ResponseEntity.ok(vehicleLocation);
            } else {
                log.warn("No tracking data found for vehicle: {}", vehicleId);
                return ResponseEntity.notFound().build();
            }
            
        } catch (Exception e) {
            log.error("Error retrieving vehicle tracking for: {}", vehicleId, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get traffic metrics for a specific zone
     */
    @GetMapping("/zones/{zoneId}/metrics")
    public ResponseEntity<TrafficMetricsResponse> getZoneTrafficMetrics(@PathVariable String zoneId) {
        log.info("Dashboard request for zone traffic metrics: {}", zoneId);
        
        try {
            TrafficMetricsResponse allMetrics = dashboardService.getTrafficMetrics();
            
            // Filter metrics for the specific zone
            TrafficMetricsResponse zoneMetrics = TrafficMetricsResponse.builder()
                .totalActiveVehicles(allMetrics.getVehiclesByZone().getOrDefault(zoneId, 0))
                .vehiclesInTollZones(allMetrics.getVehiclesByZone().getOrDefault(zoneId, 0))
                .vehiclesByZone(Map.of(zoneId, allMetrics.getVehiclesByZone().getOrDefault(zoneId, 0)))
                .averageSpeedByZone(Map.of(zoneId, allMetrics.getAverageSpeedByZone().getOrDefault(zoneId, 0.0)))
                .timestamp(allMetrics.getTimestamp())
                .build();
            
            log.debug("Retrieved zone metrics for: {}", zoneId);
            return ResponseEntity.ok(zoneMetrics);
            
        } catch (Exception e) {
            log.error("Error retrieving zone metrics for: {}", zoneId, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get revenue metrics for a specific zone
     */
    @GetMapping("/zones/{zoneId}/revenue")
    public ResponseEntity<RevenueMetricsResponse> getZoneRevenueMetrics(@PathVariable String zoneId) {
        log.info("Dashboard request for zone revenue metrics: {}", zoneId);
        
        try {
            RevenueMetricsResponse allMetrics = dashboardService.getRevenueMetrics();
            
            // Filter metrics for the specific zone
            RevenueMetricsResponse zoneMetrics = RevenueMetricsResponse.builder()
                .totalRevenueToday(allMetrics.getRevenueByZone().getOrDefault(zoneId, java.math.BigDecimal.ZERO))
                .revenueByZone(Map.of(zoneId, allMetrics.getRevenueByZone().getOrDefault(zoneId, java.math.BigDecimal.ZERO)))
                .timestamp(allMetrics.getTimestamp())
                .build();
            
            log.debug("Retrieved zone revenue metrics for: {}", zoneId);
            return ResponseEntity.ok(zoneMetrics);
            
        } catch (Exception e) {
            log.error("Error retrieving zone revenue metrics for: {}", zoneId, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get system performance metrics
     */
    @GetMapping("/system/performance")
    public ResponseEntity<SystemHealthResponse.PerformanceMetrics> getPerformanceMetrics() {
        log.info("Dashboard request for performance metrics");
        
        try {
            SystemHealthResponse health = systemHealthService.getSystemHealth();
            SystemHealthResponse.PerformanceMetrics performance = health.getPerformance();
            
            log.debug("Retrieved performance metrics");
            return ResponseEntity.ok(performance);
            
        } catch (Exception e) {
            log.error("Error retrieving performance metrics", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get database health information
     */
    @GetMapping("/system/database")
    public ResponseEntity<SystemHealthResponse.DatabaseHealthInfo> getDatabaseHealth() {
        log.info("Dashboard request for database health");
        
        try {
            SystemHealthResponse health = systemHealthService.getSystemHealth();
            SystemHealthResponse.DatabaseHealthInfo dbHealth = health.getDatabase();
            
            log.debug("Retrieved database health: {}", dbHealth.getStatus());
            return ResponseEntity.ok(dbHealth);
            
        } catch (Exception e) {
            log.error("Error retrieving database health", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get cache health information
     */
    @GetMapping("/system/cache")
    public ResponseEntity<SystemHealthResponse.CacheHealthInfo> getCacheHealth() {
        log.info("Dashboard request for cache health");
        
        try {
            SystemHealthResponse health = systemHealthService.getSystemHealth();
            SystemHealthResponse.CacheHealthInfo cacheHealth = health.getCache();
            
            log.debug("Retrieved cache health: {}", cacheHealth.getStatus());
            return ResponseEntity.ok(cacheHealth);
            
        } catch (Exception e) {
            log.error("Error retrieving cache health", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get message queue health information
     */
    @GetMapping("/system/messagequeue")
    public ResponseEntity<SystemHealthResponse.MessageQueueHealthInfo> getMessageQueueHealth() {
        log.info("Dashboard request for message queue health");
        
        try {
            SystemHealthResponse health = systemHealthService.getSystemHealth();
            SystemHealthResponse.MessageQueueHealthInfo mqHealth = health.getMessageQueue();
            
            log.debug("Retrieved message queue health: {}", mqHealth.getStatus());
            return ResponseEntity.ok(mqHealth);
            
        } catch (Exception e) {
            log.error("Error retrieving message queue health", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Get real-time system status summary
     */
    @GetMapping("/system/status")
    public ResponseEntity<Map<String, Object>> getSystemStatus() {
        log.info("Dashboard request for system status summary");
        
        try {
            TrafficMetricsResponse traffic = dashboardService.getTrafficMetrics();
            RevenueMetricsResponse revenue = dashboardService.getRevenueMetrics();
            SystemHealthResponse health = systemHealthService.getSystemHealth();
            
            Map<String, Object> status = Map.of(
                "systemHealth", health.getOverallStatus(),
                "activeVehicles", traffic.getTotalActiveVehicles(),
                "vehiclesInTollZones", traffic.getVehiclesInTollZones(),
                "revenueToday", revenue.getTotalRevenueToday(),
                "transactionsToday", revenue.getTotalTransactionsToday(),
                "systemUtilization", traffic.getSystemUtilization(),
                "timestamp", java.time.LocalDateTime.now()
            );
            
            log.debug("Retrieved system status summary");
            return ResponseEntity.ok(status);
            
        } catch (Exception e) {
            log.error("Error retrieving system status", e);
            return ResponseEntity.internalServerError().build();
        }
    }
}