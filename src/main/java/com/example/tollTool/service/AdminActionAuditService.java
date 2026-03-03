package com.example.tollTool.service;

import com.example.tollTool.entity.AdminActionAuditLog;
import com.example.tollTool.repository.AdminActionAuditLogRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Service for auditing administrative actions.
 * Provides comprehensive logging and tracking of all admin activities.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminActionAuditService {

    private final AdminActionAuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    /**
     * Logs an administrative action.
     */
    @Async("auditExecutor")
    public void logAdminAction(String adminUserId, String adminUserName, String adminRole,
                              String actionType, String resourceType, String resourceId,
                              String resourceDescription, String actionDescription,
                              Map<String, Object> previousValues, Map<String, Object> newValues,
                              String sourceIp, String userAgent, String sessionId,
                              String justification) {
        try {
            String correlationId = generateCorrelationId();
            
            AdminActionAuditLog auditLog = AdminActionAuditLog.builder()
                    .adminUserId(adminUserId)
                    .adminUserName(adminUserName)
                    .adminRole(adminRole)
                    .actionType(actionType)
                    .resourceType(resourceType)
                    .resourceId(resourceId)
                    .resourceDescription(resourceDescription)
                    .actionDescription(actionDescription)
                    .previousValues(serializeToJson(previousValues))
                    .newValues(serializeToJson(newValues))
                    .sourceIp(sourceIp)
                    .userAgent(userAgent)
                    .sessionId(sessionId)
                    .justification(justification)
                    .correlationId(correlationId)
                    .isSuccessful(true)
                    .timestamp(LocalDateTime.now())
                    .build();

            auditLogRepository.save(auditLog);

            log.info("Admin action audited: admin={}, action={}, resource={}:{}, correlationId={}",
                    adminUserId, actionType, resourceType, resourceId, correlationId);

        } catch (Exception e) {
            log.error("Failed to audit admin action: admin={}, action={}, resource={}:{}",
                    adminUserId, actionType, resourceType, resourceId, e);
        }
    }

    /**
     * Logs a failed administrative action.
     */
    @Async("auditExecutor")
    public void logFailedAdminAction(String adminUserId, String adminUserName, String adminRole,
                                   String actionType, String resourceType, String resourceId,
                                   String actionDescription, String errorMessage,
                                   String sourceIp, String userAgent, String sessionId) {
        try {
            String correlationId = generateCorrelationId();
            
            AdminActionAuditLog auditLog = AdminActionAuditLog.builder()
                    .adminUserId(adminUserId)
                    .adminUserName(adminUserName)
                    .adminRole(adminRole)
                    .actionType(actionType)
                    .resourceType(resourceType)
                    .resourceId(resourceId)
                    .actionDescription(actionDescription)
                    .sourceIp(sourceIp)
                    .userAgent(userAgent)
                    .sessionId(sessionId)
                    .correlationId(correlationId)
                    .isSuccessful(false)
                    .errorMessage(errorMessage)
                    .timestamp(LocalDateTime.now())
                    .build();

            auditLogRepository.save(auditLog);

            log.warn("Failed admin action audited: admin={}, action={}, resource={}:{}, error={}, correlationId={}",
                    adminUserId, actionType, resourceType, resourceId, errorMessage, correlationId);

        } catch (Exception e) {
            log.error("Failed to audit failed admin action: admin={}, action={}, resource={}:{}",
                    adminUserId, actionType, resourceType, resourceId, e);
        }
    }

    /**
     * Logs vehicle management actions.
     */
    @Async("auditExecutor")
    public void logVehicleManagementAction(String adminUserId, String adminUserName, String actionType,
                                         String vehicleId, String registrationNumber,
                                         Map<String, Object> previousValues, Map<String, Object> newValues,
                                         String sourceIp, String userAgent, String justification) {
        String resourceDescription = String.format("Vehicle %s (%s)", vehicleId, registrationNumber);
        String actionDescription = String.format("%s vehicle %s", actionType, registrationNumber);
        
        logAdminAction(adminUserId, adminUserName, "ADMIN", actionType, "VEHICLE", vehicleId,
                      resourceDescription, actionDescription, previousValues, newValues,
                      sourceIp, userAgent, null, justification);
    }

    /**
     * Logs user management actions.
     */
    @Async("auditExecutor")
    public void logUserManagementAction(String adminUserId, String adminUserName, String actionType,
                                      String targetUserId, String targetUserName,
                                      Map<String, Object> previousValues, Map<String, Object> newValues,
                                      String sourceIp, String userAgent, String justification) {
        String resourceDescription = String.format("User %s (%s)", targetUserId, targetUserName);
        String actionDescription = String.format("%s user %s", actionType, targetUserName);
        
        logAdminAction(adminUserId, adminUserName, "ADMIN", actionType, "USER", targetUserId,
                      resourceDescription, actionDescription, previousValues, newValues,
                      sourceIp, userAgent, null, justification);
    }

    /**
     * Logs toll zone management actions.
     */
    @Async("auditExecutor")
    public void logTollZoneManagementAction(String adminUserId, String adminUserName, String actionType,
                                          String tollZoneId, String tollZoneName,
                                          Map<String, Object> previousValues, Map<String, Object> newValues,
                                          String sourceIp, String userAgent, String justification) {
        String resourceDescription = String.format("Toll Zone %s (%s)", tollZoneId, tollZoneName);
        String actionDescription = String.format("%s toll zone %s", actionType, tollZoneName);
        
        logAdminAction(adminUserId, adminUserName, "ADMIN", actionType, "TOLL_ZONE", tollZoneId,
                      resourceDescription, actionDescription, previousValues, newValues,
                      sourceIp, userAgent, null, justification);
    }

    /**
     * Logs pricing rule management actions.
     */
    @Async("auditExecutor")
    public void logPricingRuleManagementAction(String adminUserId, String adminUserName, String actionType,
                                             String ruleId, String ruleName,
                                             Map<String, Object> previousValues, Map<String, Object> newValues,
                                             String sourceIp, String userAgent, String justification) {
        String resourceDescription = String.format("Pricing Rule %s (%s)", ruleId, ruleName);
        String actionDescription = String.format("%s pricing rule %s", actionType, ruleName);
        
        logAdminAction(adminUserId, adminUserName, "ADMIN", actionType, "PRICING_RULE", ruleId,
                      resourceDescription, actionDescription, previousValues, newValues,
                      sourceIp, userAgent, null, justification);
    }

    /**
     * Logs dispute management actions.
     */
    @Async("auditExecutor")
    public void logDisputeManagementAction(String adminUserId, String adminUserName, String actionType,
                                         String disputeId, String disputeType,
                                         Map<String, Object> previousValues, Map<String, Object> newValues,
                                         String sourceIp, String userAgent, String justification) {
        String resourceDescription = String.format("Dispute %s (%s)", disputeId, disputeType);
        String actionDescription = String.format("%s dispute %s", actionType, disputeId);
        
        logAdminAction(adminUserId, adminUserName, "ADMIN", actionType, "DISPUTE", disputeId,
                      resourceDescription, actionDescription, previousValues, newValues,
                      sourceIp, userAgent, null, justification);
    }

    /**
     * Logs fraud alert management actions.
     */
    @Async("auditExecutor")
    public void logFraudAlertManagementAction(String adminUserId, String adminUserName, String actionType,
                                            String alertId, String fraudType,
                                            Map<String, Object> previousValues, Map<String, Object> newValues,
                                            String sourceIp, String userAgent, String justification) {
        String resourceDescription = String.format("Fraud Alert %s (%s)", alertId, fraudType);
        String actionDescription = String.format("%s fraud alert %s", actionType, alertId);
        
        logAdminAction(adminUserId, adminUserName, "ADMIN", actionType, "FRAUD_ALERT", alertId,
                      resourceDescription, actionDescription, previousValues, newValues,
                      sourceIp, userAgent, null, justification);
    }

    /**
     * Logs system configuration changes.
     */
    @Async("auditExecutor")
    public void logSystemConfigurationChange(String adminUserId, String adminUserName, String configKey,
                                           Object previousValue, Object newValue,
                                           String sourceIp, String userAgent, String justification) {
        Map<String, Object> previousValues = previousValue != null ? Map.of(configKey, previousValue) : null;
        Map<String, Object> newValues = newValue != null ? Map.of(configKey, newValue) : null;
        
        String resourceDescription = String.format("System Configuration: %s", configKey);
        String actionDescription = String.format("Updated system configuration %s", configKey);
        
        logAdminAction(adminUserId, adminUserName, "ADMIN", "UPDATE", "SYSTEM_CONFIG", configKey,
                      resourceDescription, actionDescription, previousValues, newValues,
                      sourceIp, userAgent, null, justification);
    }

    /**
     * Logs data export actions.
     */
    @Async("auditExecutor")
    public void logDataExportAction(String adminUserId, String adminUserName, String exportType,
                                  String dataRange, int recordCount,
                                  String sourceIp, String userAgent, String justification) {
        Map<String, Object> exportDetails = Map.of(
                "exportType", exportType,
                "dataRange", dataRange,
                "recordCount", recordCount,
                "exportTime", LocalDateTime.now().toString()
        );
        
        String resourceDescription = String.format("Data Export: %s (%d records)", exportType, recordCount);
        String actionDescription = String.format("Exported %s data (%d records)", exportType, recordCount);
        
        logAdminAction(adminUserId, adminUserName, "ADMIN", "EXPORT", "DATA", exportType,
                      resourceDescription, actionDescription, null, exportDetails,
                      sourceIp, userAgent, null, justification);
    }

    /**
     * Gets admin action audit trail for a specific admin user.
     */
    public List<AdminActionAuditLog> getAdminActionAuditTrail(String adminUserId, LocalDateTime startTime, LocalDateTime endTime) {
        return auditLogRepository.findByAdminUserIdAndTimestampBetweenOrderByTimestampDesc(adminUserId, startTime, endTime);
    }

    /**
     * Gets admin action statistics.
     */
    public Map<String, Object> getAdminActionStatistics(LocalDateTime startTime, LocalDateTime endTime) {
        try {
            List<Object[]> userStats = auditLogRepository.getAdminActionStatisticsByUser(startTime, endTime);
            List<Object[]> actionStats = auditLogRepository.getAdminActionStatisticsByType(startTime, endTime);
            List<Object[]> resourceStats = auditLogRepository.getAdminActionStatisticsByResourceType(startTime, endTime);
            List<Object[]> hourlyActivity = auditLogRepository.getHourlyAdminActivity(startTime, endTime);
            List<Object[]> failureRates = auditLogRepository.getFailureRateByAdminUser(startTime, endTime);

            return Map.of(
                    "userStatistics", userStats,
                    "actionStatistics", actionStats,
                    "resourceStatistics", resourceStats,
                    "hourlyActivity", hourlyActivity,
                    "failureRates", failureRates
            );
        } catch (Exception e) {
            log.error("Failed to get admin action statistics", e);
            return Map.of("error", "Failed to retrieve statistics");
        }
    }

    /**
     * Gets critical admin actions requiring attention.
     */
    public List<AdminActionAuditLog> getCriticalAdminActions(int hours) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        return auditLogRepository.findCriticalAdminActions(since);
    }

    /**
     * Finds suspicious admin activity patterns.
     */
    public List<Object[]> findSuspiciousAdminActivityPatterns(LocalDateTime startTime, LocalDateTime endTime, long threshold) {
        return auditLogRepository.findSuspiciousAdminActivityPatterns(startTime, endTime, threshold);
    }

    /**
     * Gets recent actions on a specific resource.
     */
    public List<AdminActionAuditLog> getRecentActionsOnResource(String resourceType, String resourceId, int hours) {
        LocalDateTime since = LocalDateTime.now().minusHours(hours);
        return auditLogRepository.findRecentActionsOnResource(resourceType, resourceId, since);
    }

    /**
     * Cleans up old audit logs.
     */
    public long cleanupOldAuditLogs(int daysToKeep) {
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(daysToKeep);
        long deletedCount = auditLogRepository.deleteByTimestampBefore(cutoffDate);
        
        log.info("Cleaned up {} old admin action audit logs older than {} days", deletedCount, daysToKeep);
        return deletedCount;
    }

    /**
     * Generates a correlation ID for tracking related actions.
     */
    private String generateCorrelationId() {
        return "ADMIN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /**
     * Serializes object to JSON string.
     */
    private String serializeToJson(Object object) {
        if (object == null) return null;
        
        try {
            return objectMapper.writeValueAsString(object);
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize object to JSON: {}", e.getMessage());
            return object.toString();
        }
    }
}