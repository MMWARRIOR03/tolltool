package com.example.tollTool.entity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Point;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for LocationData entity
 */
class LocationDataTest {

    private LocationData locationData;

    @BeforeEach
    void setUp() {
        locationData = LocationData.builder()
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
    void testHasAcceptableAccuracy() {
        assertTrue(locationData.hasAcceptableAccuracy());
        
        locationData.setAccuracy(BigDecimal.valueOf(15.0));
        assertFalse(locationData.hasAcceptableAccuracy());
    }

    @Test
    void testHasSufficientSatellites() {
        assertTrue(locationData.hasSufficientSatellites());
        
        locationData.setSatellites(3);
        assertFalse(locationData.hasSufficientSatellites());
    }

    @Test
    void testIsReliable() {
        assertTrue(locationData.isReliable());
        
        locationData.setAccuracy(BigDecimal.valueOf(15.0));
        assertFalse(locationData.isReliable());
    }

    @Test
    void testIsStationary() {
        assertFalse(locationData.isStationary());
        
        locationData.setSpeed(BigDecimal.valueOf(0.5));
        assertTrue(locationData.isStationary());
    }

    @Test
    void testHasAnomalousSpeed() {
        assertFalse(locationData.hasAnomalousSpeed());
        
        locationData.setSpeed(BigDecimal.valueOf(250.0));
        assertTrue(locationData.hasAnomalousSpeed());
    }

    @Test
    void testGetCoordinatesString() {
        String coordinates = locationData.getCoordinatesString();
        assertEquals("28.613900, 77.209000", coordinates);
    }

    @Test
    void testCalculateDistanceKm() {
        LocationData otherLocation = LocationData.builder()
                .latitude(BigDecimal.valueOf(28.7041))  // Red Fort, Delhi
                .longitude(BigDecimal.valueOf(77.2025))
                .build();

        double distance = locationData.calculateDistanceKm(otherLocation);
        assertTrue(distance > 0);
        assertTrue(distance < 20); // Should be less than 20km within Delhi
    }

    @Test
    void testDetectTeleportation() {
        LocationData previousLocation = LocationData.builder()
                .latitude(BigDecimal.valueOf(19.0760))  // Mumbai
                .longitude(BigDecimal.valueOf(72.8777))
                .timestamp(LocalDateTime.now().minusHours(1))
                .build();

        locationData.setTimestamp(LocalDateTime.now());
        
        // Should detect teleportation from Mumbai to Delhi in 1 hour
        assertTrue(locationData.detectTeleportation(previousLocation, 200.0));
        
        // Should not detect teleportation with higher speed limit
        assertFalse(locationData.detectTeleportation(previousLocation, 2000.0));
    }

    @Test
    void testValidateAndSetValidity() {
        locationData.validateAndSetValidity();
        assertTrue(locationData.getIsValid());
        
        // Test with invalid coordinates
        locationData.setLatitude(BigDecimal.valueOf(50.0)); // Outside India
        locationData.validateAndSetValidity();
        assertFalse(locationData.getIsValid());
    }

    @Test
    void testToPoint() {
        Point point = locationData.toPoint();
        assertNotNull(point);
        assertEquals(77.2090, point.getX(), 0.0001);
        assertEquals(28.6139, point.getY(), 0.0001);
        assertEquals(4326, point.getSRID()); // WGS84 coordinate system
    }

    @Test
    void testToPointWithNullCoordinates() {
        locationData.setLatitude(null);
        Point point = locationData.toPoint();
        assertNull(point);
    }
}