package com.example.tollTool.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

/**
 * DTO for device registration requests
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeviceRegistrationRequest {

    @NotBlank(message = "Vehicle ID cannot be blank")
    @Size(max = 50, message = "Vehicle ID cannot exceed 50 characters")
    private String vehicleId;

    @NotBlank(message = "Device ID cannot be blank")
    @Size(max = 50, message = "Device ID cannot exceed 50 characters")
    private String deviceId;

    @NotBlank(message = "Device IMEI cannot be blank")
    @Size(max = 20, message = "Device IMEI cannot exceed 20 characters")
    @Pattern(regexp = "^[0-9]{15}$", message = "Device IMEI must be 15 digits")
    private String deviceImei;
}