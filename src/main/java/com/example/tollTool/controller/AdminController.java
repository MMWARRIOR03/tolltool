package com.example.tollTool.controller;

import com.example.tollTool.service.LocationDataCacheService;
import com.example.tollTool.service.LocationHistoryCleanupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Admin controller for cache management and data cleanup operations.
 * Provides administrative endpoints for system maintenance.
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Slf4j
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final LocationDataCacheService cacheService;
    private final LocationHistoryCleanupService cleanupService;

    /**
     * Get cache statistics
     */
    @GetMapping("/cache/stats")
    public ResponseEntity<Map<String, Object>> getCacheStatistics() {
        log.info("Admin requested cache statistics");
        
        try {
            Map<String, Object> stats = cacheService.getCacheStatistics();
            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            log.error("Error retrieving cache statistics", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Clear cache for a specific vehicle
     */
    @DeleteMapping("/cache/vehicle/{vehicleId}")
    public ResponseEntity<String> clearVehicleCache(@PathVariable String vehicleId) {
        log.info("Admin requested cache clear for vehicle: {}", vehicleId);
        
        try {
            cacheService.clearVehicleCache(vehicleId);
            return ResponseEntity.ok("Cache cleared for vehicle: " + vehicleId);
        } catch (Exception e) {
            log.error("Error clearing cache for vehicle: {}", vehicleId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Failed to clear cache for vehicle: " + e.getMessage());
        }
    }

    /**
     * Clear all toll zone caches
     */
    @DeleteMapping("/cache/toll-zones")
    public ResponseEntity<String> clearTollZoneCache() {
        log.info("Admin requested toll zone cache clear");
        
        try {
            cacheService.clearTollZoneCache();
            return ResponseEntity.ok("Toll zone cache cleared successfully");
        } catch (Exception e) {
            log.error("Error clearing toll zone cache", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Failed to clear toll zone cache: " + e.getMessage());
        }
    }

    /**
     * Refresh active toll zones cache
     */
    @PostMapping("/cache/toll-zones/refresh")
    public ResponseEntity<String> refreshTollZoneCache() {
        log.info("Admin requested toll zone cache refresh");
        
        try {
            cacheService.cacheActiveTollZones();
            return ResponseEntity.ok("Toll zone cache refreshed successfully");
        } catch (Exception e) {
            log.error("Error refreshing toll zone cache", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Failed to refresh toll zone cache: " + e.getMessage());
        }
    }

    /**
     * Get cleanup statistics
     */
    @GetMapping("/cleanup/stats")
    public ResponseEntity<LocationHistoryCleanupService.CleanupStatistics> getCleanupStatistics() {
        log.info("Admin requested cleanup statistics");
        
        try {
            LocationHistoryCleanupService.CleanupStatistics stats = cleanupService.getCleanupStatistics();
            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            log.error("Error retrieving cleanup statistics", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Perform manual cleanup
     */
    @PostMapping("/cleanup/run")
    public ResponseEntity<LocationHistoryCleanupService.CleanupResult> performCleanup() {
        log.info("Admin requested manual cleanup");
        
        try {
            LocationHistoryCleanupService.CleanupResult result = cleanupService.performCleanup();
            
            if (result.isSuccess()) {
                return ResponseEntity.ok(result);
            } else {
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(result);
            }
        } catch (Exception e) {
            log.error("Error performing manual cleanup", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Perform cleanup asynchronously
     */
    @PostMapping("/cleanup/run-async")
    public ResponseEntity<String> performCleanupAsync() {
        log.info("Admin requested asynchronous cleanup");
        
        try {
            CompletableFuture<LocationHistoryCleanupService.CleanupResult> future = 
                cleanupService.performCleanupAsync();
            
            // Don't wait for completion, just confirm it started
            return ResponseEntity.accepted().body("Cleanup started asynchronously");
        } catch (Exception e) {
            log.error("Error starting asynchronous cleanup", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Failed to start cleanup: " + e.getMessage());
        }
    }

    /**
     * Clean up data for a specific vehicle
     */
    @PostMapping("/cleanup/vehicle/{vehicleId}")
    public ResponseEntity<LocationHistoryCleanupService.VehicleCleanupResult> cleanupVehicleData(
            @PathVariable String vehicleId) {
        
        log.info("Admin requested cleanup for vehicle: {}", vehicleId);
        
        try {
            LocationHistoryCleanupService.VehicleCleanupResult result = 
                cleanupService.cleanupVehicleData(vehicleId);
            
            if (result.isSuccess()) {
                return ResponseEntity.ok(result);
            } else {
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(result);
            }
        } catch (Exception e) {
            log.error("Error cleaning up vehicle data: {}", vehicleId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * System health check with detailed information
     */
    @GetMapping("/health/detailed")
    public ResponseEntity<Map<String, Object>> getDetailedHealthCheck() {
        log.debug("Admin requested detailed health check");
        
        try {
            Map<String, Object> health = Map.of(
                "status", "healthy",
                "timestamp", System.currentTimeMillis(),
                "cache", cacheService.getCacheStatistics(),
                "cleanup", cleanupService.getCleanupStatistics()
            );
            
            return ResponseEntity.ok(health);
        } catch (Exception e) {
            log.error("Error performing detailed health check", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("status", "unhealthy", "error", e.getMessage()));
        }
    }
}