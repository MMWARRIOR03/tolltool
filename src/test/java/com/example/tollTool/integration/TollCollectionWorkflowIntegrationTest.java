package com.example.tollTool.integration;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import com.example.tollTool.service.GPSProcessingService;
import com.example.tollTool.service.TollCalculationService;
import com.example.tollTool.service.LocationDataCacheService;
import com.example.tollTool.service.FraudDetectionService;
import com.example.tollTool.service.PaymentService;
import com.example.tollTool.service.JwtAuthenticationService;
import com.example.tollTool.service.TollUserPrincipal;
import com.example.tollTool.dto.FraudAnalysisResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Acceptance check for the automatic GPS-to-toll path. */
@TestPropertySource(properties = "app.payment.simulation-enabled=true")
@AutoConfigureMockMvc
class TollCollectionWorkflowIntegrationTest extends BaseIntegrationTest {
    @Autowired GPSProcessingService gps;
    @Autowired VehicleRepository vehicles;
    @Autowired TollZoneRepository zones;
    @Autowired RouteSegmentRepository segments;
    @Autowired TollTransactionRepository transactions;
    @SpyBean TollCalculationService tollCalculation;
    @SpyBean LocationDataCacheService cache;
    @SpyBean FraudDetectionService fraudDetection;
    @Autowired PaymentService payments;
    @Autowired MockMvc mvc;
    @Autowired JwtAuthenticationService jwt;

    @BeforeEach
    void trustedGpsByDefault() {
        doReturn(FraudAnalysisResult.builder().fraudDetected(false).build())
                .when(fraudDetection).analyzeLocationData(any(LocationData.class));
    }

    @Test
    void exitingZoneCreatesOneTollTransaction() throws Exception {
        String vehicleId = "FLOW_" + UUID.randomUUID().toString().substring(0, 8);
        vehicles.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber("MH12AB1234")
                .vehicleType(VehicleType.CAR).ownerId("FLOW_OWNER").deviceId("FLOW_DEVICE").build());
        GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);
        TollZone zone = zones.saveAndFlush(TollZone.builder().zoneName("Flow zone").roadType(RoadType.HIGHWAY)
                .baseRate(new BigDecimal("2.50")).geofence(geometry.createPolygon(new Coordinate[]{
                        new Coordinate(77.0, 28.0), new Coordinate(77.1, 28.0),
                        new Coordinate(77.1, 28.1), new Coordinate(77.0, 28.1), new Coordinate(77.0, 28.0)})).build());
        LocalDateTime now = LocalDateTime.now();
        assertEquals("SUCCESS", gps.processLocationUpdate(location(vehicleId, "76.999", now.minusMinutes(20))).getStatus());
        assertEquals("SUCCESS", gps.processLocationUpdate(location(vehicleId, "77.01", now.minusMinutes(10))).getStatus());
        assertEquals("SUCCESS", gps.processLocationUpdate(location(vehicleId, "28.09", "77.05", now.minusMinutes(5))).getStatus());
        assertEquals("SUCCESS", gps.processLocationUpdate(location(vehicleId, "77.101", now.minusMinutes(1))).getStatus());
        assertEquals("VALIDATION_ERROR", gps.processLocationUpdate(location(vehicleId, "77.101", now.minusMinutes(1))).getStatus());
        var completed = segments.findByVehicleIdAndStatus(vehicleId, SegmentStatus.COMPLETED);
        assertEquals(1, completed.size(), "A zone exit must complete exactly one segment");
        assertEquals(zone.getZoneId(), completed.get(0).getTollZoneId());
        assertTrue(completed.get(0).getDistanceKm().compareTo(BigDecimal.TEN) > 0,
                "Distance must follow the intermediate GPS point rather than the straight line");
        var tolls = transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId);
        assertEquals(1, tolls.size(), "A completed segment must automatically create one toll transaction");
        assertEquals(completed.get(0).getSegmentId(), tolls.get(0).getRouteSegmentId());
        var repeated = tollCalculation.calculateTollByIds(vehicleId, completed.get(0).getSegmentId());
        assertEquals(tolls.get(0).getTransactionId(), repeated.getTransactionId());
        tollCalculation.recalculateToll(repeated.getTransactionId());
        assertEquals(1, transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).size(),
                "Repeated calculation and recalculation must not create extra transactions");

        transactions.deleteById(repeated.getTransactionId());
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { start.await(); return tollCalculation.calculateTollByIds(vehicleId, completed.get(0).getSegmentId()); });
            var second = pool.submit(() -> { start.await(); return tollCalculation.calculateTollByIds(vehicleId, completed.get(0).getSegmentId()); });
            start.countDown();
            assertEquals(first.get(15, TimeUnit.SECONDS).getTransactionId(), second.get(15, TimeUnit.SECONDS).getTransactionId());
            assertEquals(1, transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).size());
        } finally {
            pool.shutdownNow();
        }
        var transaction = transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).get(0);
        transaction.setPaymentMethod(PaymentMethod.UPI);
        transactions.saveAndFlush(transaction);
        String owner = userToken("FLOW_OWNER");
        String other = userToken("OTHER_OWNER");
        String path = "/api/payments/";
        for (String endpoint : new String[]{"status/", "transaction/"}) {
            mvc.perform(get(path + endpoint + transaction.getTransactionId()).header("Authorization", "Bearer " + other))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get(path + "history/" + vehicleId).header("Authorization", "Bearer " + other))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/users/FLOW_OWNER/trip-history").header("Authorization", "Bearer " + other))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/toll/transaction/" + transaction.getTransactionId()).header("Authorization", "Bearer " + other))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/toll/recent/" + vehicleId).header("Authorization", "Bearer " + other))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/toll/history").header("Authorization", "Bearer " + other)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"vehicleId\":\"" + vehicleId + "\"}")).andExpect(status().isForbidden());
        mvc.perform(post(path + "track/" + transaction.getTransactionId()).header("Authorization", "Bearer " + other))
                .andExpect(status().isForbidden());
        mvc.perform(post(path + "process/" + transaction.getTransactionId()).header("Authorization", "Bearer " + other))
                .andExpect(status().isForbidden());
        mvc.perform(get(path + "status/" + transaction.getTransactionId()).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());
        mvc.perform(get(path + "history/" + vehicleId).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());
        mvc.perform(get("/api/users/FLOW_OWNER/trip-history").header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/toll/transaction/" + transaction.getTransactionId()).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());
        String admin = jwt.generateAccessToken(TollUserPrincipal.createForAdmin("FLOW_ADMIN", "admin@example.com", "Admin", "Test"));
        mvc.perform(get(path + "status/" + transaction.getTransactionId()).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        var paymentRequest = mvc.perform(post(path + "process/" + transaction.getTransactionId())
                        .header("Authorization", "Bearer " + owner)).andExpect(request().asyncStarted()).andReturn();
        mvc.perform(asyncDispatch(paymentRequest)).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        assertEquals(PaymentStatus.COMPLETED, transactions.findById(transaction.getTransactionId()).orElseThrow().getPaymentStatus());
        assertFalse(payments.processPaymentByTransactionId(transaction.getTransactionId()).get(15, TimeUnit.SECONDS).isSuccess());
        assertTrue(payments.processRefund(transaction.getTransactionId(), "mock refund").get(15, TimeUnit.SECONDS).isSuccess());
        assertEquals(PaymentStatus.REFUNDED, transactions.findById(transaction.getTransactionId()).orElseThrow().getPaymentStatus());
    }

    @Test
    void calculationFailureRollsBackTheExit() {
        String vehicleId = "FAIL_" + UUID.randomUUID().toString().substring(0, 8);
        vehicles.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber("DL11ZZ9876")
                .vehicleType(VehicleType.CAR).ownerId("FLOW_OWNER").deviceId("FLOW_DEVICE").build());
        GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);
        zones.saveAndFlush(TollZone.builder().zoneName("Failure zone").roadType(RoadType.HIGHWAY)
                .baseRate(new BigDecimal("2.50")).geofence(geometry.createPolygon(new Coordinate[]{
                        new Coordinate(78.0, 28.0), new Coordinate(78.1, 28.0),
                        new Coordinate(78.1, 28.1), new Coordinate(78.0, 28.1), new Coordinate(78.0, 28.0)})).build());
        LocalDateTime now = LocalDateTime.now();
        gps.processLocationUpdate(location(vehicleId, "77.999", now.minusMinutes(20)));
        gps.processLocationUpdate(location(vehicleId, "78.01", now.minusMinutes(10)));
        doThrow(new IllegalStateException("calculation unavailable")).when(tollCalculation)
                .calculateTollByIds(eq(vehicleId), any(UUID.class));
        assertThrows(RuntimeException.class, () -> gps.processLocationUpdate(location(vehicleId, "78.101", now.minusMinutes(1))));
        assertEquals(1, segments.findByVehicleIdAndStatus(vehicleId, SegmentStatus.ACTIVE).size());
        assertTrue(segments.findByVehicleIdAndStatus(vehicleId, SegmentStatus.COMPLETED).isEmpty());
        assertTrue(transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).isEmpty());
        doCallRealMethod().when(tollCalculation).calculateTollByIds(eq(vehicleId), any(UUID.class));
        assertEquals("SUCCESS", gps.processLocationUpdate(location(vehicleId, "78.101", now.minusMinutes(1))).getStatus());
        assertEquals(1, transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).size());
    }

    @Test
    void zoneDetectionFallsBackToDatabaseWhenCacheFails() {
        String vehicleId = "CACHE_" + UUID.randomUUID().toString().substring(0, 8);
        vehicles.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber("KA11ZZ9876")
                .vehicleType(VehicleType.CAR).ownerId("FLOW_OWNER").deviceId("FLOW_DEVICE").build());
        GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);
        zones.saveAndFlush(TollZone.builder().zoneName("Cache failure zone").roadType(RoadType.HIGHWAY)
                .baseRate(new BigDecimal("2.50")).geofence(geometry.createPolygon(new Coordinate[]{
                        new Coordinate(79.0, 28.0), new Coordinate(79.1, 28.0),
                        new Coordinate(79.1, 28.1), new Coordinate(79.0, 28.1), new Coordinate(79.0, 28.0)})).build());
        doThrow(new IllegalStateException("cache unavailable")).when(cache).getCachedZoneLookup(anyDouble(), anyDouble());
        LocalDateTime now = LocalDateTime.now();
        gps.processLocationUpdate(location(vehicleId, "78.999", now.minusMinutes(20)));
        gps.processLocationUpdate(location(vehicleId, "79.01", now.minusMinutes(10)));
        gps.processLocationUpdate(location(vehicleId, "79.101", now.minusMinutes(1)));
        assertEquals(1, transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).size());
    }

    @Test
    void flaggedLocationHoldsActiveSegmentWithoutCharging() {
        String vehicleId = "FRAUD_" + UUID.randomUUID().toString().substring(0, 8);
        vehicles.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber("UP11ZZ9876")
                .vehicleType(VehicleType.CAR).ownerId("FLOW_OWNER").deviceId("FLOW_DEVICE").build());
        GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);
        zones.saveAndFlush(TollZone.builder().zoneName("Review zone").roadType(RoadType.HIGHWAY)
                .baseRate(new BigDecimal("2.50")).geofence(geometry.createPolygon(new Coordinate[]{
                        new Coordinate(80.0, 28.0), new Coordinate(80.1, 28.0),
                        new Coordinate(80.1, 28.1), new Coordinate(80.0, 28.1), new Coordinate(80.0, 28.0)})).build());
        LocalDateTime now = LocalDateTime.now();
        gps.processLocationUpdate(location(vehicleId, "79.999", now.minusMinutes(20)));
        gps.processLocationUpdate(location(vehicleId, "80.01", now.minusMinutes(10)));
        doReturn(FraudAnalysisResult.builder().fraudDetected(true)
                .detectedFraudTypes(java.util.List.of(FraudType.REPORTING_ANOMALY)).severityScore(5).build())
                .when(fraudDetection).analyzeLocationData(argThat(point -> point != null &&
                        new BigDecimal("80.101").compareTo(point.getLongitude()) == 0));
        var response = gps.processLocationUpdate(location(vehicleId, "80.101", now.minusMinutes(1)));
        assertTrue(response.getMessage().contains("review"));
        assertEquals(1, segments.findByVehicleIdAndStatus(vehicleId, SegmentStatus.FRAUD_SUSPECTED).size());
        assertTrue(transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).isEmpty());
    }

    private LocationUpdateRequest location(String vehicleId, String longitude, LocalDateTime time) {
        return location(vehicleId, "28.05", longitude, time);
    }

    private String userToken(String userId) {
        return jwt.generateAccessToken(TollUserPrincipal.builder().userId(userId).userType("USER")
                .status(UserStatus.ACTIVE).authorities(java.util.List.of("ROLE_USER")).build());
    }

    private LocationUpdateRequest location(String vehicleId, String latitude, String longitude, LocalDateTime time) {
        return LocationUpdateRequest.builder().vehicleId(vehicleId).deviceId("FLOW_DEVICE")
                .latitude(new BigDecimal(latitude)).longitude(new BigDecimal(longitude))
                .speed(new BigDecimal("45" )).accuracy(new BigDecimal("2"))
                .satellites(8).timestamp(time).build();
    }
}
