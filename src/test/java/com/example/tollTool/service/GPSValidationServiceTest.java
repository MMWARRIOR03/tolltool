package com.example.tollTool.service;

import com.example.tollTool.entity.LocationData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for GPSValidationService
 */
class GPSValidationServiceTest {

    private GPSValidationService gpsValidationService;
    private LocationData validLocationData;

    @BeforeEach
    void setUp() {
        gpsValidationService = new GPSValidationService();
        
        validLocationData = LocationData.builder()
                .vehicleId("TEST_VEHICLE_001")
                .latitude(BigDecimal.valueOf(28.6139))  // New Delhi
                .longitude(BigDecimal.valueOf(77.2090))
                .altitude(BigDecimal.valueOf(216.0))
                .speed(BigDecimal.valueOf(60.0))
                .heading(BigDecimal.valueOf(45.0))
                .satellites(8)
                .accuracy(BigDecimal.valueOf(5.0))
                .timestamp(LocalDateTime.now().minusMinutes(5))
                .isValid(true)
                .build();
    }

    @Test
    void testValidateLocationData_ValidData() {
        GPSValidationService.GPSValidationResult result = 
            gpsValidationService.validateLocationData(validLocationData);
        
        assertTrue(result.isValid());
        assertTrue(result.isReliable());
        assertTrue(result.getErrors().isEmpty());
        assertTrue(result.getWarnings().isEmpty());
    }

    @Test
    void testValidateLocationData_InvalidCoordinates() {
        validLocationData.setLatitude(BigDecimal.valueOf(50.0)); // Outside India
        
        GPSValidationService.GPSValidationResult result = 
            gpsValidationService.validateLocationData(validLocationData);
        
        assertFalse(result.isValid());
        assertFalse(result.getErrors().isEmpty());
        assertTrue(result.getErrors().get(0).contains("geographical bounds"));
    }

    @Test
    void testValidateLocationData_PoorAccuracy() {
        validLocationData.setAccuracy(BigDecimal.valueOf(15.0));
        
        GPSValidationService.GPSValidationResult result = 
            gpsValidationService.validateLocationData(validLocationData);
        
        assertTrue(result.isValid()); // Still valid but not reliable
        assertFalse(result.isReliable());
        assertFalse(result.getWarnings().isEmpty());
        assertTrue(result.getWarnings().get(0).contains("accuracy"));
    }

    @Test
    void testValidateLocationData_AnomalousSpeed() {
        validLocationData.setSpeed(BigDecimal.valueOf(350.0));
        
        GPSValidationService.GPSValidationResult result = 
            gpsValidationService.validateLocationData(validLocationData);
        
        assertFalse(result.isValid());
        assertFalse(result.getErrors().isEmpty());
        assertTrue(result.getErrors().get(0).contains("Speed exceeds"));
    }

    @Test
    void testIsValidCoordinates() {
        assertTrue(gpsValidationService.isValidCoordinates(
            BigDecimal.valueOf(28.6139), BigDecimal.valueOf(77.2090)));
        
        assertFalse(gpsValidationService.isValidCoordinates(
            BigDecimal.valueOf(50.0), BigDecimal.valueOf(77.2090)));
        
        assertFalse(gpsValidationService.isValidCoordinates(null, BigDecimal.valueOf(77.2090)));
    }

    @Test
    void testIsValidTimestamp() {
        assertTrue(gpsValidationService.isValidTimestamp(LocalDateTime.now().minusMinutes(5)));
        assertFalse(gpsValidationService.isValidTimestamp(LocalDateTime.now().plusHours(1)));
        assertFalse(gpsValidationService.isValidTimestamp(null));
    }

    @Test
    void testHasAcceptableAccuracy() {
        assertTrue(gpsValidationService.hasAcceptableAccuracy(validLocationData));
        
        validLocationData.setAccuracy(BigDecimal.valueOf(15.0));
        assertFalse(gpsValidationService.hasAcceptableAccuracy(validLocationData));
    }

    @Test
    void testHasSufficientSatellites() {
        assertTrue(gpsValidationService.hasSufficientSatellites(validLocationData));
        
        validLocationData.setSatellites(3);
        assertFalse(gpsValidationService.hasSufficientSatellites(validLocationData));
    }

    @Test
    void testDetectTeleportation() {
        LocationData previousLocation = LocationData.builder()
                .latitude(BigDecimal.valueOf(19.0760))  // Mumbai
                .longitude(BigDecimal.valueOf(72.8777))
                .timestamp(LocalDateTime.now().minusHours(1))
                .build();

        validLocationData.setTimestamp(LocalDateTime.now());
        
        assertTrue(gpsValidationService.detectTeleportation(previousLocation, validLocationData));
        assertFalse(gpsValidationService.detectTeleportation(null, validLocationData));
    }

    @Test
    void testCalculateDataQualityScore() {
        double score = gpsValidationService.calculateDataQualityScore(validLocationData);
        assertTrue(score > 0.8); // Should be high quality
        
        validLocationData.setAccuracy(BigDecimal.valueOf(50.0));
        validLocationData.setSatellites(3);
        
        double lowScore = gpsValidationService.calculateDataQualityScore(validLocationData);
        assertTrue(lowScore < score); // Should be lower quality
    }

    @Test
    void testMeetsMinimumRequirements() {
        assertTrue(gpsValidationService.meetsMinimumRequirements(validLocationData));
        
        validLocationData.setLatitude(BigDecimal.valueOf(50.0)); // Outside India
        assertFalse(gpsValidationService.meetsMinimumRequirements(validLocationData));
    }

    @Test
    void testFilterValidLocationData() {
        LocationData invalidLocation = LocationData.builder()
                .vehicleId("TEST_VEHICLE_002")
                .latitude(BigDecimal.valueOf(50.0)) // Outside India
                .longitude(BigDecimal.valueOf(77.2090))
                .timestamp(LocalDateTime.now())
                .isValid(true)
                .build();

        List<LocationData> locationSequence = Arrays.asList(validLocationData, invalidLocation);
        List<LocationData> filtered = gpsValidationService.filterValidLocationData(locationSequence);
        
        assertEquals(1, filtered.size());
        assertEquals(validLocationData.getVehicleId(), filtered.get(0).getVehicleId());
    }

    @Test
    void testCalculateAverageDataQuality() {
        LocationData goodLocation = LocationData.builder()
                .vehicleId("TEST_VEHICLE_002")
                .latitude(BigDecimal.valueOf(28.7041))
                .longitude(BigDecimal.valueOf(77.2025))
                .satellites(10)
                .accuracy(BigDecimal.valueOf(3.0))
                .speed(BigDecimal.valueOf(50.0))
                .timestamp(LocalDateTime.now().minusMinutes(10))
                .isValid(true)
                .build();

        List<LocationData> locationSequence = Arrays.asList(validLocationData, goodLocation);
        double avgQuality = gpsValidationService.calculateAverageDataQuality(locationSequence);
        
        assertTrue(avgQuality > 0.8);
        
        // Test with empty list
        assertEquals(0.0, gpsValidationService.calculateAverageDataQuality(Arrays.asList()));
    }
}