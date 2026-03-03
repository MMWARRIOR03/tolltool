package com.example.tollTool.service;

import com.example.tollTool.entity.LocationData;
import com.example.tollTool.repository.LocationDataRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Service for managing location data lifecycle including cleanup, archival,
 * and data retention policies to maintain optimal database performance.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LocationHistoryCleanupService {

    private final LocationDataRepository locationDataRepository;
    private final LocationDataCacheService cacheService;

    // Configuration properties
    @Value("${app.location-data.retention-days:90}")
    private int retentionDays;

    @Value("${app.location-data.archive-days:30}")
    private int archiveDays;

    @Value("${app.location-data.cleanup-batch-size:1000}")
    private int cleanupBatchSize;

    @Value("${app.location-data.max-accuracy-threshold:50.0}")
    private double maxAccuracyThreshold;

    @Value("${app.location-data.min-satellites:4}")
    private int minSatellites;

    @Value("${app.location-data.enable-auto-cleanup:true}")
    private boolean enableAutoCleanup;

    // Thread pool for async operations
    private final Executor cleanupExecutor = Executors.newFixedThreadPool(2);

    /**
     * Scheduled cleanup job that runs daily at 2 AM
     * Removes old location data beyond retention period
     */
    @Scheduled(cron = "0 0 2 * * ?") // Daily at 2 AM
    @Transactional
    public void performScheduledCleanup() {
        if (!enableAutoCleanup) {
            log.info("Auto cleanup is disabled, skipping scheduled cleanup");
            return;
        }

        log.info("Starting scheduled location data cleanup");
        
        try {
            CleanupResult result = performCleanup();
            
            log.info("Scheduled cleanup completed successfully. " +
                    "Deleted: {} records, Archived: {} records, " +
                    "Invalid marked: {} records, Duration: {} ms",
                    result.getDeletedRecords(),
                    result.getArchivedRecords(),
                    result.getInvalidMarkedRecords(),
                    result.getDurationMs());
                    
        } catch (Exception e) {
            log.error("Error during scheduled cleanup", e);
        }
    }

    /**
     * Perform comprehensive cleanup of location data
     * @return cleanup result with statistics
     */
    @Transactional
    public CleanupResult performCleanup() {
        long startTime = System.currentTimeMillis();
        
        log.info("Starting location data cleanup with retention period: {} days", retentionDays);
        
        CleanupResult result = new CleanupResult();
        
        try {
            // Step 1: Delete old location data beyond retention period
            int deletedRecords = deleteOldLocationData();
            result.setDeletedRecords(deletedRecords);
            
            // Step 2: Mark invalid location data based on quality thresholds
            int invalidMarked = markInvalidLocationData();
            result.setInvalidMarkedRecords(invalidMarked);
            
            // Step 3: Archive old but valid location data
            int archivedRecords = archiveOldLocationData();
            result.setArchivedRecords(archivedRecords);
            
            // Step 4: Clean up cache entries for deleted vehicles
            cleanupOrphanedCacheEntries();
            
            result.setDurationMs(System.currentTimeMillis() - startTime);
            result.setSuccess(true);
            
            log.info("Location data cleanup completed successfully in {} ms", result.getDurationMs());
            
        } catch (Exception e) {
            result.setSuccess(false);
            result.setErrorMessage(e.getMessage());
            log.error("Error during location data cleanup", e);
        }
        
        return result;
    }

    /**
     * Perform cleanup asynchronously
     * @return CompletableFuture with cleanup result
     */
    public CompletableFuture<CleanupResult> performCleanupAsync() {
        return CompletableFuture.supplyAsync(this::performCleanup, cleanupExecutor);
    }

    /**
     * Delete location data older than retention period
     * @return number of deleted records
     */
    private int deleteOldLocationData() {
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(retentionDays);
        
        log.info("Deleting location data older than: {}", cutoffDate.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        
        try {
            int deletedCount = locationDataRepository.deleteLocationDataOlderThan(cutoffDate);
            log.info("Deleted {} old location data records", deletedCount);
            return deletedCount;
            
        } catch (Exception e) {
            log.error("Error deleting old location data", e);
            throw new RuntimeException("Failed to delete old location data", e);
        }
    }

    /**
     * Mark invalid location data based on quality thresholds
     * @return number of records marked as invalid
     */
    private int markInvalidLocationData() {
        log.info("Marking invalid location data with accuracy > {} and satellites < {}", 
                maxAccuracyThreshold, minSatellites);
        
        try {
            int invalidByAccuracy = locationDataRepository.markInvalidByAccuracy(
                java.math.BigDecimal.valueOf(maxAccuracyThreshold));
            
            int invalidBySatellites = locationDataRepository.markInvalidBySatelliteCount(minSatellites);
            
            int totalInvalid = invalidByAccuracy + invalidBySatellites;
            log.info("Marked {} records as invalid (accuracy: {}, satellites: {})", 
                    totalInvalid, invalidByAccuracy, invalidBySatellites);
            
            return totalInvalid;
            
        } catch (Exception e) {
            log.error("Error marking invalid location data", e);
            throw new RuntimeException("Failed to mark invalid location data", e);
        }
    }

    /**
     * Archive old location data (placeholder for future implementation)
     * In a production system, this would move data to a separate archive table or storage
     * @return number of archived records
     */
    private int archiveOldLocationData() {
        LocalDateTime archiveCutoffDate = LocalDateTime.now().minusDays(archiveDays);
        
        log.info("Archiving location data older than: {}", 
                archiveCutoffDate.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        
        try {
            // For now, just count the records that would be archived
            // In a real implementation, this would move data to archive storage
            
            // This is a placeholder - in production you would:
            // 1. Select old but valid location data
            // 2. Insert into archive table/storage
            // 3. Delete from main table after successful archive
            
            log.info("Archive functionality is not yet implemented - placeholder");
            return 0;
            
        } catch (Exception e) {
            log.error("Error archiving location data", e);
            throw new RuntimeException("Failed to archive location data", e);
        }
    }

    /**
     * Clean up orphaned cache entries
     */
    private void cleanupOrphanedCacheEntries() {
        try {
            log.info("Cleaning up orphaned cache entries");
            
            // Get cache statistics before cleanup
            Map<String, Object> statsBefore = cacheService.getCacheStatistics();
            
            // In a production system, you would:
            // 1. Get list of active vehicles from database
            // 2. Compare with cached vehicle data
            // 3. Remove cache entries for inactive/deleted vehicles
            
            log.info("Cache cleanup completed. Stats before: {}", statsBefore);
            
        } catch (Exception e) {
            log.error("Error cleaning up cache entries", e);
            // Don't fail the entire cleanup for cache errors
        }
    }

    /**
     * Get cleanup statistics and recommendations
     * @return cleanup statistics
     */
    public CleanupStatistics getCleanupStatistics() {
        try {
            LocalDateTime cutoffDate = LocalDateTime.now().minusDays(retentionDays);
            LocalDateTime archiveCutoffDate = LocalDateTime.now().minusDays(archiveDays);
            
            CleanupStatistics stats = new CleanupStatistics();
            
            // Count records that would be deleted
            long recordsToDelete = countLocationDataOlderThan(cutoffDate);
            stats.setRecordsToDelete(recordsToDelete);
            
            // Count records that would be archived
            long recordsToArchive = countLocationDataBetween(archiveCutoffDate, cutoffDate);
            stats.setRecordsToArchive(recordsToArchive);
            
            // Count invalid records
            long invalidRecords = countInvalidLocationData();
            stats.setInvalidRecords(invalidRecords);
            
            // Get cache statistics
            Map<String, Object> cacheStats = cacheService.getCacheStatistics();
            stats.setCacheStatistics(cacheStats);
            
            // Calculate estimated cleanup time (rough estimate)
            long estimatedTimeMs = (recordsToDelete + recordsToArchive) / 100; // ~100 records per ms
            stats.setEstimatedCleanupTimeMs(estimatedTimeMs);
            
            return stats;
            
        } catch (Exception e) {
            log.error("Error getting cleanup statistics", e);
            return new CleanupStatistics();
        }
    }

    /**
     * Force cleanup for a specific vehicle
     * @param vehicleId the vehicle ID
     * @return cleanup result for the vehicle
     */
    @Transactional
    public VehicleCleanupResult cleanupVehicleData(String vehicleId) {
        if (vehicleId == null || vehicleId.trim().isEmpty()) {
            throw new IllegalArgumentException("Vehicle ID cannot be null or empty");
        }
        
        log.info("Starting cleanup for vehicle: {}", vehicleId);
        long startTime = System.currentTimeMillis();
        
        try {
            VehicleCleanupResult result = new VehicleCleanupResult();
            result.setVehicleId(vehicleId);
            
            // Delete old location data for this vehicle
            LocalDateTime cutoffDate = LocalDateTime.now().minusDays(retentionDays);
            
            // Count records before deletion
            long recordsBefore = countLocationDataForVehicle(vehicleId);
            result.setRecordsBefore(recordsBefore);
            
            // Delete old records (this would need a custom query)
            // For now, just clear the cache
            cacheService.clearVehicleCache(vehicleId);
            
            // Count records after deletion
            long recordsAfter = countLocationDataForVehicle(vehicleId);
            result.setRecordsAfter(recordsAfter);
            result.setDeletedRecords(recordsBefore - recordsAfter);
            
            result.setDurationMs(System.currentTimeMillis() - startTime);
            result.setSuccess(true);
            
            log.info("Vehicle cleanup completed for {}: {} records deleted in {} ms", 
                    vehicleId, result.getDeletedRecords(), result.getDurationMs());
            
            return result;
            
        } catch (Exception e) {
            log.error("Error during vehicle cleanup for: {}", vehicleId, e);
            
            VehicleCleanupResult result = new VehicleCleanupResult();
            result.setVehicleId(vehicleId);
            result.setSuccess(false);
            result.setErrorMessage(e.getMessage());
            result.setDurationMs(System.currentTimeMillis() - startTime);
            
            return result;
        }
    }

    /**
     * Count location data older than a specific date
     */
    private long countLocationDataOlderThan(LocalDateTime cutoffDate) {
        // This would need a custom query in the repository
        // For now, return 0 as placeholder
        return 0;
    }

    /**
     * Count location data between two dates
     */
    private long countLocationDataBetween(LocalDateTime startDate, LocalDateTime endDate) {
        // This would need a custom query in the repository
        // For now, return 0 as placeholder
        return 0;
    }

    /**
     * Count invalid location data
     */
    private long countInvalidLocationData() {
        // This would need a custom query in the repository
        // For now, return 0 as placeholder
        return 0;
    }

    /**
     * Count location data for a specific vehicle
     */
    private long countLocationDataForVehicle(String vehicleId) {
        // This would need a custom query in the repository
        // For now, return 0 as placeholder
        return 0;
    }

    /**
     * Result class for cleanup operations
     */
    public static class CleanupResult {
        private int deletedRecords;
        private int archivedRecords;
        private int invalidMarkedRecords;
        private long durationMs;
        private boolean success;
        private String errorMessage;

        // Getters and setters
        public int getDeletedRecords() { return deletedRecords; }
        public void setDeletedRecords(int deletedRecords) { this.deletedRecords = deletedRecords; }

        public int getArchivedRecords() { return archivedRecords; }
        public void setArchivedRecords(int archivedRecords) { this.archivedRecords = archivedRecords; }

        public int getInvalidMarkedRecords() { return invalidMarkedRecords; }
        public void setInvalidMarkedRecords(int invalidMarkedRecords) { this.invalidMarkedRecords = invalidMarkedRecords; }

        public long getDurationMs() { return durationMs; }
        public void setDurationMs(long durationMs) { this.durationMs = durationMs; }

        public boolean isSuccess() { return success; }
        public void setSuccess(boolean success) { this.success = success; }

        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    }

    /**
     * Statistics class for cleanup information
     */
    public static class CleanupStatistics {
        private long recordsToDelete;
        private long recordsToArchive;
        private long invalidRecords;
        private long estimatedCleanupTimeMs;
        private Map<String, Object> cacheStatistics;

        // Getters and setters
        public long getRecordsToDelete() { return recordsToDelete; }
        public void setRecordsToDelete(long recordsToDelete) { this.recordsToDelete = recordsToDelete; }

        public long getRecordsToArchive() { return recordsToArchive; }
        public void setRecordsToArchive(long recordsToArchive) { this.recordsToArchive = recordsToArchive; }

        public long getInvalidRecords() { return invalidRecords; }
        public void setInvalidRecords(long invalidRecords) { this.invalidRecords = invalidRecords; }

        public long getEstimatedCleanupTimeMs() { return estimatedCleanupTimeMs; }
        public void setEstimatedCleanupTimeMs(long estimatedCleanupTimeMs) { this.estimatedCleanupTimeMs = estimatedCleanupTimeMs; }

        public Map<String, Object> getCacheStatistics() { return cacheStatistics; }
        public void setCacheStatistics(Map<String, Object> cacheStatistics) { this.cacheStatistics = cacheStatistics; }
    }

    /**
     * Result class for vehicle-specific cleanup
     */
    public static class VehicleCleanupResult {
        private String vehicleId;
        private long recordsBefore;
        private long recordsAfter;
        private long deletedRecords;
        private long durationMs;
        private boolean success;
        private String errorMessage;

        // Getters and setters
        public String getVehicleId() { return vehicleId; }
        public void setVehicleId(String vehicleId) { this.vehicleId = vehicleId; }

        public long getRecordsBefore() { return recordsBefore; }
        public void setRecordsBefore(long recordsBefore) { this.recordsBefore = recordsBefore; }

        public long getRecordsAfter() { return recordsAfter; }
        public void setRecordsAfter(long recordsAfter) { this.recordsAfter = recordsAfter; }

        public long getDeletedRecords() { return deletedRecords; }
        public void setDeletedRecords(long deletedRecords) { this.deletedRecords = deletedRecords; }

        public long getDurationMs() { return durationMs; }
        public void setDurationMs(long durationMs) { this.durationMs = durationMs; }

        public boolean isSuccess() { return success; }
        public void setSuccess(boolean success) { this.success = success; }

        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    }
}