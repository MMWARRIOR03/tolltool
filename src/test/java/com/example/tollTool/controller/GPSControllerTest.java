package com.example.tollTool.controller;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.dto.LocationUpdateResponse;
import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.VehicleStatus;
import com.example.tollTool.entity.VehicleType;
import com.example.tollTool.repository.VehicleRepository;
import com.example.tollTool.service.GPSProcessingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Unit tests for GPSController REST endpoints.
 * Tests GPS data ingestion API functionality and validation.
 */
@WebMvcTest(GPSController.class)
class GPSControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private GPSProcessingService gpsProcessingService;

    @MockBean
    private VehicleRepository vehicleRepository;

    private LocationUpdateRequest validLocationRequest;
    private Vehicle testVehicle;

    @BeforeEach
    void setUp() {
        // Create test vehicle
        testVehicle = Vehicle.builder()
                .vehicleId("TEST_VEHICLE_001")
                .registrationNumber("MH12AB1234")
                .vehicleType(VehicleType.CAR)
                .ownerId("OWNER_001")
                .deviceId("DEVICE_001")
                .status(VehicleStatus.ACTIVE)
                .build();

        // Create valid location request
        validLocationRequest = LocationUpdateRequest.builder()
                .vehicleId("TEST_VEHICLE_001")
                .deviceId("DEVICE_001")
                .latitude(new BigDecimal("19.0760"))
                .longitude(new BigDecimal("72.8777"))
                .altitude(new BigDecimal("14.5"))
                .speed(new BigDecimal("60.0"))
                .heading(new BigDecimal("90.0"))
                .satellites(8)
                .accuracy(new BigDecimal("5.0"))
                .timestamp(LocalDateTime.now().minusMinutes(1))
                .build();
    }

    @Test
    void testProcessLocationUpdate_Success() throws Exception {
        // Mock successful processing
        LocationUpdateResponse successResponse = LocationUpdateResponse.success(
                UUID.randomUUID(), "TEST_VEHICLE_001", "TOLL_ZONE_001");
        
        when(gpsProcessingService.processLocationUpdate(any(LocationUpdateRequest.class)))
                .thenReturn(successResponse);

        mockMvc.perform(post("/api/gps/location")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validLocationRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.vehicleId").value("TEST_VEHICLE_001"))
                .andExpect(jsonPath("$.tollZoneDetected").value(true))
                .andExpect(jsonPath("$.currentTollZone").value("TOLL_ZONE_001"));
    }

    @Test
    void testProcessLocationUpdate_ValidationError() throws Exception {
        // Create invalid request (latitude out of bounds)
        LocationUpdateRequest invalidRequest = LocationUpdateRequest.builder()
                .vehicleId("TEST_VEHICLE_001")
                .deviceId("DEVICE_001")
                .latitude(new BigDecimal("50.0")) // Outside India bounds
                .longitude(new BigDecimal("72.8777"))
                .timestamp(LocalDateTime.now())
                .build();

        mockMvc.perform(post("/api/gps/location")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testProcessLocationUpdate_MissingRequiredFields() throws Exception {
        // Create request with missing required fields
        LocationUpdateRequest incompleteRequest = LocationUpdateRequest.builder()
                .vehicleId("TEST_VEHICLE_001")
                // Missing deviceId, latitude, longitude, timestamp
                .build();

        mockMvc.perform(post("/api/gps/location")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(incompleteRequest)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testProcessLocationUpdate_WithDeviceToken() throws Exception {
        LocationUpdateResponse successResponse = LocationUpdateResponse.success(
                UUID.randomUUID(), "TEST_VEHICLE_001", null);
        
        when(gpsProcessingService.processLocationUpdate(any(LocationUpdateRequest.class)))
                .thenReturn(successResponse);

        mockMvc.perform(post("/api/gps/location")
                .header("X-Device-Token", "valid-device-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validLocationRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetLocationHistory_Success() throws Exception {
        mockMvc.perform(get("/api/gps/location/history/TEST_VEHICLE_001")
                .param("limit", "10"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "USER")
    void testGetLocationHistory_AsUser() throws Exception {
        mockMvc.perform(get("/api/gps/location/history/TEST_VEHICLE_001")
                .param("limit", "10"))
                .andExpect(status().isOk());
    }

    @Test
    void testGetLocationHistory_Unauthorized() throws Exception {
        mockMvc.perform(get("/api/gps/location/history/TEST_VEHICLE_001"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetCurrentTollZone_Success() throws Exception {
        when(gpsProcessingService.getCurrentTollZone("TEST_VEHICLE_001"))
                .thenReturn(Optional.of("TOLL_ZONE_001"));

        mockMvc.perform(get("/api/gps/location/current-zone/TEST_VEHICLE_001"))
                .andExpect(status().isOk())
                .andExpect(content().string("TOLL_ZONE_001"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetCurrentTollZone_NotInTollZone() throws Exception {
        when(gpsProcessingService.getCurrentTollZone("TEST_VEHICLE_001"))
                .thenReturn(Optional.empty());

        mockMvc.perform(get("/api/gps/location/current-zone/TEST_VEHICLE_001"))
                .andExpect(status().isNoContent());
    }

    @Test
    void testHealthCheck() throws Exception {
        mockMvc.perform(get("/api/gps/health"))
                .andExpect(status().isOk())
                .andExpect(content().string("GPS Processing Service is healthy"));
    }

    @Test
    void testProcessLocationUpdate_InvalidLatitude() throws Exception {
        LocationUpdateRequest invalidRequest = LocationUpdateRequest.builder()
                .vehicleId("TEST_VEHICLE_001")
                .deviceId("DEVICE_001")
                .latitude(new BigDecimal("5.0")) // Below minimum for India
                .longitude(new BigDecimal("72.8777"))
                .timestamp(LocalDateTime.now())
                .build();

        mockMvc.perform(post("/api/gps/location")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testProcessLocationUpdate_InvalidLongitude() throws Exception {
        LocationUpdateRequest invalidRequest = LocationUpdateRequest.builder()
                .vehicleId("TEST_VEHICLE_001")
                .deviceId("DEVICE_001")
                .latitude(new BigDecimal("19.0760"))
                .longitude(new BigDecimal("67.0")) // Below minimum for India
                .timestamp(LocalDateTime.now())
                .build();

        mockMvc.perform(post("/api/gps/location")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testProcessLocationUpdate_FutureTimestamp() throws Exception {
        LocationUpdateRequest invalidRequest = LocationUpdateRequest.builder()
                .vehicleId("TEST_VEHICLE_001")
                .deviceId("DEVICE_001")
                .latitude(new BigDecimal("19.0760"))
                .longitude(new BigDecimal("72.8777"))
                .timestamp(LocalDateTime.now().plusHours(1)) // Future timestamp
                .build();

        mockMvc.perform(post("/api/gps/location")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest());
    }
}