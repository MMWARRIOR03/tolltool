package com.example.tollTool.service;

import com.example.tollTool.entity.TollTransactionAuditLog;
import com.example.tollTool.repository.TollTransactionAuditLogRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Service for auditing toll transactions.
 * Provides comprehensive logging and tracking of all toll-related activities.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TollTransactionAuditService {

    private final TollTransactionAuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    /**
     * Logs toll calculation event.
     */
    @Async("auditExecutor")
    public void logTollCalculation(String transactionId, String vehicleId, String userId,
                                  BigDecimal amount, String tollZoneId, String routeSegmentId,
                                  Double distanceKm, Double entryLat, Double entryLon,
                                  Double exitLat, Double exitLon, LocalDateTime entryTime,
                                  LocalDateTime exitTime, Map<String, Object> pricingDetails,
                                  String sourceIp, String userAgent) {
        try {
            String correlationId = generateCorrelationId();
            
            TollTransactionAuditLog auditLog = TollTransactionAuditLog.builder()
                    .transactionId(transactionId)
                    .vehicleId(vehicleId)
                    .userId(userId)
                    .eventType("TOLL_CALCULATED")
                    .transactionStatus("PENDING")
                    .amount(amount)
                    .originalAmount(amount)
                    .tollZoneId(tollZoneId)
                    .routeSegmentId(routeSegmentId)
                    .distanceKm(distanceKm)
                    .entryLatitude(entryLat)
                    .entryLongitude(entryLon)
                    .exitLatitude(exitLat)
                    .exitLongitude(exitLon)
                    .entryTime(entryTime)
                    .exitTime(exitTime)
                    .sourceIp(sourceIp)
                    .userAgent(userAgent)
                    .pricingDetails(serializeToJson(pricingDetails))
                    .correlationId(correlationId)
                    .timestamp(LocalDateTime.now())
                    .build();

            auditLogRepository.save(auditLog);

            log.info("Toll calculation audited: transactionId={}, vehicleId={}, amount={}, correlationId={}",
                    transactionId, vehicleId, amount, correlationId);

        } catch (Exception e) {
            log.error("Failed to audit toll calculation for transaction: {}", transactionId, e);
        }
    }

    /**
     * Logs payment initiation event.
     */
    @Async("auditExecutor")
    public void logPaymentInitiation(String transactionId, String vehicleId, String userId,
                                   BigDecimal amount, String paymentMethod, String sourceIp,
                                   String userAgent, String correlationId) {
        try {
            TollTransactionAuditLog auditLog = TollTransactionAuditLog.builder()
                    .transactionId(transactionId)
                    .vehicleId(vehicleId)
                    .userId(userId)
                    .eventType("PAYMENT_INITIATED")
                    .transactionStatus("PENDING")
                    .amount(amount)
                    .paymentMethod(paymentMethod)
                    .sourceIp(sourceIp)
                    .userAgent(userAgent)
                    .correlationId(correlationId)
                    .timestamp(LocalDateTime.now())
                    .build();

            auditLogRepository.save(auditLog);

            log.info("Payment initiation audited: transactionId={}, paymentMethod={}, amount={}, correlationId={}",
                    transactionId, paymentMethod, amount, correlationId);

        } catch (Exception e) {
            log.error("Failed to audit payment initiation for transaction: {}", transactionId, e);
        }
    }

    /**
     * Logs payment completion event.
     */
    @Async("auditExecutor")
    public void logPaymentCompletion(String transactionId, String vehicleId, String userId,
                                   BigDecimal amount, String paymentMethod, String gatewayTransactionId,
                                   String sourceIp, String userAgent, String correlationId) {
        try {
            TollTransactionAuditLog auditLog = TollTransactionAuditLog.builder()
                    .transactionId(transactionId)
                    .vehicleId(vehicleId)
                    .userId(userId)
                    .eventType("PAYMENT_COMPLETED")
                    .transactionStatus("COMPLETED")
                    .amount(amount)
                    .paymentMethod(paymentMethod)
                    .paymentGatewayTransactionId(gatewayTransactionId)
                    .sourceIp(sourceIp)
                    .userAgent(userAgent)
                    .correlationId(correlationId)
                    .timestamp(LocalDateTime.now())
                    .build();

            auditLogRepository.save(auditLog);

            log.info("Payment completion audited: transactionId={}, gatewayTransactionId={}, amount={}, correlationId={}",
                    transactionId, gatewayTransactionId, amount, correlationId);

        } catch (Exception e) {
            log.error("Failed to audit payment completion for transaction: {}", transactionId, e);
        }
    }

    /**
     * Logs payment failure event.
     */
    @Async("auditExecutor")
    public void logPaymentFailure(String transactionId, String vehicleId, String userId,
                                BigDecimal amount, String paymentMethod, String errorDetails,
                                String sourceIp, String userAgent, String correlationId) {
        try {
            TollTransactionAuditLog auditLog = TollTransactionAuditLog.builder()
                    .transactionId(transactionId)
                    .vehicleId(vehicleId)
                    .userId(userId)
                    .eventType("PAYMENT_FAILED")
                    .transactionStatus("FAILED")
                    .amount(amount)
                    .paymentMethod(paymentMethod)
                    .errorDetails(errorDetails)
                    .sourceIp(sourceIp)
                    .userAgent(userAgent)
                    .correlationId(correlationId)
                    .timestamp(LocalDateTime.now())
                    .build();

            auditLogRepository.save(auditLog);

            log.warn("Payment failure audited: transactionId={}, paymentMethod={}, error={}, correlationId={}",
                    transactionId, paymentMethod, errorDetails, correlationId);

        } catch (Exception e) {
            log.error("Failed to audit payment failure for transaction: {}", transactionId, e);
        }
    }

    /**
     * Logs refund processing event.
     */
    @Async("auditExecutor")
    public void logRefundProcessing(String transactionId, String vehicleId, String userId,
                                  BigDecimal refundAmount, BigDecimal originalAmount, String reason,
                                  String sourceIp, String userAgent, String correlationId) {
        try {
            TollTransactionAuditLog auditLog = TollTransactionAuditLog.builder()
                    .transactionId(transactionId)
                    .vehicleId(vehicleId)
                    .userId(userId)
                    .eventType("REFUND_PROCESSED")
                    .transactionStatus("REFUNDED")
                    .amount(refundAmount)
                    .originalAmount(originalAmount)
                    .errorDetails(reason) // Using errorDetails field for refund reason
                    .sourceIp(sourceIp)
                    .userAgent(userAgent)
                    .correlationId(correlationId)
                    .timestamp(LocalDateTime.now())
                    .build();

            auditLogRepository.save(auditLog);

            log.info("Refund processing audited: transactionId={}, refundAmount={}, reason={}, correlationId={}",
                    transactionId, refundAmount, reason, correlationId);

        } catch (Exception e) {
            log.error("Failed to audit refund processing for transaction: {}", transactionId, e);
        }
    }

    /**
     * Logs fraud detection results for a transaction.
     */
    @Async("auditExecutor")
    public void logFraudAnalysis(String transactionId, String vehicleId, Map<String, Object> fraudAnalysisResult,
                               String correlationId) {
        try {
            // Find existing audit log to update with fraud analysis
            List<TollTransactionAuditLog> existingLogs = auditLogRepository.findByTransactionIdOrderByTimestampDesc(transactionId);
            
            if (!existingLogs.isEmpty()) {
                TollTransactionAuditLog latestLog = existingLogs.get(0);
                latestLog.setFraudAnalysisResult(serializeToJson(fraudAnalysisResult));
                auditLogRepository.save(latestLog);
            } else {
                // Create new audit log if none exists
                TollTransactionAuditLog auditLog = TollTransactionAuditLog.builder()
                        .transactionId(transactionId)
                        .vehicleId(vehicleId)
                        .eventType("FRAUD_ANALYSIS")
                        .transactionStatus("ANALYZED")
                        .fraudAnalysisResult(serializeToJson(fraudAnalysisResult))
                        .correlationId(correlationId)
                        .timestamp(LocalDateTime.now())
                        .build();

                auditLogRepository.save(auditLog);
            }

            log.info("Fraud analysis audited: transactionId={}, vehicleId={}, correlationId={}",
                    transactionId, vehicleId, correlationId);

        } catch (Exception e) {
            log.error("Failed to audit fraud analysis for transaction: {}", transactionId, e);
        }
    }

    /**
     * Gets transaction audit trail for a specific transaction.
     */
    public List<TollTransactionAuditLog> getTransactionAuditTrail(String transactionId) {
        return auditLogRepository.findByTransactionIdOrderByTimestampDesc(transactionId);
    }

    /**
     * Gets transaction statistics for a time period.
     */
    public Map<String, Object> getTransactionStatistics(LocalDateTime startTime, LocalDateTime endTime) {
        try {
            List<Object[]> eventStats = auditLogRepository.getTransactionStatisticsByEventType(startTime, endTime);
            List<Object[]> revenueStats = auditLogRepository.getRevenueStatisticsByPaymentMethod(startTime, endTime);
            List<Object[]> hourlyVolume = auditLogRepository.getHourlyTransactionVolume(startTime, endTime);
            Double avgProcessingTime = auditLogRepository.getAverageTransactionProcessingTime(startTime, endTime);

            return Map.of(
                    "eventStatistics", eventStats,
                    "revenueStatistics", revenueStats,
                    "hourlyVolume", hourlyVolume,
                    "averageProcessingTimeSeconds", avgProcessingTime != null ? avgProcessingTime : 0.0
            );
        } catch (Exception e) {
            log.error("Failed to get transaction statistics", e);
            return Map.of("error", "Failed to retrieve statistics");
        }
    }

    /**
     * Gets failed transactions for analysis.
     */
    public List<TollTransactionAuditLog> getFailedTransactions(LocalDateTime startTime, LocalDateTime endTime) {
        return auditLogRepository.findFailedTransactions(startTime, endTime);
    }

    /**
     * Gets payment failure analysis.
     */
    public List<Object[]> getPaymentFailureAnalysis(LocalDateTime startTime, LocalDateTime endTime) {
        return auditLogRepository.getPaymentFailureAnalysis(startTime, endTime);
    }

    /**
     * Finds suspicious transaction patterns.
     */
    public List<Object[]> findSuspiciousTransactionPatterns(LocalDateTime startTime, LocalDateTime endTime,
                                                           long transactionThreshold, BigDecimal amountThreshold) {
        return auditLogRepository.findSuspiciousTransactionPatterns(startTime, endTime, transactionThreshold, amountThreshold);
    }

    /**
     * Cleans up old audit logs.
     */
    public long cleanupOldAuditLogs(int daysToKeep) {
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(daysToKeep);
        long deletedCount = auditLogRepository.deleteByTimestampBefore(cutoffDate);
        
        log.info("Cleaned up {} old toll transaction audit logs older than {} days", deletedCount, daysToKeep);
        return deletedCount;
    }

    /**
     * Generates a correlation ID for tracking related events.
     */
    private String generateCorrelationId() {
        return "TOLL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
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