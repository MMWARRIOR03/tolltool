package com.example.tollTool.integration;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.dto.LocationUpdateResponse;
import com.example.tollTool.dto.TollCalculationResponse;
import com.example.tollTool.dto.VehicleRegistrationRequest;
import com.example.tollTool.dto.VehicleResponse;
import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import com.example.tollTool.service.GPSProcessingService;
import com.example.tollTool.service.TollCalculationService;
import com.example.tollTool.service.VehicleService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end integration test for complete toll collection workflow.
 * Tests the entire flow from GPS data ingestion to toll calculation and payment.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TollCollectionWorkflowIntegrationTest extends BaseIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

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
    private VehicleService vehicleService;

    @Autowired
    private GPSProcessingService gpsProcessingService;

    @Autowired
    private TollCalculationService tollCalculationService;

    private String baseUrl;
    private String testVehicleId;
    private String testTollZoneId;

    @BeforeEach
    void setUp() {
        baseUrl = "http://localhost:" + port;
        setupTestData();
    }

    private void setupTestData() {
        // Create test toll zone
        TollZone tollZone = TollZone.builder()
                .zoneId("TEST_ZONE_001")
                .zoneName("Test Highway Zone")
                .baseRate(new BigDecimal("2.50"))
                .roadType(RoadType.HIGHWAY)
                .isActive(true)
                .build();
        tollZoneRepository.save(tollZone);
        testTollZoneId = tollZone.getZoneId();

        // Create pricing rule
        PricingRule pricingRule = PricingRule.builder()
                .ruleId("TEST_RULE_001")
                .tollZoneId(testTollZoneId)
                .type(PricingType.TIME_BASED)
                .multiplier(new BigDecimal("1.5"))
                .isActive(true)
                .build();
        pricingRuleRepository.save(pricingRule);

        // Register test vehicle
        VehicleRegistrationRequest vehicleRequest = VehicleRegistrationRequest.builder()
                .registrationNumber("TEST123")
                .vehicleType("CAR")
                .ownerId("TEST_OWNER_001")
                .deviceId("ESP32_TEST_001")
                .build();

        ResponseEntity<VehicleResponse> vehicleResponse = restTemplate.postForEntity(
                baseUrl + "/api/vehicles/register",
                vehicleRequest,
                VehicleResponse.class
        );

        assertEquals(HttpStatus.CREATED, vehicleResponse.getStatusCode());
        assertNotNull(vehicleResponse.getBody());
        testVehicleId = vehicleResponse.getBody().getVehicleId();
    }

    @Test
    @Transactional
    void testCompleteE2ETollCollectionWorkflow() {
        // Step 1: Vehicle enters toll zone
        LocationUpdateRequest entryLocation = LocationUpdateRequest.builder()
                .vehicleId(testVehicleId)
                .latitude(12.9716)
                .longitude(77.5946)
                .altitude(920.0)
                .speed(60.0)
                .heading(45.0)
                .satellites(8)
                .accuracy(5.0)
                .timestamp(LocalDateTime.now())
                .build();

        ResponseEntity<LocationUpdateResponse> entryResponse = restTemplate.postForEntity(
                baseUrl + "/api/gps/location",
                entryLocation,
                LocationUpdateResponse.class
        );

        assertEquals(HttpStatus.OK, entryResponse.getStatusCode());
        assertNotNull(entryResponse.getBody());
        assertTrue(entryResponse.getBody().isProcessed());

        // Step 2: Vehicle travels within toll zone
        LocationUpdateRequest travelLocation = LocationUpdateRequest.builder()
                .vehicleId(testVehicleId)
                .latitude(12.9816)
                .longitude(77.6046)
                .altitude(925.0)
                .speed(65.0)
                .heading(45.0)
                .satellites(9)
                .accuracy(4.0)
                .timestamp(LocalDateTime.now().plusMinutes(10))
                .build();

        ResponseEntity<LocationUpdateResponse> travelResponse = restTemplate.postForEntity(
                baseUrl + "/api/gps/location",
                travelLocation,
                LocationUpdateResponse.class
        );

        assertEquals(HttpStatus.OK, travelResponse.getStatusCode());
        assertTrue(travelResponse.getBody().isProcessed());

        // Step 3: Vehicle exits toll zone
        LocationUpdateRequest exitLocation = LocationUpdateRequest.builder()
                .vehicleId(testVehicleId)
                .latitude(12.9916)
                .longitude(77.6146)
                .altitude(930.0)
                .speed(70.0)
                .heading(45.0)
                .satellites(10)
                .accuracy(3.0)
                .timestamp(LocalDateTime.now().plusMinutes(20))
                .build();

        ResponseEntity<LocationUpdateResponse> exitResponse = restTemplate.postForEntity(
                baseUrl + "/api/gps/location",
                exitLocation,
                LocationUpdateResponse.class
        );

        assertEquals(HttpStatus.OK, exitResponse.getStatusCode());
        assertTrue(exitResponse.getBody().isProcessed());

        // Step 4: Verify location data was stored
        List<LocationData> locationHistory = locationDataRepository.findByVehicleIdOrderByTimestampDesc(testVehicleId);
        assertEquals(3, locationHistory.size());

        // Step 5: Verify route segment was created
        List<RouteSegment> routeSegments = routeSegmentRepository.findByVehicleIdOrderByEntryTimeDesc(testVehicleId);
        assertFalse(routeSegments.isEmpty());

        RouteSegment segment = routeSegments.get(0);
        assertNotNull(segment.getEntryPoint());
        assertNotNull(segment.getExitPoint());
        assertTrue(segment.getDistanceKm() > 0);

        // Step 6: Verify toll transaction was created
        List<TollTransaction> transactions = tollTransactionRepository.findByVehicleIdOrderByTimestampDesc(testVehicleId);
        assertFalse(transactions.isEmpty());

        TollTransaction transaction = transactions.get(0);
        assertNotNull(transaction.getAmount());
        assertTrue(transaction.getAmount().compareTo(BigDecimal.ZERO) > 0);
        assertEquals(PaymentStatus.PENDING, transaction.getStatus());

        // Step 7: Get toll calculation details
        ResponseEntity<TollCalculationResponse> calculationResponse = restTemplate.getForEntity(
                baseUrl + "/api/toll/calculation/" + transaction.getTransactionId(),
                TollCalculationResponse.class
        );

        assertEquals(HttpStatus.OK, calculationResponse.getStatusCode());
        assertNotNull(calculationResponse.getBody());
        assertEquals(transaction.getAmount(), calculationResponse.getBody().getAmount());
    }

    @Test
    void testGPSDataValidationAndFraudDetection() {
        // Test invalid GPS coordinates (outside India)
        LocationUpdateRequest invalidLocation = LocationUpdateRequest.builder()
                .vehicleId(testVehicleId)
                .latitude(40.7128) // New York coordinates
                .longitude(-74.0060)
                .altitude(10.0)
                .speed(60.0)
                .heading(0.0)
                .satellites(8)
                .accuracy(5.0)
                .timestamp(LocalDateTime.now())
                .build();

        ResponseEntity<LocationUpdateResponse> invalidResponse = restTemplate.postForEntity(
                baseUrl + "/api/gps/location",
                invalidLocation,
                LocationUpdateResponse.class
        );

        assertEquals(HttpStatus.BAD_REQUEST, invalidResponse.getStatusCode());

        // Test impossible speed (teleportation detection)
        LocationUpdateRequest location1 = LocationUpdateRequest.builder()
                .vehicleId(testVehicleId)
                .latitude(12.9716)
                .longitude(77.5946)
                .altitude(920.0)
                .speed(60.0)
                .heading(45.0)
                .satellites(8)
                .accuracy(5.0)
                .timestamp(LocalDateTime.now())
                .build();

        restTemplate.postForEntity(baseUrl + "/api/gps/location", location1, LocationUpdateResponse.class);

        // Location 500km away just 1 minute later (impossible speed)
        LocationUpdateRequest location2 = LocationUpdateRequest.builder()
                .vehicleId(testVehicleId)
                .latitude(17.3850) // Hyderabad coordinates
                .longitude(78.4867)
                .altitude(542.0)
                .speed(60.0)
                .heading(45.0)
                .satellites(8)
                .accuracy(5.0)
                .timestamp(LocalDateTime.now().plusMinutes(1))
                .build();

        ResponseEntity<LocationUpdateResponse> teleportResponse = restTemplate.postForEntity(
                baseUrl + "/api/gps/location",
                location2,
                LocationUpdateResponse.class
        );

        // Should be flagged as suspicious but still processed
        assertEquals(HttpStatus.OK, teleportResponse.getStatusCode());
        assertNotNull(teleportResponse.getBody());
        assertTrue(teleportResponse.getBody().isSuspicious());
    }

    @Test
    void testDynamicPricingApplication() {
        // Create high traffic scenario
        for (int i = 0; i < 5; i++) {
            String vehicleId = "TRAFFIC_VEHICLE_" + i;
            
            // Register vehicle
            VehicleRegistrationRequest vehicleRequest = VehicleRegistrationRequest.builder()
                    .registrationNumber("TRAFFIC" + i)
                    .vehicleType("CAR")
                    .ownerId("TRAFFIC_OWNER_" + i)
                    .deviceId("ESP32_TRAFFIC_" + i)
                    .build();

            restTemplate.postForEntity(baseUrl + "/api/vehicles/register", vehicleRequest, VehicleResponse.class);

            // Send location updates to create traffic
            LocationUpdateRequest location = LocationUpdateRequest.builder()
                    .vehicleId(vehicleId)
                    .latitude(12.9716 + (i * 0.001))
                    .longitude(77.5946 + (i * 0.001))
                    .altitude(920.0)
                    .speed(30.0) // Slow speed indicates traffic
                    .heading(45.0)
                    .satellites(8)
                    .accuracy(5.0)
                    .timestamp(LocalDateTime.now())
                    .build();

            restTemplate.postForEntity(baseUrl + "/api/gps/location", location, LocationUpdateResponse.class);
        }

        // Now test pricing for main vehicle in high traffic
        LocationUpdateRequest entryLocation = LocationUpdateRequest.builder()
                .vehicleId(testVehicleId)
                .latitude(12.9716)
                .longitude(77.5946)
                .altitude(920.0)
                .speed(25.0) // Slow speed due to traffic
                .heading(45.0)
                .satellites(8)
                .accuracy(5.0)
                .timestamp(LocalDateTime.now())
                .build();

        restTemplate.postForEntity(baseUrl + "/api/gps/location", entryLocation, LocationUpdateResponse.class);

        LocationUpdateRequest exitLocation = LocationUpdateRequest.builder()
                .vehicleId(testVehicleId)
                .latitude(12.9816)
                .longitude(77.6046)
                .altitude(925.0)
                .speed(30.0)
                .heading(45.0)
                .satellites(9)
                .accuracy(4.0)
                .timestamp(LocalDateTime.now().plusMinutes(15))
                .build();

        restTemplate.postForEntity(baseUrl + "/api/gps/location", exitLocation, LocationUpdateResponse.class);

        // Verify dynamic pricing was applied
        List<TollTransaction> transactions = tollTransactionRepository.findByVehicleIdOrderByTimestampDesc(testVehicleId);
        assertFalse(transactions.isEmpty());

        TollTransaction transaction = transactions.get(0);
        // Should have higher toll due to traffic-based pricing
        assertTrue(transaction.getAmount().compareTo(new BigDecimal("2.50")) > 0);
    }

    @Test
    void testPaymentProcessingIntegration() {
        // Complete a toll journey
        LocationUpdateRequest entryLocation = LocationUpdateRequest.builder()
                .vehicleId(testVehicleId)
                .latitude(12.9716)
                .longitude(77.5946)
                .altitude(920.0)
                .speed(60.0)
                .heading(45.0)
                .satellites(8)
                .accuracy(5.0)
                .timestamp(LocalDateTime.now())
                .build();

        restTemplate.postForEntity(baseUrl + "/api/gps/location", entryLocation, LocationUpdateResponse.class);

        LocationUpdateRequest exitLocation = LocationUpdateRequest.builder()
                .vehicleId(testVehicleId)
                .latitude(12.9816)
                .longitude(77.6046)
                .altitude(925.0)
                .speed(65.0)
                .heading(45.0)
                .satellites(9)
                .accuracy(4.0)
                .timestamp(LocalDateTime.now().plusMinutes(10))
                .build();

        restTemplate.postForEntity(baseUrl + "/api/gps/location", exitLocation, LocationUpdateResponse.class);

        // Get the created transaction
        List<TollTransaction> transactions = tollTransactionRepository.findByVehicleIdOrderByTimestampDesc(testVehicleId);
        assertFalse(transactions.isEmpty());

        TollTransaction transaction = transactions.get(0);
        String transactionId = transaction.getTransactionId();

        // Process payment
        ResponseEntity<String> paymentResponse = restTemplate.postForEntity(
                baseUrl + "/api/payment/process/" + transactionId,
                null,
                String.class
        );

        assertEquals(HttpStatus.OK, paymentResponse.getStatusCode());

        // Verify payment status updated
        Optional<TollTransaction> updatedTransaction = tollTransactionRepository.findById(transactionId);
        assertTrue(updatedTransaction.isPresent());
        // Payment status should be updated (COMPLETED or FAILED depending on mock gateway)
        assertNotEquals(PaymentStatus.PENDING, updatedTransaction.get().getStatus());
    }

    @Test
    void testVehicleFleetManagement() {
        // Register multiple vehicles for fleet testing
        for (int i = 1; i <= 3; i++) {
            VehicleRegistrationRequest vehicleRequest = VehicleRegistrationRequest.builder()
                    .registrationNumber("FLEET" + i)
                    .vehicleType("TRUCK")
                    .ownerId("FLEET_OWNER_001")
                    .deviceId("ESP32_FLEET_" + i)
                    .build();

            ResponseEntity<VehicleResponse> response = restTemplate.postForEntity(
                    baseUrl + "/api/vehicles/register",
                    vehicleRequest,
                    VehicleResponse.class
            );

            assertEquals(HttpStatus.CREATED, response.getStatusCode());
        }

        // Get fleet status
        ResponseEntity<String> fleetResponse = restTemplate.getForEntity(
                baseUrl + "/api/vehicles/fleet/FLEET_OWNER_001",
                String.class
        );

        assertEquals(HttpStatus.OK, fleetResponse.getStatusCode());
        assertNotNull(fleetResponse.getBody());
    }

    @Test
    void testSystemHealthAndMonitoring() {
        // Test health endpoint
        ResponseEntity<String> healthResponse = restTemplate.getForEntity(
                baseUrl + "/actuator/health",
                String.class
        );

        assertEquals(HttpStatus.OK, healthResponse.getStatusCode());

        // Test custom health endpoint
        ResponseEntity<String> customHealthResponse = restTemplate.getForEntity(
                baseUrl + "/api/health/system",
                String.class
        );

        assertEquals(HttpStatus.OK, customHealthResponse.getStatusCode());

        // Test metrics endpoint
        ResponseEntity<String> metricsResponse = restTemplate.getForEntity(
                baseUrl + "/api/metrics/system",
                String.class
        );

        assertEquals(HttpStatus.OK, metricsResponse.getStatusCode());
    }
}