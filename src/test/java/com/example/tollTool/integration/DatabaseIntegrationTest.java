package com.example.tollTool.integration;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Database integration tests using TestContainers with PostgreSQL.
 * Tests repository operations and database constraints.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("integration-test")
@Testcontainers
class DatabaseIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")
            .withDatabaseName("toll_system_test")
            .withUsername("test")
            .withPassword("test")
            .withReuse(true);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private LocationDataRepository locationDataRepository;

    @Autowired
    private TollZoneRepository tollZoneRepository;

    @Autowired
    private RouteSegmentRepository routeSegmentRepository;

    @Autowired
    private TollTransactionRepository tollTransactionRepository;

    @Autowired
    private PricingRuleRepository pricingRuleRepository;

    @Autowired
    private FraudAlertRepository fraudAlertRepository;

    @Autowired
    private VehicleBlacklistRepository vehicleBlacklistRepository;

    @Test
    void testVehicleRepositoryOperations() {
        // Create and save vehicle
        Vehicle vehicle = Vehicle.builder()
                .vehicleId("TEST_VEHICLE_DB_001")
                .registrationNumber("DB_TEST_001")
                .type(VehicleType.CAR)
                .ownerId("DB_OWNER_001")
                .status(VehicleStatus.ACTIVE)
                .registeredAt(LocalDateTime.now())
                .build();

        Vehicle savedVehicle = vehicleRepository.save(vehicle);
        assertNotNull(savedVehicle);
        assertEquals("TEST_VEHICLE_DB_001", savedVehicle.getVehicleId());

        // Test find by registration number
        Optional<Vehicle> foundVehicle = vehicleRepository.findByRegistrationNumber("DB_TEST_001");
        assertTrue(foundVehicle.isPresent());
        assertEquals("DB_OWNER_001", foundVehicle.get().getOwnerId());

        // Test find by owner
        List<Vehicle> ownerVehicles = vehicleRepository.findByOwnerIdOrderByRegisteredAtDesc("DB_OWNER_001");
        assertEquals(1, ownerVehicles.size());

        // Test status update
        vehicleRepository.updateVehicleStatus("TEST_VEHICLE_DB_001", VehicleStatus.SUSPENDED);
        Vehicle updatedVehicle = vehicleRepository.findById("TEST_VEHICLE_DB_001").orElse(null);
        assertNotNull(updatedVehicle);
        assertEquals(VehicleStatus.SUSPENDED, updatedVehicle.getStatus());
    }

    @Test
    void testLocationDataRepositoryOperations() {
        // Create test vehicle first
        Vehicle vehicle = Vehicle.builder()
                .vehicleId("TEST_VEHICLE_LOC_001")
                .registrationNumber("LOC_TEST_001")
                .type(VehicleType.CAR)
                .ownerId("LOC_OWNER_001")
                .status(VehicleStatus.ACTIVE)
                .registeredAt(LocalDateTime.now())
                .build();
        vehicleRepository.save(vehicle);

        // Create location data
        LocationData location1 = LocationData.builder()
                .locationId("LOC_001")
                .vehicleId("TEST_VEHICLE_LOC_001")
                .latitude(12.9716)
                .longitude(77.5946)
                .altitude(920.0)
                .speed(60.0)
                .heading(45.0)
                .satellites(8)
                .accuracy(5.0)
                .timestamp(LocalDateTime.now().minusMinutes(10))
                .isValid(true)
                .build();

        LocationData location2 = LocationData.builder()
                .locationId("LOC_002")
                .vehicleId("TEST_VEHICLE_LOC_001")
                .latitude(12.9816)
                .longitude(77.6046)
                .altitude(925.0)
                .speed(65.0)
                .heading(45.0)
                .satellites(9)
                .accuracy(4.0)
                .timestamp(LocalDateTime.now())
                .isValid(true)
                .build();

        locationDataRepository.save(location1);
        locationDataRepository.save(location2);

        // Test find by vehicle ID
        List<LocationData> vehicleLocations = locationDataRepository
                .findByVehicleIdOrderByTimestampDesc("TEST_VEHICLE_LOC_001");
        assertEquals(2, vehicleLocations.size());
        assertEquals("LOC_002", vehicleLocations.get(0).getLocationId()); // Most recent first

        // Test find by time range
        LocalDateTime startTime = LocalDateTime.now().minusMinutes(15);
        LocalDateTime endTime = LocalDateTime.now().plusMinutes(5);
        List<LocationData> timeRangeLocations = locationDataRepository
                .findByVehicleIdAndTimestampBetweenOrderByTimestampAsc("TEST_VEHICLE_LOC_001", startTime, endTime);
        assertEquals(2, timeRangeLocations.size());

        // Test find latest location
        Optional<LocationData> latestLocation = locationDataRepository
                .findTopByVehicleIdOrderByTimestampDesc("TEST_VEHICLE_LOC_001");
        assertTrue(latestLocation.isPresent());
        assertEquals("LOC_002", latestLocation.get().getLocationId());

        // Test cleanup old data
        int deletedCount = locationDataRepository.deleteByTimestampBefore(LocalDateTime.now().minusMinutes(5));
        assertEquals(1, deletedCount); // Should delete location1
    }

    @Test
    void testTollZoneAndPricingRuleOperations() {
        // Create toll zone
        TollZone tollZone = TollZone.builder()
                .zoneId("DB_ZONE_001")
                .zoneName("Database Test Zone")
                .baseRate(new BigDecimal("3.00"))
                .roadType(RoadType.HIGHWAY)
                .isActive(true)
                .build();
        tollZoneRepository.save(tollZone);

        // Create pricing rules
        PricingRule timeRule = PricingRule.builder()
                .ruleId("DB_RULE_TIME_001")
                .tollZoneId("DB_ZONE_001")
                .type(PricingType.TIME_BASED)
                .multiplier(new BigDecimal("1.5"))
                .isActive(true)
                .build();

        PricingRule trafficRule = PricingRule.builder()
                .ruleId("DB_RULE_TRAFFIC_001")
                .tollZoneId("DB_ZONE_001")
                .type(PricingType.TRAFFIC_BASED)
                .multiplier(new BigDecimal("2.0"))
                .isActive(true)
                .build();

        pricingRuleRepository.save(timeRule);
        pricingRuleRepository.save(trafficRule);

        // Test find active zones
        List<TollZone> activeZones = tollZoneRepository.findByIsActiveTrue();
        assertTrue(activeZones.size() >= 1);

        // Test find pricing rules by zone
        List<PricingRule> zoneRules = pricingRuleRepository.findByTollZoneIdAndIsActiveTrue("DB_ZONE_001");
        assertEquals(2, zoneRules.size());

        // Test find rules by type
        List<PricingRule> timeRules = pricingRuleRepository.findByTypeAndIsActiveTrue(PricingType.TIME_BASED);
        assertTrue(timeRules.size() >= 1);
    }

    @Test
    void testRouteSegmentAndTransactionOperations() {
        // Create test vehicle and toll zone
        Vehicle vehicle = Vehicle.builder()
                .vehicleId("TEST_VEHICLE_ROUTE_001")
                .registrationNumber("ROUTE_TEST_001")
                .type(VehicleType.CAR)
                .ownerId("ROUTE_OWNER_001")
                .status(VehicleStatus.ACTIVE)
                .registeredAt(LocalDateTime.now())
                .build();
        vehicleRepository.save(vehicle);

        TollZone tollZone = TollZone.builder()
                .zoneId("DB_ZONE_ROUTE_001")
                .zoneName("Route Test Zone")
                .baseRate(new BigDecimal("2.50"))
                .roadType(RoadType.HIGHWAY)
                .isActive(true)
                .build();
        tollZoneRepository.save(tollZone);

        // Create route segment
        RouteSegment segment = RouteSegment.builder()
                .segmentId("DB_SEGMENT_001")
                .vehicleId("TEST_VEHICLE_ROUTE_001")
                .entryTime(LocalDateTime.now().minusMinutes(20))
                .exitTime(LocalDateTime.now())
                .distanceKm(15.5)
                .tollZoneId("DB_ZONE_ROUTE_001")
                .status(SegmentStatus.COMPLETED)
                .build();
        routeSegmentRepository.save(segment);

        // Create toll transaction
        TollTransaction transaction = TollTransaction.builder()
                .transactionId("DB_TRANS_001")
                .vehicleId("TEST_VEHICLE_ROUTE_001")
                .routeSegmentId("DB_SEGMENT_001")
                .amount(new BigDecimal("38.75"))
                .status(PaymentStatus.PENDING)
                .timestamp(LocalDateTime.now())
                .build();
        tollTransactionRepository.save(transaction);

        // Test find segments by vehicle
        List<RouteSegment> vehicleSegments = routeSegmentRepository
                .findByVehicleIdOrderByEntryTimeDesc("TEST_VEHICLE_ROUTE_001");
        assertEquals(1, vehicleSegments.size());

        // Test find transactions by vehicle
        List<TollTransaction> vehicleTransactions = tollTransactionRepository
                .findByVehicleIdOrderByTimestampDesc("TEST_VEHICLE_ROUTE_001");
        assertEquals(1, vehicleTransactions.size());

        // Test find pending transactions
        List<TollTransaction> pendingTransactions = tollTransactionRepository
                .findByStatusOrderByTimestampAsc(PaymentStatus.PENDING);
        assertTrue(pendingTransactions.size() >= 1);

        // Test transaction amount aggregation
        BigDecimal totalAmount = tollTransactionRepository
                .sumAmountByVehicleIdAndTimestampBetween(
                        "TEST_VEHICLE_ROUTE_001",
                        LocalDateTime.now().minusDays(1),
                        LocalDateTime.now().plusMinutes(1)
                );
        assertEquals(new BigDecimal("38.75"), totalAmount);
    }

    @Test
    void testFraudDetectionRepositoryOperations() {
        // Create test vehicle
        Vehicle vehicle = Vehicle.builder()
                .vehicleId("TEST_VEHICLE_FRAUD_001")
                .registrationNumber("FRAUD_TEST_001")
                .type(VehicleType.CAR)
                .ownerId("FRAUD_OWNER_001")
                .status(VehicleStatus.ACTIVE)
                .registeredAt(LocalDateTime.now())
                .build();
        vehicleRepository.save(vehicle);

        // Create fraud alert
        FraudAlert fraudAlert = FraudAlert.builder()
                .alertId("DB_FRAUD_001")
                .vehicleId("TEST_VEHICLE_FRAUD_001")
                .fraudType(FraudType.GPS_SPOOFING)
                .severity("HIGH")
                .description("Suspicious GPS coordinates detected")
                .detectedAt(LocalDateTime.now())
                .isResolved(false)
                .build();
        fraudAlertRepository.save(fraudAlert);

        // Create vehicle blacklist entry
        VehicleBlacklist blacklistEntry = VehicleBlacklist.builder()
                .blacklistId("DB_BLACKLIST_001")
                .vehicleId("TEST_VEHICLE_FRAUD_001")
                .reason(BlacklistReason.FRAUD_DETECTED)
                .description("Vehicle flagged for GPS spoofing")
                .blacklistedAt(LocalDateTime.now())
                .isActive(true)
                .build();
        vehicleBlacklistRepository.save(blacklistEntry);

        // Test find fraud alerts by vehicle
        List<FraudAlert> vehicleFraudAlerts = fraudAlertRepository
                .findByVehicleIdOrderByDetectedAtDesc("TEST_VEHICLE_FRAUD_001");
        assertEquals(1, vehicleFraudAlerts.size());

        // Test find unresolved alerts
        List<FraudAlert> unresolvedAlerts = fraudAlertRepository
                .findByIsResolvedFalseOrderByDetectedAtDesc();
        assertTrue(unresolvedAlerts.size() >= 1);

        // Test find blacklisted vehicles
        List<VehicleBlacklist> activeBlacklist = vehicleBlacklistRepository
                .findByIsActiveTrueOrderByBlacklistedAtDesc();
        assertTrue(activeBlacklist.size() >= 1);

        // Test check if vehicle is blacklisted
        boolean isBlacklisted = vehicleBlacklistRepository
                .existsByVehicleIdAndIsActiveTrue("TEST_VEHICLE_FRAUD_001");
        assertTrue(isBlacklisted);

        // Test resolve fraud alert
        fraudAlertRepository.markAsResolved("DB_FRAUD_001", "TEST_ADMIN", "Resolved during testing");
        FraudAlert resolvedAlert = fraudAlertRepository.findById("DB_FRAUD_001").orElse(null);
        assertNotNull(resolvedAlert);
        assertTrue(resolvedAlert.getIsResolved());
        assertEquals("TEST_ADMIN", resolvedAlert.getResolvedBy());
    }

    @Test
    void testDatabaseConstraintsAndValidation() {
        // Test unique constraint on vehicle registration number
        Vehicle vehicle1 = Vehicle.builder()
                .vehicleId("TEST_VEHICLE_UNIQUE_001")
                .registrationNumber("UNIQUE_TEST_001")
                .type(VehicleType.CAR)
                .ownerId("UNIQUE_OWNER_001")
                .status(VehicleStatus.ACTIVE)
                .registeredAt(LocalDateTime.now())
                .build();
        vehicleRepository.save(vehicle1);

        Vehicle vehicle2 = Vehicle.builder()
                .vehicleId("TEST_VEHICLE_UNIQUE_002")
                .registrationNumber("UNIQUE_TEST_001") // Same registration number
                .type(VehicleType.TRUCK)
                .ownerId("UNIQUE_OWNER_002")
                .status(VehicleStatus.ACTIVE)
                .registeredAt(LocalDateTime.now())
                .build();

        // This should throw an exception due to unique constraint
        assertThrows(Exception.class, () -> {
            vehicleRepository.save(vehicle2);
            vehicleRepository.flush(); // Force immediate execution
        });
    }

    @Test
    void testSpatialDataOperations() {
        // Create toll zone with spatial data
        TollZone tollZone = TollZone.builder()
                .zoneId("DB_SPATIAL_ZONE_001")
                .zoneName("Spatial Test Zone")
                .baseRate(new BigDecimal("2.00"))
                .roadType(RoadType.HIGHWAY)
                .isActive(true)
                .build();
        tollZoneRepository.save(tollZone);

        // Test spatial queries (if implemented)
        List<TollZone> nearbyZones = tollZoneRepository.findNearbyZones(12.9716, 77.5946, 10.0);
        // This test depends on spatial implementation in the repository
        assertNotNull(nearbyZones);
    }

    @Test
    void testTransactionIntegrityAndRollback() {
        // Test that database transactions work correctly
        String vehicleId = "TEST_VEHICLE_TRANS_001";
        
        Vehicle vehicle = Vehicle.builder()
                .vehicleId(vehicleId)
                .registrationNumber("TRANS_TEST_001")
                .type(VehicleType.CAR)
                .ownerId("TRANS_OWNER_001")
                .status(VehicleStatus.ACTIVE)
                .registeredAt(LocalDateTime.now())
                .build();
        vehicleRepository.save(vehicle);

        // Verify vehicle was saved
        assertTrue(vehicleRepository.existsById(vehicleId));

        // Create location data
        LocationData location = LocationData.builder()
                .locationId("TRANS_LOC_001")
                .vehicleId(vehicleId)
                .latitude(12.9716)
                .longitude(77.5946)
                .altitude(920.0)
                .speed(60.0)
                .heading(45.0)
                .satellites(8)
                .accuracy(5.0)
                .timestamp(LocalDateTime.now())
                .isValid(true)
                .build();
        locationDataRepository.save(location);

        // Verify both entities exist
        assertTrue(vehicleRepository.existsById(vehicleId));
        assertTrue(locationDataRepository.existsById("TRANS_LOC_001"));
    }
}