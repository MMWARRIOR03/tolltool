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
    @Autowired LocationDataRepository locations;
    @Autowired RouteReviewRepository routeReviews;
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
    void sequencedTimestampCannotMoveBackwardsAfterAHeldPoint() {
        String vehicleId = "HOLDSEQ_" + UUID.randomUUID().toString().substring(0, 8);
        vehicles.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber("MH12AB6793")
                .vehicleType(VehicleType.CAR).ownerId("FLOW_OWNER").deviceId("FLOW_DEVICE").build());
        var epoch = UUID.randomUUID();
        var now = LocalDateTime.now();
        var first = location(vehicleId, "84.500", now.minusMinutes(10));
        first.setSequenceEpoch(epoch);
        first.setSequenceNumber(1L);
        assertEquals("SUCCESS", gps.processLocationUpdate(first).getStatus());
        doReturn(FraudAnalysisResult.builder().fraudDetected(true)
                .detectedFraudTypes(java.util.List.of(FraudType.REPORTING_ANOMALY)).severityScore(5).build())
                .when(fraudDetection).analyzeLocationData(argThat(point -> point != null &&
                        new BigDecimal("84.501").compareTo(point.getLongitude()) == 0));
        var held = location(vehicleId, "84.501", now.minusMinutes(5));
        held.setSequenceEpoch(epoch);
        held.setSequenceNumber(2L);
        assertTrue(gps.processLocationUpdate(held).getMessage().contains("review"));
        var earlier = location(vehicleId, "84.502", now.minusMinutes(7));
        earlier.setSequenceEpoch(epoch);
        earlier.setSequenceNumber(3L);
        assertEquals("VALIDATION_ERROR", gps.processLocationUpdate(earlier).getStatus());
        assertEquals(2, locations.findByVehicleIdAndTimestampBetween(vehicleId, now.minusMinutes(11), now).size());
    }

    @Test
    void outOfOrderSingleDeviceBatchCreatesOnlyOneTollAndCanBeRetried() {
        String vehicleId = "BATCH_" + UUID.randomUUID().toString().substring(0, 8);
        vehicles.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber("MH12AB6792")
                .vehicleType(VehicleType.CAR).ownerId("FLOW_OWNER").deviceId("FLOW_DEVICE").build());
        GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);
        zones.saveAndFlush(TollZone.builder().zoneName("Offline batch zone").roadType(RoadType.HIGHWAY)
                .baseRate(new BigDecimal("2.50")).geofence(geometry.createPolygon(new Coordinate[]{
                        new Coordinate(83.0, 28.0), new Coordinate(83.01, 28.0),
                        new Coordinate(83.01, 28.1), new Coordinate(83.0, 28.1), new Coordinate(83.0, 28.0)})).build());
        var now = LocalDateTime.now();
        var epoch = UUID.randomUUID();
        var outside = location(vehicleId, "82.999", now.minusMinutes(6));
        var inside = location(vehicleId, "83.001", now.minusMinutes(4));
        var exit = location(vehicleId, "83.011", now.minusMinutes(2));
        var ordered = java.util.List.of(outside, inside, exit);
        for (int i = 0; i < ordered.size(); i++) {
            ordered.get(i).setSequenceEpoch(epoch);
            ordered.get(i).setSequenceNumber((long) i + 1);
        }
        var conflicting = location(vehicleId, "82.998", outside.getTimestamp());
        conflicting.setSequenceEpoch(epoch);
        conflicting.setSequenceNumber(1L);
        var rejected = gps.processBatchLocationUpdate(java.util.List.of(exit, outside, conflicting));
        assertTrue(rejected.stream().allMatch(response -> "VALIDATION_ERROR".equals(response.getStatus())));
        assertTrue(locations.findByVehicleIdAndTimestampBetween(vehicleId, now.minusMinutes(10), now).isEmpty());
        assertTrue(transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).isEmpty());
        var input = java.util.List.of(exit, outside, inside);
        var result = gps.processBatchLocationUpdate(input);
        assertEquals(3, result.size());
        assertTrue(result.stream().allMatch(response -> "SUCCESS".equals(response.getStatus())));
        assertEquals(1, transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).size());
        var retry = gps.processBatchLocationUpdate(input);
        assertEquals(result.stream().map(response -> response.getLocationId()).toList(),
                retry.stream().map(response -> response.getLocationId()).toList());
        assertEquals(1, transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).size());
    }

    @Test
    void concurrentTollPaymentRequestsOnlyProcessOnce() throws Exception {
        String vehicleId = "PAYRACE_" + UUID.randomUUID().toString().substring(0, 8);
        vehicles.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber("MH12AB6791")
                .vehicleType(VehicleType.CAR).ownerId("FLOW_OWNER").deviceId("FLOW_DEVICE").build());
        GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);
        TollZone zone = zones.saveAndFlush(TollZone.builder().zoneName("Payment race zone").roadType(RoadType.HIGHWAY)
                .baseRate(new BigDecimal("2.50")).geofence(geometry.createPolygon(new Coordinate[]{
                        new Coordinate(82.0, 28.0), new Coordinate(82.01, 28.0),
                        new Coordinate(82.01, 28.01), new Coordinate(82.0, 28.01), new Coordinate(82.0, 28.0)})).build());
        var now = LocalDateTime.now();
        var segment = segments.saveAndFlush(RouteSegment.builder().vehicleId(vehicleId).tollZoneId(zone.getZoneId())
                .entryPoint(geometry.createPoint(new Coordinate(82.001, 28.005)))
                .exitPoint(geometry.createPoint(new Coordinate(82.009, 28.005)))
                .entryTime(now.minusMinutes(2)).exitTime(now).distanceKm(BigDecimal.ONE)
                .status(SegmentStatus.COMPLETED).build());
        var transaction = transactions.saveAndFlush(TollTransaction.builder().vehicleId(vehicleId)
                .routeSegmentId(segment.getSegmentId()).tollZoneId(zone.getZoneId()).distanceKm(BigDecimal.ONE)
                .baseAmount(new BigDecimal("10.00")).totalAmount(new BigDecimal("10.00"))
                .paymentMethod(PaymentMethod.UPI).transactionTime(now).build());
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { start.await(); return payments.processPaymentByTransactionId(transaction.getTransactionId()).get(20, TimeUnit.SECONDS); });
            var second = pool.submit(() -> { start.await(); return payments.processPaymentByTransactionId(transaction.getTransactionId()).get(20, TimeUnit.SECONDS); });
            start.countDown();
            assertNotEquals(first.get(25, TimeUnit.SECONDS).isSuccess(), second.get(25, TimeUnit.SECONDS).isSuccess());
            assertEquals(PaymentStatus.COMPLETED, transactions.findById(transaction.getTransactionId()).orElseThrow().getPaymentStatus());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void sequencedGpsRetriesAreDeduplicatedAndConflictingPayloadsRejected() throws Exception {
        String vehicleId = "REPLAY_" + UUID.randomUUID().toString().substring(0, 8);
        vehicles.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber("MH12AB6789")
                .vehicleType(VehicleType.CAR).ownerId("FLOW_OWNER").deviceId("FLOW_DEVICE").build());
        var request = location(vehicleId, "76.500", LocalDateTime.now().minusMinutes(10));
        request.setSequenceEpoch(UUID.randomUUID());
        request.setSequenceNumber(1L);
        var badStart = location(vehicleId, "76.500", request.getTimestamp());
        badStart.setSequenceEpoch(request.getSequenceEpoch());
        badStart.setSequenceNumber(3L);
        assertEquals("VALIDATION_ERROR", gps.processLocationUpdate(badStart).getStatus());
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { start.await(); return gps.processLocationUpdate(request); });
            var second = pool.submit(() -> { start.await(); return gps.processLocationUpdate(request); });
            start.countDown();
            var result = first.get(20, TimeUnit.SECONDS);
            var retry = second.get(20, TimeUnit.SECONDS);
            assertEquals("SUCCESS", result.getStatus());
            assertEquals("SUCCESS", retry.getStatus());
            assertEquals(result.getLocationId(), retry.getLocationId());
            assertEquals(1, locations.findByVehicleIdAndTimestampBetween(vehicleId,
                    request.getTimestamp().minusMinutes(1), request.getTimestamp().plusMinutes(1)).size());
            var changed = location(vehicleId, "76.501", request.getTimestamp());
            changed.setSequenceEpoch(request.getSequenceEpoch());
            changed.setSequenceNumber(request.getSequenceNumber());
            assertEquals("VALIDATION_ERROR", gps.processLocationUpdate(changed).getStatus());
            var later = location(vehicleId, "76.502", request.getTimestamp().plusMinutes(1));
            later.setSequenceEpoch(request.getSequenceEpoch());
            later.setSequenceNumber(2L);
            assertEquals("SUCCESS", gps.processLocationUpdate(later).getStatus());
            assertEquals(result.getLocationId(), gps.processLocationUpdate(request).getLocationId());
            var gap = location(vehicleId, "76.504", request.getTimestamp().plusMinutes(3));
            gap.setSequenceEpoch(request.getSequenceEpoch());
            gap.setSequenceNumber(4L);
            assertEquals("VALIDATION_ERROR", gps.processLocationUpdate(gap).getStatus());
            var missing = location(vehicleId, "76.503", request.getTimestamp().plusMinutes(2));
            missing.setSequenceEpoch(request.getSequenceEpoch());
            missing.setSequenceNumber(3L);
            assertEquals("SUCCESS", gps.processLocationUpdate(missing).getStatus());
            assertEquals("SUCCESS", gps.processLocationUpdate(gap).getStatus());
            var incomplete = location(vehicleId, "76.503", request.getTimestamp().plusMinutes(2));
            incomplete.setSequenceNumber(3L);
            assertEquals("VALIDATION_ERROR", gps.processLocationUpdate(incomplete).getStatus());
        } finally {
            pool.shutdownNow();
        }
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
        mvc.perform(put(path + "transaction/" + transaction.getTransactionId() + "/method")
                .header("Authorization", "Bearer " + other).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"paymentMethod\":\"UPI\"}")).andExpect(status().isForbidden());
        mvc.perform(put(path + "transaction/" + transaction.getTransactionId() + "/method")
                .header("Authorization", "Bearer " + owner).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"paymentMethod\":\"UPI\"}")).andExpect(status().isNoContent());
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
        mvc.perform(put(path + "transaction/" + transaction.getTransactionId() + "/method")
                .header("Authorization", "Bearer " + owner).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"paymentMethod\":\"UPI\"}")).andExpect(status().isBadRequest());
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
        var exit = location(vehicleId, "78.101", now.minusMinutes(1));
        exit.setSequenceEpoch(UUID.randomUUID());
        exit.setSequenceNumber(1L);
        assertThrows(RuntimeException.class, () -> gps.processLocationUpdate(exit));
        assertEquals(1, segments.findByVehicleIdAndStatus(vehicleId, SegmentStatus.ACTIVE).size());
        assertTrue(segments.findByVehicleIdAndStatus(vehicleId, SegmentStatus.COMPLETED).isEmpty());
        assertTrue(transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).isEmpty());
        doCallRealMethod().when(tollCalculation).calculateTollByIds(eq(vehicleId), any(UUID.class));
        var retried = gps.processLocationUpdate(exit);
        assertEquals("SUCCESS", retried.getStatus());
        assertEquals(retried.getLocationId(), gps.processLocationUpdate(exit).getLocationId());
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
    void implausibleRouteSpeedRequiresAuditedAdminApprovalBeforeBilling() throws Exception {
        String vehicleId = "FAST_" + UUID.randomUUID().toString().substring(0, 8);
        vehicles.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber("MH12AB6790")
                .vehicleType(VehicleType.CAR).ownerId("FLOW_OWNER").deviceId("FLOW_DEVICE").build());
        GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);
        zones.saveAndFlush(TollZone.builder().zoneName("Fast route zone").roadType(RoadType.HIGHWAY)
                .baseRate(new BigDecimal("2.50")).geofence(geometry.createPolygon(new Coordinate[]{
                        new Coordinate(81.0, 28.0), new Coordinate(81.1, 28.0),
                        new Coordinate(81.1, 28.1), new Coordinate(81.0, 28.1), new Coordinate(81.0, 28.0)})).build());
        var now = LocalDateTime.now();
        gps.processLocationUpdate(location(vehicleId, "80.999", now.minusMinutes(6)));
        gps.processLocationUpdate(location(vehicleId, "81.010", now.minusMinutes(4)));
        gps.processLocationUpdate(location(vehicleId, "81.101", now.minusMinutes(2)));
        var held = segments.findByVehicleIdAndStatus(vehicleId, SegmentStatus.FRAUD_SUSPECTED);
        assertEquals(1, held.size());
        assertTrue(transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> tollCalculation.calculateToll(held.get(0)));
        String admin = jwt.generateAccessToken(TollUserPrincipal.createForAdmin("REVIEW_ADMIN", "review@example.com", "Review", "Admin"));
        String reviewPath = "/api/admin/route-reviews/" + held.get(0).getSegmentId();
        assertNotNull(held.get(0).getHoldLocationId());
        mvc.perform(get(reviewPath + "/evidence").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.points.totalElements").value(2))
                .andExpect(jsonPath("$.points.content[1].valid").value(true));
        mvc.perform(get("/api/admin/route-reviews").header("Authorization", "Bearer " + userToken("FLOW_OWNER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/route-reviews").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].segmentId").exists());
        mvc.perform(post(reviewPath + "/approve").header("Authorization", "Bearer " + userToken("FLOW_OWNER"))
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\"Reviewed\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(reviewPath + "/approve").header("Authorization", "Bearer " + admin)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest());
        doThrow(new RuntimeException("calculation unavailable")).when(tollCalculation)
                .calculateTollByIds(eq(vehicleId), eq(held.get(0).getSegmentId()));
        mvc.perform(post(reviewPath + "/approve").header("Authorization", "Bearer " + admin)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\"Retry after failure\"}"))
                .andExpect(status().isInternalServerError());
        assertTrue(routeReviews.findById(held.get(0).getSegmentId()).isEmpty());
        assertEquals(SegmentStatus.FRAUD_SUSPECTED, segments.findById(held.get(0).getSegmentId()).orElseThrow().getStatus());
        doCallRealMethod().when(tollCalculation).calculateTollByIds(eq(vehicleId), eq(held.get(0).getSegmentId()));
        String approved;
        var startReview = new CountDownLatch(1);
        var reviewPool = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<String> approve = () -> {
                startReview.await();
                return mvc.perform(post(reviewPath + "/approve").header("Authorization", "Bearer " + admin)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\"Verified with operator\"}"))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.decision").value("APPROVED"))
                        .andReturn().getResponse().getContentAsString();
            };
            var first = reviewPool.submit(approve);
            var second = reviewPool.submit(approve);
            startReview.countDown();
            approved = first.get(20, TimeUnit.SECONDS);
            assertEquals(approved, second.get(20, TimeUnit.SECONDS));
        } finally {
            reviewPool.shutdownNow();
        }
        mvc.perform(post(reviewPath + "/cancel").header("Authorization", "Bearer " + admin)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\"Conflicting decision\"}"))
                .andExpect(status().isConflict());
        var created = transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId);
        assertEquals(1, created.size());
        assertTrue(approved.contains(created.get(0).getTransactionId().toString()));
        var reviewed = segments.findById(held.get(0).getSegmentId()).orElseThrow();
        assertEquals(SegmentStatus.VALIDATED, reviewed.getStatus());
        assertTrue(reviewed.getFraudFlags().contains("ROUTE_FRAUD_INDICATORS"));
        var decision = routeReviews.findById(reviewed.getSegmentId()).orElseThrow();
        assertEquals("REVIEW_ADMIN", decision.getReviewerId());
        assertEquals("Verified with operator", decision.getReason());
        assertEquals(reviewed.getFraudFlags(), decision.getFraudFlags());
        mvc.perform(get(reviewPath).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewerId").value("REVIEW_ADMIN"))
                .andExpect(jsonPath("$.reason").value("Verified with operator"));
        payments.selectPaymentMethod(created.get(0).getTransactionId(), PaymentMethod.UPI);
        assertTrue(payments.processPaymentByTransactionId(created.get(0).getTransactionId()).get(15, TimeUnit.SECONDS).isSuccess());
    }

    @Test
    void flaggedLocationHoldsActiveSegmentWithoutCharging() throws Exception {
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
        var flagged = location(vehicleId, "80.101", now.minusMinutes(1));
        flagged.setSequenceEpoch(UUID.randomUUID());
        flagged.setSequenceNumber(1L);
        var response = gps.processLocationUpdate(flagged);
        assertTrue(response.getMessage().contains("review"));
        var retried = gps.processLocationUpdate(flagged);
        assertTrue(retried.getMessage().contains("review"));
        assertEquals(response.getLocationId(), retried.getLocationId());
        assertEquals(1, segments.findByVehicleIdAndStatus(vehicleId, SegmentStatus.FRAUD_SUSPECTED).size());
        assertTrue(transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId).isEmpty());
        var segmentId = segments.findByVehicleIdAndStatus(vehicleId, SegmentStatus.FRAUD_SUSPECTED).get(0).getSegmentId();
        String admin = jwt.generateAccessToken(TollUserPrincipal.createForAdmin("REVIEW_ADMIN", "review@example.com", "Review", "Admin"));
        String path = "/api/admin/route-reviews/" + segmentId;
        assertEquals("SUCCESS", gps.processLocationUpdate(location(vehicleId, "80.102", now)).getStatus());
        mvc.perform(get(path + "/evidence").header("Authorization", "Bearer " + userToken("FLOW_OWNER")))
                .andExpect(status().isForbidden());
        mvc.perform(get(path + "/evidence").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.holdLocationId").value(response.getLocationId().toString()))
                .andExpect(jsonPath("$.points.totalElements").value(2))
                .andExpect(jsonPath("$.points.content[1].valid").value(false));
        mvc.perform(get(path + "/evidence").param("size", "1").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.points.totalPages").value(2));
        mvc.perform(get(path + "/evidence").param("size", "101").header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path + "/approve").header("Authorization", "Bearer " + admin)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\"Incomplete\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post(path + "/cancel").header("Authorization", "Bearer " + admin)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"reason\":\"Unable to verify\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.decision").value("CANCELLED"));
        assertEquals(SegmentStatus.CANCELLED, segments.findById(segmentId).orElseThrow().getStatus());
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
