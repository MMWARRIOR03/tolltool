package com.example.tollTool.controller;

import com.example.tollTool.dto.*;
import com.example.tollTool.entity.LocationData;
import com.example.tollTool.service.GPSProcessingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

/**
 * REST Controller for GPS data ingestion and processing.
 * Handles location updates from vehicle units and provides GPS-related APIs.
 */
@RestController
@RequestMapping("/api/gps")
@RequiredArgsConstructor
@Slf4j
@Validated
public class GPSController {

    private final GPSProcessingService gpsProcessingService;

    /**
     * Process a single GPS location update from a vehicle unit
     */
    @PostMapping("/location")
    public ResponseEntity<LocationUpdateResponse> processLocationUpdate(
            @Valid @RequestBody LocationUpdateRequest request,
            @RequestHeader(value = "X-Device-Token", required = false) String deviceToken) {
        
        log.info("Received location update for vehicle: {} from device: {}", 
                request.getVehicleId(), request.getDeviceId());
        
        try {
            // Set device token from header if provided
            if (deviceToken != null) {
                request.setDeviceToken(deviceToken);
            }
            
            LocationUpdateResponse response = gpsProcessingService.processLocationUpdate(request);
            
            // Return appropriate HTTP status based on processing result
            HttpStatus status = switch (response.getStatus()) {
                case "SUCCESS" -> HttpStatus.OK;
                case "VALIDATION_ERROR" -> HttpStatus.UNPROCESSABLE_ENTITY;
                case "PROCESSING_ERROR" -> HttpStatus.BAD_REQUEST;
                default -> HttpStatus.INTERNAL_SERVER_ERROR;
            };
            
            return ResponseEntity.status(status).body(response);
            
        } catch (Exception e) {
            log.error("Unexpected error processing location update for vehicle: {}", 
                     request.getVehicleId(), e);
            
            LocationUpdateResponse errorResponse = LocationUpdateResponse.processingError(
                request.getVehicleId(), 
                "Unexpected error occurred during processing"
            );
            
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
        }
    }

    /**
     * Process multiple GPS location updates in a batch
     */
    @PostMapping("/location/batch")
    public ResponseEntity<BatchLocationUpdateResponse> processBatchLocationUpdate(
            @Valid @RequestBody BatchLocationUpdateRequest request,
            @RequestHeader(value = "X-Device-Token", required = false) String deviceToken) {
        
        log.info("Received batch location update with batch ID: {} containing {} locations", 
                request.getBatchId(), request.getBatchSize());
        
        try {
            // Set device token for all locations if provided
            if (deviceToken != null) {
                request.getLocationUpdates().forEach(loc -> loc.setDeviceToken(deviceToken));
            }
            
            List<LocationUpdateResponse> results = gpsProcessingService
                .processBatchLocationUpdate(request.getLocationUpdates());
            
            // Create batch response from individual results
            int successful = (int) results.stream()
                .filter(r -> "SUCCESS".equals(r.getStatus()))
                .count();
            
            BatchLocationUpdateResponse batchResponse = BatchLocationUpdateResponse.builder()
                .batchId(request.getBatchId())
                .totalRequests(request.getBatchSize())
                .successfulUpdates(successful)
                .failedUpdates(request.getBatchSize() - successful)
                .responses(results)
                .build();
            
            // Return appropriate HTTP status based on overall result
            HttpStatus status;
            if (successful == request.getBatchSize()) {
                status = HttpStatus.OK;
            } else if (successful > 0) {
                status = HttpStatus.MULTI_STATUS;
            } else {
                status = HttpStatus.BAD_REQUEST;
            }
            
            return ResponseEntity.status(status).body(batchResponse);
            
        } catch (Exception e) {
            log.error("Unexpected error processing batch location update: {}", 
                     request.getBatchId(), e);
            
            BatchLocationUpdateResponse errorResponse = BatchLocationUpdateResponse.error(
                request.getBatchId(), 
                request.getBatchSize(), 
                "Unexpected error occurred during batch processing"
            );
            
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
        }
    }

    /**
     * Get recent location history for a vehicle (Admin/User access)
     */
    @GetMapping("/location/history/{vehicleId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and @vehicleRepository.existsByVehicleIdAndOwnerId(#vehicleId, principal.userId))")
    public ResponseEntity<List<LocationData>> getLocationHistory(
            @PathVariable String vehicleId,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit) {
        
        log.debug("Retrieving location history for vehicle: {} with limit: {}", vehicleId, limit);
        
        try {
            List<LocationData> locationHistory = gpsProcessingService
                .getRecentLocationHistory(vehicleId, limit);
            
            return ResponseEntity.ok(locationHistory);
            
        } catch (Exception e) {
            log.error("Error retrieving location history for vehicle: {}", vehicleId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get current toll zone for a vehicle (Admin/User access)
     */
    @GetMapping("/location/current-zone/{vehicleId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('USER')")
    public ResponseEntity<String> getCurrentTollZone(@PathVariable String vehicleId) {
        
        log.debug("Retrieving current toll zone for vehicle: {}", vehicleId);
        
        try {
            Optional<String> currentTollZone = gpsProcessingService.getCurrentTollZone(vehicleId);
            
            if (currentTollZone.isPresent()) {
                return ResponseEntity.ok(currentTollZone.get());
            } else {
                return ResponseEntity.noContent().build();
            }
            
        } catch (Exception e) {
            log.error("Error retrieving current toll zone for vehicle: {}", vehicleId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Initialize toll zone cache (Admin only)
     */
    @PostMapping("/admin/cache/init")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> initializeTollZoneCache() {
        log.info("Admin requested toll zone cache initialization");
        
        try {
            gpsProcessingService.initializeTollZoneCache();
            return ResponseEntity.ok("Toll zone cache initialized successfully");
        } catch (Exception e) {
            log.error("Error initializing toll zone cache", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Failed to initialize toll zone cache: " + e.getMessage());
        }
    }

    /**
     * Health check endpoint for GPS processing service
     */
    @GetMapping("/health")
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("GPS Processing Service is healthy");
    }
}
