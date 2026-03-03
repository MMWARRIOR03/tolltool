package com.example.tollTool.controller;

import com.example.tollTool.entity.AdminActionAuditLog;
import com.example.tollTool.entity.SecurityAuditLog;
import com.example.tollTool.entity.SystemEventLog;
import com.example.tollTool.entity.TollTransactionAuditLog;
import com.example.tollTool.service.AdminActionAuditService;
import com.example.tollTool.service.LogAggregationService;
import com.example.tollTool.service.SecurityAuditService;
import com.example.tollTool.service.SystemEventLogService;
import com.example.tollTool.service.TollTransactionAuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Controller for audit logging and analytics.
 * Provides endpoints for accessing audit logs, analytics, and compliance reports.
 */
@RestController
@RequestMapping("/api/audit")
@RequiredArgsConstructor
@Slf4j
public class AuditLoggingController {

    private final TollTransactionAuditService tollTransactionAuditService;
    private final AdminActionAuditService adminActionAuditService;
    private final SecurityAuditService securityAuditService;
    private final SystemEventLogService systemEventLogService;
    private final LogAggregationService logAggregationService;

    /**
     * Gets system dashboard data with comprehensive metrics.
     */
    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getSystemDashboard(
            @RequestParam(defaultValue = "24") int hours) {
        
        LocalDateTime endTime = LocalDateTime.now();
        LocalDateTime startTime = endTime.minusHours(hours);
        
        Map<String, Object> dashboardData = logAggregationService.getSystemDashboardData(startTime, endTime);
        return ResponseEntity.ok(dashboardData);
    }

    /**
     * Gets toll transaction audit trail for a specific transaction.
     */
    @GetMapping("/transactions/{transactionId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<TollTransactionAuditLog>> getTransactionAuditTrail(
            @PathVariable String transactionId) {
        
        List<TollTransactionAuditLog> auditTrail = tollTransactionAuditService.getTransactionAuditTrail(transactionId);
        return ResponseEntity.ok(auditTrail);
    }

    /**
     * Gets transaction statistics for a time period.
     */
    @GetMapping("/transactions/statistics")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getTransactionStatistics(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        Map<String, Object> statistics = tollTransactionAuditService.getTransactionStatistics(startTime, endTime);
        return ResponseEntity.ok(statistics);
    }

    /**
     * Gets failed transactions for analysis.
     */
    @GetMapping("/transactions/failures")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<TollTransactionAuditLog>> getFailedTransactions(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        List<TollTransactionAuditLog> failedTransactions = tollTransactionAuditService.getFailedTransactions(startTime, endTime);
        return ResponseEntity.ok(failedTransactions);
    }

    /**
     * Gets payment failure analysis.
     */
    @GetMapping("/transactions/payment-failures")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Object[]>> getPaymentFailureAnalysis(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        List<Object[]> analysis = tollTransactionAuditService.getPaymentFailureAnalysis(startTime, endTime);
        return ResponseEntity.ok(analysis);
    }

    /**
     * Gets admin action audit trail for a specific admin user.
     */
    @GetMapping("/admin-actions/{adminUserId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminActionAuditLog>> getAdminActionAuditTrail(
            @PathVariable String adminUserId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        List<AdminActionAuditLog> auditTrail = adminActionAuditService.getAdminActionAuditTrail(adminUserId, startTime, endTime);
        return ResponseEntity.ok(auditTrail);
    }

    /**
     * Gets admin action statistics.
     */
    @GetMapping("/admin-actions/statistics")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getAdminActionStatistics(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        Map<String, Object> statistics = adminActionAuditService.getAdminActionStatistics(startTime, endTime);
        return ResponseEntity.ok(statistics);
    }

    /**
     * Gets critical admin actions requiring attention.
     */
    @GetMapping("/admin-actions/critical")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminActionAuditLog>> getCriticalAdminActions(
            @RequestParam(defaultValue = "24") int hours) {
        
        List<AdminActionAuditLog> criticalActions = adminActionAuditService.getCriticalAdminActions(hours);
        return ResponseEntity.ok(criticalActions);
    }

    /**
     * Gets recent security events for a specific IP.
     */
    @GetMapping("/security/events/ip/{sourceIp}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<SecurityAuditLog>> getRecentEventsForIp(
            @PathVariable String sourceIp,
            @RequestParam(defaultValue = "24") int hours) {
        
        List<SecurityAuditLog> events = securityAuditService.getRecentEventsForIp(sourceIp, hours);
        return ResponseEntity.ok(events);
    }

    /**
     * Gets recent security events by type.
     */
    @GetMapping("/security/events/type/{eventType}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<SecurityAuditLog>> getRecentEventsByType(
            @PathVariable String eventType,
            @RequestParam(defaultValue = "24") int hours) {
        
        List<SecurityAuditLog> events = securityAuditService.getRecentEventsByType(eventType, hours);
        return ResponseEntity.ok(events);
    }

    /**
     * Gets security event statistics.
     */
    @GetMapping("/security/statistics")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Long>> getSecurityEventStatistics() {
        Map<String, Long> statistics = securityAuditService.getSecurityEventStatistics();
        return ResponseEntity.ok(statistics);
    }

    /**
     * Gets system event statistics.
     */
    @GetMapping("/system/statistics")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getSystemEventStatistics(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        Map<String, Object> statistics = systemEventLogService.getSystemEventStatistics(startTime, endTime);
        return ResponseEntity.ok(statistics);
    }

    /**
     * Gets unresolved critical system events.
     */
    @GetMapping("/system/critical-events")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<SystemEventLog>> getUnresolvedCriticalEvents() {
        List<SystemEventLog> events = systemEventLogService.getUnresolvedCriticalEvents();
        return ResponseEntity.ok(events);
    }

    /**
     * Marks a system event as resolved.
     */
    @PutMapping("/system/events/{eventId}/resolve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> markEventAsResolved(
            @PathVariable Long eventId,
            @RequestParam String resolvedBy,
            @RequestParam String resolutionNotes) {
        
        systemEventLogService.markEventAsResolved(eventId, resolvedBy, resolutionNotes);
        return ResponseEntity.ok().build();
    }

    /**
     * Gets correlated events for a specific correlation ID.
     */
    @GetMapping("/correlations/{correlationId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getCorrelatedEvents(@PathVariable String correlationId) {
        Map<String, Object> correlatedEvents = logAggregationService.getCorrelatedEvents(correlationId);
        return ResponseEntity.ok(correlatedEvents);
    }

    /**
     * Analyzes suspicious activity patterns.
     */
    @GetMapping("/analysis/suspicious-patterns")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> analyzeSuspiciousActivityPatterns(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        Map<String, Object> analysis = logAggregationService.analyzeSuspiciousActivityPatterns(startTime, endTime);
        return ResponseEntity.ok(analysis);
    }

    /**
     * Gets comprehensive audit trail for a specific entity.
     */
    @GetMapping("/entities/{entityType}/{entityId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getEntityAuditTrail(
            @PathVariable String entityType,
            @PathVariable String entityId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        Map<String, Object> auditTrail = logAggregationService.getEntityAuditTrail(entityType, entityId, startTime, endTime);
        return ResponseEntity.ok(auditTrail);
    }

    /**
     * Gets system performance trends.
     */
    @GetMapping("/analysis/performance-trends")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getSystemPerformanceTrends(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        Map<String, Object> trends = logAggregationService.getSystemPerformanceTrends(startTime, endTime);
        return ResponseEntity.ok(trends);
    }

    /**
     * Gets compliance report data.
     */
    @GetMapping("/compliance/report")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getComplianceReportData(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        
        Map<String, Object> complianceData = logAggregationService.getComplianceReportData(startTime, endTime);
        return ResponseEntity.ok(complianceData);
    }

    /**
     * Gets log summary statistics.
     */
    @GetMapping("/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getLogSummaryStatistics(
            @RequestParam(defaultValue = "24") int hours) {
        
        LocalDateTime endTime = LocalDateTime.now();
        LocalDateTime startTime = endTime.minusHours(hours);
        
        Map<String, Object> summary = logAggregationService.getLogSummaryStatistics(startTime, endTime);
        return ResponseEntity.ok(summary);
    }

    /**
     * Finds suspicious transaction patterns.
     */
    @GetMapping("/analysis/suspicious-transactions")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Object[]>> findSuspiciousTransactionPatterns(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime,
            @RequestParam(defaultValue = "50") long transactionThreshold,
            @RequestParam(defaultValue = "1000") BigDecimal amountThreshold) {
        
        List<Object[]> patterns = tollTransactionAuditService.findSuspiciousTransactionPatterns(
                startTime, endTime, transactionThreshold, amountThreshold);
        return ResponseEntity.ok(patterns);
    }

    /**
     * Finds suspicious admin activity patterns.
     */
    @GetMapping("/analysis/suspicious-admin-activity")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Object[]>> findSuspiciousAdminActivityPatterns(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime,
            @RequestParam(defaultValue = "20") long threshold) {
        
        List<Object[]> patterns = adminActionAuditService.findSuspiciousAdminActivityPatterns(startTime, endTime, threshold);
        return ResponseEntity.ok(patterns);
    }

    /**
     * Gets recent actions on a specific resource.
     */
    @GetMapping("/resources/{resourceType}/{resourceId}/actions")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminActionAuditLog>> getRecentActionsOnResource(
            @PathVariable String resourceType,
            @PathVariable String resourceId,
            @RequestParam(defaultValue = "168") int hours) { // Default 7 days
        
        List<AdminActionAuditLog> actions = adminActionAuditService.getRecentActionsOnResource(resourceType, resourceId, hours);
        return ResponseEntity.ok(actions);
    }

    /**
     * Gets events with high processing time.
     */
    @GetMapping("/system/high-processing-time")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<SystemEventLog>> getHighProcessingTimeEvents(
            @RequestParam(defaultValue = "5000") long thresholdMs,
            @RequestParam(defaultValue = "24") int hours) {
        
        List<SystemEventLog> events = systemEventLogService.getHighProcessingTimeEvents(thresholdMs, hours);
        return ResponseEntity.ok(events);
    }

    /**
     * Gets events by trace ID for distributed tracing.
     */
    @GetMapping("/system/trace/{traceId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<SystemEventLog>> getEventsByTraceId(@PathVariable String traceId) {
        List<SystemEventLog> events = systemEventLogService.getEventsByTraceId(traceId);
        return ResponseEntity.ok(events);
    }
}