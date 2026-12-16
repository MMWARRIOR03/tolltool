package com.example.tollTool.service;

import com.example.tollTool.dto.BatchLocationUpdateRequest;
import com.example.tollTool.dto.BatchLocationUpdateResponse;
import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.dto.LocationUpdateResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Processes each batch item through the same pipeline as an individual update. */
@Service
@Slf4j
public class BatchLocationDataService {
    private static final int MAX_BATCH_SIZE = 500;
    private final GPSProcessingService gpsProcessingService;
    private final Executor batchProcessingExecutor = Executors.newFixedThreadPool(4);

    public BatchLocationDataService(@Lazy GPSProcessingService gpsProcessingService) {
        this.gpsProcessingService = gpsProcessingService;
    }

    public BatchLocationUpdateResponse processBatchLocationUpdate(BatchLocationUpdateRequest batchRequest) {
        long startTime = System.currentTimeMillis();
        if (batchRequest == null || batchRequest.getLocationUpdates() == null
                || batchRequest.getLocationUpdates().isEmpty()
                || batchRequest.getLocationUpdates().size() > MAX_BATCH_SIZE) {
            return BatchLocationUpdateResponse.builder()
                    .batchId(batchRequest == null ? null : batchRequest.getBatchId())
                    .totalRequests(0).successfulUpdates(0).failedUpdates(0)
                    .error("Batch must contain between 1 and 500 location updates")
                    .responses(List.of()).build();
        }

        List<LocationUpdateResponse> responses = new ArrayList<>();
        for (LocationUpdateRequest request : batchRequest.getLocationUpdates()) {
            try {
                responses.add(gpsProcessingService.processLocationUpdate(request));
            } catch (Exception e) {
                String vehicleId = request == null ? null : request.getVehicleId();
                log.error("Error processing batch location update for vehicle: {}", vehicleId, e);
                responses.add(LocationUpdateResponse.processingError(vehicleId, "Processing error"));
            }
        }
        int successful = (int) responses.stream().filter(response -> "SUCCESS".equals(response.getStatus())).count();
        return BatchLocationUpdateResponse.builder()
                .batchId(batchRequest.getBatchId())
                .totalRequests(responses.size()).successfulUpdates(successful)
                .failedUpdates(responses.size() - successful)
                .processingTimeMs(System.currentTimeMillis() - startTime)
                .responses(responses).build();
    }

    public CompletableFuture<BatchLocationUpdateResponse> processBatchLocationUpdateAsync(BatchLocationUpdateRequest request) {
        return CompletableFuture.supplyAsync(() -> processBatchLocationUpdate(request), batchProcessingExecutor);
    }
}
