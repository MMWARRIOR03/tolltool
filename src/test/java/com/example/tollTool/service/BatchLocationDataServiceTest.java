package com.example.tollTool.service;

import com.example.tollTool.dto.BatchLocationUpdateRequest;
import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.dto.LocationUpdateResponse;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BatchLocationDataServiceTest {
    @Test
    void processesEveryPointInOrderThroughNormalGpsPipeline() {
        var gps = mock(GPSProcessingService.class);
        var service = new BatchLocationDataService(gps);
        var first = LocationUpdateRequest.builder().vehicleId("vehicle-1").build();
        var second = LocationUpdateRequest.builder().vehicleId("vehicle-2").build();
        var success = LocationUpdateResponse.success(UUID.randomUUID(), "vehicle-1", null);
        var rejected = LocationUpdateResponse.validationError("vehicle-2", List.of("Device rejected"), List.of());
        when(gps.processLocationUpdate(first)).thenReturn(success);
        when(gps.processLocationUpdate(second)).thenReturn(rejected);

        var response = service.processBatchLocationUpdate(BatchLocationUpdateRequest.builder()
                .batchId("batch-1").locationUpdates(List.of(first, second)).build());

        assertEquals(List.of(success, rejected), response.getResponses());
        assertEquals(1, response.getSuccessfulUpdates());
        assertEquals(1, response.getFailedUpdates());
        var order = inOrder(gps);
        order.verify(gps).processLocationUpdate(first);
        order.verify(gps).processLocationUpdate(second);
    }

    @Test
    void rejectsEmptyBatchWithoutProcessing() {
        var gps = mock(GPSProcessingService.class);
        var service = new BatchLocationDataService(gps);
        assertNotNull(service.processBatchLocationUpdate(BatchLocationUpdateRequest.builder()
                .locationUpdates(List.of()).build()).getError());
        verifyNoInteractions(gps);
    }
}
