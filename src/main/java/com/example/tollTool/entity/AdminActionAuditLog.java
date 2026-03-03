package com.example.tollTool.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Entity for storing administrative action audit logs.
 * Tracks all administrative actions performed in the system.
 */
@Entity
@Table(name = "admin_action_audit_logs", indexes = {
    @Index(name = "idx_admin_audit_timestamp", columnList = "timestamp"),
    @Index(name = "idx_admin_audit_admin_id", columnList = "adminUserId"),
    @Index(name = "idx_admin_audit_action_type", columnList = "actionType"),
    @Index(name = "idx_admin_audit_resource_type", columnList = "resourceType"),
    @Index(name = "idx_admin_audit_severity", columnList = "severity")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminActionAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String adminUserId;

    @Column(length = 100)
    private String adminUserName;

    @Column(length = 100)
    private String adminRole;

    @Column(nullable = false, length = 50)
    private String actionType; // CREATE, UPDATE, DELETE, VIEW, EXPORT, APPROVE, REJECT, SUSPEND, ACTIVATE

    @Column(nullable = false, length = 50)
    private String resourceType; // VEHICLE, USER, TOLL_ZONE, PRICING_RULE, DISPUTE, FRAUD_ALERT, SYSTEM_CONFIG

    @Column(length = 100)
    private String resourceId;

    @Column(columnDefinition = "TEXT")
    private String resourceDescription;

    @Column(columnDefinition = "TEXT")
    private String actionDescription;

    @Column(columnDefinition = "TEXT")
    private String previousValues; // JSON string with previous values for UPDATE actions

    @Column(columnDefinition = "TEXT")
    private String newValues; // JSON string with new values for CREATE/UPDATE actions

    @Column(nullable = false)
    private LocalDateTime timestamp;

    @Column(length = 45) // IPv6 max length
    private String sourceIp;

    @Column(length = 500)
    private String userAgent;

    @Column(length = 100)
    private String sessionId;

    @Column(length = 50)
    private String severity; // LOW, MEDIUM, HIGH, CRITICAL

    @Column(columnDefinition = "TEXT")
    private String justification; // Reason for the action

    @Column(length = 100)
    private String approvedBy; // For actions requiring approval

    @Column
    private LocalDateTime approvedAt;

    @Column(columnDefinition = "TEXT")
    private String additionalContext; // JSON string for extra context

    @Column(length = 100)
    private String correlationId; // For tracking related actions

    @Column
    private Boolean isSuccessful;

    @Column(columnDefinition = "TEXT")
    private String errorMessage; // If action failed

    @PrePersist
    protected void onCreate() {
        if (timestamp == null) {
            timestamp = LocalDateTime.now();
        }
        if (severity == null) {
            severity = determineSeverity(actionType, resourceType);
        }
        if (isSuccessful == null) {
            isSuccessful = true; // Default to successful unless specified otherwise
        }
    }

    /**
     * Determines severity based on action type and resource type.
     */
    private String determineSeverity(String actionType, String resourceType) {
        if (actionType == null || resourceType == null) return "LOW";
        
        // Critical actions
        if ("DELETE".equals(actionType) || "SUSPEND".equals(actionType)) {
            return "CRITICAL";
        }
        
        // High severity actions
        if ("UPDATE".equals(actionType) && ("SYSTEM_CONFIG".equals(resourceType) || 
            "PRICING_RULE".equals(resourceType) || "TOLL_ZONE".equals(resourceType))) {
            return "HIGH";
        }
        
        // Medium severity actions
        if ("CREATE".equals(actionType) || "APPROVE".equals(actionType) || "REJECT".equals(actionType)) {
            return "MEDIUM";
        }
        
        // Low severity actions (VIEW, EXPORT, etc.)
        return "LOW";
    }
}