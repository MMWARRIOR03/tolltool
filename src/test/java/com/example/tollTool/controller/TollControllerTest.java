package com.example.tollTool.controller;

import com.example.tollTool.dto.TollCalculationRequest;
import com.example.tollTool.dto.TollCalculationResponse;
import com.example.tollTool.dto.TollEstimateRequest;
import com.example.tollTool.entity.*;
import com.example.tollTool.repository.RouteSegmentRepository;
import com.example.tollTool.repository.TollTransactionRepository;
import com.example.tollTool.repository.TollZoneRepository;
import com.example.tollTool.service.TollCalculationService;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Unit tests for TollController
 */
@org.springframework.context.annotation.Import(com.example.tollTool.config.SecurityConfig.class)
@WebMvcTest(TollController.class)
class TollControllerTest {
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.example.tollTool.service.SessionRevocationService sessionRevocationService;
    @MockBean(name = "paymentAuthorizationService") private com.example.tollTool.service.PaymentAuthorizationService paymentAuthorizationService;

    @MockBean private com.example.tollTool.service.TollUserDetailsService userDetailsService;
    @MockBean private com.example.tollTool.service.JwtAuthenticationService jwtAuthenticationService;
    @MockBean private com.example.tollTool.service.SecurityLoggingService securityLoggingService;
    @MockBean private com.example.tollTool.service.RateLimitingService rateLimitingService;
    @MockBean private com.example.tollTool.service.SecurityAuditService securityAuditService;

    @org.junit.jupiter.api.BeforeEach
    void configureRequestLogging() {
        when(paymentAuthorizationService.canAccess(any(), any())).thenReturn(true);
        when(paymentAuthorizationService.canAccessVehicle(any(), any())).thenReturn(true);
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

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private TollCalculationService tollCalculationService;

    @MockBean
    private TollTransactionRepository tollTransactionRepository;

    @MockBean
    private RouteSegmentRepository routeSegmentRepository;

    @MockBean
    private TollZoneRepository tollZoneRepository;

    private UUID routeSegmentId;
    private UUID tollZoneId;
    private UUID transactionId;
    private String vehicleId;
    private TollTransaction mockTransaction;
    private RouteSegment mockRouteSegment;
    private TollZone mockTollZone;

    @BeforeEach
    void setUp() {
        routeSegmentId = UUID.randomUUID();
        tollZoneId = UUID.randomUUID();
        transactionId = UUID.randomUUID();
        vehicleId = "TEST-VEHICLE-001";

        mockTollZone = TollZone.builder()
            .zoneId(tollZoneId)
            .zoneName("Test Toll Zone")
            .baseRate(BigDecimal.valueOf(2.50))
            .build();

        mockRouteSegment = RouteSegment.builder()
            .segmentId(routeSegmentId)
            .vehicleId(vehicleId)
            .tollZoneId(tollZoneId)
            .distanceKm(BigDecimal.valueOf(10.5))
            .status(SegmentStatus.COMPLETED)
            .entryTime(LocalDateTime.now().minusHours(1))
            .exitTime(LocalDateTime.now())
            .build();

        mockTransaction = TollTransaction.builder()
            .transactionId(transactionId)
            .vehicleId(vehicleId)
            .routeSegmentId(routeSegmentId)
            .tollZoneId(tollZoneId)
            .baseAmount(BigDecimal.valueOf(26.25))
            .dynamicMultiplier(BigDecimal.valueOf(1.2))
            .totalAmount(BigDecimal.valueOf(31.50))
            .distanceKm(BigDecimal.valueOf(10.5))
            .paymentStatus(PaymentStatus.PENDING)
            .transactionTime(LocalDateTime.now())
            .fraudScore(BigDecimal.valueOf(0.1))
            .build();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testCalculateToll_Success() throws Exception {
        // Arrange
        TollCalculationRequest request = TollCalculationRequest.builder()
            .vehicleId(vehicleId)
            .routeSegmentId(routeSegmentId)
            .forceRecalculation(false)
            .build();

        when(tollCalculationService.calculateTollByIds(vehicleId, routeSegmentId))
            .thenReturn(mockTransaction);
        when(tollZoneRepository.findById(tollZoneId))
            .thenReturn(Optional.of(mockTollZone));

        // Act & Assert
        mockMvc.perform(post("/api/toll/calculate")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.transactionId").value(transactionId.toString()))
            .andExpect(jsonPath("$.vehicleId").value(vehicleId))
            .andExpect(jsonPath("$.totalAmount").value(31.50))
            .andExpect(jsonPath("$.distanceKm").value(10.5))
            .andExpect(jsonPath("$.tollZoneName").value("Test Toll Zone"))
            .andExpect(jsonPath("$.estimate").value(false));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void forceRecalculationRejectsMismatchedVehicle() throws Exception {
        TollCalculationRequest request = TollCalculationRequest.builder()
                .vehicleId("OTHER-VEHICLE").routeSegmentId(routeSegmentId).forceRecalculation(true).build();
        when(tollTransactionRepository.findByRouteSegmentIdOrderByTransactionTimeDesc(routeSegmentId))
                .thenReturn(java.util.List.of(mockTransaction));
        mockMvc.perform(post("/api/toll/calculate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verify(tollCalculationService, org.mockito.Mockito.never()).recalculateToll(any());
    }

    @Test
    @WithMockUser(roles = "USER")
    void testEstimateToll_Success() throws Exception {
        // Arrange
        TollEstimateRequest request = TollEstimateRequest.builder()
            .vehicleId(vehicleId)
            .routeSegmentId(routeSegmentId)
            .includeCurrentPricing(true)
            .build();

        when(routeSegmentRepository.findById(routeSegmentId))
            .thenReturn(Optional.of(mockRouteSegment));
        when(tollCalculationService.estimateToll(mockRouteSegment))
            .thenReturn(BigDecimal.valueOf(28.75));
        when(tollZoneRepository.findById(tollZoneId))
            .thenReturn(Optional.of(mockTollZone));

        // Act & Assert
        mockMvc.perform(post("/api/toll/estimate")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.vehicleId").value(vehicleId))
            .andExpect(jsonPath("$.totalAmount").value(28.75))
            .andExpect(jsonPath("$.distanceKm").value(10.5))
            .andExpect(jsonPath("$.tollZoneName").value("Test Toll Zone"))
            .andExpect(jsonPath("$.estimate").value(true));
    }

    @Test
    @WithMockUser(roles = "USER")
    void testGetTransactionDetails_Success() throws Exception {
        // Arrange
        when(tollTransactionRepository.findById(transactionId))
            .thenReturn(Optional.of(mockTransaction));
        when(tollZoneRepository.findById(tollZoneId))
            .thenReturn(Optional.of(mockTollZone));

        // Act & Assert
        mockMvc.perform(get("/api/toll/transaction/{transactionId}", transactionId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.transactionId").value(transactionId.toString()))
            .andExpect(jsonPath("$.vehicleId").value(vehicleId))
            .andExpect(jsonPath("$.totalAmount").value(31.50))
            .andExpect(jsonPath("$.tollZoneName").value("Test Toll Zone"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void testGetTransactionDetails_NotFound() throws Exception {
        // Arrange
        when(tollTransactionRepository.findById(transactionId))
            .thenReturn(Optional.empty());

        // Act & Assert
        mockMvc.perform(get("/api/toll/transaction/{transactionId}", transactionId))
            .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "USER")
    void testGetActiveTripEstimate_NoActiveTrip() throws Exception {
        // Arrange
        when(routeSegmentRepository.findByVehicleIdAndStatus(vehicleId, SegmentStatus.ACTIVE))
            .thenReturn(java.util.Collections.emptyList());

        // Act & Assert
        mockMvc.perform(get("/api/toll/active-trip/{vehicleId}", vehicleId))
            .andExpect(status().isNoContent());
    }

    @Test
    void testHealthCheck() throws Exception {
        // The toll health endpoint is public.
        mockMvc.perform(get("/api/toll/health"))
            .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "USER")
    void testCalculateToll_Unauthorized() throws Exception {
        // Arrange
        TollCalculationRequest request = TollCalculationRequest.builder()
            .vehicleId(vehicleId)
            .routeSegmentId(routeSegmentId)
            .build();

        // Act & Assert - USER role should not be able to calculate tolls
        mockMvc.perform(post("/api/toll/calculate")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testCalculateToll_InvalidRequest() throws Exception {
        // Arrange - missing required fields
        TollCalculationRequest request = TollCalculationRequest.builder()
            .vehicleId("") // Invalid empty vehicle ID
            .routeSegmentId(routeSegmentId)
            .build();

        // Act & Assert
        mockMvc.perform(post("/api/toll/calculate")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testCalculateToll_ServiceException() throws Exception {
        // Arrange
        TollCalculationRequest request = TollCalculationRequest.builder()
            .vehicleId(vehicleId)
            .routeSegmentId(routeSegmentId)
            .build();

        when(tollCalculationService.calculateTollByIds(vehicleId, routeSegmentId))
            .thenThrow(new IllegalArgumentException("Route segment not found"));

        // Act & Assert
        mockMvc.perform(post("/api/toll/calculate")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }
}
