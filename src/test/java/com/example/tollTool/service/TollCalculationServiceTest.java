package com.example.tollTool.service;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for TollCalculationService.
 * Tests toll calculation logic, validation, and business rules.
 */
@ExtendWith(MockitoExtension.class)
class TollCalculationServiceTest {

    @Mock
    private RouteSegmentRepository routeSegmentRepository;

    @Mock
    private RouteReviewRepository routeReviewRepository;

    @Mock
    private TollZoneRepository tollZoneRepository;

    @Mock
    private PricingRuleRepository pricingRuleRepository;

    @Mock
    private TollTransactionRepository tollTransactionRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private TollValidationService tollValidationService;

    @Mock
    private DynamicPricingService dynamicPricingService;

    @Mock
    private MetricsService metricsService;

    @InjectMocks
    private TollCalculationService tollCalculationService;

    private RouteSegment testRouteSegment;
    private TollZone testTollZone;
    private Vehicle testVehicle;
    private GeometryFactory geometryFactory;

    @BeforeEach
    void setUp() {
        geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);
        
        // Create test data
        setupTestRouteSegment();
        setupTestTollZone();
        setupTestVehicle();
    }

    private void setupTestRouteSegment() {
        Point entryPoint = geometryFactory.createPoint(new Coordinate(77.5946, 12.9716));
        Point exitPoint = geometryFactory.createPoint(new Coordinate(77.6046, 12.9816));
        
        testRouteSegment = RouteSegment.builder()
                .segmentId(UUID.randomUUID())
                .vehicleId("TEST_VEHICLE_001")
                .tollZoneId(UUID.randomUUID())
                .entryPoint(entryPoint)
                .exitPoint(exitPoint)
                .entryTime(LocalDateTime.now().minusMinutes(30))
                .exitTime(LocalDateTime.now())
                .distanceKm(BigDecimal.valueOf(5.5))
                .averageSpeed(BigDecimal.valueOf(45.0))
                .status(SegmentStatus.COMPLETED)
                .dataQualityScore(BigDecimal.valueOf(0.95))
                .build();
    }

    private void setupTestTollZone() {
        testTollZone = TollZone.builder()
                .zoneId(testRouteSegment.getTollZoneId())
                .zoneName("Test Highway Zone")
                .zoneCode("THZ001")
                .baseRate(BigDecimal.valueOf(2.50)) // ₹2.50 per km
                .roadType(RoadType.HIGHWAY)
                .isActive(true)
                .priority(5)
                .build();
    }

    private void setupTestVehicle() {
        testVehicle = Vehicle.builder()
                .vehicleId("TEST_VEHICLE_001")
                .registrationNumber("KA01AB1234")
                .vehicleType(VehicleType.CAR)
                .ownerId("OWNER_001")
                .status(VehicleStatus.ACTIVE)
                .build();
    }

    private void mockDynamicPricingService(VehicleType vehicleType, BigDecimal finalMultiplier) {
        DynamicPricingService.PricingMultiplier pricingMultiplier = DynamicPricingService.PricingMultiplier.builder()
                .tollZoneId(testTollZone.getZoneId())
                .vehicleType(vehicleType)
                .baseMultiplier(BigDecimal.ONE)
                .trafficMultiplier(BigDecimal.ONE)
                .timeMultiplier(finalMultiplier)
                .weatherMultiplier(BigDecimal.ONE)
                .eventMultiplier(BigDecimal.ONE)
                .finalMultiplier(finalMultiplier)
                .calculatedAt(LocalDateTime.now())
                .build();
        when(dynamicPricingService.calculatePricingMultiplier(testTollZone.getZoneId(), vehicleType))
                .thenReturn(pricingMultiplier);
    }

    @Test
    void testCalculateToll_BasicCalculation() {
        // Arrange
        when(tollZoneRepository.findById(testRouteSegment.getTollZoneId()))
                .thenReturn(Optional.of(testTollZone));
        when(vehicleRepository.findById(testRouteSegment.getVehicleId()))
                .thenReturn(Optional.of(testVehicle));
        
        mockDynamicPricingService(testVehicle.getVehicleType(), BigDecimal.ONE);
        
        TollValidationService.TollValidationResult validationResult = 
                new TollValidationService.TollValidationResult();
        when(tollValidationService.validateTransaction(any())).thenReturn(validationResult);
        
        TollTransaction savedTransaction = TollTransaction.builder()
                .transactionId(UUID.randomUUID())
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(testRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(13.75))
                .dynamicMultiplier(BigDecimal.ONE)
                .totalAmount(BigDecimal.valueOf(13.75))
                .distanceKm(testRouteSegment.getDistanceKm())
                .paymentStatus(PaymentStatus.PENDING)
                .build();
        
        when(tollTransactionRepository.save(any(TollTransaction.class)))
                .thenReturn(savedTransaction);

        // Act
        TollTransaction result = tollCalculationService.calculateToll(testRouteSegment);

        // Assert
        assertNotNull(result);
        assertEquals(testVehicle.getVehicleId(), result.getVehicleId());
        assertEquals(testRouteSegment.getSegmentId(), result.getRouteSegmentId());
        assertEquals(testTollZone.getZoneId(), result.getTollZoneId());
        
        // Base calculation: 5.5 km * ₹2.50/km * 1.0 (car multiplier) = ₹13.75
        assertEquals(0, BigDecimal.valueOf(13.75).compareTo(result.getBaseAmount()));
        assertEquals(0, BigDecimal.ONE.compareTo(result.getDynamicMultiplier()));
        assertEquals(0, BigDecimal.valueOf(13.75).compareTo(result.getTotalAmount()));
        
        verify(tollTransactionRepository).save(any(TollTransaction.class));
    }

    @Test
    void testCalculateToll_WithDynamicPricing() {
        // Arrange
        PricingRule surgePricingRule = PricingRule.builder()
                .ruleId(UUID.randomUUID())
                .ruleName("Peak Hour Surge")
                .pricingType(PricingType.TIME_BASED)
                .multiplier(BigDecimal.valueOf(1.5))
                .priority(80)
                .isActive(true)
                .effectiveFrom(LocalDateTime.now().minusDays(1))
                .build();

        when(tollZoneRepository.findById(testRouteSegment.getTollZoneId()))
                .thenReturn(Optional.of(testTollZone));
        when(vehicleRepository.findById(testRouteSegment.getVehicleId()))
                .thenReturn(Optional.of(testVehicle));
        mockDynamicPricingService(testVehicle.getVehicleType(), BigDecimal.valueOf(1.5));
        
        TollValidationService.TollValidationResult validationResult = 
                new TollValidationService.TollValidationResult();
        when(tollValidationService.validateTransaction(any())).thenReturn(validationResult);
        
        TollTransaction savedTransaction = TollTransaction.builder()
                .transactionId(UUID.randomUUID())
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(testRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(13.75))
                .dynamicMultiplier(BigDecimal.valueOf(1.5))
                .totalAmount(BigDecimal.valueOf(20.63))
                .distanceKm(testRouteSegment.getDistanceKm())
                .paymentStatus(PaymentStatus.PENDING)
                .build();
        
        when(tollTransactionRepository.save(any(TollTransaction.class)))
                .thenReturn(savedTransaction);

        // Act
        TollTransaction result = tollCalculationService.calculateToll(testRouteSegment);

        // Assert
        assertNotNull(result);
        assertEquals(0, BigDecimal.valueOf(1.5).compareTo(result.getDynamicMultiplier()));
        assertEquals(0, BigDecimal.valueOf(20.63).compareTo(result.getTotalAmount()));
    }

    @Test
    void testCalculateToll_TruckVehicleType() {
        // Arrange
        testVehicle.setVehicleType(VehicleType.TRUCK); // 2.5x multiplier
        
        when(tollZoneRepository.findById(testRouteSegment.getTollZoneId()))
                .thenReturn(Optional.of(testTollZone));
        when(vehicleRepository.findById(testRouteSegment.getVehicleId()))
                .thenReturn(Optional.of(testVehicle));
        
        mockDynamicPricingService(VehicleType.TRUCK, BigDecimal.ONE);
        
        TollValidationService.TollValidationResult validationResult = 
                new TollValidationService.TollValidationResult();
        when(tollValidationService.validateTransaction(any())).thenReturn(validationResult);
        
        TollTransaction savedTransaction = TollTransaction.builder()
                .transactionId(UUID.randomUUID())
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(testRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(34.38)) // 5.5 * 2.50 * 2.5
                .dynamicMultiplier(BigDecimal.ONE)
                .totalAmount(BigDecimal.valueOf(34.38))
                .distanceKm(testRouteSegment.getDistanceKm())
                .paymentStatus(PaymentStatus.PENDING)
                .build();
        
        when(tollTransactionRepository.save(any(TollTransaction.class)))
                .thenReturn(savedTransaction);

        // Act
        TollTransaction result = tollCalculationService.calculateToll(testRouteSegment);

        // Assert
        assertNotNull(result);
        // Base calculation: 5.5 km * ₹2.50/km * 2.5 (truck multiplier) = ₹34.38
        assertEquals(0, BigDecimal.valueOf(34.38).compareTo(result.getBaseAmount()));
    }

    @Test
    void testCalculateToll_ValidationFailure() {
        // Arrange
        when(tollZoneRepository.findById(testRouteSegment.getTollZoneId()))
                .thenReturn(Optional.of(testTollZone));
        when(vehicleRepository.findById(testRouteSegment.getVehicleId()))
                .thenReturn(Optional.of(testVehicle));
        
        mockDynamicPricingService(testVehicle.getVehicleType(), BigDecimal.ONE);
        
        TollValidationService.TollValidationResult validationResult = 
                new TollValidationService.TollValidationResult();
        validationResult.addError("Invalid distance");
        when(tollValidationService.validateTransaction(any())).thenReturn(validationResult);

        // Act & Assert
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> {
            tollCalculationService.calculateToll(testRouteSegment);
        });
        
        assertTrue(exception.getMessage().contains("Transaction validation failed"));
        verify(tollTransactionRepository, never()).save(any());
    }

    @Test
    void testCalculateToll_IncompleteRouteSegment() {
        // Arrange
        testRouteSegment.setStatus(SegmentStatus.ACTIVE);
        testRouteSegment.setExitTime(null);

        // Act & Assert
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> {
            tollCalculationService.calculateToll(testRouteSegment);
        });
        
        assertTrue(exception.getMessage().contains("Route segment must be completed"));
    }

    @Test
    void testCalculateToll_TollZoneNotFound() {
        // Arrange
        when(tollZoneRepository.findById(testRouteSegment.getTollZoneId()))
                .thenReturn(Optional.empty());

        // Act & Assert
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> {
            tollCalculationService.calculateToll(testRouteSegment);
        });
        
        assertTrue(exception.getMessage().contains("Toll zone not found"));
    }

    @Test
    void testCalculateToll_VehicleNotFound() {
        // Arrange
        when(tollZoneRepository.findById(testRouteSegment.getTollZoneId()))
                .thenReturn(Optional.of(testTollZone));
        when(vehicleRepository.findById(testRouteSegment.getVehicleId()))
                .thenReturn(Optional.empty());

        // Act & Assert
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> {
            tollCalculationService.calculateToll(testRouteSegment);
        });
        
        assertTrue(exception.getMessage().contains("Vehicle not found"));
    }

    @Test
    void testEstimateToll() {
        // Arrange
        testRouteSegment.setStatus(SegmentStatus.ACTIVE);
        testRouteSegment.setExitTime(null);
        testRouteSegment.setDistanceKm(null);
        
        when(tollZoneRepository.findById(testRouteSegment.getTollZoneId()))
                .thenReturn(Optional.of(testTollZone));
        when(vehicleRepository.findById(testRouteSegment.getVehicleId()))
                .thenReturn(Optional.of(testVehicle));
        
        mockDynamicPricingService(testVehicle.getVehicleType(), BigDecimal.ONE);

        // Act
        BigDecimal estimate = tollCalculationService.estimateToll(testRouteSegment);

        // Assert
        assertNotNull(estimate);
        assertTrue(estimate.compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    void testCalculateTollByIds() {
        // Arrange
        UUID routeSegmentId = testRouteSegment.getSegmentId();
        String vehicleId = testRouteSegment.getVehicleId();
        
        when(routeSegmentRepository.findByIdForUpdate(routeSegmentId))
                .thenReturn(Optional.of(testRouteSegment));
        when(tollZoneRepository.findById(testRouteSegment.getTollZoneId()))
                .thenReturn(Optional.of(testTollZone));
        when(vehicleRepository.findById(testRouteSegment.getVehicleId()))
                .thenReturn(Optional.of(testVehicle));
        mockDynamicPricingService(testVehicle.getVehicleType(), BigDecimal.ONE);
        
        TollValidationService.TollValidationResult validationResult = 
                new TollValidationService.TollValidationResult();
        when(tollValidationService.validateTransaction(any())).thenReturn(validationResult);
        
        TollTransaction savedTransaction = TollTransaction.builder()
                .transactionId(UUID.randomUUID())
                .vehicleId(testVehicle.getVehicleId())
                .routeSegmentId(testRouteSegment.getSegmentId())
                .tollZoneId(testTollZone.getZoneId())
                .baseAmount(BigDecimal.valueOf(13.75))
                .dynamicMultiplier(BigDecimal.ONE)
                .totalAmount(BigDecimal.valueOf(13.75))
                .distanceKm(testRouteSegment.getDistanceKm())
                .paymentStatus(PaymentStatus.PENDING)
                .build();
        
        when(tollTransactionRepository.save(any(TollTransaction.class)))
                .thenReturn(savedTransaction);

        // Act
        TollTransaction result = tollCalculationService.calculateTollByIds(vehicleId, routeSegmentId);

        // Assert
        assertNotNull(result);
        assertEquals(vehicleId, result.getVehicleId());
        assertEquals(routeSegmentId, result.getRouteSegmentId());
    }

    @Test
    void testCalculateTollByIds_RouteSegmentNotFound() {
        // Arrange
        UUID routeSegmentId = UUID.randomUUID();
        String vehicleId = "TEST_VEHICLE_001";
        
        when(routeSegmentRepository.findByIdForUpdate(routeSegmentId))
                .thenReturn(Optional.empty());

        // Act & Assert
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> {
            tollCalculationService.calculateTollByIds(vehicleId, routeSegmentId);
        });
        
        assertTrue(exception.getMessage().contains("Route segment not found"));
    }

    @Test
    void testCalculateTollByIds_VehicleMismatch() {
        // Arrange
        UUID routeSegmentId = testRouteSegment.getSegmentId();
        String wrongVehicleId = "WRONG_VEHICLE_001";
        
        when(routeSegmentRepository.findByIdForUpdate(routeSegmentId))
                .thenReturn(Optional.of(testRouteSegment));

        // Act & Assert
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> {
            tollCalculationService.calculateTollByIds(wrongVehicleId, routeSegmentId);
        });
        
        assertTrue(exception.getMessage().contains("Route segment does not belong to vehicle"));
    }

    @Test
    void testGetTollSummary() {
        // Arrange
        String vehicleId = "TEST_VEHICLE_001";
        LocalDateTime startTime = LocalDateTime.now().minusDays(7);
        LocalDateTime endTime = LocalDateTime.now();
        
        List<TollTransaction> mockTransactions = List.of(
                TollTransaction.builder()
                        .vehicleId(vehicleId)
                        .totalAmount(BigDecimal.valueOf(15.50))
                        .distanceKm(BigDecimal.valueOf(6.2))
                        .paymentStatus(PaymentStatus.COMPLETED)
                        .build(),
                TollTransaction.builder()
                        .vehicleId(vehicleId)
                        .totalAmount(BigDecimal.valueOf(22.75))
                        .distanceKm(BigDecimal.valueOf(9.1))
                        .paymentStatus(PaymentStatus.COMPLETED)
                        .build()
        );
        
        when(tollTransactionRepository.findByVehicleIdAndTransactionTimeBetween(vehicleId, startTime, endTime))
                .thenReturn(mockTransactions);

        // Act
        TollCalculationService.TollCalculationSummary summary = 
                tollCalculationService.getTollSummary(vehicleId, startTime, endTime);

        // Assert
        assertNotNull(summary);
        assertEquals(vehicleId, summary.getVehicleId());
        assertEquals(2, summary.getTransactionCount());
        assertEquals(0, BigDecimal.valueOf(38.25).compareTo(summary.getTotalAmount()));
        assertEquals(0, BigDecimal.valueOf(15.3).compareTo(summary.getTotalDistance()));
        assertEquals(0, BigDecimal.valueOf(2.50).compareTo(summary.getAverageRatePerKm()));
    }
}
