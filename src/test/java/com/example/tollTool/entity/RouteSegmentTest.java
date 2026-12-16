package com.example.tollTool.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for RouteSegment entity
 */
class RouteSegmentTest {

    private RouteSegment routeSegment;
    private GeometryFactory geometryFactory;
    private Point entryPoint;
    private Point exitPoint;
    private LocalDateTime entryTime;
    private LocalDateTime exitTime;

    @BeforeEach
    void setUp() {
        geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);
        entryPoint = geometryFactory.createPoint(new Coordinate(77.0, 28.0));
        exitPoint = geometryFactory.createPoint(new Coordinate(77.1, 28.1));
        entryTime = LocalDateTime.of(2024, 1, 15, 10, 0, 0);
        exitTime = LocalDateTime.of(2024, 1, 15, 10, 30, 0);

        routeSegment = RouteSegment.builder()
            .vehicleId("TEST001")
            .tollZoneId(UUID.randomUUID())
            .entryPoint(entryPoint)
            .entryTime(entryTime)
            .status(SegmentStatus.ACTIVE)
            .gpsPointsCount(25)
            .build();
    }

    @Test
    void testGetJourneyDuration_CompletedSegment_ReturnsCorrectDuration() {
        routeSegment.setExitTime(exitTime);
        
        Duration duration = routeSegment.getJourneyDuration();
        
        assertNotNull(duration);
        assertEquals(30, duration.toMinutes());
    }

    @Test
    void testGetJourneyDuration_ActiveSegment_ReturnsNull() {
        Duration duration = routeSegment.getJourneyDuration();
        
        assertNull(duration);
    }

    @Test
    void testGetJourneyDurationHours_CompletedSegment_ReturnsCorrectHours() {
        routeSegment.setExitTime(exitTime);
        
        Double durationHours = routeSegment.getJourneyDurationHours();
        
        assertNotNull(durationHours);
        assertEquals(0.5, durationHours, 0.001);
    }

    @Test
    void testIsActive_ActiveSegment_ReturnsTrue() {
        assertTrue(routeSegment.isActive());
    }

    @Test
    void testIsActive_CompletedSegment_ReturnsFalse() {
        routeSegment.setStatus(SegmentStatus.COMPLETED);
        routeSegment.setExitTime(exitTime);
        
        assertFalse(routeSegment.isActive());
    }

    @Test
    void testIsCompleted_CompletedSegment_ReturnsTrue() {
        routeSegment.setStatus(SegmentStatus.COMPLETED);
        routeSegment.setExitTime(exitTime);
        
        assertTrue(routeSegment.isCompleted());
    }

    @Test
    void validatedSegmentWithExitIsCompleted() {
        routeSegment.setStatus(SegmentStatus.VALIDATED);
        routeSegment.setExitTime(exitTime);
        assertTrue(routeSegment.isCompleted());
        routeSegment.setExitTime(null);
        assertFalse(routeSegment.isCompleted());
    }

    @Test
    void testIsCompleted_ActiveSegment_ReturnsFalse() {
        assertFalse(routeSegment.isCompleted());
    }

    @Test
    void testCompleteSegment_ValidData_UpdatesSegmentCorrectly() {
        routeSegment.completeSegment(exitPoint, exitTime);
        
        assertEquals(exitPoint, routeSegment.getExitPoint());
        assertEquals(exitTime, routeSegment.getExitTime());
        assertEquals(SegmentStatus.COMPLETED, routeSegment.getStatus());
        assertNotNull(routeSegment.getDistanceKm());
        assertTrue(routeSegment.getDistanceKm().compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    void testCalculateDistanceKm_ValidPoints_ReturnsPositiveDistance() {
        routeSegment.setExitPoint(exitPoint);
        
        double distance = routeSegment.calculateDistanceKm();
        
        assertTrue(distance > 0);
        // Distance between (77.0, 28.0) and (77.1, 28.1) should be approximately 15.7 km
        assertTrue(distance > 10 && distance < 20);
    }

    @Test
    void testCalculateDistanceKm_MissingExitPoint_ReturnsZero() {
        double distance = routeSegment.calculateDistanceKm();
        
        assertEquals(0.0, distance);
    }

    @Test
    void testCalculateRouteDistanceKm_NoRoutePath_ReturnsStraightLineDistance() {
        routeSegment.setExitPoint(exitPoint);
        
        double routeDistance = routeSegment.calculateRouteDistanceKm();
        double straightDistance = routeSegment.calculateDistanceKm();
        
        assertEquals(straightDistance, routeDistance, 0.001);
    }

    @Test
    void testHasFraudIndicators_WithFraudFlags_ReturnsTrue() {
        routeSegment.setFraudFlags("SPEED_ANOMALY,GPS_SPOOFING");
        
        assertTrue(routeSegment.hasFraudIndicators());
    }

    @Test
    void testHasFraudIndicators_WithHighAverageSpeed_ReturnsTrue() {
        routeSegment.setAverageSpeed(BigDecimal.valueOf(250.0));
        
        assertTrue(routeSegment.hasFraudIndicators());
    }

    @Test
    void testHasFraudIndicators_WithHighMaxSpeed_ReturnsTrue() {
        routeSegment.setMaxSpeed(BigDecimal.valueOf(300.0));
        
        assertTrue(routeSegment.hasFraudIndicators());
    }

    @Test
    void testHasFraudIndicators_WithTeleportation_ReturnsTrue() {
        routeSegment.setExitTime(entryTime.plusSeconds(30)); // 30 seconds
        routeSegment.setDistanceKm(BigDecimal.valueOf(5.0)); // 5 km in 30 seconds
        
        assertTrue(routeSegment.hasFraudIndicators());
    }

    @Test
    void testHasFraudIndicators_NormalSegment_ReturnsFalse() {
        routeSegment.setAverageSpeed(BigDecimal.valueOf(80.0));
        routeSegment.setMaxSpeed(BigDecimal.valueOf(100.0));
        routeSegment.setExitTime(exitTime);
        routeSegment.setDistanceKm(BigDecimal.valueOf(40.0));
        
        assertFalse(routeSegment.hasFraudIndicators());
    }

    @Test
    void testAddFraudFlag_NewFlag_AddsFlag() {
        routeSegment.addFraudFlag("SPEED_ANOMALY");
        
        assertEquals("SPEED_ANOMALY", routeSegment.getFraudFlags());
    }

    @Test
    void testAddFraudFlag_AdditionalFlag_AppendsFlag() {
        routeSegment.setFraudFlags("SPEED_ANOMALY");
        routeSegment.addFraudFlag("GPS_SPOOFING");
        
        assertEquals("SPEED_ANOMALY,GPS_SPOOFING", routeSegment.getFraudFlags());
    }

    @Test
    void testClearFraudFlags_RemovesAllFlags() {
        routeSegment.setFraudFlags("SPEED_ANOMALY,GPS_SPOOFING");
        
        routeSegment.clearFraudFlags();
        
        assertNull(routeSegment.getFraudFlags());
    }

    @Test
    void testHasGoodDataQuality_HighQualityScore_ReturnsTrue() {
        routeSegment.setDataQualityScore(BigDecimal.valueOf(0.9));
        
        assertTrue(routeSegment.hasGoodDataQuality());
    }

    @Test
    void testHasGoodDataQuality_LowQualityScore_ReturnsFalse() {
        routeSegment.setDataQualityScore(BigDecimal.valueOf(0.7));
        
        assertFalse(routeSegment.hasGoodDataQuality());
    }

    @Test
    void testCalculateDataQualityScore_SufficientGpsPoints_HighScore() {
        routeSegment.setGpsPointsCount(20);
        routeSegment.setExitTime(entryTime.plusHours(1)); // 1 hour journey
        routeSegment.setAverageSpeed(BigDecimal.valueOf(80.0));
        routeSegment.setMaxSpeed(BigDecimal.valueOf(100.0));
        routeSegment.setMinSpeed(BigDecimal.valueOf(60.0));
        
        routeSegment.calculateDataQualityScore();
        
        assertTrue(routeSegment.getDataQualityScore().compareTo(BigDecimal.valueOf(0.8)) >= 0);
    }

    @Test
    void testCalculateDataQualityScore_InsufficientGpsPoints_LowerScore() {
        routeSegment.setGpsPointsCount(3);
        routeSegment.setExitTime(entryTime.plusHours(1));
        
        routeSegment.calculateDataQualityScore();
        
        assertTrue(routeSegment.getDataQualityScore().compareTo(BigDecimal.valueOf(0.7)) <= 0);
    }

    @Test
    void testCalculateDataQualityScore_VeryShortJourney_LowerScore() {
        routeSegment.setGpsPointsCount(20);
        routeSegment.setExitTime(entryTime.plusSeconds(30)); // 30 seconds
        
        routeSegment.calculateDataQualityScore();
        
        assertTrue(routeSegment.getDataQualityScore().compareTo(BigDecimal.valueOf(0.7)) <= 0);
    }

    @Test
    void testGetSegmentInfo_ReturnsFormattedString() {
        routeSegment.setSegmentId(UUID.randomUUID());
        routeSegment.setDistanceKm(BigDecimal.valueOf(15.5));
        routeSegment.setExitTime(exitTime);
        
        String info = routeSegment.getSegmentInfo();
        
        assertNotNull(info);
        assertTrue(info.contains("TEST001"));
        assertTrue(info.contains("15.50"));
        assertTrue(info.contains("30.0"));
    }

    @Test
    void testCancel_UpdatesStatusToCancelled() {
        routeSegment.cancel();
        
        assertEquals(SegmentStatus.CANCELLED, routeSegment.getStatus());
    }

    @Test
    void testMarkAsError_UpdatesStatusToError() {
        routeSegment.markAsError();
        
        assertEquals(SegmentStatus.ERROR, routeSegment.getStatus());
    }

    @Test
    void testGetEntryCoordinatesString_ValidEntryPoint_ReturnsFormattedString() {
        String coordinates = routeSegment.getEntryCoordinatesString();
        
        assertEquals("28.000000, 77.000000", coordinates);
    }

    @Test
    void testGetExitCoordinatesString_NoExitPoint_ReturnsNA() {
        String coordinates = routeSegment.getExitCoordinatesString();
        
        assertEquals("N/A", coordinates);
    }

    @Test
    void testGetExitCoordinatesString_ValidExitPoint_ReturnsFormattedString() {
        routeSegment.setExitPoint(exitPoint);
        
        String coordinates = routeSegment.getExitCoordinatesString();
        
        assertEquals("28.100000, 77.100000", coordinates);
    }
}
