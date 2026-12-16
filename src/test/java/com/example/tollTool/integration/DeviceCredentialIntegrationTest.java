package com.example.tollTool.integration;

import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.VehicleType;
import com.example.tollTool.repository.VehicleRepository;
import com.example.tollTool.service.JwtAuthenticationService;
import com.example.tollTool.service.TollUserPrincipal;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** End-to-end provisioning, scoped GPS access and credential rotation. */
@AutoConfigureMockMvc
class DeviceCredentialIntegrationTest extends BaseIntegrationTest {
    private static final String SECRET = "integration-device-secret-0123456789abcdef";
    private static final String ROTATED = "rotated-device-secret-0123456789abcdefgh";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired VehicleRepository vehicles;
    @Autowired JwtAuthenticationService tokens;

    @Test
    void deviceCredentialIsScopedAndRotationRevokesOldTokens() throws Exception {
        vehicles.saveAndFlush(Vehicle.builder().vehicleId("VEHICLE_DEVICE_TEST")
                .registrationNumber("MH12AB1260").vehicleType(VehicleType.CAR).ownerId("OWNER").build());
        String adminToken = tokens.generateAccessToken(TollUserPrincipal.createForAdmin("ADMIN_DEVICE_TEST", "admin@example.com", "Admin", "Test"));
        provision(adminToken, SECRET);
        Vehicle saved = vehicles.findById("VEHICLE_DEVICE_TEST").orElseThrow();
        assertNotNull(saved.getDeviceSecretHash());
        assertNotEquals(SECRET, saved.getDeviceSecretHash());
        assertFalse(mapper.writeValueAsString(saved).contains(saved.getDeviceSecretHash()));

        authenticate("VEHICLE_DEVICE_TEST", "DEVICE_TEST", "wrong-device-secret-0123456789abcdef")
                .andExpect(status().isUnauthorized());
        authenticate("VEHICLE_DEVICE_TEST", "OTHER_DEVICE", SECRET).andExpect(status().isUnauthorized());
        authenticate("OTHER_VEHICLE", "DEVICE_TEST", SECRET).andExpect(status().isUnauthorized());
        JsonNode auth = mapper.readTree(authenticate("VEHICLE_DEVICE_TEST", "DEVICE_TEST", SECRET)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String access = auth.get("accessToken").asText();
        String refresh = auth.get("refreshToken").asText();
        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("refreshToken", refresh))))
                .andExpect(status().isOk());

        Map<String, Object> good = location("VEHICLE_DEVICE_TEST", "DEVICE_TEST");
        Map<String, Object> wrongVehicle = location("ANOTHER_VEHICLE", "DEVICE_TEST");
        Map<String, Object> wrongDevice = location("VEHICLE_DEVICE_TEST", "ANOTHER_DEVICE");
        mvc.perform(post("/api/gps/location").header("X-Device-Token", access)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(good)))
                .andExpect(status().isUnauthorized());
        gps(access, wrongVehicle).andExpect(status().isForbidden());
        gps(access, wrongDevice).andExpect(status().isForbidden());
        mvc.perform(post("/api/gps/location/batch").header("Authorization", "Bearer " + access)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("batchId", "batch-1", "locationUpdates", List.of(good, wrongVehicle)))))
                .andExpect(status().isForbidden());
        gps(access, good).andExpect(status().isOk());

        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk());
        gps(access, good).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("refreshToken", refresh))))
                .andExpect(status().isUnauthorized());
        JsonNode newSession = mapper.readTree(authenticate("VEHICLE_DEVICE_TEST", "DEVICE_TEST", SECRET)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        access = newSession.get("accessToken").asText();
        refresh = newSession.get("refreshToken").asText();

        provision(adminToken, ROTATED);
        gps(access, good).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("refreshToken", refresh))))
                .andExpect(status().isUnauthorized());
        authenticate("VEHICLE_DEVICE_TEST", "DEVICE_TEST", SECRET).andExpect(status().isUnauthorized());
        authenticate("VEHICLE_DEVICE_TEST", "DEVICE_TEST", ROTATED).andExpect(status().isOk());
    }

    private void provision(String admin, String secret) throws Exception {
        mvc.perform(post("/api/admin/vehicles/device/register").header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("vehicleId", "VEHICLE_DEVICE_TEST", "deviceId", "DEVICE_TEST",
                        "deviceImei", "123456789012345", "deviceSecret", secret))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.deviceSecret").doesNotExist());
    }

    private org.springframework.test.web.servlet.ResultActions authenticate(String vehicle, String device, String secret) throws Exception {
        return mvc.perform(post("/api/auth/device").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("vehicleId", vehicle, "deviceId", device, "deviceSecret", secret))));
    }

    private org.springframework.test.web.servlet.ResultActions gps(String access, Map<String, Object> location) throws Exception {
        return mvc.perform(post("/api/gps/location").header("Authorization", "Bearer " + access)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(location)));
    }

    private Map<String, Object> location(String vehicle, String device) {
        return Map.of("vehicleId", vehicle, "deviceId", device, "latitude", 28.6139, "longitude", 77.2090,
                "accuracy", 5, "speed", 30, "satellites", 8, "timestamp", LocalDateTime.now().minusMinutes(1).toString());
    }
}
