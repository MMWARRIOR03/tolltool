package com.example.tollTool.controller;

import com.example.tollTool.dto.TollReportRequest;
import com.example.tollTool.dto.TollReportResponse;
import com.example.tollTool.dto.RevenueMetricsResponse;
import com.example.tollTool.dto.AnalyticsMetricsResponse;
import com.example.tollTool.service.ReportingService;
import com.example.tollTool.service.AnalyticsService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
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
import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Test class for ReportingController
 */
@org.springframework.context.annotation.Import(com.example.tollTool.config.SecurityConfig.class)
@WebMvcTest(ReportingController.class)
class ReportingControllerTest {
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
    private ReportingService reportingService;

    @MockBean
    private AnalyticsService analyticsService;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGenerateReport() throws Exception {
        // Given
        TollReportRequest request = TollReportRequest.builder()
                .startDate(LocalDateTime.now().minusDays(7))
                .endDate(LocalDateTime.now())
                .reportType("REVENUE")
                .groupBy("DAY")
                .includeDetails(true)
                .build();

        TollReportResponse response = TollReportResponse.builder()
                .reportType("REVENUE")
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .generatedAt(LocalDateTime.now())
                .totalRevenue(BigDecimal.valueOf(50000))
                .totalTransactions(1000L)
                .uniqueVehicles(500L)
                .activeTollZones(5L)
                .build();

        when(reportingService.generateReport(any(TollReportRequest.class))).thenReturn(response);

        // When & Then
        mockMvc.perform(post("/api/reports/generate")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportType").value("REVENUE"))
                .andExpect(jsonPath("$.totalRevenue").value(50000))
                .andExpect(jsonPath("$.totalTransactions").value(1000))
                .andExpect(jsonPath("$.uniqueVehicles").value(500))
                .andExpect(jsonPath("$.activeTollZones").value(5));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetRevenueMetrics() throws Exception {
        // Given
        RevenueMetricsResponse response = RevenueMetricsResponse.builder()
                .totalRevenueToday(BigDecimal.valueOf(10000))
                .totalRevenueThisWeek(BigDecimal.valueOf(50000))
                .totalRevenueThisMonth(BigDecimal.valueOf(200000))
                .averageTransactionValue(BigDecimal.valueOf(50))
                .totalTransactionsToday(200)
                .growthRate(15.5)
                .timestamp(LocalDateTime.now())
                .build();

        when(reportingService.getRevenueMetrics()).thenReturn(response);

        // When & Then
        mockMvc.perform(get("/api/reports/revenue-metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRevenueToday").value(10000))
                .andExpect(jsonPath("$.totalRevenueThisWeek").value(50000))
                .andExpect(jsonPath("$.totalRevenueThisMonth").value(200000))
                .andExpect(jsonPath("$.averageTransactionValue").value(50))
                .andExpect(jsonPath("$.totalTransactionsToday").value(200))
                .andExpect(jsonPath("$.growthRate").value(15.5));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testExportReport() throws Exception {
        // Given
        TollReportRequest request = TollReportRequest.builder()
                .startDate(LocalDateTime.now().minusDays(7))
                .endDate(LocalDateTime.now())
                .reportType("REVENUE")
                .format("CSV")
                .build();

        byte[] csvData = "Report Type,REVENUE\nTotal Revenue,50000".getBytes();
        when(reportingService.exportReport(any(TollReportRequest.class))).thenReturn(csvData);

        // When & Then
        mockMvc.perform(post("/api/reports/export")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv"))
                .andExpect(header().exists("Content-Disposition"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetRevenueReport() throws Exception {
        // Given
        TollReportResponse response = TollReportResponse.builder()
                .reportType("REVENUE")
                .totalRevenue(BigDecimal.valueOf(75000))
                .totalTransactions(1500L)
                .build();

        when(reportingService.generateReport(any(TollReportRequest.class))).thenReturn(response);

        // When & Then
        mockMvc.perform(get("/api/reports/revenue")
                        .param("startDate", "2024-01-01T00:00:00")
                        .param("endDate", "2024-01-07T23:59:59")
                        .param("groupBy", "DAY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportType").value("REVENUE"))
                .andExpect(jsonPath("$.totalRevenue").value(75000))
                .andExpect(jsonPath("$.totalTransactions").value(1500));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetDashboardWidget() throws Exception {
        // Given
        Map<String, Object> widgetData = new HashMap<>();
        widgetData.put("todayRevenue", BigDecimal.valueOf(5000));
        widgetData.put("weekRevenue", BigDecimal.valueOf(25000));
        widgetData.put("timestamp", LocalDateTime.now());

        when(reportingService.getDashboardWidgetData(anyString(), anyMap())).thenReturn(widgetData);

        // When & Then
        mockMvc.perform(get("/api/reports/widgets/REVENUE_SUMMARY")
                        .param("period", "today"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.todayRevenue").value(5000))
                .andExpect(jsonPath("$.weekRevenue").value(25000));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetAnalytics() throws Exception {
        // Given
        AnalyticsMetricsResponse response = AnalyticsMetricsResponse.builder()
                .timestamp(LocalDateTime.now())
                .period("DAILY")
                .performance(AnalyticsMetricsResponse.PerformanceMetrics.builder()
                        .totalRevenue(BigDecimal.valueOf(100000))
                        .systemUptime(99.5)
                        .build())
                .build();

        when(analyticsService.generateAnalytics(any(LocalDateTime.class), any(LocalDateTime.class), anyString()))
                .thenReturn(response);

        // When & Then
        mockMvc.perform(get("/api/reports/analytics")
                        .param("startDate", "2024-01-01T00:00:00")
                        .param("endDate", "2024-01-07T23:59:59")
                        .param("period", "DAILY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("DAILY"))
                .andExpect(jsonPath("$.performance.totalRevenue").value(100000))
                .andExpect(jsonPath("$.performance.systemUptime").value(99.5));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetReportTypes() throws Exception {
        mockMvc.perform(get("/api/reports/types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.REVENUE").value("Revenue analysis and financial metrics"))
                .andExpect(jsonPath("$.TRAFFIC").value("Traffic volume and patterns analysis"))
                .andExpect(jsonPath("$.FRAUD").value("Fraud detection and security analysis"))
                .andExpect(jsonPath("$.SUMMARY").value("Comprehensive overview of all metrics"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetExportFormats() throws Exception {
        mockMvc.perform(get("/api/reports/formats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.JSON").value("JavaScript Object Notation"))
                .andExpect(jsonPath("$.CSV").value("Comma Separated Values"))
                .andExpect(jsonPath("$.PDF").value("Portable Document Format"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testGetAvailableWidgets() throws Exception {
        mockMvc.perform(get("/api/reports/widgets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.REVENUE_SUMMARY").value("Revenue summary with growth metrics"))
                .andExpect(jsonPath("$.TRAFFIC_VOLUME").value("Traffic volume and hourly trends"))
                .andExpect(jsonPath("$.TOP_ZONES").value("Top performing toll zones by revenue"))
                .andExpect(jsonPath("$.FRAUD_ALERTS").value("Fraud detection alerts and statistics"))
                .andExpect(jsonPath("$.PAYMENT_STATUS").value("Payment status distribution"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void testValidateReportRequest() throws Exception {
        // Given
        TollReportRequest request = TollReportRequest.builder()
                .startDate(LocalDateTime.now().minusDays(7))
                .endDate(LocalDateTime.now())
                .reportType("REVENUE")
                .build();

        // When & Then
        mockMvc.perform(post("/api/reports/validate")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.message").value("Report parameters are valid"))
                .andExpect(jsonPath("$.estimatedRecords").exists())
                .andExpect(jsonPath("$.estimatedProcessingTime").exists());
    }

    @Test
    @WithMockUser(roles = "OPERATOR")
    void testUnauthorizedAccess() throws Exception {
        // Test that OPERATOR role cannot access admin-only endpoints
        TollReportRequest request = TollReportRequest.builder()
                .startDate(LocalDateTime.now().minusDays(7))
                .endDate(LocalDateTime.now())
                .reportType("REVENUE")
                .format("CSV")
                .build();

        // OPERATOR role should not be able to access compliance endpoint
        // The security rule must reject this role before invoking the service.
        mockMvc.perform(get("/api/reports/compliance")
                        .param("startDate", "2024-01-01T00:00:00")
                        .param("endDate", "2024-01-07T23:59:59")
                        .param("standard", "NHAI"))
                .andExpect(status().isForbidden());
    }

    @Test
    void testUnauthenticatedAccess() throws Exception {
        // Test that unauthenticated users cannot access any endpoints
        mockMvc.perform(get("/api/reports/revenue-metrics"))
                .andExpect(status().isUnauthorized());
    }
}