package com.example.tollTool.controller;

import com.example.tollTool.dto.SystemHealthResponse;
import com.example.tollTool.service.SystemHealthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Unit tests for HealthController
 */
@org.springframework.context.annotation.Import(com.example.tollTool.config.SecurityConfig.class)
@WebMvcTest(HealthController.class)
class HealthControllerTest {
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

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private SystemHealthService systemHealthService;

    @Test
    void testPingEndpoint() throws Exception {
        mockMvc.perform(get("/api/health/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("GPS Toll System"))
                .andExpect(jsonPath("$.version").value("1.0.0"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testSystemHealthEndpointWithHealthySystem() throws Exception {
        // Mock healthy system response
        SystemHealthResponse healthyResponse = SystemHealthResponse.builder()
                .overallStatus("HEALTHY")
                .timestamp(LocalDateTime.now())
                .serviceStatuses(Map.of(
                    "database", "HEALTHY",
                    "cache", "HEALTHY",
                    "messageQueue", "HEALTHY"
                ))
                .build();
        
        when(systemHealthService.getSystemHealth()).thenReturn(healthyResponse);

        mockMvc.perform(get("/api/health/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overallStatus").value("HEALTHY"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.serviceStatuses").exists());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testSystemHealthEndpointWithUnhealthySystem() throws Exception {
        // Mock unhealthy system response
        SystemHealthResponse unhealthyResponse = SystemHealthResponse.builder()
                .overallStatus("DEGRADED")
                .timestamp(LocalDateTime.now())
                .serviceStatuses(Map.of(
                    "database", "HEALTHY",
                    "cache", "UNHEALTHY",
                    "messageQueue", "HEALTHY"
                ))
                .build();
        
        when(systemHealthService.getSystemHealth()).thenReturn(unhealthyResponse);

        mockMvc.perform(get("/api/health/status"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.overallStatus").value("DEGRADED"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.serviceStatuses").exists());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testComponentHealthEndpoint() throws Exception {
        // Mock system health response with component details
        SystemHealthResponse.DatabaseHealthInfo dbHealth = SystemHealthResponse.DatabaseHealthInfo.builder()
                .status("HEALTHY")
                .connectionCount(10L)
                .activeConnections(3L)
                .responseTimeMs(50.0)
                .build();
        
        SystemHealthResponse.CacheHealthInfo cacheHealth = SystemHealthResponse.CacheHealthInfo.builder()
                .status("HEALTHY")
                .hitRate(85L)
                .missRate(15L)
                .memoryUsage(1024L)
                .build();
        
        SystemHealthResponse healthResponse = SystemHealthResponse.builder()
                .overallStatus("HEALTHY")
                .database(dbHealth)
                .cache(cacheHealth)
                .timestamp(LocalDateTime.now())
                .build();
        
        when(systemHealthService.getSystemHealth()).thenReturn(healthResponse);

        mockMvc.perform(get("/api/health/components"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.database").exists())
                .andExpect(jsonPath("$.database.status").value("HEALTHY"))
                .andExpect(jsonPath("$.database.connectionCount").value(10))
                .andExpect(jsonPath("$.cache").exists())
                .andExpect(jsonPath("$.cache.status").value("HEALTHY"))
                .andExpect(jsonPath("$.cache.hitRate").value(85));
    }

    @Test
    void testSystemHealthEndpointWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/health/status"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void testComponentHealthEndpointWithoutAdminRole() throws Exception {
        mockMvc.perform(get("/api/health/components"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void testComponentHealthEndpointWithUserRole() throws Exception {
        mockMvc.perform(get("/api/health/components"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testSystemHealthEndpointWithServiceException() throws Exception {
        // Mock service throwing exception
        when(systemHealthService.getSystemHealth()).thenThrow(new RuntimeException("Health check failed"));

        mockMvc.perform(get("/api/health/status"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.overallStatus").value("UNHEALTHY"))
                .andExpect(jsonPath("$.serviceStatuses.error").exists());
    }
}