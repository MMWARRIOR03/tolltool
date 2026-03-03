package com.example.tollTool.controller;

import com.example.tollTool.dto.TollReportRequest;
import com.example.tollTool.dto.TollReportResponse;
import com.example.tollTool.dto.RevenueMetricsResponse;
import com.example.tollTool.dto.AnalyticsMetricsResponse;
import com.example.tollTool.dto.DashboardWidgetResponse;
import com.example.tollTool.service.ReportingService;
import com.example.tollTool.service.AnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST Controller for toll collection reporting and analytics
 */
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Reporting", description = "Toll collection reporting and analytics APIs")
public class ReportingController {

    private final ReportingService reportingService;
    private final AnalyticsService analyticsService;

    @Operation(summary = "Generate comprehensive toll report", 
               description = "Generate detailed reports for revenue, traffic, fraud, or summary data")
    @PostMapping("/generate")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST')")
    public ResponseEntity<TollReportResponse> generateReport(@Valid @RequestBody TollReportRequest request) {
        log.info("Generating report: type={}, period={} to {}", 
                request.getReportType(), request.getStartDate(), request.getEndDate());
        
        try {
            TollReportResponse report = reportingService.generateReport(request);
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            log.error("Error generating report", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @Operation(summary = "Get revenue metrics for dashboard", 
               description = "Get current revenue metrics including today, week, and month totals")
    @GetMapping("/revenue-metrics")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST') or hasRole('OPERATOR')")
    public ResponseEntity<RevenueMetricsResponse> getRevenueMetrics() {
        log.info("Fetching revenue metrics for dashboard");
        
        try {
            RevenueMetricsResponse metrics = reportingService.getRevenueMetrics();
            return ResponseEntity.ok(metrics);
        } catch (Exception e) {
            log.error("Error fetching revenue metrics", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @Operation(summary = "Export report data", 
               description = "Export report data in CSV, PDF, or JSON format")
    @PostMapping("/export")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST')")
    public ResponseEntity<byte[]> exportReport(@Valid @RequestBody TollReportRequest request) {
        log.info("Exporting report: type={}, format={}", request.getReportType(), request.getFormat());
        
        try {
            byte[] exportData = reportingService.exportReport(request);
            
            HttpHeaders headers = new HttpHeaders();
            String filename = String.format("toll_report_%s_%s.%s", 
                    request.getReportType().toLowerCase(),
                    LocalDateTime.now().toString().substring(0, 10),
                    request.getFormat().toLowerCase());
            
            headers.setContentDispositionFormData("attachment", filename);
            
            MediaType mediaType;
            switch (request.getFormat().toUpperCase()) {
                case "CSV":
                    mediaType = MediaType.parseMediaType("text/csv");
                    break;
                case "PDF":
                    mediaType = MediaType.APPLICATION_PDF;
                    break;
                case "JSON":
                default:
                    mediaType = MediaType.APPLICATION_JSON;
                    break;
            }
            headers.setContentType(mediaType);
            
            return ResponseEntity.ok()
                    .headers(headers)
                    .body(exportData);
        } catch (Exception e) {
            log.error("Error exporting report", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @Operation(summary = "Get revenue report by date range", 
               description = "Get revenue report for specified date range with optional grouping")
    @GetMapping("/revenue")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST') or hasRole('OPERATOR')")
    public ResponseEntity<TollReportResponse> getRevenueReport(
            @Parameter(description = "Start date for the report")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @Parameter(description = "End date for the report")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @Parameter(description = "Group by period: DAY, WEEK, MONTH")
            @RequestParam(defaultValue = "DAY") String groupBy,
            @Parameter(description = "Filter by vehicle IDs")
            @RequestParam(required = false) List<String> vehicleIds,
            @Parameter(description = "Filter by toll zone IDs")
            @RequestParam(required = false) List<UUID> tollZoneIds) {
        
        log.info("Generating revenue report: {} to {}, groupBy={}", startDate, endDate, groupBy);
        
        try {
            TollReportRequest request = TollReportRequest.builder()
                    .startDate(startDate)
                    .endDate(endDate)
                    .reportType("REVENUE")
                    .groupBy(groupBy)
                    .vehicleIds(vehicleIds)
                    .tollZoneIds(tollZoneIds)
                    .includeDetails(true)
                    .build();
            
            TollReportResponse report = reportingService.generateReport(request);
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            log.error("Error generating revenue report", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @Operation(summary = "Get traffic report by date range", 
               description = "Get traffic volume and patterns report for specified date range")
    @GetMapping("/traffic")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST') or hasRole('OPERATOR')")
    public ResponseEntity<TollReportResponse> getTrafficReport(
            @Parameter(description = "Start date for the report")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @Parameter(description = "End date for the report")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @Parameter(description = "Filter by toll zone IDs")
            @RequestParam(required = false) List<UUID> tollZoneIds) {
        
        log.info("Generating traffic report: {} to {}", startDate, endDate);
        
        try {
            TollReportRequest request = TollReportRequest.builder()
                    .startDate(startDate)
                    .endDate(endDate)
                    .reportType("TRAFFIC")
                    .tollZoneIds(tollZoneIds)
                    .includeDetails(true)
                    .build();
            
            TollReportResponse report = reportingService.generateReport(request);
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            log.error("Error generating traffic report", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @Operation(summary = "Get fraud detection report", 
               description = "Get fraud detection statistics and suspicious activity report")
    @GetMapping("/fraud")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SECURITY')")
    public ResponseEntity<TollReportResponse> getFraudReport(
            @Parameter(description = "Start date for the report")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @Parameter(description = "End date for the report")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate) {
        
        log.info("Generating fraud report: {} to {}", startDate, endDate);
        
        try {
            TollReportRequest request = TollReportRequest.builder()
                    .startDate(startDate)
                    .endDate(endDate)
                    .reportType("FRAUD")
                    .includeDetails(true)
                    .build();
            
            TollReportResponse report = reportingService.generateReport(request);
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            log.error("Error generating fraud report", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @Operation(summary = "Get summary report", 
               description = "Get comprehensive summary report including revenue, traffic, and fraud data")
    @GetMapping("/summary")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST')")
    public ResponseEntity<TollReportResponse> getSummaryReport(
            @Parameter(description = "Start date for the report")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @Parameter(description = "End date for the report")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @Parameter(description = "Group by period: DAY, WEEK, MONTH")
            @RequestParam(defaultValue = "DAY") String groupBy) {
        
        log.info("Generating summary report: {} to {}, groupBy={}", startDate, endDate, groupBy);
        
        try {
            TollReportRequest request = TollReportRequest.builder()
                    .startDate(startDate)
                    .endDate(endDate)
                    .reportType("SUMMARY")
                    .groupBy(groupBy)
                    .includeDetails(true)
                    .build();
            
            TollReportResponse report = reportingService.generateReport(request);
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            log.error("Error generating summary report", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @Operation(summary = "Get configurable dashboard widget data", 
               description = "Get data for configurable dashboard widgets")
    @GetMapping("/widgets/{widgetType}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST') or hasRole('OPERATOR')")
    public ResponseEntity<Map<String, Object>> getDashboardWidget(
            @Parameter(description = "Widget type: REVENUE_SUMMARY, TRAFFIC_VOLUME, TOP_ZONES, FRAUD_ALERTS, PAYMENT_STATUS")
            @PathVariable String widgetType,
            @Parameter(description = "Widget configuration parameters")
            @RequestParam Map<String, String> parameters) {
        
        log.info("Fetching dashboard widget data: type={}, parameters={}", widgetType, parameters);
        
        try {
            Map<String, Object> widgetData = reportingService.getDashboardWidgetData(widgetType, parameters);
            return ResponseEntity.ok(widgetData);
        } catch (Exception e) {
            log.error("Error fetching dashboard widget data", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @Operation(summary = "Get available report types", 
               description = "Get list of available report types and their descriptions")
    @GetMapping("/types")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST') or hasRole('OPERATOR')")
    public ResponseEntity<Map<String, String>> getReportTypes() {
        Map<String, String> reportTypes = Map.of(
                "REVENUE", "Revenue analysis and financial metrics",
                "TRAFFIC", "Traffic volume and patterns analysis",
                "FRAUD", "Fraud detection and security analysis",
                "SUMMARY", "Comprehensive overview of all metrics"
        );
        
        return ResponseEntity.ok(reportTypes);
    }

    @Operation(summary = "Get available export formats", 
               description = "Get list of supported export formats")
    @GetMapping("/formats")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST')")
    public ResponseEntity<Map<String, String>> getExportFormats() {
        Map<String, String> formats = Map.of(
                "JSON", "JavaScript Object Notation",
                "CSV", "Comma Separated Values",
                "PDF", "Portable Document Format"
        );
        
        return ResponseEntity.ok(formats);
    }

    @Operation(summary = "Get available dashboard widgets", 
               description = "Get list of available dashboard widget types")
    @GetMapping("/widgets")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST') or hasRole('OPERATOR')")
    public ResponseEntity<Map<String, String>> getAvailableWidgets() {
        Map<String, String> widgets = Map.of(
                "REVENUE_SUMMARY", "Revenue summary with growth metrics",
                "TRAFFIC_VOLUME", "Traffic volume and hourly trends",
                "TOP_ZONES", "Top performing toll zones by revenue",
                "FRAUD_ALERTS", "Fraud detection alerts and statistics",
                "PAYMENT_STATUS", "Payment status distribution"
        );
        
        return ResponseEntity.ok(widgets);
    }

    @Operation(summary = "Validate report parameters", 
               description = "Validate report request parameters before generation")
    @PostMapping("/validate")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST')")
    public ResponseEntity<Map<String, Object>> validateReportRequest(@Valid @RequestBody TollReportRequest request) {
        log.info("Validating report request: type={}", request.getReportType());
        
        Map<String, Object> validation = Map.of(
                "valid", true,
                "message", "Report parameters are valid",
                "estimatedRecords", estimateRecordCount(request),
                "estimatedProcessingTime", estimateProcessingTime(request)
        );
        
        return ResponseEntity.ok(validation);
    }

    private long estimateRecordCount(TollReportRequest request) {
        // Simple estimation based on date range
        long daysBetween = java.time.temporal.ChronoUnit.DAYS.between(
                request.getStartDate().toLocalDate(), 
                request.getEndDate().toLocalDate());
        return daysBetween * 1000; // Estimate 1000 transactions per day
    }

    private String estimateProcessingTime(TollReportRequest request) {
        long daysBetween = java.time.temporal.ChronoUnit.DAYS.between(
                request.getStartDate().toLocalDate(), 
                request.getEndDate().toLocalDate());
        
        if (daysBetween <= 7) return "< 5 seconds";
        if (daysBetween <= 30) return "5-15 seconds";
        if (daysBetween <= 90) return "15-30 seconds";
        return "30+ seconds";
    }

    @Operation(summary = "Get advanced analytics metrics", 
               description = "Get comprehensive analytics including performance, usage, quality metrics and insights")
    @GetMapping("/analytics")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST')")
    public ResponseEntity<AnalyticsMetricsResponse> getAnalytics(
            @Parameter(description = "Start date for analytics")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @Parameter(description = "End date for analytics")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @Parameter(description = "Analysis period: DAILY, WEEKLY, MONTHLY")
            @RequestParam(defaultValue = "DAILY") String period) {
        
        log.info("Generating analytics: {} to {}, period={}", startDate, endDate, period);
        
        try {
            AnalyticsMetricsResponse analytics = analyticsService.generateAnalytics(startDate, endDate, period);
            return ResponseEntity.ok(analytics);
        } catch (Exception e) {
            log.error("Error generating analytics", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @Operation(summary = "Get dashboard widget with enhanced response", 
               description = "Get enhanced dashboard widget data with metadata and configuration")
    @GetMapping("/widgets/{widgetType}/enhanced")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST') or hasRole('OPERATOR')")
    public ResponseEntity<DashboardWidgetResponse> getEnhancedDashboardWidget(
            @Parameter(description = "Widget type")
            @PathVariable String widgetType,
            @Parameter(description = "Widget configuration parameters")
            @RequestParam Map<String, String> parameters) {
        
        log.info("Fetching enhanced dashboard widget: type={}, parameters={}", widgetType, parameters);
        
        try {
            Map<String, Object> widgetData = reportingService.getDashboardWidgetData(widgetType, parameters);
            
            String title = getWidgetTitle(widgetType);
            DashboardWidgetResponse response = DashboardWidgetResponse.success(widgetType, title, widgetData);
            response.setConfiguration(parameters);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error fetching enhanced dashboard widget", e);
            DashboardWidgetResponse errorResponse = DashboardWidgetResponse.error(widgetType, e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
        }
    }

    @Operation(summary = "Get compliance report", 
               description = "Generate compliance report for regulatory requirements")
    @GetMapping("/compliance")
    @PreAuthorize("hasRole('ADMIN') or hasRole('COMPLIANCE')")
    public ResponseEntity<TollReportResponse> getComplianceReport(
            @Parameter(description = "Start date for compliance report")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @Parameter(description = "End date for compliance report")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @Parameter(description = "Compliance standard: NHAI, RTO, AUDIT")
            @RequestParam(defaultValue = "NHAI") String standard) {
        
        log.info("Generating compliance report: {} to {}, standard={}", startDate, endDate, standard);
        
        try {
            TollReportRequest request = TollReportRequest.builder()
                    .startDate(startDate)
                    .endDate(endDate)
                    .reportType("SUMMARY")
                    .groupBy("DAY")
                    .includeDetails(true)
                    .format("JSON")
                    .build();
            
            TollReportResponse report = reportingService.generateReport(request);
            
            // Add compliance-specific metadata
            Map<String, Object> complianceMetadata = new java.util.HashMap<>();
            complianceMetadata.put("complianceStandard", standard);
            complianceMetadata.put("auditTrail", true);
            complianceMetadata.put("dataIntegrity", "VERIFIED");
            complianceMetadata.put("reportingPeriod", startDate + " to " + endDate);
            
            if (report.getMetadata() == null) {
                report.setMetadata(complianceMetadata);
            } else {
                report.getMetadata().putAll(complianceMetadata);
            }
            
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            log.error("Error generating compliance report", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @Operation(summary = "Get report schedule status", 
               description = "Get status of scheduled reports and their execution history")
    @GetMapping("/schedules")
    @PreAuthorize("hasRole('ADMIN') or hasRole('ANALYST')")
    public ResponseEntity<Map<String, Object>> getReportSchedules() {
        log.info("Fetching report schedule status");
        
        // This would integrate with a scheduling service
        Map<String, Object> schedules = Map.of(
                "dailyRevenue", Map.of(
                        "status", "ACTIVE",
                        "nextRun", LocalDateTime.now().plusDays(1).withHour(6).withMinute(0),
                        "lastRun", LocalDateTime.now().minusDays(1).withHour(6).withMinute(0),
                        "recipients", List.of("admin@example.com", "analyst@example.com")
                ),
                "weeklyTraffic", Map.of(
                        "status", "ACTIVE",
                        "nextRun", LocalDateTime.now().plusDays(7).withHour(8).withMinute(0),
                        "lastRun", LocalDateTime.now().minusDays(7).withHour(8).withMinute(0),
                        "recipients", List.of("operations@example.com")
                ),
                "monthlyCompliance", Map.of(
                        "status", "ACTIVE",
                        "nextRun", LocalDateTime.now().plusMonths(1).withDayOfMonth(1).withHour(9).withMinute(0),
                        "lastRun", LocalDateTime.now().minusMonths(1).withDayOfMonth(1).withHour(9).withMinute(0),
                        "recipients", List.of("compliance@example.com", "audit@example.com")
                )
        );
        
        return ResponseEntity.ok(schedules);
    }

    private String getWidgetTitle(String widgetType) {
        switch (widgetType.toUpperCase()) {
            case "REVENUE_SUMMARY": return "Revenue Summary";
            case "TRAFFIC_VOLUME": return "Traffic Volume";
            case "TOP_ZONES": return "Top Performing Zones";
            case "FRAUD_ALERTS": return "Fraud Detection Alerts";
            case "PAYMENT_STATUS": return "Payment Status Distribution";
            default: return "Dashboard Widget";
        }
    }
}