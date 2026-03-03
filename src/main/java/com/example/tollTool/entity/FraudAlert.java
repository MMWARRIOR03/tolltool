package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * FraudAlert entity representing detected fraud incidents in the toll system.
 * Maps to the fraud_alerts table in the database.
 */
@Entity
@Table(name = "fraud_alerts", indexes = {
    @Index(name = "idx_fraud_alerts_vehicle_timestamp", columnList = "vehicleId, detectedAt"),
    @Index(name = "idx_fraud_alerts_fraud_type", columnList = "fraudType"),
    @Index(name = "idx_fraud_alerts_severity", columnList = "severity")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FraudAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "alert_id")
    private UUID alertId;

    @Column(name = "vehicle_id", length = 50, nullable = false)
    @NotBlank(message = "Vehicle ID cannot be blank")
    @Size(max = 50, message = "Vehicle ID cannot exceed 50 characters")
    private String vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "fraud_type", nullable = false)
    @NotNull(message = "Fraud type cannot be null")
    private FraudType fraudType;

    @Column(name = "severity", nullable = false)
    @NotNull(message = "Severity cannot be null")
    @Min(value = 1, message = "Severity must be between 1 and 10")
    @Max(value = 10, message = "Severity must be between 1 and 10")
    @Builder.Default
    private Integer severity = 5;

    @Column(name = "description", length = 1000)
    @Size(max = 1000, message = "Description cannot exceed 1000 characters")
    private String description;

    @Column(name = "evidence", columnDefinition = "TEXT")
    private String evidence;

    @Column(name = "latitude", precision = 10, scale = 8)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 11, scale = 8)
    private BigDecimal longitude;

    @Column(name = "detected_at", nullable = false)
    @NotNull(message = "Detection timestamp cannot be null")
    private LocalDateTime detectedAt;

    @Column(name = "resolved", nullable = false)
    @Builder.Default
    private Boolean resolved = false;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @Column(name = "resolved_by", length = 50)
    @Size(max = 50, message = "Resolved by cannot exceed 50 characters")
    private String resolvedBy;

    @Column(name = "resolution_notes", length = 1000)
    @Size(max = 1000, message = "Resolution notes cannot exceed 1000 characters")
    private String resolutionNotes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Relationship with Vehicle entity
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id", referencedColumnName = "vehicle_id", insertable = false, updatable = false)
    private Vehicle vehicle;

    /**
     * Check if this is a high severity fraud alert
     * @return true if severity is 8 or higher
     */
    public boolean isHighSeverity() {
        return severity != null && severity >= 8;
    }

    /**
     * Check if this is a critical fraud alert requiring immediate action
     * @return true if severity is 10
     */
    public boolean isCritical() {
        return severity != null && severity == 10;
    }

    /**
     * Mark the fraud alert as resolved
     * @param resolvedBy the user who resolved the alert
     * @param resolutionNotes notes about the resolution
     */
    public void resolve(String resolvedBy, String resolutionNotes) {
        this.resolved = true;
        this.resolvedAt = LocalDateTime.now();
        this.resolvedBy = resolvedBy;
        this.resolutionNotes = resolutionNotes;
    }

    /**
     * Get coordinates as a formatted string
     * @return formatted coordinate string or null if coordinates are not available
     */
    public String getCoordinatesString() {
        if (latitude == null || longitude == null) {
            return null;
        }
        return String.format("%.6f, %.6f", latitude.doubleValue(), longitude.doubleValue());
    }

    /**
     * Get a summary of the fraud alert for logging
     * @return formatted summary string
     */
    public String getSummary() {
        return String.format("FraudAlert[%s] Vehicle: %s, Type: %s, Severity: %d, Time: %s", 
                           alertId, vehicleId, fraudType, severity, detectedAt);
    }
}