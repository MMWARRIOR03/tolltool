package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Entity representing geofence violations detected by the system.
 * Tracks violations such as entering restricted areas or invalid coordinates.
 */
@Entity
@Table(name = "geofence_violations")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GeofenceViolation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "violation_id")
    private String violationId;

    @Column(name = "vehicle_id", nullable = false)
    @NotBlank(message = "Vehicle ID cannot be blank")
    @Size(max = 50, message = "Vehicle ID cannot exceed 50 characters")
    private String vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "violation_type", nullable = false)
    @NotNull(message = "Violation type cannot be null")
    private GeofenceViolationType violationType;

    @Column(name = "latitude", precision = 10, scale = 8)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 11, scale = 8)
    private BigDecimal longitude;

    @Column(name = "restricted_area_name")
    @Size(max = 100, message = "Restricted area name cannot exceed 100 characters")
    private String restrictedAreaName;

    @Column(name = "description", length = 1000)
    @Size(max = 1000, message = "Description cannot exceed 1000 characters")
    private String description;

    @Column(name = "penalty_amount", precision = 10, scale = 2)
    private BigDecimal penaltyAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @NotNull(message = "Violation status cannot be null")
    @Builder.Default
    private ViolationStatus status = ViolationStatus.PENDING;

    @Column(name = "detected_at", nullable = false)
    @NotNull(message = "Detection timestamp cannot be null")
    private LocalDateTime detectedAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @Column(name = "resolved_by")
    @Size(max = 50, message = "Resolved by cannot exceed 50 characters")
    private String resolvedBy;

    @Column(name = "resolution_notes", length = 1000)
    @Size(max = 1000, message = "Resolution notes cannot exceed 1000 characters")
    private String resolutionNotes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /**
     * Check if the violation is resolved
     */
    public boolean isResolved() {
        return status == ViolationStatus.RESOLVED || status == ViolationStatus.DISMISSED;
    }

    /**
     * Check if the violation is pending action
     */
    public boolean isPending() {
        return status == ViolationStatus.PENDING;
    }

    /**
     * Check if penalty has been applied
     */
    public boolean hasPenalty() {
        return penaltyAmount != null && penaltyAmount.compareTo(BigDecimal.ZERO) > 0;
    }

    /**
     * Resolve the violation
     */
    public void resolve(String resolvedBy, String notes) {
        this.status = ViolationStatus.RESOLVED;
        this.resolvedAt = LocalDateTime.now();
        this.resolvedBy = resolvedBy;
        this.resolutionNotes = notes;
    }

    /**
     * Dismiss the violation (false positive)
     */
    public void dismiss(String resolvedBy, String notes) {
        this.status = ViolationStatus.DISMISSED;
        this.resolvedAt = LocalDateTime.now();
        this.resolvedBy = resolvedBy;
        this.resolutionNotes = notes;
    }

    /**
     * Apply penalty to the violation
     */
    public void applyPenalty(BigDecimal amount) {
        this.penaltyAmount = amount;
        this.status = ViolationStatus.PENALTY_APPLIED;
    }
}