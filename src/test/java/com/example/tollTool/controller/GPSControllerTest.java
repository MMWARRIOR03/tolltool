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
@org.springframework.context.annotation.Import(com.example.tollTool.config.SecurityConfig.class)
@WebMvcTest(GPSController.class)
class GPSControllerTest {
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.example.tollTool.service.SessionRevocationService sessionRevocationService;

    @MockBean private com.example.tollTool.service.TollUserDetailsService userDetailsService;
    @MockBean private com.example.tollTool.service.JwtAuthenticationService jwtAuthenticationService;
    @MockBean private com.example.tollTool.service.SecurityLoggingService securityLoggingService;
    @MockBean private com.example.tollTool.service.RateLimitingService rateLimitingService;
    @MockBean private com.example.tollTool.service.SecurityAuditService securityAuditService;
    @MockBean(name = "deviceAuthorizationService") private com.example.tollTool.service.DeviceAuthorizationService deviceAuthorizationService;

    @org.junit.jupiter.api.BeforeEach
    void configureRequestLogging() {
        org.mockito.Mockito.when(securityLoggingService.setupRequestContext(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn("test-request");
        org.mockito.Mockito.when(rateLimitingService.isGpsRequestAllowed(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        org.mockito.Mockito.when(rateLimitingService.isApiRequestAllowed(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        org.mockito.Mockito.when(rateLimitingService.isAuthRequestAllowed(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        org.mockito.Mockito.when(rateLimitingService.isPaymentRequestAllowed(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        org.mockito.Mockito.when(deviceAuthorizationService.canSubmit(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        org.mockito.Mockito.when(deviceAuthorizationService.canSubmitBatch(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
    }


    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private GPSProcessingService gpsProcessingService;

    @MockBean(name = "vehicleRepository")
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
    @WithMockUser(roles = "ADMIN")
    void testSequencedLocationRequiresEpoch() throws Exception {
        validLocationRequest.setSequenceNumber(1L);
        mockMvc.perform(post("/api/gps/location")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validLocationRequest)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "DEVICE")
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
    @WithMockUser(roles = "DEVICE")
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
    @WithMockUser(roles = "DEVICE")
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
    @WithMockUser(roles = "DEVICE")
    void testProcessLocationUpdate_IgnoresLegacyDeviceTokenHeader() throws Exception {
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
        org.mockito.Mockito.verify(rateLimitingService, org.mockito.Mockito.times(1))
                .isApiRequestAllowed(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void testGetLocationHistory_AsUser() throws Exception {
        var principal = com.example.tollTool.service.TollUserPrincipal.builder()
                .userId("OWNER_001").userType("USER").authorities(java.util.List.of("ROLE_USER")).build();
        when(vehicleRepository.existsByVehicleIdAndOwnerId("TEST_VEHICLE_001", "OWNER_001")).thenReturn(true);
        mockMvc.perform(get("/api/gps/location/history/TEST_VEHICLE_001")
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(principal))
                .param("limit", "10"))
                .andExpect(status().isOk());
    }

    @Test
    void testGetLocationHistory_AnotherUsersVehicleIsForbidden() throws Exception {
        var principal = com.example.tollTool.service.TollUserPrincipal.builder()
                .userId("OTHER_OWNER").userType("USER").authorities(java.util.List.of("ROLE_USER")).build();
        mockMvc.perform(get("/api/gps/location/history/TEST_VEHICLE_001")
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(principal)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "USER")
    void testGetLocationHistory_UnknownPrincipalTypeIsForbidden() throws Exception {
        mockMvc.perform(get("/api/gps/location/history/TEST_VEHICLE_001"))
                .andExpect(status().isForbidden());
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
    @WithMockUser(roles = "DEVICE")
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
    @WithMockUser(roles = "DEVICE")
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
    @WithMockUser(roles = "DEVICE")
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
