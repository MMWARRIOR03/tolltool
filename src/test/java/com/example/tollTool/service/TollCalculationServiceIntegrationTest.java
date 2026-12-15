package com.example.tollTool.service;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test for TollCalculationService.
 * Tests the service with actual database repositories.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TollCalculationServiceIntegrationTest {

    @Autowired
    private TollCalculationService tollCalculationService;

    @Autowired
    private RouteSegmentRepository routeSegmentRepository;

    @Autowired
    private TollZoneRepository tollZoneRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private TollTransactionRepository tollTransactionRepository;

    private GeometryFactory geometryFactory;
    private TollZone testTollZone;
    private Vehicle testVehicle;
    private RouteSegment testRouteSegment;

    @BeforeEach
    void setUp() {
        geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);
        
        // Clean up any existing test data
        tollTransactionRepository.deleteAll();
        routeSegmentRepository.deleteAll();
        tollZoneRepository.deleteAll();
        vehicleRepository.deleteAll();
        
        // Create test data
        createTestTollZone();
        createTestVehicle();
        createTestRouteSegment();
    }

    private void createTestTollZone() {
        // Create a simple rectangular polygon for the toll zone
        Coordinate[] coordinates = {
            new Coordinate(77.5900, 12.9700),
            new Coordinate(77.6100, 12.9700),
            new Coordinate(77.6100, 12.9900),
            new Coordinate(77.5900, 12.9900),
            new Coordinate(77.5900, 12.9700) // Close the polygon
        };
        
        Polygon geofence = geometryFactory.createPolygon(coordinates);
        
        testTollZone = TollZone.builder()
                .zoneName("Integration Test Zone")
                .zoneCode("ITZ001")
                .description("Test zone for integration testing")
                .geofence(geofence)
                .baseRate(BigDecimal.valueOf(3.00)) // ₹3.00 per km
                .roadType(RoadType.HIGHWAY)
                .maxSpeedLimit(80)
                .isActive(true)
                .priority(5)
                .createdBy("TEST")
                .build();
        
        testTollZone = tollZoneRepository.save(testTollZone);
    }

    private void createTestVehicle() {
        testVehicle = Vehicle.builder()
                .vehicleId("INTEG_TEST_001")
                .registrationNumber("KA01XY9999")
                .vehicleType(VehicleType.CAR)
                .ownerId("OWNER_INTEG_001")
                .deviceId("DEVICE_001")
                .deviceImei("123456789012345")
                .status(VehicleStatus.ACTIVE)
                .build();
        
        testVehicle = vehicleRepository.save(testVehicle);
    }

    private void createTestRouteSegment() {
        Point entryPoint = geometryFactory.createPoint(new Coordinate(77.5950, 12.9750));
        Point exitPoint = geometryFactory.createPoint(new Coordinate(77.6050, 12.9850));
        
        testRouteSegment = RouteSegment.builder()
                .vehicleId(testVehicle.getVehicleId())
                .tollZoneId(testTollZone.getZoneId())
                .entryPoint(entryPoint)
                .exitPoint(exitPoint)
                .entryTime(LocalDateTime.now().minusMinutes(45))
                .exitTime(LocalDateTime.now().minusMinutes(5))
                .distanceKm(BigDecimal.valueOf(8.2))
                .averageSpeed(BigDecimal.valueOf(55.0))
                .maxSpeed(BigDecimal.valueOf(75.0))
                .minSpeed(BigDecimal.valueOf(35.0))
                .status(SegmentStatus.COMPLETED)
                .gpsPointsCount(25)
                .dataQualityScore(BigDecimal.valueOf(0.92))
                .build();
        
        testRouteSegment = routeSegmentRepository.save(testRouteSegment);
    }

    @Test
    void testCalculateToll_EndToEnd() {
        // Act
        TollTransaction result = tollCalculationService.calculateToll(testRouteSegment);

        // Assert
        assertNotNull(result);
        assertNotNull(result.getTransactionId());
        assertEquals(testVehicle.getVehicleId(), result.getVehicleId());
        assertEquals(testRouteSegment.getSegmentId(), result.getRouteSegmentId());
        assertEquals(testTollZone.getZoneId(), result.getTollZoneId());
        
        // Verify calculation: 8.2 km * ₹3.00/km * 1.0 (car multiplier) = ₹24.60
        assertEquals(0, BigDecimal.valueOf(24.60).compareTo(result.getBaseAmount()));
        assertEquals(0, BigDecimal.ONE.compareTo(result.getDynamicMultiplier()));
        assertEquals(0, BigDecimal.valueOf(24.60).compareTo(result.getTotalAmount()));
        assertEquals(0, testRouteSegment.getDistanceKm().compareTo(result.getDistanceKm()));
        assertEquals(PaymentStatus.PENDING, result.getPaymentStatus());
        
        // Verify transaction was saved to database
        assertTrue(tollTransactionRepository.existsById(result.getTransactionId()));
        
        // Verify pricing context is populated
        assertNotNull(result.getPricingContext());
        assertTrue(result.getPricingContext().contains("Integration Test Zone"));
        assertTrue(result.getPricingContext().contains("Car"));
        
        // Verify fraud score is calculated
        assertNotNull(result.getFraudScore());
        assertTrue(result.getFraudScore().compareTo(BigDecimal.ZERO) >= 0);
        assertTrue(result.getFraudScore().compareTo(BigDecimal.ONE) <= 0);
    }

    @Test
    void testCalculateTollByIds_EndToEnd() {
        // Act
        TollTransaction result = tollCalculationService.calculateTollByIds(
                testVehicle.getVehicleId(), 
                testRouteSegment.getSegmentId()
        );

        // Assert
        assertNotNull(result);
        assertEquals(testVehicle.getVehicleId(), result.getVehicleId());
        assertEquals(testRouteSegment.getSegmentId(), result.getRouteSegmentId());
        assertEquals(0, BigDecimal.valueOf(24.60).compareTo(result.getTotalAmount()));
        
        // Verify transaction was saved
        assertTrue(tollTransactionRepository.existsById(result.getTransactionId()));
    }

    @Test
    void testEstimateToll_ActiveSegment() {
        // Arrange - create an active route segment
        testRouteSegment.setStatus(SegmentStatus.ACTIVE);
        testRouteSegment.setExitTime(null);
        testRouteSegment.setDistanceKm(null);
        routeSegmentRepository.save(testRouteSegment);

        // Act
        BigDecimal estimate = tollCalculationService.estimateToll(testRouteSegment);

        // Assert
        assertNotNull(estimate);
        assertTrue(estimate.compareTo(BigDecimal.ZERO) > 0);
        // Should be a reasonable estimate based on toll zone area
        assertTrue(estimate.compareTo(BigDecimal.valueOf(100)) < 0); // Less than ₹100
    }

    @Test
    void testGetTollSummary_WithTransactions() {
        // Arrange - create a toll transaction first
        TollTransaction transaction = tollCalculationService.calculateToll(testRouteSegment);
        
        // Mark as completed for summary calculation
        transaction.setPaymentStatus(PaymentStatus.COMPLETED);
        tollTransactionRepository.save(transaction);

        LocalDateTime startTime = LocalDateTime.now().minusDays(1);
        LocalDateTime endTime = LocalDateTime.now().plusHours(1);

        // Act
        TollCalculationService.TollCalculationSummary summary = 
                tollCalculationService.getTollSummary(testVehicle.getVehicleId(), startTime, endTime);

        // Assert
        assertNotNull(summary);
        assertEquals(testVehicle.getVehicleId(), summary.getVehicleId());
        assertEquals(1, summary.getTransactionCount());
        assertEquals(0, BigDecimal.valueOf(24.60).compareTo(summary.getTotalAmount()));
        assertEquals(0, BigDecimal.valueOf(8.2).compareTo(summary.getTotalDistance()));
        assertEquals(0, BigDecimal.valueOf(3.00).compareTo(summary.getAverageRatePerKm()));
    }

    @Test
    void testCalculateToll_WithTruckVehicle() {
        // Arrange - change vehicle type to truck
        testVehicle.setVehicleType(VehicleType.TRUCK);
        vehicleRepository.save(testVehicle);

        // Act
        TollTransaction result = tollCalculationService.calculateToll(testRouteSegment);

        // Assert
        assertNotNull(result);
        // Verify calculation: 8.2 km * ₹3.00/km * 2.5 (truck multiplier) = ₹61.50
        assertEquals(0, BigDecimal.valueOf(61.50).compareTo(result.getBaseAmount()));
        assertEquals(0, BigDecimal.valueOf(61.50).compareTo(result.getTotalAmount()));
    }

    @Test
    void testCalculateToll_WithMotorcycle() {
        // Arrange - change vehicle type to motorcycle
        testVehicle.setVehicleType(VehicleType.MOTORCYCLE);
        vehicleRepository.save(testVehicle);

        // Act
        TollTransaction result = tollCalculationService.calculateToll(testRouteSegment);

        // Assert
        assertNotNull(result);
        // Verify calculation: 8.2 km * ₹3.00/km * 0.5 (motorcycle multiplier) = ₹12.30
        assertEquals(0, BigDecimal.valueOf(12.30).compareTo(result.getBaseAmount()));
        assertEquals(0, BigDecimal.valueOf(12.30).compareTo(result.getTotalAmount()));
    }

    @Test
    void testCalculateToll_WithFraudIndicators() {
        // Arrange - add fraud indicators to route segment
        testRouteSegment.addFraudFlag("SPEED_ANOMALY");
        testRouteSegment.setMaxSpeed(BigDecimal.valueOf(250.0)); // Impossible speed
        testRouteSegment.setAverageSpeed(BigDecimal.valueOf(250.0)); // Push fraud score above warning threshold
        testRouteSegment.setDataQualityScore(BigDecimal.valueOf(0.3)); // Poor quality
        routeSegmentRepository.save(testRouteSegment);

        // Act
        TollTransaction result = tollCalculationService.calculateToll(testRouteSegment);

        // Assert
        assertNotNull(result);
        // Should still calculate toll but with higher fraud score
        assertTrue(result.getFraudScore().compareTo(BigDecimal.valueOf(0.5)) > 0);
        assertNotNull(result.getNotes());
        assertTrue(result.getNotes().contains("warnings") || result.getNotes().contains("Validation"));
    }
}
