package com.example.tollTool.service;

import com.example.tollTool.entity.LocationData;
import com.example.tollTool.repository.LocationDataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HistoricalGpsValidationServiceTest {
    @Mock GPSValidationService gps;
    @Mock FraudDetectionService fraud;
    @Mock LocationDataRepository locations;
    HistoricalGpsValidationService validation;
    List<LocationData> points;

    @BeforeEach void setUp() {
        validation = new HistoricalGpsValidationService(gps, fraud, locations);
        ReflectionTestUtils.setField(validation, "duplicateThreshold", 10);
        var time = LocalDateTime.now().minusHours(1);
        points = List.of(point(time), point(time.plusMinutes(1)), point(time.plusMinutes(2)));
    }

    @Test void checksHistoricalNeighboursAndBoundsCoordinateSearchAtObservationTime() {
        var result = new GPSValidationService.GPSValidationResult();
        result.setReliable(true);
        when(gps.validateLocationData(points.get(1))).thenReturn(result);
        validation.validate(points, 1);
        verify(gps).detectTeleportation(points.get(0), points.get(1));
        verify(gps).detectTeleportation(points.get(1), points.get(2));
        verify(locations).countHistoricalCoordinateDuplicates(eq("V"), any(), any(),
                eq(points.get(1).getTimestamp().minusMinutes(5)), eq(points.get(1).getTimestamp()));
    }

    @Test void rejectsImpossibleMovementIntoOrOutOfReplacement() {
        var result = new GPSValidationService.GPSValidationResult();
        result.setReliable(true);
        when(gps.validateLocationData(points.get(1))).thenReturn(result);
        when(gps.detectTeleportation(any(), any())).thenAnswer(call -> call.getArgument(0) == points.get(1));
        assertThrows(IllegalStateException.class, () -> validation.validate(points, 1));
    }

    @Test void rejectsMissingOrAmbiguousSurroundingEvidence() {
        assertThrows(IllegalStateException.class, () -> validation.validate(points, 0));
        points.get(2).setTimestamp(points.get(1).getTimestamp());
        assertThrows(IllegalStateException.class, () -> validation.validate(points, 1));
    }

    private LocationData point(LocalDateTime time) {
        return LocationData.builder().vehicleId("V").timestamp(time).latitude(new BigDecimal("28"))
                .longitude(new BigDecimal("77")).isValid(true).accuracy(BigDecimal.ONE).satellites(8).build();
    }
}
