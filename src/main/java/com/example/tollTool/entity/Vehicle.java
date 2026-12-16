package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.ToString;

/**
 * Vehicle entity representing registered vehicles in the toll system.
 * Maps to the vehicles table in the database.
 */
@Entity
@Table(name = "vehicles")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Vehicle {

    @Id
    @Column(name = "vehicle_id", length = 50)
    @NotBlank(message = "Vehicle ID cannot be blank")
    @Size(max = 50, message = "Vehicle ID cannot exceed 50 characters")
    private String vehicleId;

    @Column(name = "registration_number", length = 20, nullable = false, unique = true)
    @NotBlank(message = "Registration number cannot be blank")
    @Size(max = 20, message = "Registration number cannot exceed 20 characters")
    @Pattern(regexp = "^[A-Z]{2}[0-9]{2}[A-Z]{1,2}[0-9]{4}$", 
             message = "Registration number must follow Indian vehicle registration format")
    private String registrationNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", nullable = false)
    @NotNull(message = "Vehicle type cannot be null")
    private VehicleType vehicleType;

    @Column(name = "owner_id", length = 50, nullable = false)
    @NotBlank(message = "Owner ID cannot be blank")
    @Size(max = 50, message = "Owner ID cannot exceed 50 characters")
    private String ownerId;

    @Column(name = "device_id", length = 50)
    @Size(max = 50, message = "Device ID cannot exceed 50 characters")
    private String deviceId;

    @Column(name = "device_secret_hash", length = 100)
    @JsonIgnore
    @ToString.Exclude
    private String deviceSecretHash;

    @Column(name = "device_credential_version", length = 36)
    @JsonIgnore
    @ToString.Exclude
    private String deviceCredentialVersion;

    @Column(name = "device_imei", length = 20)
    @Size(max = 20, message = "Device IMEI cannot exceed 20 characters")
    @Pattern(regexp = "^[0-9]{15}$", message = "Device IMEI must be 15 digits")
    private String deviceImei;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @NotNull(message = "Vehicle status cannot be null")
    @Builder.Default
    private VehicleStatus status = VehicleStatus.ACTIVE;

    @CreationTimestamp
    @Column(name = "registered_at", nullable = false, updatable = false)
    private LocalDateTime registeredAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * Check if the vehicle is currently active and can be used for toll collection
     */
    public boolean isActive() {
        return this.status == VehicleStatus.ACTIVE;
    }

    /**
     * Check if the vehicle has a registered GPS device
     */
    public boolean hasRegisteredDevice() {
        return this.deviceId != null && !this.deviceId.trim().isEmpty();
    }

    /**
     * Get device information as a formatted string
     */
    public String getDeviceInfo() {
        if (deviceId == null && deviceImei == null) {
            return "No device registered";
        }
        StringBuilder info = new StringBuilder();
        if (deviceId != null) {
            info.append("Device ID: ").append(deviceId);
        }
        if (deviceImei != null) {
            if (info.length() > 0) {
                info.append(", ");
            }
            info.append("IMEI: ").append(deviceImei);
        }
        return info.toString();
    }

    /**
     * Activate the vehicle for toll collection
     */
    public void activate() {
        if (this.status == VehicleStatus.SUSPENDED || this.status == VehicleStatus.INACTIVE) {
            this.status = VehicleStatus.ACTIVE;
        }
    }

    /**
     * Suspend the vehicle from toll collection
     */
    public void suspend() {
        if (this.status == VehicleStatus.ACTIVE) {
            this.status = VehicleStatus.SUSPENDED;
        }
    }

    /**
     * Deactivate the vehicle
     */
    public void deactivate() {
        if (this.status != VehicleStatus.BLACKLISTED) {
            this.status = VehicleStatus.INACTIVE;
        }
    }

    /**
     * Blacklist the vehicle (permanent action)
     */
    public void blacklist() {
        this.status = VehicleStatus.BLACKLISTED;
    }

    /**
     * Register or update device information
     */
    public void registerDevice(String deviceId, String deviceImei) {
        this.deviceId = deviceId;
        this.deviceImei = deviceImei;
    }
}
