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
import java.util.Comparator;
import java.util.Objects;
import java.util.stream.IntStream;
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

        List<LocationUpdateRequest> requests = batchRequest.getLocationUpdates();
        List<Integer> order = IntStream.range(0, requests.size()).boxed().collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        LocationUpdateRequest first = requests.get(0);
        boolean singleSequencedStream = first != null && first.getVehicleId() != null && first.getDeviceId() != null
                && first.getSequenceEpoch() != null && first.getSequenceNumber() != null
                && requests.stream().allMatch(point -> point != null && point.getSequenceNumber() != null
                    && Objects.equals(first.getVehicleId(), point.getVehicleId())
                    && Objects.equals(first.getDeviceId(), point.getDeviceId())
                    && Objects.equals(first.getSequenceEpoch(), point.getSequenceEpoch()));
        if (singleSequencedStream) {
            order.sort(Comparator.comparing(index -> requests.get(index).getSequenceNumber()));
            for (int i = 0; i < order.size(); i++) {
                var point = requests.get(order.get(i));
                if (point.getTimestamp() == null) {
                    return rejectBatch(batchRequest, startTime, "Every sequenced point must have a timestamp");
                }
                if (i == 0) continue;
                var previous = requests.get(order.get(i - 1));
                if (point.getSequenceNumber().equals(previous.getSequenceNumber())) {
                    if (!GPSProcessingService.replayFingerprint(point).equals(GPSProcessingService.replayFingerprint(previous))) {
                        return rejectBatch(batchRequest, startTime, "A sequence identity is used for different points in this batch");
                    }
                } else if (!point.getTimestamp().isAfter(previous.getTimestamp())) {
                    return rejectBatch(batchRequest, startTime, "GPS timestamps must increase with sequence numbers");
                }
            }
        }
        List<LocationUpdateResponse> responses = new ArrayList<>(java.util.Collections.nCopies(requests.size(), null));
        boolean streamFailed = false;
        for (int index : order) {
            LocationUpdateRequest request = requests.get(index);
            if (singleSequencedStream && streamFailed) {
                responses.set(index, LocationUpdateResponse.validationError(request.getVehicleId(),
                        List.of("Not processed because an earlier sequence failed"), List.of()));
                continue;
            }
            try {
                responses.set(index, gpsProcessingService.processLocationUpdate(request));
            } catch (Exception e) {
                String vehicleId = request == null ? null : request.getVehicleId();
                log.error("Error processing batch location update for vehicle: {}", vehicleId, e);
                responses.set(index, LocationUpdateResponse.processingError(vehicleId, "Processing error"));
            }
            if (singleSequencedStream && !"SUCCESS".equals(responses.get(index).getStatus())) {
                streamFailed = true;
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

    private BatchLocationUpdateResponse rejectBatch(BatchLocationUpdateRequest request, long startTime, String message) {
        var responses = request.getLocationUpdates().stream()
                .map(point -> LocationUpdateResponse.validationError(point == null ? null : point.getVehicleId(),
                        List.of(message), List.of()))
                .toList();
        return BatchLocationUpdateResponse.builder().batchId(request.getBatchId())
                .totalRequests(responses.size()).successfulUpdates(0).failedUpdates(responses.size())
                .processingTimeMs(System.currentTimeMillis() - startTime).error(message).responses(responses).build();
    }

    public CompletableFuture<BatchLocationUpdateResponse> processBatchLocationUpdateAsync(BatchLocationUpdateRequest request) {
        return CompletableFuture.supplyAsync(() -> processBatchLocationUpdate(request), batchProcessingExecutor);
    }
}
