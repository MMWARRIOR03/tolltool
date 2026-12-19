package com.example.tollTool.integration;

import com.example.tollTool.dto.*;
import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import com.example.tollTool.service.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class OfflineGpsReplayIntegrationTest extends BaseIntegrationTest {
    static final java.util.concurrent.atomic.AtomicInteger registrations = new java.util.concurrent.atomic.AtomicInteger(6800);
    @Autowired OfflineGpsReplayService replay;
    @Autowired OfflineGpsPointRepository inbox;
    @Autowired LocationDataRepository locations;
    @Autowired VehicleRepository vehicles;
    @SpyBean GPSProcessingService gps;
    @SpyBean FraudDetectionService fraud;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JwtAuthenticationService jwt;
    String vehicleId;
    UUID epoch;
    LocalDateTime time;

    @BeforeEach void setup() {
        vehicleId = "OFFLINE_" + UUID.randomUUID().toString().substring(0, 8);
        epoch = UUID.randomUUID(); time = LocalDateTime.now().minusMinutes(10);
        vehicles.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber("MH12AB" + registrations.getAndIncrement())
                .vehicleType(VehicleType.CAR).ownerId("OWNER").deviceId("OFFLINE_DEVICE")
                .deviceSecretHash("not-a-real-secret").deviceCredentialVersion(UUID.randomUUID().toString()).build());
        doReturn(FraudAnalysisResult.builder().fraudDetected(false).build()).when(fraud).analyzeLocationData(any(LocationData.class));
    }

    @Test void persistsGapsAndDrainsWhenMissingPointsArrive() {
        var third = point(3, 2);
        var staged = replay.submit(third);
        assertEquals(OfflineGpsPoint.State.BUFFERED, staged.state());
        assertEquals(staged.id(), replay.submit(third).id());
        var otherEpoch = point(1, 0); otherEpoch.setSequenceEpoch(UUID.randomUUID());
        assertEquals("VALIDATION_ERROR", gps.processLocationUpdate(otherEpoch).getStatus());
        var conflictingDirect = point(3, 2); conflictingDirect.setLongitude(new BigDecimal("85.555"));
        assertEquals("VALIDATION_ERROR", gps.processLocationUpdate(conflictingDirect).getStatus());
        assertEquals(OfflineGpsPoint.State.PROCESSED, replay.submit(point(1, 0)).state());
        assertEquals(OfflineGpsPoint.State.PROCESSED, replay.submit(point(2, 1)).state());
        assertEquals(OfflineGpsPoint.State.PROCESSED, replay.receipt(staged.id()).orElseThrow().state());
        assertEquals(3, locations.findByVehicleIdAndTimestampBetween(vehicleId, time.minusMinutes(1), time.plusMinutes(5)).size());
        assertFalse(inbox.findById(staged.id()).orElseThrow().getPayload().contains("deviceToken"));
        var conflict = point(3, 2); conflict.setLongitude(new BigDecimal("85.555"));
        assertThrows(IllegalStateException.class, () -> replay.submit(conflict));
    }

    @Test void olderDataIsHeldInsteadOfRewritingAcceptedJourney() {
        var accepted = point(1, 5);
        assertEquals("SUCCESS", gps.processLocationUpdate(accepted).getStatus());
        var late = point(1, 0); late.setSequenceEpoch(UUID.randomUUID());
        var receipt = replay.submit(late);
        assertEquals(OfflineGpsPoint.State.REVIEW_REQUIRED, receipt.state());
        assertEquals(1, locations.findByVehicleIdAndTimestampBetween(vehicleId, time.minusMinutes(1), time.plusMinutes(10)).size());
        var next = point(2, 6); next.setSequenceEpoch(late.getSequenceEpoch());
        assertEquals(OfflineGpsPoint.State.BUFFERED, replay.submit(next).state());
    }

    @Test void bufferedPointsFromPreviousDeviceRegistrationAreHeld() {
        var buffered = replay.submit(point(2, 1));
        assertEquals(OfflineGpsPoint.State.BUFFERED, buffered.state());
        var vehicle = vehicles.findById(vehicleId).orElseThrow();
        vehicle.setDeviceCredentialVersion(UUID.randomUUID().toString());
        vehicles.saveAndFlush(vehicle);
        assertEquals(OfflineGpsPoint.State.PROCESSED, replay.submit(point(1, 0)).state());
        assertEquals(OfflineGpsPoint.State.REVIEW_REQUIRED, replay.receipt(buffered.id()).orElseThrow().state());
    }

    @Test void failedProcessingRemainsDurableAndSucceedsOnRetry() {
        var request = point(1, 0);
        doThrow(new IllegalStateException("temporary failure")).when(gps).processBufferedLocationUpdate(any(), anyString());
        var first = replay.submit(request);
        assertEquals(OfflineGpsPoint.State.BUFFERED, first.state());
        doCallRealMethod().when(gps).processBufferedLocationUpdate(any(), anyString());
        var retry = replay.submit(request);
        assertEquals(first.id(), retry.id());
        assertEquals(OfflineGpsPoint.State.PROCESSED, retry.state());
        assertEquals(1, locations.findByVehicleIdAndTimestampBetween(vehicleId, time.minusMinutes(1), time.plusMinutes(2)).size());
    }

    @Test void inboxRequiresBoundDeviceAndProtectsReceipts() throws Exception {
        var principal = TollUserPrincipal.createForDevice("OFFLINE_DEVICE", vehicleId);
        principal.setDeviceCredentialVersion(vehicles.findById(vehicleId).orElseThrow().getDeviceCredentialVersion());
        String token = jwt.generateAccessToken(principal);
        var point = point(3, 2);
        var response = mvc.perform(post("/api/gps/replay/inbox").header("Authorization", "Bearer " + token)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(point)))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.state").value("BUFFERED"))
                .andReturn().getResponse().getContentAsString();
        var id = mapper.readTree(response).get("id").asText();
        mvc.perform(get("/api/gps/replay/inbox/" + id).header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        var user = TollUserPrincipal.builder().userId("OTHER").userType("USER").authorities(java.util.List.of("ROLE_USER")).build();
        mvc.perform(get("/api/gps/replay/inbox/" + id).header("Authorization", "Bearer " + jwt.generateAccessToken(user)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/operator/index.html")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/offline-gps").header("Authorization", "Bearer " + jwt.generateAccessToken(user)))
                .andExpect(status().isForbidden());
        var admin = TollUserPrincipal.createForAdmin("REVIEW_ADMIN", "review@example.com", "Review", "Admin");
        mvc.perform(get("/api/admin/offline-gps").header("Authorization", "Bearer " + jwt.generateAccessToken(admin)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/offline-gps/" + id).header("Authorization", "Bearer " + jwt.generateAccessToken(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.point.vehicleId").value(vehicleId))
                .andExpect(jsonPath("$.point.deviceToken").doesNotExist());
        point.setVehicleId("OTHER_VEHICLE");
        mvc.perform(post("/api/gps/replay/inbox").header("Authorization", "Bearer " + token)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(point)))
                .andExpect(status().isForbidden());
    }

    private LocationUpdateRequest point(long sequence, int minutes) {
        return LocationUpdateRequest.builder().vehicleId(vehicleId).deviceId("OFFLINE_DEVICE")
                .latitude(new BigDecimal("28.05")).longitude(new BigDecimal("85.500").add(BigDecimal.valueOf(sequence).movePointLeft(3)))
                .speed(new BigDecimal("40")).accuracy(new BigDecimal("2")).satellites(8)
                .timestamp(time.plusMinutes(minutes)).sequenceEpoch(epoch).sequenceNumber(sequence).deviceToken("must-not-be-stored").build();
    }
}
