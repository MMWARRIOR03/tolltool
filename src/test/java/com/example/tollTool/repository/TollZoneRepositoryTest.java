package com.example.tollTool.repository;

import com.example.tollTool.entity.TollZone;
import com.example.tollTool.entity.RoadType;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.annotation.DirtiesContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for TollZoneRepository
 */
@DataJpaTest
@ActiveProfiles("test")
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class TollZoneRepositoryTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:15-3.3").asCompatibleSubstituteFor("postgres"))
            .withInitScript("postgis-init.sql");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("spring.flyway.enabled", () -> false);
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private TollZoneRepository tollZoneRepository;

    private GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);

    @Test
    void testFindByIsActiveTrue_ReturnsOnlyActiveZones() {
        // Create test data
        TollZone activeZone = createTestTollZone("Active Zone", "ACT001", true);
        TollZone inactiveZone = createTestTollZone("Inactive Zone", "INA001", false);
        
        entityManager.persistAndFlush(activeZone);
        entityManager.persistAndFlush(inactiveZone);

        // Test
        List<TollZone> activeZones = tollZoneRepository.findByIsActiveTrue();

        // Verify
        assertEquals(1, activeZones.size());
        assertEquals("Active Zone", activeZones.get(0).getZoneName());
    }

    @Test
    void testFindByRoadTypeAndIsActiveTrue_ReturnsCorrectZones() {
        // Create test data
        TollZone highwayZone = createTestTollZone("Highway Zone", "HWY001", true);
        highwayZone.setRoadType(RoadType.HIGHWAY);
        
        TollZone expresswayZone = createTestTollZone("Expressway Zone", "EXP001", true);
        expresswayZone.setRoadType(RoadType.EXPRESSWAY);
        
        entityManager.persistAndFlush(highwayZone);
        entityManager.persistAndFlush(expresswayZone);

        // Test
        List<TollZone> highwayZones = tollZoneRepository.findByRoadTypeAndIsActiveTrue(RoadType.HIGHWAY);

        // Verify
        assertEquals(1, highwayZones.size());
        assertEquals("Highway Zone", highwayZones.get(0).getZoneName());
        assertEquals(RoadType.HIGHWAY, highwayZones.get(0).getRoadType());
    }

    @Test
    void testFindByZoneCodeAndIsActiveTrue_ReturnsCorrectZone() {
        // Create test data
        TollZone testZone = createTestTollZone("Test Zone", "TST001", true);
        entityManager.persistAndFlush(testZone);

        // Test
        Optional<TollZone> foundZone = tollZoneRepository.findByZoneCodeAndIsActiveTrue("TST001");

        // Verify
        assertTrue(foundZone.isPresent());
        assertEquals("Test Zone", foundZone.get().getZoneName());
    }

    @Test
    void testFindByZoneCodeAndIsActiveTrue_InactiveZone_ReturnsEmpty() {
        // Create test data
        TollZone inactiveZone = createTestTollZone("Inactive Zone", "INA001", false);
        entityManager.persistAndFlush(inactiveZone);

        // Test
        Optional<TollZone> foundZone = tollZoneRepository.findByZoneCodeAndIsActiveTrue("INA001");

        // Verify
        assertFalse(foundZone.isPresent());
    }

    @Test
    void testCountByRoadTypeAndIsActiveTrue_ReturnsCorrectCount() {
        // Create test data
        TollZone highway1 = createTestTollZone("Highway 1", "HWY001", true);
        highway1.setRoadType(RoadType.HIGHWAY);
        
        TollZone highway2 = createTestTollZone("Highway 2", "HWY002", true);
        highway2.setRoadType(RoadType.HIGHWAY);
        
        TollZone expressway = createTestTollZone("Expressway", "EXP001", true);
        expressway.setRoadType(RoadType.EXPRESSWAY);
        
        entityManager.persistAndFlush(highway1);
        entityManager.persistAndFlush(highway2);
        entityManager.persistAndFlush(expressway);

        // Test
        long highwayCount = tollZoneRepository.countByRoadTypeAndIsActiveTrue(RoadType.HIGHWAY);
        long expresswayCount = tollZoneRepository.countByRoadTypeAndIsActiveTrue(RoadType.EXPRESSWAY);

        // Verify
        assertEquals(2, highwayCount);
        assertEquals(1, expresswayCount);
    }

    @Test
    void testFindByIsActiveTrueAndBaseRateBetweenOrderByBaseRateAsc_ReturnsCorrectZones() {
        // Create test data
        TollZone cheapZone = createTestTollZone("Cheap Zone", "CHP001", true);
        cheapZone.setBaseRate(BigDecimal.valueOf(2.50));
        
        TollZone mediumZone = createTestTollZone("Medium Zone", "MED001", true);
        mediumZone.setBaseRate(BigDecimal.valueOf(5.00));
        
        TollZone expensiveZone = createTestTollZone("Expensive Zone", "EXP001", true);
        expensiveZone.setBaseRate(BigDecimal.valueOf(10.00));
        
        entityManager.persistAndFlush(cheapZone);
        entityManager.persistAndFlush(mediumZone);
        entityManager.persistAndFlush(expensiveZone);

        // Test
        List<TollZone> zonesInRange = tollZoneRepository.findByIsActiveTrueAndBaseRateBetweenOrderByBaseRateAsc(
            BigDecimal.valueOf(3.00), BigDecimal.valueOf(8.00)
        );

        // Verify
        assertEquals(1, zonesInRange.size());
        assertEquals("Medium Zone", zonesInRange.get(0).getZoneName());
        assertEquals(BigDecimal.valueOf(5.00), zonesInRange.get(0).getBaseRate());
    }

    @Test
    void testFindByIsActiveTrueAndZoneNameContainingIgnoreCase_ReturnsMatchingZones() {
        // Create test data
        TollZone testZone1 = createTestTollZone("Delhi Highway Zone", "DEL001", true);
        TollZone testZone2 = createTestTollZone("Mumbai Express Zone", "MUM001", true);
        TollZone testZone3 = createTestTollZone("Chennai Bridge", "CHE001", true);
        
        entityManager.persistAndFlush(testZone1);
        entityManager.persistAndFlush(testZone2);
        entityManager.persistAndFlush(testZone3);

        // Test
        List<TollZone> zonesWithZone = tollZoneRepository.findByIsActiveTrueAndZoneNameContainingIgnoreCase("zone");

        // Verify
        assertEquals(2, zonesWithZone.size());
        assertTrue(zonesWithZone.stream().anyMatch(z -> z.getZoneName().equals("Delhi Highway Zone")));
        assertTrue(zonesWithZone.stream().anyMatch(z -> z.getZoneName().equals("Mumbai Express Zone")));
    }

    private TollZone createTestTollZone(String name, String code, boolean isActive) {
        // Create a simple rectangular polygon
        Coordinate[] coordinates = {
            new Coordinate(77.0, 28.0),
            new Coordinate(77.1, 28.0),
            new Coordinate(77.1, 28.1),
            new Coordinate(77.0, 28.1),
            new Coordinate(77.0, 28.0)
        };
        Polygon polygon = geometryFactory.createPolygon(coordinates);

        return TollZone.builder()
            .zoneName(name)
            .zoneCode(code)
            .description("Test toll zone")
            .geofence(polygon)
            .baseRate(BigDecimal.valueOf(5.50))
            .roadType(RoadType.HIGHWAY)
            .maxSpeedLimit(100)
            .isActive(isActive)
            .priority(5)
            .build();
    }
}
