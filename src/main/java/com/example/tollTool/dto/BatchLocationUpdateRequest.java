package com.example.tollTool.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Request DTO for batch location updates from multiple vehicles.
 * Supports processing multiple GPS location updates in a single API call
 * to improve performance and reduce network overhead.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BatchLocationUpdateRequest {

    /**
     * Unique identifier for this batch request
     */
    @NotNull(message = "Batch ID cannot be null")
    private String batchId;

    /**
     * List of location updates to process
     */
    @NotNull(message = "Location updates list cannot be null")
    @NotEmpty(message = "Location updates list cannot be empty")
    @Size(max = 500, message = "Batch size cannot exceed 500 location updates")
    @Valid
    private List<LocationUpdateRequest> locationUpdates;

    /**
     * Timestamp when the batch was created
     */
    @NotNull(message = "Timestamp cannot be null")
    @Builder.Default
    private LocalDateTime timestamp = LocalDateTime.now();

    /**
     * Optional priority level for batch processing
     * Higher values indicate higher priority
     */
    @Builder.Default
    private Integer priority = 5;

    /**
     * Optional source identifier (e.g., device type, application)
     */
    private String source;

    /**
     * Optional metadata for the batch
     */
    private String metadata;

    /**
     * Whether to process the batch asynchronously
     */
    @Builder.Default
    private Boolean async = false;

    /**
     * Maximum processing time allowed for this batch (in seconds)
     */
    @Builder.Default
    private Integer maxProcessingTimeSeconds = 300;

    /**
     * Get the number of location updates in this batch
     * @return number of location updates
     */
    public int getBatchSize() {
        return locationUpdates != null ? locationUpdates.size() : 0;
    }

    /**
     * Get the number of unique vehicles in this batch
     * @return number of unique vehicles
     */
    public long getUniqueVehicleCount() {
        if (locationUpdates == null) {
            return 0;
        }
        
        return locationUpdates.stream()
            .map(LocationUpdateRequest::getVehicleId)
            .distinct()
            .count();
    }

    /**
     * Check if this is a high-priority batch
     * @return true if priority is above 7
     */
    public boolean isHighPriority() {
        return priority != null && priority > 7;
    }

    /**
     * Check if batch processing should be done asynchronously
     * @return true if async processing is requested
     */
    public boolean shouldProcessAsync() {
        return async != null && async;
    }

    /**
     * Validate the batch request
     * @return true if the batch is valid
     */
    public boolean isValid() {
        if (batchId == null || batchId.trim().isEmpty()) {
            return false;
        }
        
        if (locationUpdates == null || locationUpdates.isEmpty()) {
            return false;
        }
        
        if (locationUpdates.size() > 500) {
            return false;
        }
        
        if (timestamp == null) {
            return false;
        }
        
        // Check if all location updates are valid
        return locationUpdates.stream().allMatch(this::isLocationUpdateValid);
    }

    /**
     * Validate individual location update
     */
    private boolean isLocationUpdateValid(LocationUpdateRequest locationUpdate) {
        if (locationUpdate == null) {
            return false;
        }
        
        if (locationUpdate.getVehicleId() == null || locationUpdate.getVehicleId().trim().isEmpty()) {
            return false;
        }
        
        if (locationUpdate.getLatitude() == null || locationUpdate.getLongitude() == null) {
            return false;
        }
        
        if (locationUpdate.getTimestamp() == null) {
            return false;
        }
        
        return true;
    }

    /**
     * Get summary information about the batch
     * @return batch summary string
     */
    public String getBatchSummary() {
        return String.format("Batch %s: %d updates from %d vehicles (Priority: %d, Async: %s)", 
            batchId, 
            getBatchSize(), 
            getUniqueVehicleCount(), 
            priority != null ? priority : 0,
            shouldProcessAsync() ? "Yes" : "No"
        );
    }
}