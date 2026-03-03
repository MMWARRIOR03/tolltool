package com.example.tollTool.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Entity for storing security audit logs.
 * Tracks all security-related events in the system.
 */
@Entity
@Table(name = "security_audit_logs", indexes = {
    @Index(name = "idx_audit_timestamp", columnList = "timestamp"),
    @Index(name = "idx_audit_event_type", columnList = "eventType"),
    @Index(name = "idx_audit_source_ip", columnList = "sourceIp"),
    @Index(name = "idx_audit_resource", columnList = "resource")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SecurityAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String eventType;

    @Column(nullable = false, length = 45) // IPv6 max length
    private String sourceIp;

    @Column(length = 255)
    private String resource;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 500)
    private String userAgent;

    @Column(nullable = false)
    private LocalDateTime timestamp;

    @Column(length = 100)
    private String userId;

    @Column(length = 100)
    private String sessionId;

    @Column(length = 50)
    private String severity; // LOW, MEDIUM, HIGH, CRITICAL

    @Column(columnDefinition = "TEXT")
    private String additionalData; // JSON string for extra data

    @PrePersist
    protected void onCreate() {
        if (timestamp == null) {
            timestamp = LocalDateTime.now();
        }
        if (severity == null) {
            severity = determineSeverity(eventType);
        }
    }

    /**
     * Determines severity based on event type.
     */
    private String determineSeverity(String eventType) {
        if (eventType == null) return "LOW";
        
        return switch (eventType) {
            case "FRAUD_DETECTED", "SUSPICIOUS_ACTIVITY", "UNAUTHORIZED_ACCESS" -> "CRITICAL";
            case "AUTH_FAILURE", "RATE_LIMIT_EXCEEDED", "INVALID_TOKEN" -> "HIGH";
            case "GPS_DATA_ACCESS", "PAYMENT_FAILURE", "ADMIN_ACTION" -> "MEDIUM";
            default -> "LOW";
        };
    }
}