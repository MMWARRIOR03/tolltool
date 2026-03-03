package com.example.tollTool.service;

import com.example.tollTool.entity.AdminActionAuditLog;
import com.example.tollTool.entity.SecurityAuditLog;
import com.example.tollTool.entity.SystemEventLog;
import com.example.tollTool.entity.TollTransactionAuditLog;
import com.example.tollTool.repository.AdminActionAuditLogRepository;
import com.example.tollTool.repository.SecurityAuditLogRepository;
import com.example.tollTool.repository.SystemEventLogRepository;
import com.example.tollTool.repository.TollTransactionAuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service for log aggregation and analysis.
 * Provides comprehensive log analysis, correlation, and reporting capabilities.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LogAggregationService {

    private final TollTransactionAuditLogRepository tollTransactionAuditLogRepository;
    private final AdminActionAuditLogRepository adminActionAuditLogRepository;
    private final SecurityAuditLogRepository securityAuditLogRepository;
    private final SystemEventLogRepository systemEventLogRepository;

    /**
     * Gets comprehensive system dashboard data.
     */
    public Map<String, Object> getSystemDashboardData(LocalDateTime startTime, LocalDateTime endTime) {
        try {
            Map<String, Object> dashboard = new HashMap<>();

            // Transaction metrics
            List<Object[]> transactionStats = tollTransactionAuditLogRepository.getTransactionStatisticsByEventType(startTime, endTime);
            List<Object[]> revenueStats = tollTransactionAuditLogRepository.getRevenueStatisticsByPaymentMethod(startTime, endTime);
            
            // Security metrics
            List<SecurityAuditLog> criticalSecurityEvents = securityAuditLogRepository.findBySeverityAndTimestampAfterOrderByTimestampDesc("CRITICAL", startTime);
            List<Object[]> securityEventStats = securityAuditLogRepository.getEventStatisticsByType(startTime, endTime);
            
            // Admin activity metrics
            List<Object[]> adminActionStats = adminActionAuditLogRepository.getAdminActionStatisticsByType(startTime, endTime);
            List<AdminActionAuditLog> criticalAdminActions = adminActionAuditLogRepository.findCriticalAdminActions(startTime);
            
            // System health metrics
            List<SystemEventLog> unresolvedCriticalEvents = systemEventLogRepository.findUnresolvedCriticalEvents();
            List<Object[]> systemEventStats = systemEventLogRepository.getSystemEventStatisticsByComponent(startTime, endTime);
            List<Object[]> errorStats = systemEventLogRepository.getErrorFrequencyByComponent(startTime, endTime);

            dashboard.put("transactionStatistics", transactionStats);
            dashboard.put("revenueStatistics", revenueStats);
            dashboard.put("criticalSecurityEvents", criticalSecurityEvents);
            dashboard.put("securityEventStatistics", securityEventStats);
            dashboard.put("adminActionStatistics", adminActionStats);
            dashboard.put("criticalAdminActions", criticalAdminActions);
            dashboard.put("unresolvedCriticalEvents", unresolvedCriticalEvents);
            dashboard.put("systemEventStatistics", systemEventStats);
            dashboard.put("errorStatistics", errorStats);
            dashboard.put("generatedAt", LocalDateTime.now());

            return dashboard;

        } catch (Exception e) {
            log.error("Failed to generate system dashboard data", e);
            return Map.of("error", "Failed to generate dashboard data", "timestamp", LocalDateTime.now());
        }
    }

    /**
     * Gets correlated events for a specific correlation ID.
     */
    public Map<String, Object> getCorrelatedEvents(String correlationId) {
        try {
            Map<String, Object> correlatedEvents = new HashMap<>();

            // Find toll transaction events
            List<TollTransactionAuditLog> tollEvents = tollTransactionAuditLogRepository.findByTransactionIdOrderByTimestampDesc(correlationId);
            if (tollEvents.isEmpty()) {
                // Try to find by correlation ID in other tables
                List<AdminActionAuditLog> adminEvents = adminActionAuditLogRepository.findByCorrelationIdOrderByTimestampDesc(correlationId);
                List<SystemEventLog> systemEvents = systemEventLogRepository.findByCorrelationIdOrderByTimestampDesc(correlationId);
                
                correlatedEvents.put("adminActions", adminEvents);
                correlatedEvents.put("systemEvents", systemEvents);
            } else {
                correlatedEvents.put("tollTransactions", tollEvents);
                
                // Find related security events for the same vehicle/user
                String vehicleId = tollEvents.get(0).getVehicleId();
                String userId = tollEvents.get(0).getUserId();
                
                if (vehicleId != null) {
                    List<SecurityAuditLog> securityEvents = securityAuditLogRepository.findByResourcePatternAndTimestampAfter(
                            "/api/gps/*", tollEvents.get(tollEvents.size() - 1).getTimestamp());
                    correlatedEvents.put("securityEvents", securityEvents);
                }
            }

            correlatedEvents.put("correlationId", correlationId);
            correlatedEvents.put("retrievedAt", LocalDateTime.now());

            return correlatedEvents;

        } catch (Exception e) {
            log.error("Failed to get correlated events for correlation ID: {}", correlationId, e);
            return Map.of("error", "Failed to retrieve correlated events", "correlationId", correlationId);
        }
    }

    /**
     * Analyzes suspicious activity patterns across all log types.
     */
    public Map<String, Object> analyzeSuspiciousActivityPatterns(LocalDateTime startTime, LocalDateTime endTime) {
        try {
            Map<String, Object> analysis = new HashMap<>();

            // Suspicious transaction patterns
            List<Object[]> suspiciousTransactions = tollTransactionAuditLogRepository.findSuspiciousTransactionPatterns(
                    startTime, endTime, 50, new java.math.BigDecimal("1000"));

            // Suspicious admin activity patterns
            List<Object[]> suspiciousAdminActivity = adminActionAuditLogRepository.findSuspiciousAdminActivityPatterns(
                    startTime, endTime, 20);

            // Suspicious security patterns
            List<Object[]> suspiciousSecurityActivity = securityAuditLogRepository.findSuspiciousActivityPatterns(
                    startTime, 5);

            // High processing time events
            List<SystemEventLog> highProcessingTimeEvents = systemEventLogRepository.findHighProcessingTimeEvents(
                    5000L, LocalDateTime.now().minusHours(24));

            analysis.put("suspiciousTransactions", suspiciousTransactions);
            analysis.put("suspiciousAdminActivity", suspiciousAdminActivity);
            analysis.put("suspiciousSecurityActivity", suspiciousSecurityActivity);
            analysis.put("highProcessingTimeEvents", highProcessingTimeEvents);
            analysis.put("analysisTime", LocalDateTime.now());
            analysis.put("timeRange", Map.of("start", startTime, "end", endTime));

            return analysis;

        } catch (Exception e) {
            log.error("Failed to analyze suspicious activity patterns", e);
            return Map.of("error", "Failed to analyze suspicious patterns", "timestamp", LocalDateTime.now());
        }
    }

    /**
     * Gets comprehensive audit trail for a specific entity.
     */
    public Map<String, Object> getEntityAuditTrail(String entityType, String entityId, LocalDateTime startTime, LocalDateTime endTime) {
        try {
            Map<String, Object> auditTrail = new HashMap<>();

            switch (entityType.toUpperCase()) {
                case "VEHICLE" -> {
                    List<TollTransactionAuditLog> tollEvents = tollTransactionAuditLogRepository.findByVehicleIdAndTimestampBetweenOrderByTimestampDesc(
                            entityId, startTime, endTime);
                    List<AdminActionAuditLog> adminEvents = adminActionAuditLogRepository.findByResourceTypeAndResourceIdOrderByTimestampDesc(
                            "VEHICLE", entityId);
                    
                    auditTrail.put("tollTransactions", tollEvents);
                    auditTrail.put("adminActions", adminEvents);
                }
                case "USER" -> {
                    List<TollTransactionAuditLog> tollEvents = tollTransactionAuditLogRepository.findByUserIdAndTimestampBetweenOrderByTimestampDesc(
                            entityId, startTime, endTime);
                    List<AdminActionAuditLog> adminEvents = adminActionAuditLogRepository.findByResourceTypeAndResourceIdOrderByTimestampDesc(
                            "USER", entityId);
                    List<SecurityAuditLog> securityEvents = securityAuditLogRepository.findByUserIdAndTimestampAfterOrderByTimestampDesc(
                            entityId, startTime);
                    
                    auditTrail.put("tollTransactions", tollEvents);
                    auditTrail.put("adminActions", adminEvents);
                    auditTrail.put("securityEvents", securityEvents);
                }
                case "ADMIN" -> {
                    List<AdminActionAuditLog> adminEvents = adminActionAuditLogRepository.findByAdminUserIdAndTimestampBetweenOrderByTimestampDesc(
                            entityId, startTime, endTime);
                    List<SecurityAuditLog> securityEvents = securityAuditLogRepository.findByUserIdAndTimestampAfterOrderByTimestampDesc(
                            entityId, startTime);
                    
                    auditTrail.put("adminActions", adminEvents);
                    auditTrail.put("securityEvents", securityEvents);
                }
                default -> {
                    auditTrail.put("error", "Unsupported entity type: " + entityType);
                }
            }

            auditTrail.put("entityType", entityType);
            auditTrail.put("entityId", entityId);
            auditTrail.put("timeRange", Map.of("start", startTime, "end", endTime));
            auditTrail.put("retrievedAt", LocalDateTime.now());

            return auditTrail;

        } catch (Exception e) {
            log.error("Failed to get audit trail for entity: {}:{}", entityType, entityId, e);
            return Map.of("error", "Failed to retrieve audit trail", "entityType", entityType, "entityId", entityId);
        }
    }

    /**
     * Gets system performance trends.
     */
    public Map<String, Object> getSystemPerformanceTrends(LocalDateTime startTime, LocalDateTime endTime) {
        try {
            Map<String, Object> trends = new HashMap<>();

            // Transaction performance trends
            Double avgTransactionProcessingTime = tollTransactionAuditLogRepository.getAverageTransactionProcessingTime(startTime, endTime);
            List<Object[]> hourlyTransactionVolume = tollTransactionAuditLogRepository.getHourlyTransactionVolume(startTime, endTime);

            // System performance trends
            List<Object[]> performanceMetrics = systemEventLogRepository.getPerformanceMetricsByComponent(startTime, endTime);
            List<Object[]> healthTrends = systemEventLogRepository.getSystemHealthTrends(startTime, endTime);
            List<Object[]> hourlySystemEvents = systemEventLogRepository.getHourlySystemEventCounts(startTime, endTime);

            // Admin activity trends
            List<Object[]> hourlyAdminActivity = adminActionAuditLogRepository.getHourlyAdminActivity(startTime, endTime);

            // Security event trends
            List<Object[]> hourlySecurityEvents = securityAuditLogRepository.getHourlyEventCounts(startTime, endTime);

            trends.put("averageTransactionProcessingTime", avgTransactionProcessingTime);
            trends.put("hourlyTransactionVolume", hourlyTransactionVolume);
            trends.put("performanceMetrics", performanceMetrics);
            trends.put("healthTrends", healthTrends);
            trends.put("hourlySystemEvents", hourlySystemEvents);
            trends.put("hourlyAdminActivity", hourlyAdminActivity);
            trends.put("hourlySecurityEvents", hourlySecurityEvents);
            trends.put("timeRange", Map.of("start", startTime, "end", endTime));
            trends.put("generatedAt", LocalDateTime.now());

            return trends;

        } catch (Exception e) {
            log.error("Failed to get system performance trends", e);
            return Map.of("error", "Failed to retrieve performance trends", "timestamp", LocalDateTime.now());
        }
    }

    /**
     * Gets compliance report data.
     */
    public Map<String, Object> getComplianceReportData(LocalDateTime startTime, LocalDateTime endTime) {
        try {
            Map<String, Object> complianceData = new HashMap<>();

            // Transaction compliance data
            List<Object[]> transactionStats = tollTransactionAuditLogRepository.getTransactionStatisticsByEventType(startTime, endTime);
            List<TollTransactionAuditLog> failedTransactions = tollTransactionAuditLogRepository.findFailedTransactions(startTime, endTime);

            // Admin action compliance data
            List<Object[]> adminActionStats = adminActionAuditLogRepository.getAdminActionStatisticsByType(startTime, endTime);
            List<AdminActionAuditLog> criticalAdminActions = adminActionAuditLogRepository.findCriticalAdminActions(startTime);

            // Security compliance data
            List<Object[]> securityEventStats = securityAuditLogRepository.getEventStatisticsByType(startTime, endTime);
            List<SecurityAuditLog> criticalSecurityEvents = securityAuditLogRepository.findBySeverityAndTimestampAfterOrderByTimestampDesc("CRITICAL", startTime);

            // System compliance data
            List<SystemEventLog> unresolvedCriticalEvents = systemEventLogRepository.findUnresolvedCriticalEvents();
            List<Object[]> resolutionTimeStats = systemEventLogRepository.getResolutionTimeStatistics(startTime, endTime);

            complianceData.put("transactionStatistics", transactionStats);
            complianceData.put("failedTransactions", failedTransactions.size());
            complianceData.put("adminActionStatistics", adminActionStats);
            complianceData.put("criticalAdminActions", criticalAdminActions.size());
            complianceData.put("securityEventStatistics", securityEventStats);
            complianceData.put("criticalSecurityEvents", criticalSecurityEvents.size());
            complianceData.put("unresolvedCriticalEvents", unresolvedCriticalEvents.size());
            complianceData.put("resolutionTimeStatistics", resolutionTimeStats);
            complianceData.put("reportPeriod", Map.of("start", startTime, "end", endTime));
            complianceData.put("generatedAt", LocalDateTime.now());

            return complianceData;

        } catch (Exception e) {
            log.error("Failed to generate compliance report data", e);
            return Map.of("error", "Failed to generate compliance report", "timestamp", LocalDateTime.now());
        }
    }

    /**
     * Scheduled task to clean up old logs.
     */
    @Scheduled(cron = "0 0 2 * * ?") // Run daily at 2 AM
    public void cleanupOldLogs() {
        try {
            int retentionDays = 90; // Configurable retention period

            long deletedTollLogs = tollTransactionAuditLogRepository.deleteByTimestampBefore(
                    LocalDateTime.now().minusDays(retentionDays));
            long deletedAdminLogs = adminActionAuditLogRepository.deleteByTimestampBefore(
                    LocalDateTime.now().minusDays(retentionDays));
            long deletedSecurityLogs = securityAuditLogRepository.deleteByTimestampBefore(
                    LocalDateTime.now().minusDays(retentionDays));
            long deletedSystemLogs = systemEventLogRepository.deleteByTimestampBefore(
                    LocalDateTime.now().minusDays(retentionDays));

            log.info("Log cleanup completed: {} toll logs, {} admin logs, {} security logs, {} system logs deleted",
                    deletedTollLogs, deletedAdminLogs, deletedSecurityLogs, deletedSystemLogs);

        } catch (Exception e) {
            log.error("Failed to cleanup old logs", e);
        }
    }

    /**
     * Generates log summary statistics.
     */
    public Map<String, Object> getLogSummaryStatistics(LocalDateTime startTime, LocalDateTime endTime) {
        try {
            Map<String, Object> summary = new HashMap<>();

            // Count logs by type
            long tollLogCount = tollTransactionAuditLogRepository.count();
            long adminLogCount = adminActionAuditLogRepository.count();
            long securityLogCount = securityAuditLogRepository.count();
            long systemLogCount = systemEventLogRepository.count();

            // Get recent activity counts (simplified approach)
            long recentTollLogs = tollTransactionAuditLogRepository.findByEventTypeAndTimestampBetweenOrderByTimestampDesc(
                    "TOLL_CALCULATED", startTime, endTime).size();
            long recentAdminActions = adminActionAuditLogRepository.findByActionTypeAndTimestampBetweenOrderByTimestampDesc(
                    "CREATE", startTime, endTime).size(); // Using CREATE as example
            long recentSecurityEvents = securityAuditLogRepository.findByEventTypeAndTimestampAfterOrderByTimestampDesc(
                    "AUTH_FAILURE", startTime).size(); // Using AUTH_FAILURE as example
            long recentSystemEvents = systemEventLogRepository.findByEventTypeAndTimestampBetweenOrderByTimestampDesc(
                    "INFO", startTime, endTime).size(); // Using INFO as example

            summary.put("totalCounts", Map.of(
                    "tollLogs", tollLogCount,
                    "adminLogs", adminLogCount,
                    "securityLogs", securityLogCount,
                    "systemLogs", systemLogCount
            ));

            summary.put("recentActivity", Map.of(
                    "tollLogs", recentTollLogs,
                    "adminActions", recentAdminActions,
                    "securityEvents", recentSecurityEvents,
                    "systemEvents", recentSystemEvents
            ));

            summary.put("timeRange", Map.of("start", startTime, "end", endTime));
            summary.put("generatedAt", LocalDateTime.now());

            return summary;

        } catch (Exception e) {
            log.error("Failed to generate log summary statistics", e);
            return Map.of("error", "Failed to generate summary statistics", "timestamp", LocalDateTime.now());
        }
    }
}