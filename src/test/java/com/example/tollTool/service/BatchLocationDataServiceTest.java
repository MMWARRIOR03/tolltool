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
    void processesSingleStreamInSequenceOrderButReturnsResponsesInRequestOrder() {
        var gps = mock(GPSProcessingService.class);
        var service = new BatchLocationDataService(gps);
        var epoch = UUID.randomUUID();
        var now = java.time.LocalDateTime.now();
        var third = LocationUpdateRequest.builder().vehicleId("vehicle").deviceId("device").sequenceEpoch(epoch).sequenceNumber(3L).timestamp(now).build();
        var first = LocationUpdateRequest.builder().vehicleId("vehicle").deviceId("device").sequenceEpoch(epoch).sequenceNumber(1L).timestamp(now.minusMinutes(2)).build();
        var second = LocationUpdateRequest.builder().vehicleId("vehicle").deviceId("device").sequenceEpoch(epoch).sequenceNumber(2L).timestamp(now.minusMinutes(1)).build();
        var result1 = LocationUpdateResponse.success(UUID.randomUUID(), "vehicle", null);
        var result2 = LocationUpdateResponse.success(UUID.randomUUID(), "vehicle", null);
        var result3 = LocationUpdateResponse.success(UUID.randomUUID(), "vehicle", null);
        when(gps.processLocationUpdate(first)).thenReturn(result1);
        when(gps.processLocationUpdate(second)).thenReturn(result2);
        when(gps.processLocationUpdate(third)).thenReturn(result3);
        var result = service.processBatchLocationUpdate(BatchLocationUpdateRequest.builder()
                .batchId("offline").locationUpdates(List.of(third, first, second)).build());
        assertEquals(List.of(result3, result1, result2), result.getResponses());
        var order = inOrder(gps);
        order.verify(gps).processLocationUpdate(first);
        order.verify(gps).processLocationUpdate(second);
        order.verify(gps).processLocationUpdate(third);
    }

    @Test
    void stopsSingleStreamAfterAnEarlierPointFails() {
        var gps = mock(GPSProcessingService.class);
        var service = new BatchLocationDataService(gps);
        var epoch = UUID.randomUUID();
        var now = java.time.LocalDateTime.now();
        var first = LocationUpdateRequest.builder().vehicleId("vehicle").deviceId("device").sequenceEpoch(epoch)
                .sequenceNumber(1L).timestamp(now.minusSeconds(1)).build();
        var second = LocationUpdateRequest.builder().vehicleId("vehicle").deviceId("device").sequenceEpoch(epoch)
                .sequenceNumber(2L).timestamp(now).build();
        when(gps.processLocationUpdate(first)).thenReturn(LocationUpdateResponse.validationError("vehicle", List.of("Conflict"), List.of()));
        var result = service.processBatchLocationUpdate(BatchLocationUpdateRequest.builder().locationUpdates(List.of(second, first)).build());
        assertEquals(2, result.getFailedUpdates());
        assertTrue(result.getResponses().get(0).getValidationErrors().get(0).contains("earlier sequence"));
        verify(gps).processLocationUpdate(first);
        verify(gps, never()).processLocationUpdate(second);
    }

    @Test
    void rejectsContradictoryPointsBeforeProcessingAnything() {
        var gps = mock(GPSProcessingService.class);
        var service = new BatchLocationDataService(gps);
        var epoch = UUID.randomUUID();
        var now = java.time.LocalDateTime.now();
        var first = LocationUpdateRequest.builder().vehicleId("vehicle").deviceId("device").sequenceEpoch(epoch)
                .sequenceNumber(1L).timestamp(now).latitude(new java.math.BigDecimal("28.0")).build();
        var conflict = LocationUpdateRequest.builder().vehicleId("vehicle").deviceId("device").sequenceEpoch(epoch)
                .sequenceNumber(1L).timestamp(now).latitude(new java.math.BigDecimal("29.0")).build();
        var result = service.processBatchLocationUpdate(BatchLocationUpdateRequest.builder()
                .locationUpdates(List.of(first, conflict)).build());
        assertEquals(0, result.getSuccessfulUpdates());
        assertEquals(2, result.getFailedUpdates());
        verifyNoInteractions(gps);
    }

    @Test
    void rejectsSequenceTimestampDisagreementBeforeProcessingAnything() {
        var gps = mock(GPSProcessingService.class);
        var service = new BatchLocationDataService(gps);
        var epoch = UUID.randomUUID();
        var now = java.time.LocalDateTime.now();
        var first = LocationUpdateRequest.builder().vehicleId("vehicle").deviceId("device").sequenceEpoch(epoch).sequenceNumber(1L).timestamp(now).build();
        var second = LocationUpdateRequest.builder().vehicleId("vehicle").deviceId("device").sequenceEpoch(epoch).sequenceNumber(2L).timestamp(now.minusSeconds(1)).build();
        var result = service.processBatchLocationUpdate(BatchLocationUpdateRequest.builder().locationUpdates(List.of(second, first)).build());
        assertEquals(2, result.getFailedUpdates());
        verifyNoInteractions(gps);
    }

    @Test
    void doesNotReorderDifferentEpochs() {
        var gps = mock(GPSProcessingService.class);
        var service = new BatchLocationDataService(gps);
        var first = LocationUpdateRequest.builder().vehicleId("vehicle").deviceId("device").sequenceEpoch(UUID.randomUUID()).sequenceNumber(2L).build();
        var second = LocationUpdateRequest.builder().vehicleId("vehicle").deviceId("device").sequenceEpoch(UUID.randomUUID()).sequenceNumber(1L).build();
        when(gps.processLocationUpdate(any())).thenAnswer(call -> LocationUpdateResponse.success(UUID.randomUUID(), "vehicle", null));
        service.processBatchLocationUpdate(BatchLocationUpdateRequest.builder().locationUpdates(List.of(first, second)).build());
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
