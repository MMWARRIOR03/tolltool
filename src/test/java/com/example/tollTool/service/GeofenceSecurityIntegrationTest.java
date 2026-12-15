package com.example.tollTool.service;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.GeofenceViolationRepository;
import com.example.tollTool.repository.VehicleBlacklistRepository;
import com.example.tollTool.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test for geofence security functionality.
 * Tests the complete flow of violation detection, penalty application, and blacklisting.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class GeofenceSecurityIntegrationTest {

    @Autowired
    private GeofenceValidator geofenceValidator;

    @Autowired
    private VehiclePenaltyService penaltyService;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private GeofenceViolationRepository violationRepository;

    @Autowired
    private VehicleBlacklistRepository blacklistRepository;

    private Vehicle testVehicle;

    @BeforeEach
    void setUp() {
        // Create test vehicle
        testVehicle = Vehicle.builder()
                .vehicleId("TEST-VEHICLE-001")
                .registrationNumber("DL01AB1234")
                .vehicleType(VehicleType.CAR)
                .ownerId("TEST-OWNER-001")
                .deviceId("TEST-DEVICE-001")
                .deviceImei("123456789012345")
                .status(VehicleStatus.ACTIVE)
                .build();
        
        vehicleRepository.save(testVehicle);
    }

    @Test
    void testRestrictedAreaViolationDetection() {
        // Test coordinates in Delhi Airport Restricted Zone
        Coordinate restrictedCoordinate = new Coordinate(77.10, 28.56);
        
        // Validate coordinates should return false and record violation
        boolean isValid = geofenceValidator.validateCoordinates(testVehicle.getVehicleId(), restrictedCoordinate);
        
        assertFalse(isValid, "Coordinates in restricted area should be invalid");
        
        // Check that violation was recorded
        List<GeofenceViolation> violations = violationRepository.findByVehicleIdOrderByDetectedAtDesc(testVehicle.getVehicleId());
        assertEquals(1, violations.size(), "Should have recorded one violation");
        
        GeofenceViolation violation = violations.get(0);
        assertEquals(GeofenceViolationType.RESTRICTED_AREA_ENTRY, violation.getViolationType());
        assertEquals("Delhi Airport Restricted Zone", violation.getRestrictedAreaName());
        assertTrue(violation.hasPenalty(), "Violation should have penalty applied");
    }

    @Test
    void testInvalidCoordinatesViolation() {
        // Test coordinates outside India bounds
        Coordinate invalidCoordinate = new Coordinate(0.0, 0.0); // Atlantic Ocean
        
        boolean isValid = geofenceValidator.validateCoordinates(testVehicle.getVehicleId(), invalidCoordinate);
        
        assertFalse(isValid, "Coordinates outside India should be invalid");
        
        // Check violation was recorded
        List<GeofenceViolation> violations = violationRepository.findByVehicleIdOrderByDetectedAtDesc(testVehicle.getVehicleId());
        assertEquals(1, violations.size());
        assertEquals(GeofenceViolationType.INVALID_COORDINATES, violations.get(0).getViolationType());
    }

    @Test
    void testTeleportationDetection() {
        // Create two location data points with impossible speed
        LocationData previous = LocationData.builder()
                .vehicleId(testVehicle.getVehicleId())
                .latitude(BigDecimal.valueOf(28.6139)) // Delhi
                .longitude(BigDecimal.valueOf(77.2090))
                .timestamp(LocalDateTime.now().minusMinutes(10))
                .build();

        LocationData current = LocationData.builder()
                .vehicleId(testVehicle.getVehicleId())
                .latitude(BigDecimal.valueOf(19.0760)) // Mumbai
                .longitude(BigDecimal.valueOf(72.8777))
                .timestamp(LocalDateTime.now())
                .build();

        boolean isTeleportation = geofenceValidator.detectTeleportation(previous, current);
        
        assertTrue(isTeleportation, "Should detect teleportation between Delhi and Mumbai in 10 minutes");
        
        // Check violation was recorded
        List<GeofenceViolation> violations = violationRepository.findByVehicleIdOrderByDetectedAtDesc(testVehicle.getVehicleId());
        assertEquals(1, violations.size());
        assertEquals(GeofenceViolationType.TELEPORTATION_DETECTED, violations.get(0).getViolationType());
    }

    @Test
    void testVehicleBlacklistingAfterMultipleViolations() {
        // Record multiple violations to trigger blacklisting
        for (int i = 0; i < 6; i++) {
            penaltyService.recordViolation(
                testVehicle.getVehicleId(),
                GeofenceViolationType.RESTRICTED_AREA_ENTRY,
                BigDecimal.valueOf(28.56),
                BigDecimal.valueOf(77.10),
                "Test violation " + i,
                "Test Area"
            );
        }

        // Check that vehicle was blacklisted
        assertTrue(penaltyService.isVehicleBlacklisted(testVehicle.getVehicleId()), 
                "Vehicle should be blacklisted after multiple violations");
        
        // Check blacklist entry
        var blacklist = penaltyService.getActiveBlacklist(testVehicle.getVehicleId());
        assertTrue(blacklist.isPresent(), "Should have active blacklist entry");
        assertEquals(BlacklistReason.REPEATED_VIOLATIONS, blacklist.get().getBlacklistReason());
    }

    @Test
    void testManualBlacklisting() {
        // Manually blacklist vehicle
        VehicleBlacklist blacklist = penaltyService.blacklistVehicle(
            testVehicle.getVehicleId(),
            BlacklistReason.FRAUD_DETECTED,
            "Manual blacklist for testing",
            "TEST-ADMIN"
        );

        assertNotNull(blacklist);
        assertTrue(penaltyService.isVehicleBlacklisted(testVehicle.getVehicleId()));
        
        // Remove from blacklist
        penaltyService.removeFromBlacklist(testVehicle.getVehicleId(), "TEST-ADMIN", "Test completed");
        
        assertFalse(penaltyService.isVehicleBlacklisted(testVehicle.getVehicleId()));
    }

    @Test
    void testViolationResolution() {
        // Record a violation
        GeofenceViolation violation = penaltyService.recordViolation(
            testVehicle.getVehicleId(),
            GeofenceViolationType.OFF_ROAD_COORDINATES,
            BigDecimal.valueOf(28.6139),
            BigDecimal.valueOf(77.2090),
            "Test violation",
            null
        );

        assertEquals(ViolationStatus.PENALTY_APPLIED, violation.getStatus());
        assertTrue(violation.hasPenalty());

        // Resolve the violation
        penaltyService.resolveViolation(violation.getViolationId(), "TEST-ADMIN", "False positive");

        // Refresh violation from database
        GeofenceViolation resolvedViolation = violationRepository.findById(violation.getViolationId()).orElse(null);
        assertNotNull(resolvedViolation);
        assertTrue(resolvedViolation.isResolved(), "Violation should be resolved");
        assertEquals("TEST-ADMIN", resolvedViolation.getResolvedBy());
    }

    @Test
    void testPenaltyCalculation() {
        // Test different penalty amounts
        assertEquals(new BigDecimal("500.00"), 
                penaltyService.calculatePenalty(GeofenceViolationType.RESTRICTED_AREA_ENTRY));
        assertEquals(new BigDecimal("200.00"), 
                penaltyService.calculatePenalty(GeofenceViolationType.OFF_ROAD_COORDINATES));
        assertEquals(new BigDecimal("1000.00"), 
                penaltyService.calculatePenalty(GeofenceViolationType.TELEPORTATION_DETECTED));
        assertEquals(new BigDecimal("2000.00"), 
                penaltyService.calculatePenalty(GeofenceViolationType.GPS_MANIPULATION));
    }

    @Test
    void testValidCoordinates() {
        // Test valid coordinates in Delhi
        Coordinate validCoordinate = new Coordinate(77.1534, 28.6139);
        
        boolean isValid = geofenceValidator.validateCoordinates(testVehicle.getVehicleId(), validCoordinate);
        
        assertTrue(isValid, "Valid coordinates in Delhi should be accepted");
        
        // Should not have recorded any violations
        List<GeofenceViolation> violations = violationRepository.findByVehicleIdOrderByDetectedAtDesc(testVehicle.getVehicleId());
        assertEquals(0, violations.size(), "Should not have recorded any violations for valid coordinates");
    }
}
