package com.example.tollTool.service;

import com.example.tollTool.dto.FraudAnalysisResult;
import com.example.tollTool.entity.*;
import com.example.tollTool.repository.FraudAlertRepository;
import com.example.tollTool.repository.LocationDataRepository;
import com.example.tollTool.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for FraudDetectionService
 */
@ExtendWith(MockitoExtension.class)
class FraudDetectionServiceTest {

    @Mock
    private FraudAlertRepository fraudAlertRepository;

    @Mock
    private LocationDataRepository locationDataRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private FraudEventPublisher fraudEventPublisher;

    @InjectMocks
    private FraudDetectionService fraudDetectionService;

    private LocationData validLocationData;
    private LocationData speedAnomalyLocationData;
    private LocationData teleportationLocationData;
    private Vehicle testVehicle;

    @BeforeEach
    void setUp() {
        // Set configuration values using reflection
        ReflectionTestUtils.setField(fraudDetectionService, "maxHighwaySpeedKmh", 200.0);
        ReflectionTestUtils.setField(fraudDetectionService, "maxCitySpeedKmh", 80.0);
        ReflectionTestUtils.setField(fraudDetectionService, "teleportationThresholdKm", 50.0);
        ReflectionTestUtils.setField(fraudDetectionService, "duplicateCoordinateThreshold", 10);
        ReflectionTestUtils.setField(fraudDetectionService, "analysisWindowHours", 24);
        ReflectionTestUtils.setField(fraudDetectionService, "minReportingIntervalSeconds", 5);
        ReflectionTestUtils.setField(fraudDetectionService, "maxReportingIntervalSeconds", 300);

        // Create test data
        validLocationData = LocationData.builder()
            .vehicleId("TEST001")
            .latitude(BigDecimal.valueOf(28.6139))
            .longitude(BigDecimal.valueOf(77.2090))
            .speed(BigDecimal.valueOf(60.0))
            .accuracy(BigDecimal.valueOf(5.0))
            .satellites(8)
            .timestamp(LocalDateTime.now())
            .isValid(true)
            .build();

        speedAnomalyLocationData = LocationData.builder()
            .vehicleId("TEST002")
            .latitude(BigDecimal.valueOf(28.6139))
            .longitude(BigDecimal.valueOf(77.2090))
            .speed(BigDecimal.valueOf(250.0)) // Exceeds max speed
            .accuracy(BigDecimal.valueOf(5.0))
            .satellites(8)
            .timestamp(LocalDateTime.now())
            .isValid(true)
            .build();

        teleportationLocationData = LocationData.builder()
            .vehicleId("TEST003")
            .latitude(BigDecimal.valueOf(19.0760)) // Mumbai coordinates
            .longitude(BigDecimal.valueOf(72.8777))
            .speed(BigDecimal.valueOf(60.0))
            .accuracy(BigDecimal.valueOf(5.0))
            .satellites(8)
            .timestamp(LocalDateTime.now())
            .isValid(true)
            .build();

        testVehicle = Vehicle.builder()
            .vehicleId("TEST001")
            .registrationNumber("DL01AB1234")
            .vehicleType(VehicleType.CAR)
            .ownerId("OWNER001")
            .status(VehicleStatus.ACTIVE)
            .build();
    }

    @Test
    void testAnalyzeLocationData_ValidData_NoFraudDetected() {
        // Arrange
        when(locationDataRepository.findByVehicleIdOrderByTimestampDesc(eq("TEST001"), any(PageRequest.class)))
            .thenReturn(new PageImpl<>(Collections.emptyList()));
        when(locationDataRepository.findByLatitudeAndLongitudeAndTimestampAfter(any(), any(), any()))
            .thenReturn(Collections.emptyList());

        // Act
        FraudAnalysisResult result = fraudDetectionService.analyzeLocationData(validLocationData);

        // Assert
        assertFalse(result.isFraudDetected());
        assertTrue(result.getDetectedFraudTypes().isEmpty());
        assertEquals(1, result.getSeverityScore());
        verify(fraudAlertRepository, never()).save(any(FraudAlert.class));
    }

    @Test
    void testAnalyzeLocationData_SpeedAnomaly_FraudDetected() {
        // Arrange
        when(locationDataRepository.findByVehicleIdOrderByTimestampDesc(eq("TEST002"), any(PageRequest.class)))
            .thenReturn(new PageImpl<>(Collections.emptyList()));
        when(locationDataRepository.findByLatitudeAndLongitudeAndTimestampAfter(any(), any(), any()))
            .thenReturn(Collections.emptyList());

        // Act
        FraudAnalysisResult result = fraudDetectionService.analyzeLocationData(speedAnomalyLocationData);

        // Assert
        assertTrue(result.isFraudDetected());
        assertTrue(result.getDetectedFraudTypes().contains(FraudType.SPEED_ANOMALY));
        assertEquals(8, result.getSeverityScore());
        assertTrue(result.getAnalysisDetails().containsKey(FraudType.SPEED_ANOMALY));
        verify(fraudAlertRepository, times(1)).save(any(FraudAlert.class));
    }

    @Test
    void testAnalyzeLocationData_Teleportation_FraudDetected() {
        // Arrange
        LocationData previousLocation = LocationData.builder()
            .vehicleId("TEST003")
            .latitude(BigDecimal.valueOf(28.6139)) // Delhi coordinates
            .longitude(BigDecimal.valueOf(77.2090))
            .speed(BigDecimal.valueOf(60.0))
            .timestamp(LocalDateTime.now().minusMinutes(10)) // 10 minutes ago
            .isValid(true)
            .build();

        when(locationDataRepository.findByVehicleIdOrderByTimestampDesc(eq("TEST003"), any(PageRequest.class)))
            .thenReturn(new PageImpl<>(Arrays.asList(previousLocation)));
        when(locationDataRepository.findByLatitudeAndLongitudeAndTimestampAfter(any(), any(), any()))
            .thenReturn(Collections.emptyList());

        // Act
        FraudAnalysisResult result = fraudDetectionService.analyzeLocationData(teleportationLocationData);

        // Assert
        assertTrue(result.isFraudDetected());
        assertTrue(result.getDetectedFraudTypes().contains(FraudType.TELEPORTATION));
        assertEquals(9, result.getSeverityScore());
        assertTrue(result.getAnalysisDetails().containsKey(FraudType.TELEPORTATION));
        verify(fraudAlertRepository, times(1)).save(any(FraudAlert.class));
    }

    @Test
    void testAnalyzeLocationData_CoordinateDuplication_FraudDetected() {
        // Arrange
        List<LocationData> duplicateLocations = Arrays.asList(
            LocationData.builder().vehicleId("OTHER001").build(),
            LocationData.builder().vehicleId("OTHER002").build(),
            LocationData.builder().vehicleId("OTHER003").build(),
            LocationData.builder().vehicleId("OTHER004").build(),
            LocationData.builder().vehicleId("OTHER005").build(),
            LocationData.builder().vehicleId("OTHER006").build(),
            LocationData.builder().vehicleId("OTHER007").build(),
            LocationData.builder().vehicleId("OTHER008").build(),
            LocationData.builder().vehicleId("OTHER009").build(),
            LocationData.builder().vehicleId("OTHER010").build()
        );

        when(locationDataRepository.findByVehicleIdOrderByTimestampDesc(eq("TEST001"), any(PageRequest.class)))
            .thenReturn(new PageImpl<>(Collections.emptyList()));
        when(locationDataRepository.findByLatitudeAndLongitudeAndTimestampAfter(any(), any(), any()))
            .thenReturn(duplicateLocations);

        // Act
        FraudAnalysisResult result = fraudDetectionService.analyzeLocationData(validLocationData);

        // Assert
        assertTrue(result.isFraudDetected());
        assertTrue(result.getDetectedFraudTypes().contains(FraudType.COORDINATE_DUPLICATION));
        assertEquals(7, result.getSeverityScore());
        verify(fraudAlertRepository, times(1)).save(any(FraudAlert.class));
    }

    @Test
    void testDetectSpeedAnomaly_ValidSpeed_ReturnsFalse() {
        // Act
        boolean result = fraudDetectionService.detectSpeedAnomaly(validLocationData);

        // Assert
        assertFalse(result);
    }

    @Test
    void testDetectSpeedAnomaly_ExcessiveSpeed_ReturnsTrue() {
        // Act
        boolean result = fraudDetectionService.detectSpeedAnomaly(speedAnomalyLocationData);

        // Assert
        assertTrue(result);
    }

    @Test
    void testDetectSpeedAnomaly_NullSpeed_ReturnsFalse() {
        // Arrange
        LocationData nullSpeedData = LocationData.builder()
            .vehicleId("TEST001")
            .speed(null)
            .build();

        // Act
        boolean result = fraudDetectionService.detectSpeedAnomaly(nullSpeedData);

        // Assert
        assertFalse(result);
    }

    @Test
    void testDetectTeleportation_ValidMovement_ReturnsFalse() {
        // Arrange
        LocationData previous = LocationData.builder()
            .vehicleId("TEST001")
            .latitude(BigDecimal.valueOf(28.6139))
            .longitude(BigDecimal.valueOf(77.2090))
            .timestamp(LocalDateTime.now().minusHours(1))
            .build();

        LocationData current = LocationData.builder()
            .vehicleId("TEST001")
            .latitude(BigDecimal.valueOf(28.6200)) // Small movement
            .longitude(BigDecimal.valueOf(77.2150))
            .timestamp(LocalDateTime.now())
            .build();

        // Act
        boolean result = fraudDetectionService.detectTeleportation(previous, current);

        // Assert
        assertFalse(result);
    }

    @Test
    void testDetectTeleportation_ImpossibleMovement_ReturnsTrue() {
        // Arrange
        LocationData previous = LocationData.builder()
            .vehicleId("TEST001")
            .latitude(BigDecimal.valueOf(28.6139)) // Delhi
            .longitude(BigDecimal.valueOf(77.2090))
            .timestamp(LocalDateTime.now().minusMinutes(5)) // 5 minutes ago
            .build();

        LocationData current = LocationData.builder()
            .vehicleId("TEST001")
            .latitude(BigDecimal.valueOf(19.0760)) // Mumbai
            .longitude(BigDecimal.valueOf(72.8777))
            .timestamp(LocalDateTime.now())
            .build();

        // Act
        boolean result = fraudDetectionService.detectTeleportation(previous, current);

        // Assert
        assertTrue(result);
    }

    @Test
    void testDetectInvalidCoordinates_ValidCoordinates_ReturnsFalse() {
        // Act
        boolean result = fraudDetectionService.detectInvalidCoordinates(validLocationData);

        // Assert
        assertFalse(result);
    }

    @Test
    void testDetectInvalidCoordinates_OutOfBounds_ReturnsTrue() {
        // Arrange
        LocationData invalidData = LocationData.builder()
            .vehicleId("TEST001")
            .latitude(BigDecimal.valueOf(50.0)) // Outside India bounds
            .longitude(BigDecimal.valueOf(100.0))
            .build();

        // Act
        boolean result = fraudDetectionService.detectInvalidCoordinates(invalidData);

        // Assert
        assertTrue(result);
    }

    @Test
    void testFlagSuspiciousVehicle_GPSSpoofing_SuspendsVehicle() {
        // Arrange
        when(vehicleRepository.findById("TEST001")).thenReturn(Optional.of(testVehicle));

        // Act
        fraudDetectionService.flagSuspiciousVehicle("TEST001", FraudType.GPS_SPOOFING);

        // Assert
        assertEquals(VehicleStatus.SUSPENDED, testVehicle.getStatus());
        verify(vehicleRepository, times(1)).save(testVehicle);
        verify(fraudAlertRepository, times(1)).save(any(FraudAlert.class));
    }

    @Test
    void testFlagSuspiciousVehicle_MinorFraud_DoesNotSuspendVehicle() {
        // Arrange
        when(vehicleRepository.findById("TEST001")).thenReturn(Optional.of(testVehicle));

        // Act
        fraudDetectionService.flagSuspiciousVehicle("TEST001", FraudType.REPORTING_ANOMALY);

        // Assert
        assertEquals(VehicleStatus.ACTIVE, testVehicle.getStatus());
        verify(vehicleRepository, never()).save(testVehicle);
        verify(fraudAlertRepository, times(1)).save(any(FraudAlert.class));
    }

    @Test
    void testFlagSuspiciousVehicle_VehicleNotFound_CreatesAlertOnly() {
        // Arrange
        when(vehicleRepository.findById("NONEXISTENT")).thenReturn(Optional.empty());

        // Act
        fraudDetectionService.flagSuspiciousVehicle("NONEXISTENT", FraudType.GPS_SPOOFING);

        // Assert
        verify(vehicleRepository, never()).save(any(Vehicle.class));
        verify(fraudAlertRepository, times(1)).save(any(FraudAlert.class));
    }
}