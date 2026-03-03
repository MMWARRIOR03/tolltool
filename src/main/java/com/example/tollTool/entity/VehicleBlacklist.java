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

import java.time.LocalDateTime;

/**
 * Entity representing blacklisted vehicles that are banned from toll collection.
 * Vehicles can be blacklisted for fraud, repeated violations, or security reasons.
 */
@Entity
@Table(name = "vehicle_blacklist")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VehicleBlacklist {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "blacklist_id")
    private String blacklistId;

    @Column(name = "vehicle_id", nullable = false)
    @NotBlank(message = "Vehicle ID cannot be blank")
    @Size(max = 50, message = "Vehicle ID cannot exceed 50 characters")
    private String vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "blacklist_reason", nullable = false)
    @NotNull(message = "Blacklist reason cannot be null")
    private BlacklistReason blacklistReason;

    @Column(name = "description", length = 1000)
    @Size(max = 1000, message = "Description cannot exceed 1000 characters")
    private String description;

    @Column(name = "blacklisted_by", nullable = false)
    @NotBlank(message = "Blacklisted by cannot be blank")
    @Size(max = 50, message = "Blacklisted by cannot exceed 50 characters")
    private String blacklistedBy;

    @Column(name = "blacklisted_at", nullable = false)
    @NotNull(message = "Blacklist timestamp cannot be null")
    private LocalDateTime blacklistedAt;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "is_permanent", nullable = false)
    @Builder.Default
    private Boolean isPermanent = false;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "removed_at")
    private LocalDateTime removedAt;

    @Column(name = "removed_by")
    @Size(max = 50, message = "Removed by cannot exceed 50 characters")
    private String removedBy;

    @Column(name = "removal_reason", length = 1000)
    @Size(max = 1000, message = "Removal reason cannot exceed 1000 characters")
    private String removalReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /**
     * Check if the blacklist entry is currently active
     */
    public boolean isCurrentlyActive() {
        if (!isActive) {
            return false;
        }
        
        if (isPermanent) {
            return true;
        }
        
        if (expiresAt != null) {
            return LocalDateTime.now().isBefore(expiresAt);
        }
        
        return true;
    }

    /**
     * Check if the blacklist entry has expired
     */
    public boolean isExpired() {
        if (isPermanent || expiresAt == null) {
            return false;
        }
        
        return LocalDateTime.now().isAfter(expiresAt);
    }

    /**
     * Remove the vehicle from blacklist
     */
    public void removeFromBlacklist(String removedBy, String reason) {
        this.isActive = false;
        this.removedAt = LocalDateTime.now();
        this.removedBy = removedBy;
        this.removalReason = reason;
    }

    /**
     * Extend the blacklist period
     */
    public void extendBlacklist(LocalDateTime newExpiryDate) {
        if (!isPermanent) {
            this.expiresAt = newExpiryDate;
        }
    }

    /**
     * Make the blacklist permanent
     */
    public void makePermanent() {
        this.isPermanent = true;
        this.expiresAt = null;
    }
}