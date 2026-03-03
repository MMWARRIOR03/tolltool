package com.example.tollTool.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for TollZone entity
 */
class TollZoneTest {

    private TollZone tollZone;
    private GeometryFactory geometryFactory;
    private Polygon testPolygon;

    @BeforeEach
    void setUp() {
        geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);
        
        // Create a simple rectangular polygon for testing
        Coordinate[] coordinates = {
            new Coordinate(77.0, 28.0),  // Bottom-left
            new Coordinate(77.1, 28.0),  // Bottom-right
            new Coordinate(77.1, 28.1),  // Top-right
            new Coordinate(77.0, 28.1),  // Top-left
            new Coordinate(77.0, 28.0)   // Close the polygon
        };
        testPolygon = geometryFactory.createPolygon(coordinates);

        tollZone = TollZone.builder()
            .zoneName("Test Zone")
            .zoneCode("TZ001")
            .description("Test toll zone for unit testing")
            .geofence(testPolygon)
            .baseRate(BigDecimal.valueOf(5.50))
            .roadType(RoadType.HIGHWAY)
            .maxSpeedLimit(100)
            .isActive(true)
            .priority(5)
            .build();
    }

    @Test
    void testContainsPoint_PointInside_ReturnsTrue() {
        Point insidePoint = geometryFactory.createPoint(new Coordinate(77.05, 28.05));
        
        assertTrue(tollZone.containsPoint(insidePoint));
    }

    @Test
    void testContainsPoint_PointOutside_ReturnsFalse() {
        Point outsidePoint = geometryFactory.createPoint(new Coordinate(77.2, 28.2));
        
        assertFalse(tollZone.containsPoint(outsidePoint));
    }

    @Test
    void testContainsCoordinates_CoordinatesInside_ReturnsTrue() {
        assertTrue(tollZone.containsCoordinates(28.05, 77.05));
    }

    @Test
    void testContainsCoordinates_CoordinatesOutside_ReturnsFalse() {
        assertFalse(tollZone.containsCoordinates(28.2, 77.2));
    }

    @Test
    void testContainsPoint_InactiveZone_ReturnsFalse() {
        tollZone.setIsActive(false);
        Point insidePoint = geometryFactory.createPoint(new Coordinate(77.05, 28.05));
        
        assertFalse(tollZone.containsPoint(insidePoint));
    }

    @Test
    void testGetAreaSquareKm_ValidPolygon_ReturnsPositiveArea() {
        double area = tollZone.getAreaSquareKm();
        
        assertTrue(area > 0);
        // The test polygon should have an area of approximately 0.01 * 0.01 * (111.32)^2 square km
        assertTrue(area > 100); // Should be around 123 square km
    }

    @Test
    void testGetCentroid_ValidPolygon_ReturnsCentroidPoint() {
        Point centroid = tollZone.getCentroid();
        
        assertNotNull(centroid);
        assertEquals(77.05, centroid.getX(), 0.001);
        assertEquals(28.05, centroid.getY(), 0.001);
    }

    @Test
    void testOverlapsWith_OverlappingZones_ReturnsTrue() {
        // Create an overlapping polygon
        Coordinate[] overlappingCoordinates = {
            new Coordinate(77.05, 28.05),  // Overlaps with original
            new Coordinate(77.15, 28.05),
            new Coordinate(77.15, 28.15),
            new Coordinate(77.05, 28.15),
            new Coordinate(77.05, 28.05)
        };
        Polygon overlappingPolygon = geometryFactory.createPolygon(overlappingCoordinates);
        
        TollZone overlappingZone = TollZone.builder()
            .zoneName("Overlapping Zone")
            .geofence(overlappingPolygon)
            .baseRate(BigDecimal.valueOf(6.00))
            .roadType(RoadType.EXPRESSWAY)
            .isActive(true)
            .build();

        assertTrue(tollZone.overlapsWith(overlappingZone));
    }

    @Test
    void testOverlapsWith_NonOverlappingZones_ReturnsFalse() {
        // Create a non-overlapping polygon
        Coordinate[] nonOverlappingCoordinates = {
            new Coordinate(77.2, 28.2),
            new Coordinate(77.3, 28.2),
            new Coordinate(77.3, 28.3),
            new Coordinate(77.2, 28.3),
            new Coordinate(77.2, 28.2)
        };
        Polygon nonOverlappingPolygon = geometryFactory.createPolygon(nonOverlappingCoordinates);
        
        TollZone nonOverlappingZone = TollZone.builder()
            .zoneName("Non-overlapping Zone")
            .geofence(nonOverlappingPolygon)
            .baseRate(BigDecimal.valueOf(6.00))
            .roadType(RoadType.EXPRESSWAY)
            .isActive(true)
            .build();

        assertFalse(tollZone.overlapsWith(nonOverlappingZone));
    }

    @Test
    void testDistanceToPoint_PointInsideZone_ReturnsZero() {
        Point insidePoint = geometryFactory.createPoint(new Coordinate(77.05, 28.05));
        
        double distance = tollZone.distanceToPoint(insidePoint);
        
        assertEquals(0.0, distance, 0.001);
    }

    @Test
    void testDistanceToPoint_PointOutsideZone_ReturnsPositiveDistance() {
        Point outsidePoint = geometryFactory.createPoint(new Coordinate(77.2, 28.2));
        
        double distance = tollZone.distanceToPoint(outsidePoint);
        
        assertTrue(distance > 0);
    }

    @Test
    void testActivateDeactivate() {
        tollZone.deactivate();
        assertFalse(tollZone.getIsActive());
        
        tollZone.activate();
        assertTrue(tollZone.getIsActive());
    }

    @Test
    void testUpdateBaseRate_ValidRate_UpdatesRate() {
        BigDecimal newRate = BigDecimal.valueOf(7.50);
        
        tollZone.updateBaseRate(newRate);
        
        assertEquals(newRate, tollZone.getBaseRate());
    }

    @Test
    void testUpdateBaseRate_NegativeRate_DoesNotUpdate() {
        BigDecimal originalRate = tollZone.getBaseRate();
        BigDecimal negativeRate = BigDecimal.valueOf(-1.00);
        
        tollZone.updateBaseRate(negativeRate);
        
        assertEquals(originalRate, tollZone.getBaseRate());
    }

    @Test
    void testGetZoneInfo_ReturnsFormattedString() {
        String info = tollZone.getZoneInfo();
        
        assertNotNull(info);
        assertTrue(info.contains("Test Zone"));
        assertTrue(info.contains("TZ001"));
        assertTrue(info.contains("Highway"));
        assertTrue(info.contains("5.50"));
        assertTrue(info.contains("Active"));
    }

    @Test
    void testHasValidGeofence_ValidGeofence_ReturnsTrue() {
        assertTrue(tollZone.hasValidGeofence());
    }

    @Test
    void testHasValidGeofence_NullGeofence_ReturnsFalse() {
        tollZone.setGeofence(null);
        
        assertFalse(tollZone.hasValidGeofence());
    }

    @Test
    void testGetGeofenceVertexCount_ValidPolygon_ReturnsCorrectCount() {
        int vertexCount = tollZone.getGeofenceVertexCount();
        
        assertEquals(5, vertexCount); // 4 corners + 1 closing point
    }

    @Test
    void testIsHighPriority_HighPriorityZone_ReturnsTrue() {
        tollZone.setPriority(8);
        
        assertTrue(tollZone.isHighPriority());
    }

    @Test
    void testIsHighPriority_LowPriorityZone_ReturnsFalse() {
        tollZone.setPriority(5);
        
        assertFalse(tollZone.isHighPriority());
    }

    @Test
    void testGetRatePerKm_ReturnsBaseRate() {
        assertEquals(tollZone.getBaseRate(), tollZone.getRatePerKm());
    }
}