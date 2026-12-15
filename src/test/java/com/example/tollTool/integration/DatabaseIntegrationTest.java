package com.example.tollTool.integration;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DatabaseIntegrationTest {
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:15-3.3").asCompatibleSubstituteFor("postgres"))
            .withInitScript("postgis-init.sql");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        properties.add("spring.flyway.enabled", () -> false);
    }

    @Autowired VehicleRepository vehicles;
    @Autowired LocationDataRepository locations;
    @Autowired TollZoneRepository zones;
    @Autowired PricingRuleRepository rules;
    @Autowired RouteSegmentRepository segments;
    @Autowired TollTransactionRepository transactions;
    @Autowired FraudAlertRepository alerts;
    @Autowired VehicleBlacklistRepository blacklist;
    private final GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);

    @Test
    void vehicleLookupAndStatusUpdate() {
        Vehicle vehicle = vehicles.saveAndFlush(vehicle("DB001", "MH12AB1234"));
        assertEquals("OWNER", vehicles.findByRegistrationNumber("MH12AB1234").orElseThrow().getOwnerId());
        assertTrue(vehicles.existsByVehicleIdAndOwnerId("DB001", "OWNER"));
        assertFalse(vehicles.existsByVehicleIdAndOwnerId("DB001", "OTHER_OWNER"));
        assertEquals(1, vehicles.findByOwnerId("OWNER").size());
        vehicle.setStatus(VehicleStatus.SUSPENDED);
        vehicles.saveAndFlush(vehicle);
        assertEquals(VehicleStatus.SUSPENDED, vehicles.findById("DB001").orElseThrow().getStatus());
    }

    @Test
    void locationsAreOrderedAndOldDataCanBeDeleted() {
        vehicles.saveAndFlush(vehicle("DB002", "MH12AB1235"));
        var older = locations.saveAndFlush(location("DB002", LocalDateTime.now().minusMinutes(10)));
        var newer = locations.saveAndFlush(location("DB002", LocalDateTime.now().minusMinutes(1)));
        var result = locations.findByVehicleIdOrderByTimestampDesc("DB002", PageRequest.of(0, 10));
        assertEquals(List.of(newer.getLocationId(), older.getLocationId()), result.map(LocationData::getLocationId).getContent());
        assertEquals(newer.getLocationId(), locations.findLatestByVehicleId("DB002").orElseThrow().getLocationId());
        assertEquals(1, locations.deleteLocationDataOlderThan(LocalDateTime.now().minusMinutes(5)));
    }

    @Test
    void zonePricingAndSpatialLookup() {
        TollZone zone = zones.saveAndFlush(zone());
        PricingRule rule = PricingRule.builder().ruleName("Peak").ruleCode("DB_PEAK")
                .tollZoneId(zone.getZoneId()).pricingType(PricingType.TIME_BASED)
                .multiplier(new BigDecimal("1.5")).effectiveFrom(LocalDateTime.now().minusDays(1)).build();
        rules.saveAndFlush(rule);
        assertEquals(1, rules.findByTollZoneIdAndIsActiveTrueOrderByPriorityDesc(zone.getZoneId()).size());
        assertEquals(zone.getZoneId(), zones.findZonesContainingPoint(28.05, 77.05).get(0).getZoneId());
        assertTrue(zones.findZonesContainingPoint(29.0, 78.0).isEmpty());
    }

    @Test
    void routeSegmentAndTransactionCanBeQueried() {
        vehicles.saveAndFlush(vehicle("DB003", "MH12AB1236"));
        TollZone zone = zones.saveAndFlush(zone());
        LocalDateTime now = LocalDateTime.now();
        RouteSegment segment = segments.saveAndFlush(RouteSegment.builder().vehicleId("DB003")
                .tollZoneId(zone.getZoneId()).entryPoint(geometry.createPoint(new Coordinate(77.05, 28.05)))
                .entryTime(now.minusMinutes(20)).exitTime(now).status(SegmentStatus.COMPLETED)
                .distanceKm(new BigDecimal("15.5")).build());
        TollTransaction transaction = transactions.saveAndFlush(TollTransaction.builder().vehicleId("DB003")
                .tollZoneId(zone.getZoneId()).routeSegmentId(segment.getSegmentId()).baseAmount(new BigDecimal("38.75"))
                .totalAmount(new BigDecimal("38.75")).distanceKm(new BigDecimal("15.5"))
                .paymentStatus(PaymentStatus.PENDING).transactionTime(now).build());
        assertEquals(segment.getSegmentId(), segments.findByVehicleIdAndStatus("DB003", SegmentStatus.COMPLETED).get(0).getSegmentId());
        assertEquals(transaction.getTransactionId(), transactions.findByVehicleIdOrderByTransactionTimeDesc("DB003").get(0).getTransactionId());
        assertTrue(transactions.findByPaymentStatusOrderByTransactionTimeDesc(PaymentStatus.PENDING).stream()
                .anyMatch(item -> item.getTransactionId().equals(transaction.getTransactionId())));
    }

    @Test
    void fraudAlertCanBeResolved() {
        vehicles.saveAndFlush(vehicle("DB004", "MH12AB1237"));
        FraudAlert alert = alerts.saveAndFlush(FraudAlert.builder().vehicleId("DB004").fraudType(FraudType.GPS_SPOOFING)
                .severity(8).detectedAt(LocalDateTime.now()).build());
        assertEquals(1, alerts.findByVehicleIdAndResolvedFalseOrderByDetectedAtDesc("DB004").size());
        alert.resolve("ADMIN", "Reviewed");
        alerts.saveAndFlush(alert);
        assertTrue(alerts.findByVehicleIdAndResolvedFalseOrderByDetectedAtDesc("DB004").isEmpty());
        assertEquals("ADMIN", alerts.findById(alert.getAlertId()).orElseThrow().getResolvedBy());
    }

    @Test
    void activeBlacklistIsFoundByVehicle() {
        vehicles.saveAndFlush(vehicle("DB007", "MH12AB1239"));
        blacklist.saveAndFlush(VehicleBlacklist.builder().vehicleId("DB007")
                .blacklistReason(BlacklistReason.FRAUD_DETECTED).blacklistedBy("ADMIN")
                .blacklistedAt(LocalDateTime.now()).build());
        assertTrue(blacklist.isVehicleBlacklisted("DB007"));
        assertTrue(blacklist.findActiveBlacklistByVehicleId("DB007").isPresent());
    }

    @Test
    void transactionRollbackRemovesInsertedVehicle() {
        vehicles.saveAndFlush(vehicle("DB008", "MH12AB1240"));
        assertTrue(vehicles.existsById("DB008"));
        TestTransaction.flagForRollback();
        TestTransaction.end();
        TestTransaction.start();
        assertFalse(vehicles.existsById("DB008"));
    }

    @Test
    void duplicateRegistrationIsRejected() {
        vehicles.saveAndFlush(vehicle("DB005", "MH12AB1238"));
        assertThrows(DataIntegrityViolationException.class,
                () -> vehicles.saveAndFlush(vehicle("DB006", "MH12AB1238")));
    }

    private Vehicle vehicle(String id, String registration) {
        return Vehicle.builder().vehicleId(id).registrationNumber(registration).ownerId("OWNER")
                .vehicleType(VehicleType.CAR).build();
    }

    private LocationData location(String id, LocalDateTime time) {
        return LocationData.builder().vehicleId(id).latitude(new BigDecimal("28.05"))
                .longitude(new BigDecimal("77.05")).timestamp(time).build();
    }

    private TollZone zone() {
        return TollZone.builder().zoneName("Database zone").roadType(RoadType.HIGHWAY)
                .baseRate(new BigDecimal("2.50")).geofence(geometry.createPolygon(new Coordinate[]{
                        new Coordinate(77.0, 28.0), new Coordinate(77.1, 28.0),
                        new Coordinate(77.1, 28.1), new Coordinate(77.0, 28.1), new Coordinate(77.0, 28.0)})).build();
    }
}
