package com.example.tollTool.service;

import com.example.tollTool.dto.BatchLocationUpdateRequest;
import com.example.tollTool.dto.BatchLocationUpdateResponse;
import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.dto.LocationUpdateResponse;
import com.example.tollTool.entity.LocationData;
import com.example.tollTool.repository.LocationDataRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Service for batch processing of GPS location data to improve performance
 * and reduce database load during high-volume data ingestion.
 */
@Service
@Slf4j
public class BatchLocationDataService {

    private final LocationDataRepository locationDataRepository;
    private final GPSProcessingService gpsProcessingService;
    private final LocationDataCacheService cacheService;
    
    public BatchLocationDataService(LocationDataRepository locationDataRepository, 
                                   @Lazy GPSProcessingService gpsProcessingService,
                                   LocationDataCacheService cacheService) {
        this.locationDataRepository = locationDataRepository;
        this.gpsProcessingService = gpsProcessingService;
        this.cacheService = cacheService;
    }
    
    // Thread pool for async batch processing
    private final Executor batchProcessingExecutor = Executors.newFixedThreadPool(4);
    
    // Batch processing configuration
    private static final int DEFAULT_BATCH_SIZE = 100;
    private static final int MAX_BATCH_SIZE = 500;
    private static final int MIN_BATCH_SIZE = 10;

    /**
     * Process multiple location updates in a single batch operation
     * @param batchRequest the batch request containing multiple location updates
     * @return batch response with processing results
     */
    @Transactional
    public BatchLocationUpdateResponse processBatchLocationUpdate(BatchLocationUpdateRequest batchRequest) {
        log.info("Processing batch location update with {} locations for {} vehicles", 
                batchRequest.getLocationUpdates().size(), 
                batchRequest.getLocationUpdates().stream()
                    .map(LocationUpdateRequest::getVehicleId)
                    .distinct()
                    .count());
        
        long startTime = System.currentTimeMillis();
        
        try {
            // Validate batch request
            BatchLocationUpdateResponse validationResponse = validateBatchRequest(batchRequest);
            if (validationResponse != null) {
                return validationResponse;
            }
            
            // Split into optimal batch sizes if needed
            List<List<LocationUpdateRequest>> batches = splitIntoBatches(
                batchRequest.getLocationUpdates(), 
                determineBatchSize(batchRequest.getLocationUpdates().size())
            );
            
            List<LocationUpdateResponse> allResponses = new ArrayList<>();
            List<LocationData> allLocationData = new ArrayList<>();
            
            // Process each batch
            for (List<LocationUpdateRequest> batch : batches) {
                BatchProcessingResult batchResult = processSingleBatch(batch);
                allResponses.addAll(batchResult.getResponses());
                allLocationData.addAll(batchResult.getLocationData());
            }
            
            // Bulk save all location data
            List<LocationData> savedLocationData = bulkSaveLocationData(allLocationData);
            
            // Update cache with new location data
            updateCacheWithBatchData(savedLocationData);
            
            long processingTime = System.currentTimeMillis() - startTime;
            
            return BatchLocationUpdateResponse.builder()
                .batchId(batchRequest.getBatchId())
                .totalRequests(batchRequest.getLocationUpdates().size())
                .successfulUpdates(countSuccessfulUpdates(allResponses))
                .failedUpdates(countFailedUpdates(allResponses))
                .processingTimeMs(processingTime)
                .responses(allResponses)
                .timestamp(LocalDateTime.now())
                .build();
            
        } catch (Exception e) {
            log.error("Error processing batch location update: {}", batchRequest.getBatchId(), e);
            return BatchLocationUpdateResponse.builder()
                .batchId(batchRequest.getBatchId())
                .totalRequests(batchRequest.getLocationUpdates().size())
                .successfulUpdates(0)
                .failedUpdates(batchRequest.getLocationUpdates().size())
                .processingTimeMs(System.currentTimeMillis() - startTime)
                .error("Batch processing failed: " + e.getMessage())
                .timestamp(LocalDateTime.now())
                .build();
        }
    }

    /**
     * Process batch location updates asynchronously
     * @param batchRequest the batch request
     * @return CompletableFuture with batch response
     */
    public CompletableFuture<BatchLocationUpdateResponse> processBatchLocationUpdateAsync(
            BatchLocationUpdateRequest batchRequest) {
        
        return CompletableFuture.supplyAsync(() -> 
            processBatchLocationUpdate(batchRequest), batchProcessingExecutor);
    }

    /**
     * Validate the batch request
     */
    private BatchLocationUpdateResponse validateBatchRequest(BatchLocationUpdateRequest batchRequest) {
        if (batchRequest == null) {
            return createErrorResponse(null, "Batch request cannot be null");
        }
        
        if (batchRequest.getLocationUpdates() == null || batchRequest.getLocationUpdates().isEmpty()) {
            return createErrorResponse(batchRequest.getBatchId(), "Location updates list cannot be empty");
        }
        
        if (batchRequest.getLocationUpdates().size() > MAX_BATCH_SIZE) {
            return createErrorResponse(batchRequest.getBatchId(), 
                "Batch size exceeds maximum allowed size of " + MAX_BATCH_SIZE);
        }
        
        return null; // No validation errors
    }

    /**
     * Process a single batch of location updates
     */
    private BatchProcessingResult processSingleBatch(List<LocationUpdateRequest> batch) {
        List<LocationUpdateResponse> responses = new ArrayList<>();
        List<LocationData> locationDataList = new ArrayList<>();
        
        for (LocationUpdateRequest request : batch) {
            try {
                // Convert to LocationData entity
                LocationData locationData = convertToLocationData(request);
                
                // Validate GPS data
                if (isValidLocationData(locationData)) {
                    locationDataList.add(locationData);
                    responses.add(LocationUpdateResponse.success(
                        null, // Will be set after saving
                        request.getVehicleId(),
                        null // Zone detection will be done after saving
                    ));
                } else {
                    responses.add(LocationUpdateResponse.validationError(
                        request.getVehicleId(),
                        List.of("Invalid GPS data"),
                        List.of()
                    ));
                }
                
            } catch (Exception e) {
                log.error("Error processing location update for vehicle: {}", request.getVehicleId(), e);
                responses.add(LocationUpdateResponse.processingError(
                    request.getVehicleId(),
                    "Processing error: " + e.getMessage()
                ));
            }
        }
        
        return new BatchProcessingResult(responses, locationDataList);
    }

    /**
     * Bulk save location data to database
     */
    private List<LocationData> bulkSaveLocationData(List<LocationData> locationDataList) {
        if (locationDataList.isEmpty()) {
            return List.of();
        }
        
        try {
            log.debug("Bulk saving {} location data records", locationDataList.size());
            return locationDataRepository.saveAll(locationDataList);
        } catch (Exception e) {
            log.error("Error bulk saving location data", e);
            throw new RuntimeException("Failed to save location data", e);
        }
    }

    /**
     * Update cache with batch location data
     */
    private void updateCacheWithBatchData(List<LocationData> locationDataList) {
        try {
            // Group by vehicle ID for efficient caching
            var locationsByVehicle = locationDataList.stream()
                .collect(Collectors.groupingBy(LocationData::getVehicleId));
            
            // Update cache for each vehicle
            locationsByVehicle.forEach((vehicleId, locations) -> {
                try {
                    cacheService.cacheLatestLocationForVehicle(vehicleId, 
                        locations.stream()
                            .max((l1, l2) -> l1.getTimestamp().compareTo(l2.getTimestamp()))
                            .orElse(null)
                    );
                } catch (Exception e) {
                    log.warn("Failed to cache location data for vehicle: {}", vehicleId, e);
                }
            });
            
        } catch (Exception e) {
            log.error("Error updating cache with batch data", e);
            // Don't fail the entire batch for cache errors
        }
    }

    /**
     * Split location updates into optimal batch sizes
     */
    private List<List<LocationUpdateRequest>> splitIntoBatches(
            List<LocationUpdateRequest> locationUpdates, int batchSize) {
        
        List<List<LocationUpdateRequest>> batches = new ArrayList<>();
        
        for (int i = 0; i < locationUpdates.size(); i += batchSize) {
            int endIndex = Math.min(i + batchSize, locationUpdates.size());
            batches.add(locationUpdates.subList(i, endIndex));
        }
        
        return batches;
    }

    /**
     * Determine optimal batch size based on total number of updates
     */
    private int determineBatchSize(int totalUpdates) {
        if (totalUpdates <= MIN_BATCH_SIZE) {
            return totalUpdates;
        } else if (totalUpdates <= DEFAULT_BATCH_SIZE) {
            return DEFAULT_BATCH_SIZE;
        } else {
            // For large batches, use smaller sub-batches for better memory management
            return Math.min(DEFAULT_BATCH_SIZE, totalUpdates / 4);
        }
    }

    /**
     * Convert LocationUpdateRequest to LocationData entity
     */
    private LocationData convertToLocationData(LocationUpdateRequest request) {
        return LocationData.builder()
                .vehicleId(request.getVehicleId())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .altitude(request.getAltitude())
                .speed(request.getSpeed())
                .heading(request.getHeading())
                .satellites(request.getSatellites())
                .accuracy(request.getAccuracy())
                .timestamp(request.getTimestamp())
                .isValid(true)
                .build();
    }

    /**
     * Validate location data
     */
    private boolean isValidLocationData(LocationData locationData) {
        if (locationData == null) {
            return false;
        }
        
        // Basic validation
        if (locationData.getLatitude() == null || locationData.getLongitude() == null) {
            return false;
        }
        
        // Coordinate bounds check (India approximately)
        if (locationData.getLatitude().doubleValue() < 6.0 || 
            locationData.getLatitude().doubleValue() > 37.0 ||
            locationData.getLongitude().doubleValue() < 68.0 || 
            locationData.getLongitude().doubleValue() > 97.0) {
            return false;
        }
        
        // Timestamp validation
        if (locationData.getTimestamp() == null || 
            locationData.getTimestamp().isAfter(LocalDateTime.now().plusMinutes(5))) {
            return false;
        }
        
        return true;
    }

    /**
     * Count successful updates in responses
     */
    private int countSuccessfulUpdates(List<LocationUpdateResponse> responses) {
        return (int) responses.stream()
            .filter(response -> "SUCCESS".equals(response.getStatus()))
            .count();
    }

    /**
     * Count failed updates in responses
     */
    private int countFailedUpdates(List<LocationUpdateResponse> responses) {
        return (int) responses.stream()
            .filter(response -> !"SUCCESS".equals(response.getStatus()))
            .count();
    }

    /**
     * Create error response for batch processing
     */
    private BatchLocationUpdateResponse createErrorResponse(String batchId, String error) {
        return BatchLocationUpdateResponse.builder()
            .batchId(batchId)
            .totalRequests(0)
            .successfulUpdates(0)
            .failedUpdates(0)
            .processingTimeMs(0L)
            .error(error)
            .timestamp(LocalDateTime.now())
            .build();
    }

    /**
     * Result class for batch processing
     */
    private static class BatchProcessingResult {
        private final List<LocationUpdateResponse> responses;
        private final List<LocationData> locationData;
        
        public BatchProcessingResult(List<LocationUpdateResponse> responses, List<LocationData> locationData) {
            this.responses = responses;
            this.locationData = locationData;
        }
        
        public List<LocationUpdateResponse> getResponses() {
            return responses;
        }
        
        public List<LocationData> getLocationData() {
            return locationData;
        }
    }
}