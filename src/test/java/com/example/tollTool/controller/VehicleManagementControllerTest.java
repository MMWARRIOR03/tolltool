package com.example.tollTool.controller;

import com.example.tollTool.dto.VehicleRegistrationRequest;
import com.example.tollTool.dto.DeviceRegistrationRequest;
import com.example.tollTool.dto.VehicleStatusUpdateRequest;
import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.VehicleStatus;
import com.example.tollTool.entity.VehicleType;
import com.example.tollTool.service.VehicleService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Unit tests for VehicleManagementController
 */
@org.springframework.context.annotation.Import(com.example.tollTool.config.SecurityConfig.class)
@WebMvcTest(VehicleManagementController.class)
class VehicleManagementControllerTest {
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.example.tollTool.service.SessionRevocationService sessionRevocationService;

    @MockBean private com.example.tollTool.service.TollUserDetailsService userDetailsService;
    @MockBean private com.example.tollTool.service.JwtAuthenticationService jwtAuthenticationService;
    @MockBean private com.example.tollTool.service.SecurityLoggingService securityLoggingService;
    @MockBean private com.example.tollTool.service.RateLimitingService rateLimitingService;
    @MockBean private com.example.tollTool.service.SecurityAuditService securityAuditService;

    @org.junit.jupiter.api.BeforeEach
    void configureRequestLogging() {
        org.mockito.Mockito.when(securityLoggingService.setupRequestContext(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn("test-request");
        org.mockito.Mockito.when(rateLimitingService.isGpsRequestAllowed(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        org.mockito.Mockito.when(rateLimitingService.isApiRequestAllowed(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        org.mockito.Mockito.when(rateLimitingService.isAuthRequestAllowed(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        org.mockito.Mockito.when(rateLimitingService.isPaymentRequestAllowed(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
    }


    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private VehicleService vehicleService;

    @Autowired
    private ObjectMapper objectMapper;

    private Vehicle testVehicle;

    @BeforeEach
    void setUp() {
        testVehicle = Vehicle.builder()
                .vehicleId("VH-TEST001")
                .registrationNumber("MH12AB1234")
                .vehicleType(VehicleType.CAR)
                .ownerId("OWNER001")
                .deviceId("DEV001")
                .deviceImei("123456789012345")
                .status(VehicleStatus.ACTIVE)
                .registeredAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testRegisterVehicle() throws Exception {
        VehicleRegistrationRequest request = VehicleRegistrationRequest.builder()
                .registrationNumber("MH12AB1234")
                .vehicleType(VehicleType.CAR)
                .ownerId("OWNER001")
                .build();

        when(vehicleService.registerVehicle(anyString(), any(VehicleType.class), anyString()))
                .thenReturn(testVehicle);

        mockMvc.perform(post("/api/admin/vehicles/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehicleId").value("VH-TEST001"))
                .andExpect(jsonPath("$.registrationNumber").value("MH12AB1234"))
                .andExpect(jsonPath("$.vehicleType").value("CAR"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testRegisterDevice() throws Exception {
        DeviceRegistrationRequest request = DeviceRegistrationRequest.builder()
                .vehicleId("VH-TEST001")
                .deviceId("DEV001")
                .deviceImei("123456789012345")
                .deviceSecret("test-device-secret-0123456789abcdef")
                .build();

        when(vehicleService.registerDevice(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(testVehicle);

        mockMvc.perform(post("/api/admin/vehicles/device/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of(
                        "vehicleId", request.getVehicleId(), "deviceId", request.getDeviceId(),
                        "deviceImei", request.getDeviceImei(), "deviceSecret", request.getDeviceSecret()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleId").value("VH-TEST001"))
                .andExpect(jsonPath("$.deviceId").value("DEV001"))
                .andExpect(jsonPath("$.deviceImei").value("123456789012345"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetVehicle() throws Exception {
        when(vehicleService.getVehicleById("VH-TEST001"))
                .thenReturn(testVehicle);

        mockMvc.perform(get("/api/admin/vehicles/VH-TEST001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleId").value("VH-TEST001"))
                .andExpect(jsonPath("$.registrationNumber").value("MH12AB1234"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testUpdateVehicleStatus() throws Exception {
        VehicleStatusUpdateRequest request = VehicleStatusUpdateRequest.builder()
                .status(VehicleStatus.SUSPENDED)
                .reason("Maintenance")
                .build();

        Vehicle suspendedVehicle = Vehicle.builder()
                .vehicleId("VH-TEST001")
                .registrationNumber("MH12AB1234")
                .vehicleType(VehicleType.CAR)
                .ownerId("OWNER001")
                .status(VehicleStatus.SUSPENDED)
                .registeredAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(vehicleService.updateVehicleStatus("VH-TEST001", VehicleStatus.SUSPENDED))
                .thenReturn(suspendedVehicle);

        mockMvc.perform(put("/api/admin/vehicles/VH-TEST001/status")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetActiveVehicles() throws Exception {
        List<Vehicle> activeVehicles = Arrays.asList(testVehicle);
        
        when(vehicleService.getActiveVehicles())
                .thenReturn(activeVehicles);

        mockMvc.perform(get("/api/admin/vehicles/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].vehicleId").value("VH-TEST001"))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetFleetSummary() throws Exception {
        when(vehicleService.getVehicleCountByStatus(VehicleStatus.ACTIVE)).thenReturn(5L);
        when(vehicleService.getVehicleCountByStatus(VehicleStatus.INACTIVE)).thenReturn(2L);
        when(vehicleService.getVehicleCountByStatus(VehicleStatus.SUSPENDED)).thenReturn(1L);
        when(vehicleService.getVehicleCountByStatus(VehicleStatus.BLACKLISTED)).thenReturn(0L);
        when(vehicleService.getEligibleVehicles()).thenReturn(Arrays.asList(testVehicle));
        when(vehicleService.getVehiclesWithoutDevices()).thenReturn(Arrays.asList());
        when(vehicleService.getVehicleCountByType(VehicleType.CAR)).thenReturn(4L);
        when(vehicleService.getVehicleCountByType(VehicleType.TRUCK)).thenReturn(2L);
        when(vehicleService.getVehicleCountByType(VehicleType.MOTORCYCLE)).thenReturn(2L);

        mockMvc.perform(get("/api/admin/vehicles/fleet/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVehicles").value(8))
                .andExpect(jsonPath("$.activeVehicles").value(5))
                .andExpect(jsonPath("$.inactiveVehicles").value(2))
                .andExpect(jsonPath("$.suspendedVehicles").value(1))
                .andExpect(jsonPath("$.blacklistedVehicles").value(0))
                .andExpect(jsonPath("$.vehiclesByType.CAR").value(4))
                .andExpect(jsonPath("$.vehiclesByType.TRUCK").value(2));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetVehiclesByOwner() throws Exception {
        List<Vehicle> ownerVehicles = Arrays.asList(testVehicle);
        
        when(vehicleService.getVehiclesByOwner("OWNER001"))
                .thenReturn(ownerVehicles);

        mockMvc.perform(get("/api/admin/vehicles/owner/OWNER001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].ownerId").value("OWNER001"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testActivateVehicle() throws Exception {
        when(vehicleService.activateVehicle("VH-TEST001"))
                .thenReturn(testVehicle);

        mockMvc.perform(post("/api/admin/vehicles/VH-TEST001/activate")
                .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleId").value("VH-TEST001"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testSuspendVehicle() throws Exception {
        Vehicle suspendedVehicle = Vehicle.builder()
                .vehicleId("VH-TEST001")
                .registrationNumber("MH12AB1234")
                .vehicleType(VehicleType.CAR)
                .ownerId("OWNER001")
                .status(VehicleStatus.SUSPENDED)
                .registeredAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(vehicleService.suspendVehicle("VH-TEST001", "Maintenance"))
                .thenReturn(suspendedVehicle);

        mockMvc.perform(post("/api/admin/vehicles/VH-TEST001/suspend")
                .with(csrf())
                .param("reason", "Maintenance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetVehicleCountByStatus() throws Exception {
        when(vehicleService.getVehicleCountByStatus(VehicleStatus.ACTIVE))
                .thenReturn(5L);

        mockMvc.perform(get("/api/admin/vehicles/count/status/ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(content().string("5"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetVehicleCountByType() throws Exception {
        when(vehicleService.getVehicleCountByType(VehicleType.CAR))
                .thenReturn(10L);

        mockMvc.perform(get("/api/admin/vehicles/count/type/CAR"))
                .andExpect(status().isOk())
                .andExpect(content().string("10"));
    }

    @Test
    void testUnauthorizedAccess() throws Exception {
        mockMvc.perform(get("/api/admin/vehicles/active"))
                .andExpect(status().isUnauthorized());
    }
}
