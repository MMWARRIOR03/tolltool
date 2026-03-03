package com.example.tollTool.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Entity for storing system event logs.
 * Captures system-level events, errors, and operational activities.
 */
@Entity
@Table(name = "system_event_logs", indexes = {
    @Index(name = "idx_system_event_timestamp", columnList = "timestamp"),
    @Index(name = "idx_system_event_type", columnList = "eventType"),
    @Index(name = "idx_system_event_severity", columnList = "severity"),
    @Index(name = "idx_system_event_component", columnList = "component"),
    @Index(name = "idx_system_event_correlation", columnList = "correlationId")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemEventLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String eventType; // SYSTEM_START, SYSTEM_STOP, ERROR, WARNING, INFO, PERFORMANCE_ALERT, HEALTH_CHECK

    @Column(nullable = false, length = 50)
    private String component; // GPS_SERVICE, TOLL_SERVICE, PAYMENT_SERVICE, FRAUD_SERVICE, DATABASE, RABBITMQ, REDIS

    @Column(nullable = false, length = 50)
    private String severity; // LOW, MEDIUM, HIGH, CRITICAL

    @Column(columnDefinition = "TEXT")
    private String message;

    @Column(columnDefinition = "TEXT")
    private String details; // Additional details or stack trace

    @Column(nullable = false)
    private LocalDateTime timestamp;

    @Column(length = 100)
    private String correlationId; // For tracking related events

    @Column(length = 100)
    private String traceId; // Distributed tracing ID

    @Column(length = 100)
    private String spanId; // Distributed tracing span ID

    @Column(columnDefinition = "TEXT")
    private String metadata; // JSON string with additional metadata

    @Column(length = 100)
    private String hostname; // Server hostname

    @Column(length = 50)
    private String environment; // DEVELOPMENT, STAGING, PRODUCTION

    @Column(length = 100)
    private String version; // Application version

    @Column
    private Long processingTimeMs; // Processing time in milliseconds

    @Column
    private Long memoryUsageMb; // Memory usage at time of event

    @Column
    private Double cpuUsagePercent; // CPU usage percentage

    @Column
    private Integer threadCount; // Active thread count

    @Column
    private Boolean isResolved; // Whether the issue has been resolved

    @Column
    private LocalDateTime resolvedAt;

    @Column(length = 100)
    private String resolvedBy;

    @Column(columnDefinition = "TEXT")
    private String resolutionNotes;

    @PrePersist
    protected void onCreate() {
        if (timestamp == null) {
            timestamp = LocalDateTime.now();
        }
        if (isResolved == null) {
            isResolved = false;
        }
        if (environment == null) {
            environment = "PRODUCTION"; // Default environment
        }
    }

    /**
     * Marks the event as resolved.
     */
    public void markAsResolved(String resolvedBy, String resolutionNotes) {
        this.isResolved = true;
        this.resolvedAt = LocalDateTime.now();
        this.resolvedBy = resolvedBy;
        this.resolutionNotes = resolutionNotes;
    }
}