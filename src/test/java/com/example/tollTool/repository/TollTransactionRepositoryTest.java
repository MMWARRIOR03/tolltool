package com.example.tollTool.repository;

import com.example.tollTool.entity.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.annotation.DirtiesContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for TollTransactionRepository.
 * Tests repository methods with actual database operations.
 */
@DataJpaTest
@ActiveProfiles("test")
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class TollTransactionRepositoryTest {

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
    private TollTransactionRepository tollTransactionRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private TollZoneRepository tollZoneRepository;

    @Autowired
    private RouteSegmentRepository routeSegmentRepository;

    private Vehicle testVehicle;
    private TollZone testTollZone;
    private RouteSegment testRouteSegment;
    private RouteSegment secondRouteSegment;
    private TollTransaction testTransaction;

    @BeforeEach
    void setUp() {
        GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);
        // Create test vehicle
        testVehicle = Vehicle.builder()
                .vehicleId("TEST001")
                .registrationNumber("MH01AB1234")
                .vehicleType(VehicleType.CAR)
                .ownerId("OWNER001")
                .deviceId("DEVICE001")
                .deviceImei("123456789012345")
                .status(VehicleStatus.ACTIVE)
                .build();
        vehicleRepository.save(testVehicle);

        // Create test toll zone (simplified for testing)
        testTollZone = TollZone.builder()
                .zoneName("Test Zone")
                .zoneCode("TEST_ZONE")
                .baseRate(BigDecimal.valueOf(10.00))
                .roadType(RoadType.HIGHWAY)
                .geofence(geometry.createPolygon(new Coordinate[]{
                    new Coordinate(77.0, 28.0), new Coordinate(77.1, 28.0),
                    new Coordinate(77.1, 28.1), new Coordinate(77.0, 28.1), new Coordinate(77.0, 28.0)}))
                .isActive(true)
                .priority(5)
                .build();
        
        // Note: In a real test, you would need to set up the geofence polygon
        // For this test, we'll assume the database setup handles the geometry
        testTollZone = tollZoneRepository.save(testTollZone);

        // Create test route segment (simplified for testing)
        testRouteSegment = RouteSegment.builder()
                .vehicleId(testVehicle.getVehicleId())
                .tollZoneId(testTollZone.getZoneId())
                .entryPoint(geometry.createPoint(new Coordinate(77.05, 28.05)))
                .entryTime(LocalDateTime.now().minusMinutes(30))
                .exitTime(LocalDateTime.now().minusMinutes(10))
                .distanceKm(BigDecimal.valueOf(15.5))
                .status(SegmentStatus.COMPLETED)
                .build();
        
        // Note: In a real test, you would need to set up the GPS points
        // For this test, we'll assume the database setup handles the geometry
        testRouteSegment = routeSegmentRepository.save(testRouteSegment);
        secondRouteSegment = routeSegmentRepository.save(RouteSegment.builder()
                .vehicleId(testVehicle.getVehicleId()).tollZoneId(testTollZone.getZoneId())
                .entryPoint(geometry.createPoint(new Coordinate(77.05, 28.05)))
                .entryTime(LocalDateTime.now().minusMinutes(60)).exitTime(LocalDateTime.now().minusMinutes(40))
                .distanceKm(BigDecimal.TEN).status(SegmentStatus.COMPLETED).build());

        // Create test toll transaction
        testTransaction = TollTransaction.builder()
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(testRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(155.00))
                .dynamicMultiplier(BigDecimal.valueOf(1.2))
                .totalAmount(BigDecimal.valueOf(186.00))
                .distanceKm(BigDecimal.valueOf(15.5))
                .paymentStatus(PaymentStatus.COMPLETED)
                .paymentMethod(PaymentMethod.UPI)
                .transactionTime(LocalDateTime.now().minusMinutes(5))
                .paymentProcessedAt(LocalDateTime.now().minusMinutes(3))
                .retryCount(0)
                .isDisputed(false)
                .build();
    }

    @Test
    @DisplayName("Should save and find toll transaction by ID")
    void shouldSaveAndFindTollTransactionById() {
        // Save transaction
        TollTransaction savedTransaction = tollTransactionRepository.saveAndFlush(testTransaction);
        
        assertNotNull(savedTransaction.getTransactionId());
        assertNotNull(savedTransaction.getCreatedAt());
        assertNotNull(savedTransaction.getUpdatedAt());
        
        // Find by ID
        Optional<TollTransaction> foundTransaction = tollTransactionRepository.findById(savedTransaction.getTransactionId());
        
        assertTrue(foundTransaction.isPresent());
        assertEquals(testTransaction.getVehicleId(), foundTransaction.get().getVehicleId());
        assertEquals(testTransaction.getTotalAmount(), foundTransaction.get().getTotalAmount());
        assertEquals(testTransaction.getPaymentStatus(), foundTransaction.get().getPaymentStatus());
    }

    @Test
    @DisplayName("Should find transactions by vehicle ID")
    void shouldFindTransactionsByVehicleId() {
        // Save test transaction
        tollTransactionRepository.save(testTransaction);
        
        // Create another transaction for the same vehicle
        TollTransaction anotherTransaction = TollTransaction.builder()
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(secondRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(100.00))
                .dynamicMultiplier(BigDecimal.ONE)
                .totalAmount(BigDecimal.valueOf(100.00))
                .distanceKm(BigDecimal.valueOf(10.0))
                .paymentStatus(PaymentStatus.PENDING)
                .transactionTime(LocalDateTime.now().minusMinutes(1))
                .retryCount(0)
                .isDisputed(false)
                .build();
        tollTransactionRepository.save(anotherTransaction);
        
        // Find transactions by vehicle ID
        List<TollTransaction> transactions = tollTransactionRepository.findByVehicleIdOrderByTransactionTimeDesc(testVehicle.getVehicleId());
        
        assertEquals(2, transactions.size());
        // Should be ordered by transaction time descending
        assertTrue(transactions.get(0).getTransactionTime().isAfter(transactions.get(1).getTransactionTime()));
    }

    @Test
    @DisplayName("Should find transactions by payment status")
    void shouldFindTransactionsByPaymentStatus() {
        // Save transactions with different statuses
        testTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        tollTransactionRepository.save(testTransaction);
        
        TollTransaction pendingTransaction = TollTransaction.builder()
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(secondRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(100.00))
                .dynamicMultiplier(BigDecimal.ONE)
                .totalAmount(BigDecimal.valueOf(100.00))
                .distanceKm(BigDecimal.valueOf(10.0))
                .paymentStatus(PaymentStatus.PENDING)
                .transactionTime(LocalDateTime.now())
                .retryCount(0)
                .isDisputed(false)
                .build();
        tollTransactionRepository.save(pendingTransaction);
        
        // Find completed transactions
        List<TollTransaction> completedTransactions = tollTransactionRepository.findByPaymentStatusOrderByTransactionTimeDesc(PaymentStatus.COMPLETED);
        assertEquals(1, completedTransactions.size());
        assertEquals(PaymentStatus.COMPLETED, completedTransactions.get(0).getPaymentStatus());
        
        // Find pending transactions
        List<TollTransaction> pendingTransactions = tollTransactionRepository.findByPaymentStatusOrderByTransactionTimeDesc(PaymentStatus.PENDING);
        assertEquals(1, pendingTransactions.size());
        assertEquals(PaymentStatus.PENDING, pendingTransactions.get(0).getPaymentStatus());
    }

    @Test
    @DisplayName("Should find transactions by toll zone")
    void shouldFindTransactionsByTollZone() {
        // Save test transaction
        tollTransactionRepository.save(testTransaction);
        
        // Find transactions by toll zone
        List<TollTransaction> transactions = tollTransactionRepository.findByTollZoneIdOrderByTransactionTimeDesc(testTollZone.getZoneId());
        
        assertEquals(1, transactions.size());
        assertEquals(testTollZone.getZoneId(), transactions.get(0).getTollZoneId());
    }

    @Test
    @DisplayName("Should count transactions by payment status")
    void shouldCountTransactionsByPaymentStatus() {
        // Save transactions with different statuses
        testTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        tollTransactionRepository.save(testTransaction);
        
        TollTransaction pendingTransaction = TollTransaction.builder()
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(secondRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(100.00))
                .dynamicMultiplier(BigDecimal.ONE)
                .totalAmount(BigDecimal.valueOf(100.00))
                .distanceKm(BigDecimal.valueOf(10.0))
                .paymentStatus(PaymentStatus.PENDING)
                .transactionTime(LocalDateTime.now())
                .retryCount(0)
                .isDisputed(false)
                .build();
        tollTransactionRepository.save(pendingTransaction);
        
        // Count by status
        long completedCount = tollTransactionRepository.countByPaymentStatus(PaymentStatus.COMPLETED);
        long pendingCount = tollTransactionRepository.countByPaymentStatus(PaymentStatus.PENDING);
        
        assertEquals(1, completedCount);
        assertEquals(1, pendingCount);
    }

    @Test
    @DisplayName("Should calculate total revenue for date range")
    void shouldCalculateTotalRevenueForDateRange() {
        // Save completed transactions
        testTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        testTransaction.setTotalAmount(BigDecimal.valueOf(150.00));
        tollTransactionRepository.save(testTransaction);
        
        TollTransaction anotherTransaction = TollTransaction.builder()
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(secondRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(100.00))
                .dynamicMultiplier(BigDecimal.ONE)
                .totalAmount(BigDecimal.valueOf(100.00))
                .distanceKm(BigDecimal.valueOf(10.0))
                .paymentStatus(PaymentStatus.COMPLETED)
                .transactionTime(LocalDateTime.now().minusMinutes(10))
                .retryCount(0)
                .isDisputed(false)
                .build();
        tollTransactionRepository.save(anotherTransaction);
        
        // Calculate total revenue
        LocalDateTime startDate = LocalDateTime.now().minusHours(1);
        LocalDateTime endDate = LocalDateTime.now().plusHours(1);
        
        BigDecimal totalRevenue = tollTransactionRepository.calculateTotalRevenue(startDate, endDate);
        
        assertEquals(0, BigDecimal.valueOf(250.00).compareTo(totalRevenue));
    }

    @Test
    @DisplayName("Should find transactions within date range")
    void shouldFindTransactionsWithinDateRange() {
        // Save transactions at different times
        testTransaction.setTransactionTime(LocalDateTime.now().minusMinutes(30));
        tollTransactionRepository.save(testTransaction);
        
        TollTransaction recentTransaction = TollTransaction.builder()
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(secondRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(100.00))
                .dynamicMultiplier(BigDecimal.ONE)
                .totalAmount(BigDecimal.valueOf(100.00))
                .distanceKm(BigDecimal.valueOf(10.0))
                .paymentStatus(PaymentStatus.PENDING)
                .transactionTime(LocalDateTime.now().minusMinutes(5))
                .retryCount(0)
                .isDisputed(false)
                .build();
        tollTransactionRepository.save(recentTransaction);
        
        // Find transactions in the last 20 minutes
        LocalDateTime startDate = LocalDateTime.now().minusMinutes(20);
        LocalDateTime endDate = LocalDateTime.now();
        
        List<TollTransaction> transactions = tollTransactionRepository.findTransactionsBetween(startDate, endDate);
        
        assertEquals(1, transactions.size());
        assertEquals(recentTransaction.getVehicleId(), transactions.get(0).getVehicleId());
    }

    @Test
    @DisplayName("Should find high fraud risk transactions")
    void shouldFindHighFraudRiskTransactions() {
        // Save transaction with high fraud score
        testTransaction.setFraudScore(BigDecimal.valueOf(0.85));
        tollTransactionRepository.save(testTransaction);
        
        // Save transaction with low fraud score
        TollTransaction lowRiskTransaction = TollTransaction.builder()
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(secondRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(100.00))
                .dynamicMultiplier(BigDecimal.ONE)
                .totalAmount(BigDecimal.valueOf(100.00))
                .distanceKm(BigDecimal.valueOf(10.0))
                .paymentStatus(PaymentStatus.COMPLETED)
                .transactionTime(LocalDateTime.now())
                .fraudScore(BigDecimal.valueOf(0.2))
                .retryCount(0)
                .isDisputed(false)
                .build();
        tollTransactionRepository.save(lowRiskTransaction);
        
        // Find high fraud risk transactions
        List<TollTransaction> highRiskTransactions = tollTransactionRepository.findHighFraudRiskTransactions(BigDecimal.valueOf(0.7));
        
        assertEquals(1, highRiskTransactions.size());
        assertEquals(BigDecimal.valueOf(0.85), highRiskTransactions.get(0).getFraudScore());
    }

    @Test
    @DisplayName("Should find disputed transactions")
    void shouldFindDisputedTransactions() {
        // Save disputed transaction
        testTransaction.setIsDisputed(true);
        testTransaction.setDisputeReason("Incorrect amount");
        tollTransactionRepository.save(testTransaction);
        
        // Save non-disputed transaction
        TollTransaction normalTransaction = TollTransaction.builder()
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(secondRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(100.00))
                .dynamicMultiplier(BigDecimal.ONE)
                .totalAmount(BigDecimal.valueOf(100.00))
                .distanceKm(BigDecimal.valueOf(10.0))
                .paymentStatus(PaymentStatus.COMPLETED)
                .transactionTime(LocalDateTime.now())
                .retryCount(0)
                .isDisputed(false)
                .build();
        tollTransactionRepository.save(normalTransaction);
        
        // Find disputed transactions
        List<TollTransaction> disputedTransactions = tollTransactionRepository.findByIsDisputedTrueOrderByTransactionTimeDesc();
        
        assertEquals(1, disputedTransactions.size());
        assertTrue(disputedTransactions.get(0).getIsDisputed());
        assertEquals("Incorrect amount", disputedTransactions.get(0).getDisputeReason());
    }

    @Test
    @DisplayName("Should find most recent transaction for vehicle")
    void shouldFindMostRecentTransactionForVehicle() {
        // Save older transaction
        testTransaction.setTransactionTime(LocalDateTime.now().minusMinutes(30));
        tollTransactionRepository.save(testTransaction);
        
        // Save newer transaction
        TollTransaction newerTransaction = TollTransaction.builder()
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(secondRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(100.00))
                .dynamicMultiplier(BigDecimal.ONE)
                .totalAmount(BigDecimal.valueOf(100.00))
                .distanceKm(BigDecimal.valueOf(10.0))
                .paymentStatus(PaymentStatus.COMPLETED)
                .transactionTime(LocalDateTime.now().minusMinutes(5))
                .retryCount(0)
                .isDisputed(false)
                .build();
        tollTransactionRepository.save(newerTransaction);
        
        // Find most recent transaction
        Optional<TollTransaction> mostRecent = tollTransactionRepository.findFirstByVehicleIdOrderByTransactionTimeDesc(testVehicle.getVehicleId());
        
        assertTrue(mostRecent.isPresent());
        assertEquals(newerTransaction.getTotalAmount(), mostRecent.get().getTotalAmount());
        assertTrue(mostRecent.get().getTransactionTime().isAfter(testTransaction.getTransactionTime()));
    }
}
