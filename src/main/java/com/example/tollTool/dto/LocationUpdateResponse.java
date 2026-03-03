package com.example.tollTool.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Response DTO for GPS location update processing results.
 * Contains processing status and any validation messages.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LocationUpdateResponse {

    private UUID locationId;
    private String vehicleId;
    private String status; // SUCCESS, VALIDATION_ERROR, PROCESSING_ERROR
    private String message;
    private LocalDateTime processedAt;
    private boolean tollZoneDetected;
    private String currentTollZone;
    private List<String> validationWarnings;
    private List<String> validationErrors;
    
    // For successful processing
    public static LocationUpdateResponse success(UUID locationId, String vehicleId, String tollZone) {
        return LocationUpdateResponse.builder()
                .locationId(locationId)
                .vehicleId(vehicleId)
                .status("SUCCESS")
                .message("Location data processed successfully")
                .processedAt(LocalDateTime.now())
                .tollZoneDetected(tollZone != null)
                .currentTollZone(tollZone)
                .build();
    }
    
    // For validation errors
    public static LocationUpdateResponse validationError(String vehicleId, List<String> errors, List<String> warnings) {
        return LocationUpdateResponse.builder()
                .vehicleId(vehicleId)
                .status("VALIDATION_ERROR")
                .message("Location data validation failed")
                .processedAt(LocalDateTime.now())
                .validationErrors(errors)
                .validationWarnings(warnings)
                .build();
    }
    
    // For processing errors
    public static LocationUpdateResponse processingError(String vehicleId, String errorMessage) {
        return LocationUpdateResponse.builder()
                .vehicleId(vehicleId)
                .status("PROCESSING_ERROR")
                .message(errorMessage)
                .processedAt(LocalDateTime.now())
                .build();
    }
}