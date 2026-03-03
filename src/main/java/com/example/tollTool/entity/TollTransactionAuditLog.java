package com.example.tollTool.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Entity for storing toll transaction audit logs.
 * Provides comprehensive audit trail for all toll-related transactions.
 */
@Entity
@Table(name = "toll_transaction_audit_logs", indexes = {
    @Index(name = "idx_toll_audit_timestamp", columnList = "timestamp"),
    @Index(name = "idx_toll_audit_vehicle_id", columnList = "vehicleId"),
    @Index(name = "idx_toll_audit_transaction_id", columnList = "transactionId"),
    @Index(name = "idx_toll_audit_event_type", columnList = "eventType"),
    @Index(name = "idx_toll_audit_status", columnList = "transactionStatus")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TollTransactionAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String transactionId;

    @Column(nullable = false, length = 50)
    private String vehicleId;

    @Column(length = 100)
    private String userId;

    @Column(nullable = false, length = 50)
    private String eventType; // TOLL_CALCULATED, PAYMENT_INITIATED, PAYMENT_COMPLETED, PAYMENT_FAILED, REFUND_PROCESSED

    @Column(nullable = false, length = 50)
    private String transactionStatus; // PENDING, COMPLETED, FAILED, REFUNDED, DISPUTED

    @Column(precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(precision = 10, scale = 2)
    private BigDecimal originalAmount;

    @Column(length = 50)
    private String paymentMethod; // UPI, CREDIT_CARD, FASTAG

    @Column(length = 100)
    private String paymentGatewayTransactionId;

    @Column(length = 100)
    private String tollZoneId;

    @Column(length = 100)
    private String routeSegmentId;

    @Column
    private Double distanceKm;

    @Column
    private Double entryLatitude;

    @Column
    private Double entryLongitude;

    @Column
    private Double exitLatitude;

    @Column
    private Double exitLongitude;

    @Column
    private LocalDateTime entryTime;

    @Column
    private LocalDateTime exitTime;

    @Column(nullable = false)
    private LocalDateTime timestamp;

    @Column(length = 45) // IPv6 max length
    private String sourceIp;

    @Column(length = 500)
    private String userAgent;

    @Column(columnDefinition = "TEXT")
    private String pricingDetails; // JSON string with pricing breakdown

    @Column(columnDefinition = "TEXT")
    private String fraudAnalysisResult; // JSON string with fraud detection results

    @Column(columnDefinition = "TEXT")
    private String errorDetails; // Error information if transaction failed

    @Column(columnDefinition = "TEXT")
    private String additionalMetadata; // JSON string for extra data

    @Column(length = 50)
    private String severity; // LOW, MEDIUM, HIGH, CRITICAL

    @Column(length = 100)
    private String correlationId; // For tracking related events

    @PrePersist
    protected void onCreate() {
        if (timestamp == null) {
            timestamp = LocalDateTime.now();
        }
        if (severity == null) {
            severity = determineSeverity(eventType, transactionStatus);
        }
    }

    /**
     * Determines severity based on event type and transaction status.
     */
    private String determineSeverity(String eventType, String transactionStatus) {
        if (eventType == null || transactionStatus == null) return "LOW";
        
        return switch (eventType) {
            case "PAYMENT_FAILED" -> "HIGH";
            case "REFUND_PROCESSED" -> "MEDIUM";
            case "PAYMENT_COMPLETED" -> "LOW";
            case "TOLL_CALCULATED" -> "LOW";
            default -> switch (transactionStatus) {
                case "FAILED" -> "HIGH";
                case "DISPUTED" -> "MEDIUM";
                case "REFUNDED" -> "MEDIUM";
                default -> "LOW";
            };
        };
    }
}