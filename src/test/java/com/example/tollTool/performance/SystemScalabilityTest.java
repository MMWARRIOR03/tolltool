package com.example.tollTool.performance;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.dto.LocationUpdateResponse;
import com.example.tollTool.dto.VehicleRegistrationRequest;
import com.example.tollTool.dto.VehicleResponse;
import com.example.tollTool.entity.VehicleType;
import com.example.tollTool.integration.BaseIntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Scalability and performance tests for the toll system.
 * Tests system behavior under high load and concurrent access patterns.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SystemScalabilityTest extends BaseIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private String baseUrl;
    private ExecutorService executorService;

    @BeforeEach
    void setUp() {
        baseUrl = "http://localhost:" + port;
        executorService = Executors.newFixedThreadPool(50);
    }

    @AfterEach
    void shutDownExecutor() {
        executorService.shutdownNow();
    }

    @Test
    void testHighVolumeGPSDataProcessing() throws InterruptedException {
        // Test processing 1000 GPS updates concurrently
        int numberOfVehicles = 100;
        int updatesPerVehicle = 10;
        int totalUpdates = numberOfVehicles * updatesPerVehicle;

        // Register vehicles first
        List<String> vehicleIds = registerVehiclesInParallel(numberOfVehicles);
        assertEquals(numberOfVehicles, vehicleIds.size());

        // Send GPS updates concurrently
        CountDownLatch latch = new CountDownLatch(totalUpdates);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger errorCount = new AtomicInteger(0);
        List<Long> responseTimes = new CopyOnWriteArrayList<>();

        long startTime = System.currentTimeMillis();

        for (String vehicleId : vehicleIds) {
            for (int i = 0; i < updatesPerVehicle; i++) {
                final int updateIndex = i;
                executorService.submit(() -> {
                    try {
                        long requestStart = System.currentTimeMillis();
                        
                        LocationUpdateRequest request = createLocationUpdateRequest(vehicleId, updateIndex);
                        ResponseEntity<LocationUpdateResponse> response = restTemplate.postForEntity(
                                baseUrl + "/api/gps/location",
                                request,
                                LocationUpdateResponse.class
                        );

                        long requestEnd = System.currentTimeMillis();
                        responseTimes.add(requestEnd - requestStart);

                        if (response.getStatusCode() == HttpStatus.OK) {
                            successCount.incrementAndGet();
                        } else {
                            errorCount.incrementAndGet();
                        }
                    } catch (Exception e) {
                        errorCount.incrementAndGet();
                    } finally {
                        latch.countDown();
                    }
                });
            }
        }

        // Wait for all requests to complete (max 2 minutes)
        assertTrue(latch.await(120, TimeUnit.SECONDS), "Not all GPS updates completed within timeout");

        long endTime = System.currentTimeMillis();
        long totalTime = endTime - startTime;

        // Calculate performance metrics
        double throughput = (double) totalUpdates / (totalTime / 1000.0);
        double averageResponseTime = responseTimes.stream().mapToLong(Long::longValue).average().orElse(0);
        long maxResponseTime = responseTimes.stream().mapToLong(Long::longValue).max().orElse(0);

        // Assertions
        assertTrue(successCount.get() > totalUpdates * 0.95, 
                "Success rate should be > 95%, got: " + (successCount.get() * 100.0 / totalUpdates) + "%");
        assertTrue(throughput > 10, "Throughput should be > 10 requests/second, got: " + throughput);
        assertTrue(averageResponseTime < 5000, "Average response time should be < 5s, got: " + averageResponseTime + "ms");
        assertTrue(maxResponseTime < 30000, "Max response time should be < 30s, got: " + maxResponseTime + "ms");

        System.out.println("Performance Metrics:");
        System.out.println("Total Updates: " + totalUpdates);
        System.out.println("Success Count: " + successCount.get());
        System.out.println("Error Count: " + errorCount.get());
        System.out.println("Total Time: " + totalTime + "ms");
        System.out.println("Throughput: " + String.format("%.2f", throughput) + " requests/second");
        System.out.println("Average Response Time: " + String.format("%.2f", averageResponseTime) + "ms");
        System.out.println("Max Response Time: " + maxResponseTime + "ms");
    }

    @Test
    void testConcurrentVehicleRegistration() throws InterruptedException {
        // Test registering 500 vehicles concurrently
        int numberOfVehicles = 500;
        CountDownLatch latch = new CountDownLatch(numberOfVehicles);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger errorCount = new AtomicInteger(0);

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < numberOfVehicles; i++) {
            final int vehicleIndex = i;
            executorService.submit(() -> {
                try {
                    VehicleRegistrationRequest request = VehicleRegistrationRequest.builder()
                            .registrationNumber("SCALE_TEST_" + String.format("%04d", vehicleIndex))
                            .vehicleType(VehicleType.CAR)
                            .ownerId("SCALE_OWNER_" + (vehicleIndex / 10))
                            .build();

                    ResponseEntity<VehicleResponse> response = restTemplate.postForEntity(
                            baseUrl + "/api/vehicles/register",
                            request,
                            VehicleResponse.class
                    );

                    if (response.getStatusCode() == HttpStatus.CREATED) {
                        successCount.incrementAndGet();
                    } else {
                        errorCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    errorCount.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        assertTrue(latch.await(60, TimeUnit.SECONDS), "Vehicle registration did not complete within timeout");

        long endTime = System.currentTimeMillis();
        double registrationThroughput = (double) numberOfVehicles / ((endTime - startTime) / 1000.0);

        // Assertions
        assertTrue(successCount.get() > numberOfVehicles * 0.98, 
                "Vehicle registration success rate should be > 98%");
        assertTrue(registrationThroughput > 5, 
                "Registration throughput should be > 5 vehicles/second, got: " + registrationThroughput);

        System.out.println("Vehicle Registration Performance:");
        System.out.println("Vehicles Registered: " + successCount.get() + "/" + numberOfVehicles);
        System.out.println("Registration Throughput: " + String.format("%.2f", registrationThroughput) + " vehicles/second");
    }

    @Test
    void testSystemBehaviorUnderMemoryPressure() throws InterruptedException {
        // Test system behavior when processing large amounts of data
        int numberOfVehicles = 50;
        int updatesPerVehicle = 100; // More updates per vehicle to create memory pressure

        List<String> vehicleIds = registerVehiclesInParallel(numberOfVehicles);

        assertEquals(numberOfVehicles, vehicleIds.size(), "Vehicle registration must succeed before the load test");

        // Monitor memory usage
        Runtime runtime = Runtime.getRuntime();
        long initialMemory = runtime.totalMemory() - runtime.freeMemory();

        CountDownLatch latch = new CountDownLatch(numberOfVehicles * updatesPerVehicle);
        AtomicInteger successCount = new AtomicInteger(0);

        for (String vehicleId : vehicleIds) {
            executorService.submit(() -> {
                for (int i = 0; i < updatesPerVehicle; i++) {
                    try {
                        LocationUpdateRequest request = createLocationUpdateRequest(vehicleId, i);
                        ResponseEntity<LocationUpdateResponse> response = restTemplate.postForEntity(
                                baseUrl + "/api/gps/location",
                                request,
                                LocationUpdateResponse.class
                        );

                        if (response.getStatusCode() == HttpStatus.OK) {
                            successCount.incrementAndGet();
                        }
                    } catch (Exception e) {
                        // Expected under memory pressure
                    } finally {
                        latch.countDown();
                    }
                }
            });
        }

        assertTrue(latch.await(180, TimeUnit.SECONDS), "Memory pressure test did not complete within timeout");

        long finalMemory = runtime.totalMemory() - runtime.freeMemory();
        long memoryIncrease = finalMemory - initialMemory;

        // System should handle memory pressure gracefully
        assertTrue(successCount.get() > (numberOfVehicles * updatesPerVehicle * 0.8), 
                "System should maintain > 80% success rate under memory pressure");

        System.out.println("Memory Pressure Test Results:");
        System.out.println("Initial Memory: " + (initialMemory / 1024 / 1024) + " MB");
        System.out.println("Final Memory: " + (finalMemory / 1024 / 1024) + " MB");
        System.out.println("Memory Increase: " + (memoryIncrease / 1024 / 1024) + " MB");
        System.out.println("Success Rate: " + (successCount.get() * 100.0 / (numberOfVehicles * updatesPerVehicle)) + "%");
    }

    @Test
    void testDatabaseConnectionPoolScaling() throws InterruptedException {
        // Test system behavior with many concurrent database operations
        int numberOfConcurrentOperations = 200;
        CountDownLatch latch = new CountDownLatch(numberOfConcurrentOperations);
        AtomicInteger successCount = new AtomicInteger(0);
        List<Long> dbResponseTimes = new CopyOnWriteArrayList<>();

        for (int i = 0; i < numberOfConcurrentOperations; i++) {
            final int operationIndex = i;
            executorService.submit(() -> {
                try {
                    long dbStart = System.currentTimeMillis();

                    // Perform database-intensive operation (vehicle status check)
                    ResponseEntity<String> response = restTemplate.getForEntity(
                            baseUrl + "/api/vehicles/DB_TEST_VEHICLE_" + operationIndex + "/status",
                            String.class
                    );

                    long dbEnd = System.currentTimeMillis();
                    dbResponseTimes.add(dbEnd - dbStart);

                    if (response.getStatusCode() == HttpStatus.OK || response.getStatusCode() == HttpStatus.NOT_FOUND) {
                        successCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    // Connection pool exhaustion or timeout
                } finally {
                    latch.countDown();
                }
            });
        }

        assertTrue(latch.await(120, TimeUnit.SECONDS), "Database operations did not complete within timeout");

        double averageDbResponseTime = dbResponseTimes.stream().mapToLong(Long::longValue).average().orElse(0);

        // Database should handle concurrent connections gracefully
        assertTrue(successCount.get() > numberOfConcurrentOperations * 0.9, 
                "Database connection pool should handle > 90% of concurrent operations");
        assertTrue(averageDbResponseTime < 10000, 
                "Average database response time should be < 10s under load");

        System.out.println("Database Connection Pool Test:");
        System.out.println("Concurrent Operations: " + numberOfConcurrentOperations);
        System.out.println("Successful Operations: " + successCount.get());
        System.out.println("Average DB Response Time: " + String.format("%.2f", averageDbResponseTime) + "ms");
    }

    @Test
    void testSystemRecoveryAfterOverload() throws InterruptedException {
        // First, overload the system
        int overloadRequests = 1000;
        CountDownLatch overloadLatch = new CountDownLatch(overloadRequests);

        // Send rapid requests to overload the system
        for (int i = 0; i < overloadRequests; i++) {
            executorService.submit(() -> {
                try {
                    LocationUpdateRequest request = createLocationUpdateRequest("OVERLOAD_VEHICLE", 0);
                    restTemplate.postForEntity(baseUrl + "/api/gps/location", request, LocationUpdateResponse.class);
                } catch (Exception e) {
                    // Expected during overload
                } finally {
                    overloadLatch.countDown();
                }
            });
        }

        overloadLatch.await(30, TimeUnit.SECONDS);

        // Wait for system to recover
        Thread.sleep(10000);

        // Test normal operations after overload
        String vehicleId = registerSingleVehicle("RECOVERY_TEST_VEHICLE");
        LocationUpdateRequest normalRequest = createLocationUpdateRequest(vehicleId, 0);

        ResponseEntity<LocationUpdateResponse> recoveryResponse = restTemplate.postForEntity(
                baseUrl + "/api/gps/location",
                normalRequest,
                LocationUpdateResponse.class
        );

        // System should recover and handle normal requests
        assertEquals(HttpStatus.OK, recoveryResponse.getStatusCode());
        assertNotNull(recoveryResponse.getBody());
        assertEquals("SUCCESS", recoveryResponse.getBody().getStatus());

        System.out.println("System Recovery Test: System recovered successfully after overload");
    }

    private List<String> registerVehiclesInParallel(int numberOfVehicles) throws InterruptedException {
        List<String> vehicleIds = new CopyOnWriteArrayList<>();
        CountDownLatch registrationLatch = new CountDownLatch(numberOfVehicles);

        for (int i = 0; i < numberOfVehicles; i++) {
            final int vehicleIndex = i;
            executorService.submit(() -> {
                try {
                    String vehicleId = registerSingleVehicle("PERF_TEST_VEHICLE_" + vehicleIndex);
                    if (vehicleId != null) {
                        vehicleIds.add(vehicleId);
                    }
                } finally {
                    registrationLatch.countDown();
                }
            });
        }

        registrationLatch.await(60, TimeUnit.SECONDS);
        return vehicleIds;
    }

    private String registerSingleVehicle(String vehiclePrefix) {
        try {
            VehicleRegistrationRequest request = VehicleRegistrationRequest.builder()
                    .registrationNumber(vehiclePrefix + "_REG")
                    .vehicleType(VehicleType.CAR)
                    .ownerId(vehiclePrefix + "_OWNER")
                    .build();

            ResponseEntity<VehicleResponse> response = restTemplate.postForEntity(
                    baseUrl + "/api/vehicles/register",
                    request,
                    VehicleResponse.class
            );

            if (response.getStatusCode() == HttpStatus.CREATED && response.getBody() != null) {
                return response.getBody().getVehicleId();
            }
        } catch (Exception e) {
            // Registration failed
        }
        return null;
    }

    private LocationUpdateRequest createLocationUpdateRequest(String vehicleId, int sequenceNumber) {
        // Create realistic GPS coordinates with slight variations
        double baseLat = 12.9716 + (sequenceNumber * 0.001);
        double baseLng = 77.5946 + (sequenceNumber * 0.001);

        return LocationUpdateRequest.builder()
                .vehicleId(vehicleId)
                .latitude(BigDecimal.valueOf(baseLat))
                .longitude(BigDecimal.valueOf(baseLng))
                .altitude(BigDecimal.valueOf(920.0 + sequenceNumber))
                .speed(BigDecimal.valueOf(60.0 + (sequenceNumber % 40)))
                .heading(BigDecimal.valueOf(45.0 + (sequenceNumber % 360)))
                .satellites(8 + (sequenceNumber % 4))
                .accuracy(BigDecimal.valueOf(3.0 + (sequenceNumber % 5)))
                .timestamp(LocalDateTime.now().plusSeconds(sequenceNumber))
                .build();
    }
}
